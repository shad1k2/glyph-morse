package dev.glyph.morse

import org.junit.Assert.*
import org.junit.Test

class MorseTest {
    @Test fun internationalTiming() {
        assertEquals(27, encode("SOS").duration)
        val signal = encode("  еА   т ")
        assertEquals(listOf(1, -3, 1, -1, 3, -7, 3), signal.pulses.map { if (it.on) it.units else -it.units })
        assertEquals("•••  ━━━  •••", encode("сос").preview)
        assertEquals(50, encode("PARIS").duration + 7)
    }

    @Test fun rejectPartialMessages() {
        assertTrue(encode(" \n").pulses.isEmpty())
        assertTrue(encode("Привет #1").pulses.isEmpty())
        assertEquals("•  ━━━━━  ••━━••", encode("Ё0?").preview)
    }
}
