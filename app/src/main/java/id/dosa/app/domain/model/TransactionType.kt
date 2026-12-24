package id.dosa.app.domain.model

enum class TransactionType(val label: String) {
    OPENING("Saldo Awal"),
    INCOME("Pemasukan"),
    EXPENSE("Pengeluaran"),
    TRANSFER("Transfer"),
    ADJUSTMENT("Penyesuaian"),
}
