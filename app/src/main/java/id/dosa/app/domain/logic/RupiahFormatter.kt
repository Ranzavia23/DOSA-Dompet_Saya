package id.dosa.app.domain.logic

object RupiahFormatter {

    private val PLAIN_DIGITS = Regex("^\\d+$")
    private val GROUPED_THOUSANDS = Regex("^\\d{1,3}(\\.\\d{3})+$")

    fun format(amount: Long): String {
        val isNegative = amount < 0L
        val digits = amount.toString().removePrefix("-")
        val grouped = groupThousands(digits)
        return if (isNegative) "-Rp $grouped" else "Rp $grouped"
    }

    fun formatSigned(amount: Long): String = when {
        amount > 0L -> "+${format(amount)}"
        amount < 0L -> format(amount)
        else -> format(0L)
    }

    fun formatDigitsOnly(amount: Long): String {
        val isNegative = amount < 0L
        val digits = amount.toString().removePrefix("-")
        val grouped = groupThousands(digits)
        return if (isNegative) "-$grouped" else grouped
    }

    fun parseInput(raw: String, allowNegative: Boolean = false): Long? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null

        val isNegative = trimmed.startsWith("-")
        if (isNegative && !allowNegative) return null

        val unsignedPart = if (isNegative) trimmed.substring(1) else trimmed
        if (unsignedPart.isEmpty()) return null

        val isValid = PLAIN_DIGITS.matches(unsignedPart) || GROUPED_THOUSANDS.matches(unsignedPart)
        if (!isValid) return null

        val normalizedDigits = unsignedPart.replace(".", "")
        return if (isNegative) {
            "-$normalizedDigits".toLongOrNull()
        } else {
            normalizedDigits.toLongOrNull()
        }
    }

    private fun groupThousands(digits: String): String {
        val length = digits.length
        if (length <= 3) return digits
        return buildString(length + (length - 1) / 3) {
            for (i in 0 until length) {
                if (i > 0 && (length - i) % 3 == 0) {
                    append('.')
                }
                append(digits[i])
            }
        }
    }
}
