package id.dosa.app.domain.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RupiahFormatterTest {

    @Test
    fun format_handlesZeroPositiveNegativeAndLargeValues() {
        assertEquals("Rp 0", RupiahFormatter.format(0L))
        assertEquals("Rp 500", RupiahFormatter.format(500L))
        assertEquals("Rp 25.000", RupiahFormatter.format(25_000L))
        assertEquals("Rp 1.250.000", RupiahFormatter.format(1_250_000L))
        assertEquals("-Rp 75.500", RupiahFormatter.format(-75_500L))
        assertEquals("Rp 5.500.000.000", RupiahFormatter.format(5_500_000_000L))
    }

    @Test
    fun formatSigned_addsPlusSignForPositiveValues() {
        assertEquals("+Rp 50.000", RupiahFormatter.formatSigned(50_000L))
        assertEquals("-Rp 50.000", RupiahFormatter.formatSigned(-50_000L))
        assertEquals("Rp 0", RupiahFormatter.formatSigned(0L))
    }

    @Test
    fun parseInput_parsesCleanAndFormattedNumbersAndRejectsInvalidText() {
        assertEquals(0L, RupiahFormatter.parseInput("0"))
        assertEquals(150_000L, RupiahFormatter.parseInput("150000"))
        assertEquals(150_000L, RupiahFormatter.parseInput("150.000"))
        assertNull(RupiahFormatter.parseInput(""))
        assertNull(RupiahFormatter.parseInput("12.50", allowNegative = false))
        assertNull(RupiahFormatter.parseInput("-1000", allowNegative = false))
        assertEquals(-1_000L, RupiahFormatter.parseInput("-1000", allowNegative = true))
        assertEquals(-15_000L, RupiahFormatter.parseInput("-15.000", allowNegative = true))
        assertNull(RupiahFormatter.parseInput("abc"))
    }
}
