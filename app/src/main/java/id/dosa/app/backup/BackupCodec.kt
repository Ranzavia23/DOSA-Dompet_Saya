package id.dosa.app.backup

import id.dosa.app.domain.logic.TransactionValidator
import id.dosa.app.domain.model.Category
import id.dosa.app.domain.model.CategoryType
import id.dosa.app.domain.model.DomainValidationException
import id.dosa.app.domain.model.ScheduleFrequency
import id.dosa.app.domain.model.ScheduledTransfer
import id.dosa.app.domain.model.Transaction
import id.dosa.app.domain.model.TransactionType
import id.dosa.app.domain.model.Wallet
import id.dosa.app.domain.model.WalletType
import id.dosa.app.schedule.ScheduledTransferValidator
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction
import java.time.LocalDate
import kotlinx.serialization.SerializationException
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

object BackupCodec {
    const val BACKUP_FORMAT_VERSION = 1
    const val CURRENT_SCHEMA_VERSION = 2
    private const val MIN_SCHEMA_VERSION = 1

    private val strictJson = Json {
        encodeDefaults = true
        ignoreUnknownKeys = false
        isLenient = false
        explicitNulls = true
    }

    fun encode(snapshot: BackupSnapshot, exportedAt: Long): String {
        val dto = BackupDocumentDto(
            backupFormatVersion = BACKUP_FORMAT_VERSION,
            schemaVersion = CURRENT_SCHEMA_VERSION,
            exportedAt = exportedAt,
            wallets = snapshot.wallets.map { w ->
                BackupWalletDto(
                    id = w.id,
                    name = w.name,
                    type = w.type.name,
                    archived = w.archived,
                )
            },
            categories = snapshot.categories.map { c ->
                BackupCategoryDto(
                    id = c.id,
                    name = c.name,
                    type = c.type.name,
                    archived = c.archived,
                )
            },
            transactions = snapshot.transactions.map { tx ->
                BackupTransactionDto(
                    id = tx.id,
                    type = tx.type.name,
                    walletId = tx.walletId,
                    toWalletId = tx.toWalletId,
                    categoryId = tx.categoryId,
                    amount = tx.amount,
                    fee = tx.fee,
                    date = tx.date,
                    createdAt = tx.createdAt,
                    note = tx.note,
                )
            },
            scheduledTransfers = snapshot.scheduledTransfers.map { s ->
                BackupScheduledTransferDto(
                    id = s.id,
                    name = s.name,
                    fromWalletId = s.fromWalletId,
                    toWalletId = s.toWalletId,
                    amount = s.amount,
                    fee = s.fee,
                    frequency = s.frequency.name,
                    nextRunDate = s.nextRunDate,
                    dayOfMonth = s.dayOfMonth,
                    active = s.active,
                    lastExecutedDate = s.lastExecutedDate,
                    createdAt = s.createdAt,
                )
            },
        )
        return strictJson.encodeToString(dto)
    }

    fun decodeUtf8Strict(bytes: ByteArray): String {
        val decoder = Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
        return try {
            decoder.decode(ByteBuffer.wrap(bytes)).toString()
        } catch (e: CharacterCodingException) {
            throw BackupException(
                code = BackupErrorCode.INVALID_DATA,
                message = "Isi file backup rusak atau tidak bisa dibaca. Data kamu tidak berubah.",
                cause = e,
            )
        }
    }

    fun decodeAndValidate(jsonString: String): BackupSnapshot {
        val dto = try {
            strictJson.decodeFromString<BackupDocumentDto>(jsonString)
        } catch (e: SerializationException) {
            throw BackupException(
                code = BackupErrorCode.INVALID_DATA,
                message = "Isi file backup rusak atau tidak cocok dengan format DOSA. Data kamu tidak berubah.",
                cause = e,
            )
        } catch (e: IllegalArgumentException) {
            throw BackupException(
                code = BackupErrorCode.INVALID_DATA,
                message = "Isi file backup tidak valid. Data kamu tidak berubah.",
                cause = e,
            )
        }

        if (dto.backupFormatVersion != BACKUP_FORMAT_VERSION) {
            throw BackupException(
                code = BackupErrorCode.INVALID_DATA,
                message = "File backup ini tidak didukung versi aplikasi sekarang. Data kamu tidak berubah.",
            )
        }
        if (dto.schemaVersion !in MIN_SCHEMA_VERSION..CURRENT_SCHEMA_VERSION) {
            throw BackupException(
                code = BackupErrorCode.INVALID_DATA,
                message = "File backup ini dibuat dengan versi aplikasi yang lebih baru. Perbarui aplikasi dulu untuk membukanya.",
            )
        }

        val wallets = dto.wallets.map { w ->
            val walletType = parseEnum<WalletType>(w.type, "jenis dompet")
            Wallet(
                id = w.id.trim(),
                name = w.name.trim(),
                type = walletType,
                archived = w.archived,
            )
        }

        val categories = dto.categories.map { c ->
            val categoryType = parseEnum<CategoryType>(c.type, "tipe kategori")
            Category(
                id = c.id.trim(),
                name = c.name.trim(),
                type = categoryType,
                archived = c.archived,
            )
        }

        val transactions = dto.transactions.map { tx ->
            val txType = parseEnum<TransactionType>(tx.type, "tipe transaksi")
            Transaction(
                id = tx.id.trim(),
                type = txType,
                walletId = tx.walletId.trim(),
                toWalletId = tx.toWalletId?.trim()?.ifBlank { null },
                categoryId = tx.categoryId?.trim()?.ifBlank { null },
                amount = tx.amount,
                fee = tx.fee,
                date = tx.date.trim(),
                createdAt = tx.createdAt,
                note = tx.note?.trim()?.ifBlank { null },
            )
        }

        val scheduledTransfers = dto.scheduledTransfers.map { s ->
            val frequency = parseEnum<ScheduleFrequency>(s.frequency, "frekuensi jadwal")
            val nextDate = s.nextRunDate.trim()
            if (frequency != ScheduleFrequency.MONTHLY && s.dayOfMonth != null) {
                throw BackupException(
                    code = BackupErrorCode.INVALID_DATA,
                    message = "Data jadwal transfer di file backup tidak cocok. Data kamu tidak berubah.",
                )
            }
            ScheduledTransfer(
                id = s.id.trim(),
                name = s.name?.trim()?.ifBlank { null },
                fromWalletId = s.fromWalletId.trim(),
                toWalletId = s.toWalletId.trim(),
                amount = s.amount,
                fee = s.fee,
                frequency = frequency,
                nextRunDate = nextDate,
                dayOfMonth = s.dayOfMonth,
                active = s.active,
                lastExecutedDate = s.lastExecutedDate?.trim()?.ifBlank { null },
                createdAt = s.createdAt,
            )
        }

        val snapshot = BackupSnapshot(
            wallets = wallets,
            categories = categories,
            transactions = transactions,
            scheduledTransfers = scheduledTransfers,
        )
        validateSnapshot(snapshot)
        return snapshot
    }

    fun validateSnapshot(snapshot: BackupSnapshot) {
        try {
            val walletById = HashMap<String, Wallet>(snapshot.wallets.size)
            for (wallet in snapshot.wallets) {
                if (wallet.id.isBlank()) {
                    throw DomainValidationException("ID dompet pada backup tidak boleh kosong")
                }
                if (wallet.name.isBlank()) {
                    throw DomainValidationException("Nama dompet pada backup tidak boleh kosong")
                }
                if (walletById.put(wallet.id, wallet) != null) {
                    throw DomainValidationException("Ditemukan ID dompet duplikat pada backup")
                }
            }

            val categoryById = HashMap<String, Category>(snapshot.categories.size)
            for (category in snapshot.categories) {
                if (category.id.isBlank()) {
                    throw DomainValidationException("ID kategori pada backup tidak boleh kosong")
                }
                if (category.name.isBlank()) {
                    throw DomainValidationException("Nama kategori pada backup tidak boleh kosong")
                }
                if (categoryById.put(category.id, category) != null) {
                    throw DomainValidationException("Ditemukan ID kategori duplikat pada backup")
                }
            }

            val txIds = HashSet<String>(snapshot.transactions.size)
            val openingWalletIds = HashSet<String>()
            for (tx in snapshot.transactions) {
                if (tx.id.isBlank()) {
                    throw DomainValidationException("ID transaksi pada backup tidak boleh kosong")
                }
                if (!txIds.add(tx.id)) {
                    throw DomainValidationException("Ditemukan ID transaksi duplikat pada backup")
                }

                val wallet = walletById[tx.walletId]
                val toWallet = tx.toWalletId?.let { id ->
                    walletById[id]
                        ?: throw DomainValidationException("Transaksi merujuk dompet tujuan yang tidak ada di backup")
                }
                val category = tx.categoryId?.let { id ->
                    categoryById[id]
                        ?: throw DomainValidationException("Transaksi merujuk kategori yang tidak ada di backup")
                }

                // Teruskan existingTransaction = tx agar transaksi historis pada dompet/kategori terarsip tetap sah,
                // sementara seluruh aturan nominal, biaya, tipe kategori, dan format tanggal tetap divalidasi penuh.
                TransactionValidator.validate(
                    transaction = tx,
                    wallet = wallet,
                    toWallet = toWallet,
                    category = category,
                    existingTransaction = tx,
                )

                if (tx.type == TransactionType.TRANSFER && tx.amount > Long.MAX_VALUE - tx.fee) {
                    throw DomainValidationException("Nominal transfer pada file backup terlalu besar")
                }
                if (tx.type == TransactionType.OPENING && !openingWalletIds.add(tx.walletId)) {
                    throw DomainValidationException("Satu dompet tidak boleh punya lebih dari satu saldo awal")
                }
            }

            val scheduleIds = HashSet<String>(snapshot.scheduledTransfers.size)
            for (schedule in snapshot.scheduledTransfers) {
                if (schedule.id.isBlank()) {
                    throw DomainValidationException("ID jadwal transfer pada backup tidak boleh kosong")
                }
                if (!scheduleIds.add(schedule.id)) {
                    throw DomainValidationException("Ditemukan jadwal transfer ganda pada backup")
                }
                if (schedule.frequency != ScheduleFrequency.MONTHLY && schedule.dayOfMonth != null) {
                    throw DomainValidationException("Pengaturan tanggal jadwal transfer tidak cocok")
                }
                if (schedule.lastExecutedDate != null) {
                    TransactionValidator.validateDate(schedule.lastExecutedDate)
                }

                val fromWallet = walletById[schedule.fromWalletId]
                val toWallet = walletById[schedule.toWalletId]
                ScheduledTransferValidator.validate(
                    schedule = schedule,
                    fromWallet = fromWallet,
                    toWallet = toWallet,
                    requireActiveWallets = schedule.active,
                )
                // Pastikan tanggal valid dan dapat diparse LocalDate
                LocalDate.parse(schedule.nextRunDate)
            }
        } catch (e: DomainValidationException) {
            throw BackupException(
                code = BackupErrorCode.INVALID_DATA,
                message = "${e.message ?: "Isi file backup tidak valid"}. Data kamu tidak berubah.",
                cause = e,
            )
        }
    }

    private inline fun <reified E : Enum<E>> parseEnum(raw: String, fieldLabel: String): E =
        try {
            enumValueOf<E>(raw.trim())
        } catch (_: IllegalArgumentException) {
            throw BackupException(
                code = BackupErrorCode.INVALID_DATA,
                message = "Data $fieldLabel pada file backup tidak dikenali. Data kamu tidak berubah.",
            )
        }
}
