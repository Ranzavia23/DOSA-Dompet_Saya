package id.dosa.app.domain.logic

import id.dosa.app.domain.model.Category
import id.dosa.app.domain.model.CategoryType
import id.dosa.app.domain.model.DomainValidationException
import id.dosa.app.domain.model.Transaction
import id.dosa.app.domain.model.TransactionType
import id.dosa.app.domain.model.Wallet
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.time.format.ResolverStyle

object TransactionValidator {

    private val STRICT_ISO_DATE_PATTERN = Regex("^\\d{4}-\\d{2}-\\d{2}$")
    private val STRICT_ISO_DATE_FORMATTER: DateTimeFormatter =
        DateTimeFormatter.ofPattern("uuuu-MM-dd").withResolverStyle(ResolverStyle.STRICT)

    fun validateDate(date: String) {
        if (!STRICT_ISO_DATE_PATTERN.matches(date)) {
            throw DomainValidationException("Format tanggal harus YYYY-MM-DD")
        }
        try {
            LocalDate.parse(date, STRICT_ISO_DATE_FORMATTER)
        } catch (_: DateTimeParseException) {
            throw DomainValidationException("Tanggal tidak valid")
        }
    }

    fun validate(
        transaction: Transaction,
        wallet: Wallet?,
        toWallet: Wallet?,
        category: Category?,
        existingTransaction: Transaction? = null,
    ) {
        validateDate(transaction.date)

        if (wallet == null) {
            throw DomainValidationException("Dompet tidak ditemukan")
        }
        if (wallet.archived && existingTransaction?.walletId != wallet.id) {
            throw DomainValidationException("Dompet yang diarsipkan tidak dapat dipakai untuk transaksi baru")
        }

        if (transaction.fee < 0L) {
            throw DomainValidationException("Biaya admin tidak boleh negatif")
        }
        if (transaction.type != TransactionType.TRANSFER && transaction.fee != 0L) {
            throw DomainValidationException("Biaya admin hanya berlaku untuk transfer")
        }

        when (transaction.type) {
            TransactionType.OPENING -> {
                if (transaction.amount < 0L) {
                    throw DomainValidationException("Saldo awal tidak boleh negatif")
                }
                if (transaction.toWalletId != null) {
                    throw DomainValidationException("Saldo awal tidak boleh memiliki dompet tujuan")
                }
                if (transaction.categoryId != null) {
                    throw DomainValidationException("Saldo awal tidak boleh memiliki kategori")
                }
            }

            TransactionType.INCOME -> {
                if (transaction.amount <= 0L) {
                    throw DomainValidationException("Nominal pemasukan harus lebih dari 0")
                }
                if (transaction.toWalletId != null) {
                    throw DomainValidationException("Pemasukan tidak boleh memiliki dompet tujuan")
                }
                validateRequiredCategory(
                    categoryId = transaction.categoryId,
                    category = category,
                    expectedType = CategoryType.INCOME,
                    existingCategoryId = existingTransaction?.categoryId,
                )
            }

            TransactionType.EXPENSE -> {
                if (transaction.amount <= 0L) {
                    throw DomainValidationException("Nominal pengeluaran harus lebih dari 0")
                }
                if (transaction.toWalletId != null) {
                    throw DomainValidationException("Pengeluaran tidak boleh memiliki dompet tujuan")
                }
                validateRequiredCategory(
                    categoryId = transaction.categoryId,
                    category = category,
                    expectedType = CategoryType.EXPENSE,
                    existingCategoryId = existingTransaction?.categoryId,
                )
            }

            TransactionType.TRANSFER -> {
                if (transaction.amount <= 0L) {
                    throw DomainValidationException("Nominal transfer harus lebih dari 0")
                }
                val destinationId = transaction.toWalletId
                    ?: throw DomainValidationException("Dompet tujuan wajib dipilih untuk transfer")
                if (destinationId == transaction.walletId) {
                    throw DomainValidationException("Dompet asal dan tujuan harus berbeda")
                }
                if (toWallet == null) {
                    throw DomainValidationException("Dompet tujuan tidak ditemukan")
                }
                if (toWallet.archived && existingTransaction?.toWalletId != toWallet.id) {
                    throw DomainValidationException("Dompet tujuan yang diarsipkan tidak dapat dipakai untuk transaksi baru")
                }
                if (transaction.categoryId != null) {
                    throw DomainValidationException("Transfer tidak boleh memiliki kategori")
                }
            }

            TransactionType.ADJUSTMENT -> {
                if (transaction.amount == 0L) {
                    throw DomainValidationException("Nominal penyesuaian tidak boleh 0")
                }
                if (transaction.toWalletId != null) {
                    throw DomainValidationException("Penyesuaian tidak boleh memiliki dompet tujuan")
                }
                if (transaction.categoryId != null) {
                    throw DomainValidationException("Penyesuaian tidak boleh memiliki kategori")
                }
            }
        }
    }

    private fun validateRequiredCategory(
        categoryId: String?,
        category: Category?,
        expectedType: CategoryType,
        existingCategoryId: String?,
    ) {
        if (categoryId == null || category == null) {
            throw DomainValidationException("Kategori wajib dipilih")
        }
        if (category.type != expectedType) {
            throw DomainValidationException("Tipe kategori tidak sesuai dengan tipe transaksi")
        }
        if (category.archived && existingCategoryId != category.id) {
            throw DomainValidationException("Kategori yang diarsipkan tidak dapat dipakai untuk transaksi baru")
        }
    }
}
