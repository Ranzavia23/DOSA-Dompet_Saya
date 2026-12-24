package id.dosa.app.ui.components

import androidx.compose.ui.text.AnnotatedString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RupiahVisualTransformationTest {

    private val transformation = RupiahVisualTransformation()

    @Test
    fun filter_formatsDigitsWithThousandSeparatorDots() {
        val cases = mapOf(
            "" to "",
            "0" to "0",
            "5" to "5",
            "50" to "50",
            "500" to "500",
            "1000" to "1.000",
            "25000" to "25.000",
            "150000" to "150.000",
            "1000000" to "1.000.000",
            "1500000" to "1.500.000",
            "11000000" to "11.000.000",
            "110000000" to "110.000.000",
            "12500000000" to "12.500.000.000",
            "999999999999999999" to "999.999.999.999.999.999",
        )

        for ((raw, expected) in cases) {
            val transformed = transformation.filter(AnnotatedString(raw))
            assertEquals("Format untuk input '$raw'", expected, transformed.text.text)
        }
    }

    @Test
    fun offsetMapping_isValidMonotonicAndRoundTripsAtEveryCursorPosition() {
        val samples = listOf(
            "",
            "1",
            "12",
            "123",
            "1000",
            "15000",
            "150000",
            "1500000",
            "11000000",
            "110000000",
            "12500000000",
            "999999999999999999",
        )

        for (raw in samples) {
            val result = transformation.filter(AnnotatedString(raw))
            val formatted = result.text.text
            val mapping = result.offsetMapping

            var prevTransformed = -1
            for (origOffset in 0..raw.length) {
                val mapped = mapping.originalToTransformed(origOffset)
                assertTrue(
                    "originalToTransformed($origOffset) pada '$raw' keluar batas: $mapped",
                    mapped in 0..formatted.length,
                )
                assertTrue(
                    "originalToTransformed harus monoton pada '$raw'",
                    mapped >= prevTransformed,
                )
                prevTransformed = mapped

                // Round-trip: transformedToOriginal(originalToTransformed(o)) == o
                val back = mapping.transformedToOriginal(mapped)
                assertEquals(
                    "Round-trip kursor gagal pada '$raw' offset=$origOffset (mapped=$mapped)",
                    origOffset,
                    back,
                )
            }

            var prevOriginal = -1
            for (transOffset in 0..formatted.length) {
                val back = mapping.transformedToOriginal(transOffset)
                assertTrue(
                    "transformedToOriginal($transOffset) pada '$formatted' keluar batas: $back",
                    back in 0..raw.length,
                )
                assertTrue(
                    "transformedToOriginal harus monoton pada '$formatted'",
                    back >= prevOriginal,
                )
                prevOriginal = back
            }
        }
    }

    @Test
    fun filterRupiahDigitsInput_stripsDotsSpacesCurrencyAndCapsAt18Digits() {
        assertEquals("11000000", filterRupiahDigitsInput("Rp 11.000.000"))
        assertEquals("1500000", filterRupiahDigitsInput("1.500.000"))
        assertEquals("0", filterRupiahDigitsInput("0"))
        assertEquals("0000", filterRupiahDigitsInput("0.000"))
        assertEquals("123456789012345678", filterRupiahDigitsInput("123456789012345678999"))
    }
}
