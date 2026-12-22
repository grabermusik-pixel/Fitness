package com.grabermusik.fitness

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BodyTrendTest {
    private fun a(vararg v: Pair<Long, Map<String, Double>>) = AppData(settings = Settings(heightCm = 169), days = v.associate { (n, c) -> dateMinus(today(), n).let { it to Day(it, comp = c) } })
    @Test fun richtungUndWertung() {
        val t = Body.trends(a(0L to mapOf("Gewicht" to 78.1, "Körperfett" to 21.7, "Grundumsatz" to 1690.0, "Körperwasser" to 56.5, "Muskelmasse" to 57.0),
            10L to mapOf("Gewicht" to 90.0), 28L to mapOf("Gewicht" to 79.0, "Körperfett" to 21.2, "Grundumsatz" to 1690.2, "Körperwasser" to 56.0, "Muskelmasse" to 56.5)))
        assertEquals(-0.9, t["Gewicht"]!!.delta, 0.01); assertEquals("mit 28 Tagen verglichen", 28, t["Gewicht"]!!.days); assertEquals(true, t["Gewicht"]!!.good); assertEquals(true, t["BMI"]!!.good)
        assertEquals(0.5, t["Körperfett"]!!.delta, 0.01); assertEquals(false, t["Körperfett"]!!.good); assertEquals(false, t["Fettmasse"]!!.good)
        assertEquals(0.0, t["Grundumsatz"]!!.delta, 0.0); assertNull(t["Grundumsatz"]!!.good); assertNull("im Normbereich ohne Wertung", t["Körperwasser"]!!.good); assertEquals(true, t["Muskelmasse"]!!.good)
    }
    @Test fun wenigeMessungen() {
        assertEquals("schon ab der zweiten Messung", 3, Body.trends(a(0L to mapOf("Gewicht" to 78.0), 3L to mapOf("Gewicht" to 77.0)))["Gewicht"]!!.days)
        assertNull(Body.trends(a(0L to mapOf("Gewicht" to 78.0)))["Gewicht"])
        val zunehmen = a(0L to mapOf("Gewicht" to 78.0), 28L to mapOf("Gewicht" to 77.0)).copy(goal = Goal(target = 80.0)); assertEquals("Ziel zunehmen", true, Body.trends(zunehmen)["Gewicht"]!!.good)
    }
}
