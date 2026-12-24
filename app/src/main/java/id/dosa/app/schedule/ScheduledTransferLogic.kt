package id.dosa.app.schedule

import id.dosa.app.data.local.dao.ScheduledTransferDao
import id.dosa.app.data.local.dao.TransactionDao
import id.dosa.app.data.local.dao.WalletDao
import id.dosa.app.data.local.entity.TransactionEntity
import id.dosa.app.data.local.entity.toDomain
import id.dosa.app.domain.logic.LedgerCalculator
import id.dosa.app.domain.logic.RupiahFormatter
import id.dosa.app.domain.logic.TransactionValidator
import id.dosa.app.domain.model.DomainValidationException
import id.dosa.app.domain.model.ScheduleFrequency
import id.dosa.app.domain.model.ScheduledTransfer
import id.dosa.app.domain.model.TransactionType
import id.dosa.app.domain.model.Wallet
import id.dosa.app.domain.repository.TransactionRunner
import java.time.Duration
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit
import java.util.UUID
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class NextCycleComputation(
    val nextRunDate: LocalDate,
    val missedPreviousCycles: Boolean,
)

data class ScheduledWorkerSlot(
    val targetRunDate: LocalDate,
    val uniqueWorkName: String,
    val delayMillis: Long,
)

sealed interface ScheduledExecutionEvent {
    val scheduleId: String
    val scheduleName: String?
    val fromWalletName: String
    val toWalletName: String
    val executionDate: String

    data class Executed(
        override val scheduleId: String,
        override val scheduleName: String?,
        override val fromWalletName: String,
        override val toWalletName: String,
        val amount: Long,
        val fee: Long,
        override val executionDate: String,
        val missedCycles: Boolean,
    ) : ScheduledExecutionEvent

    data class FailedInsufficientBalance(
        override val scheduleId: String,
        override val scheduleName: String?,
        override val fromWalletName: String,
        override val toWalletName: String,
        val requiredTotal: Long,
        override val executionDate: String,
    ) : ScheduledExecutionEvent
}

data class ScheduledTransferNotificationContent(
    val scheduleId: String,
    val executionDate: String,
    val publicTitle: String,
    val publicText: String,
    val privateTitle: String,
    val privateText: String,
)

object ScheduledTransferDateCalculator {
    const val WORKER_HOUR = 0
    const val WORKER_MINUTE = 10
    private const val WORK_NAME_PREFIX = "dosa_scheduled_transfer_"

    fun uniqueWorkNameForDate(date: LocalDate): String = "$WORK_NAME_PREFIX$date"

    fun buildTransferNote(name: String?): String {
        val clean = name?.trim().orEmpty()
        return if (clean.isEmpty()) "[Terjadwal]" else "[Terjadwal] $clean"
    }

    fun advanceOneCycle(
        currentRunDate: LocalDate,
        frequency: ScheduleFrequency,
        anchorDayOfMonth: Int? = null,
    ): LocalDate = when (frequency) {
        ScheduleFrequency.DAILY -> currentRunDate.plusDays(1)
        ScheduleFrequency.WEEKLY -> currentRunDate.plusWeeks(1)
        ScheduleFrequency.MONTHLY -> {
            val targetDay = (anchorDayOfMonth ?: currentRunDate.dayOfMonth).coerceIn(1, 31)
            val nextMonth = YearMonth.from(currentRunDate).plusMonths(1)
            nextMonth.atDay(minOf(targetDay, nextMonth.lengthOfMonth()))
        }
    }

    /**
     * Menghitung tanggal siklus masa depan berikutnya (> today) dalam waktu konstan O(1),
     * termasuk saat jadwal terlewat bertahun-tahun.
     */
    fun computeNextFutureRunDate(
        scheduledRunDate: LocalDate,
        today: LocalDate,
        frequency: ScheduleFrequency,
        anchorDayOfMonth: Int? = null,
    ): NextCycleComputation {
        if (scheduledRunDate.isAfter(today)) {
            return NextCycleComputation(
                nextRunDate = scheduledRunDate,
                missedPreviousCycles = false,
            )
        }

        val singleAdvance = advanceOneCycle(scheduledRunDate, frequency, anchorDayOfMonth)
        val missed = !singleAdvance.isAfter(today)

        val nextFutureDate = when (frequency) {
            ScheduleFrequency.DAILY -> today.plusDays(1)
            ScheduleFrequency.WEEKLY -> {
                val daysBetween = ChronoUnit.DAYS.between(scheduledRunDate, today)
                val weeksToAdvance = (daysBetween / 7L) + 1L
                scheduledRunDate.plusWeeks(weeksToAdvance)
            }

            ScheduleFrequency.MONTHLY -> {
                val targetDay = (anchorDayOfMonth ?: scheduledRunDate.dayOfMonth).coerceIn(1, 31)
                val currentMonth = YearMonth.from(today)
                val candidateThisMonth = currentMonth.atDay(minOf(targetDay, currentMonth.lengthOfMonth()))
                if (candidateThisMonth.isAfter(today)) {
                    candidateThisMonth
                } else {
                    val nextMonth = currentMonth.plusMonths(1)
                    nextMonth.atDay(minOf(targetDay, nextMonth.lengthOfMonth()))
                }
            }
        }

        return NextCycleComputation(
            nextRunDate = nextFutureDate,
            missedPreviousCycles = missed,
        )
    }

    fun computeNextWorkerSchedule(now: ZonedDateTime): ScheduledWorkerSlot {
        val todayTarget = now.toLocalDate().atTime(WORKER_HOUR, WORKER_MINUTE).atZone(now.zone)
        val targetDateTime = if (now.isBefore(todayTarget)) {
            todayTarget
        } else {
            now.toLocalDate().plusDays(1).atTime(WORKER_HOUR, WORKER_MINUTE).atZone(now.zone)
        }
        val runDate = targetDateTime.toLocalDate()
        val delayMillis = Duration.between(now, targetDateTime).toMillis().coerceAtLeast(0L)
        return ScheduledWorkerSlot(
            targetRunDate = runDate,
            uniqueWorkName = uniqueWorkNameForDate(runDate),
            delayMillis = delayMillis,
        )
    }

    fun computeWorkerScheduleAfterRun(
        now: ZonedDateTime,
        completedRunDate: LocalDate?,
    ): ScheduledWorkerSlot {
        val anchorDate = completedRunDate ?: now.toLocalDate()
        val candidate = computeNextWorkerSchedule(now)
        if (candidate.targetRunDate.isAfter(anchorDate)) {
            return candidate
        }
        val nextRunDate = anchorDate.plusDays(1)
        val targetDateTime = nextRunDate.atTime(WORKER_HOUR, WORKER_MINUTE).atZone(now.zone)
        val delayMillis = Duration.between(now, targetDateTime).toMillis().coerceAtLeast(0L)
        return ScheduledWorkerSlot(
            targetRunDate = nextRunDate,
            uniqueWorkName = uniqueWorkNameForDate(nextRunDate),
            delayMillis = delayMillis,
        )
    }
}

object ScheduledTransferValidator {
    fun validate(
        schedule: ScheduledTransfer,
        fromWallet: Wallet?,
        toWallet: Wallet?,
        requireActiveWallets: Boolean = true,
    ) {
        TransactionValidator.validateDate(schedule.nextRunDate)

        if (schedule.amount <= 0L) {
            throw DomainValidationException("Nominal transfer terjadwal harus lebih dari 0")
        }
        if (schedule.fee < 0L) {
            throw DomainValidationException("Biaya admin tidak boleh negatif")
        }
        if (schedule.amount > Long.MAX_VALUE - schedule.fee) {
            throw DomainValidationException("Total transfer terlalu besar")
        }
        if (fromWallet == null) {
            throw DomainValidationException("Dompet asal tidak ditemukan")
        }
        if (toWallet == null) {
            throw DomainValidationException("Dompet tujuan tidak ditemukan")
        }
        if (schedule.fromWalletId == schedule.toWalletId) {
            throw DomainValidationException("Dompet asal dan tujuan harus berbeda")
        }
        if (requireActiveWallets) {
            if (fromWallet.archived) {
                throw DomainValidationException("Dompet asal yang diarsipkan tidak dapat dipakai untuk jadwal aktif")
            }
            if (toWallet.archived) {
                throw DomainValidationException("Dompet tujuan yang diarsipkan tidak dapat dipakai untuk jadwal aktif")
            }
        }
        if (schedule.frequency == ScheduleFrequency.MONTHLY) {
            val dom = schedule.dayOfMonth
            if (dom != null && dom !in 1..31) {
                throw DomainValidationException("Tanggal bulanan harus antara 1 sampai 31")
            }
        }
    }
}

object ScheduledTransferNotificationFormatter {
    private const val PUBLIC_TITLE = "DOSA"
    private const val PUBLIC_TEXT_EXECUTED = "Pembaruan transfer terjadwal tersedia"
    private const val PUBLIC_TEXT_FAILED = "Peringatan transfer terjadwal tersedia"

    fun format(event: ScheduledExecutionEvent): ScheduledTransferNotificationContent {
        val label = event.scheduleName?.takeIf { it.isNotBlank() }
            ?: "${event.fromWalletName} ke ${event.toWalletName}"

        return when (event) {
            is ScheduledExecutionEvent.Executed -> {
                val feeSuffix = if (event.fee > 0L) {
                    " (+ biaya ${RupiahFormatter.format(event.fee)})"
                } else {
                    ""
                }
                val title = if (event.missedCycles) {
                    "Transfer Terjadwal Diproses (${event.executionDate})"
                } else {
                    "Transfer Terjadwal Berhasil (${event.executionDate})"
                }
                val text = if (event.missedCycles) {
                    "Jadwal $label sempat terlewat dan diproses 1 kali: " +
                        "${RupiahFormatter.format(event.amount)}$feeSuffix " +
                        "dari ${event.fromWalletName} ke ${event.toWalletName}."
                } else {
                    "$label: ${RupiahFormatter.format(event.amount)}$feeSuffix " +
                        "dari ${event.fromWalletName} ke ${event.toWalletName}."
                }
                ScheduledTransferNotificationContent(
                    scheduleId = event.scheduleId,
                    executionDate = event.executionDate,
                    publicTitle = PUBLIC_TITLE,
                    publicText = PUBLIC_TEXT_EXECUTED,
                    privateTitle = title,
                    privateText = text,
                )
            }

            is ScheduledExecutionEvent.FailedInsufficientBalance -> {
                ScheduledTransferNotificationContent(
                    scheduleId = event.scheduleId,
                    executionDate = event.executionDate,
                    publicTitle = PUBLIC_TITLE,
                    publicText = PUBLIC_TEXT_FAILED,
                    privateTitle = "Transfer Terjadwal Gagal (${event.executionDate})",
                    privateText = "Saldo ${event.fromWalletName} tidak mencukupi untuk $label " +
                        "(butuh ${RupiahFormatter.format(event.requiredTotal)}). " +
                        "Jadwal dilanjutkan ke siklus berikutnya.",
                )
            }
        }
    }
}

class ScheduledTransferExecutor(
    private val walletDao: WalletDao,
    private val transactionDao: TransactionDao,
    private val scheduledTransferDao: ScheduledTransferDao,
    private val transactionRunner: TransactionRunner,
    private val eventNotifier: (ScheduledExecutionEvent) -> Unit,
    private val todayProvider: () -> LocalDate = { LocalDate.now() },
    private val nowProvider: () -> Long = { System.currentTimeMillis() },
    private val executionMutex: Mutex = Mutex(),
) {

    suspend fun processDueSchedules(): List<ScheduledExecutionEvent> = executionMutex.withLock {
        val today = todayProvider()
        val todayStr = today.toString()
        val dueCandidates = scheduledTransferDao.getDueActive(todayStr)
        if (dueCandidates.isEmpty()) return@withLock emptyList()

        val emittedEvents = ArrayList<ScheduledExecutionEvent>(dueCandidates.size)
        for (candidate in dueCandidates) {
            val event = transactionRunner.runInTransaction {
                val current = scheduledTransferDao.getById(candidate.id) ?: return@runInTransaction null
                if (!current.active) return@runInTransaction null
                if (current.lastExecutedDate == todayStr) return@runInTransaction null

                val scheduledDate = runCatching { LocalDate.parse(current.nextRunDate) }.getOrNull()
                    ?: return@runInTransaction null
                if (scheduledDate.isAfter(today)) return@runInTransaction null

                val fromWallet = walletDao.getById(current.fromWalletId) ?: return@runInTransaction null
                val toWallet = walletDao.getById(current.toWalletId) ?: return@runInTransaction null
                if (fromWallet.archived || toWallet.archived) return@runInTransaction null

                val nextCycle = ScheduledTransferDateCalculator.computeNextFutureRunDate(
                    scheduledRunDate = scheduledDate,
                    today = today,
                    frequency = current.frequency,
                    anchorDayOfMonth = current.dayOfMonth,
                )

                val requiredTotal = if (current.amount > Long.MAX_VALUE - current.fee) {
                    Long.MAX_VALUE
                } else {
                    current.amount + current.fee
                }

                val allTransactions = transactionDao.getAll().map { it.toDomain() }
                val sourceBalance = LedgerCalculator.calculateWalletBalance(
                    walletId = current.fromWalletId,
                    transactions = allTransactions,
                )

                if (sourceBalance < requiredTotal) {
                    scheduledTransferDao.update(
                        current.copy(
                            nextRunDate = nextCycle.nextRunDate.toString(),
                            lastExecutedDate = todayStr,
                        ),
                    )
                    return@runInTransaction ScheduledExecutionEvent.FailedInsufficientBalance(
                        scheduleId = current.id,
                        scheduleName = current.name,
                        fromWalletName = fromWallet.name,
                        toWalletName = toWallet.name,
                        requiredTotal = requiredTotal,
                        executionDate = todayStr,
                    )
                }

                transactionDao.insert(
                    TransactionEntity(
                        id = UUID.randomUUID().toString(),
                        type = TransactionType.TRANSFER,
                        walletId = current.fromWalletId,
                        toWalletId = current.toWalletId,
                        categoryId = null,
                        amount = current.amount,
                        fee = current.fee,
                        date = todayStr,
                        createdAt = nowProvider(),
                        note = ScheduledTransferDateCalculator.buildTransferNote(current.name),
                    ),
                )
                scheduledTransferDao.update(
                    current.copy(
                        nextRunDate = nextCycle.nextRunDate.toString(),
                        lastExecutedDate = todayStr,
                    ),
                )
                ScheduledExecutionEvent.Executed(
                    scheduleId = current.id,
                    scheduleName = current.name,
                    fromWalletName = fromWallet.name,
                    toWalletName = toWallet.name,
                    amount = current.amount,
                    fee = current.fee,
                    executionDate = todayStr,
                    missedCycles = nextCycle.missedPreviousCycles,
                )
            }
            if (event != null) {
                emittedEvents.add(event)
            }
        }

        for (event in emittedEvents) {
            runCatching { eventNotifier(event) }
        }
        emittedEvents
    }
}
