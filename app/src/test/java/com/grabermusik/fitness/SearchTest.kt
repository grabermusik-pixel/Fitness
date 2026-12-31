package com.grabermusik.fitness

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SearchTest {
    private val a = AppData(machines = listOf(Machine("7", "beinpresse", "Beinpresse")), findings = listOf(Finding("f", today(), "Rücken", "MRT Lendenwirbelsäule")))
    private fun top(q: String) = Search.find(a, q).firstOrNull()?.route

    @Test fun findetWasGemeintIst() {
        assertEquals("labor", top("Blutdruck")); assertEquals("schlaf", top("schlaf")); assertEquals("koerper", top("bmi")); assertEquals("wert:HRV", top("HRV"))
        assertEquals("geraet:7", top("beinpresse")); assertEquals("export", top("backup")); assertEquals("wert:SpO2", top("sauerstoff"))
        assertTrue(Search.find(a, "Rücken").map { it.route }.containsAll(listOf("befund:f", "befunde")))
        assertEquals("ue statt ü", Search.find(a, "rücken"), Search.find(a, "ruecken"))
        assertEquals("Tippfehler", "labor", top("blutdrck")); assertEquals("ganzer Satz", "tagebuch", top("wo ist mein Tagebuch"))
        assertTrue(Search.find(a, "xyzq").isEmpty()); assertTrue(Search.find(a, "  ").isEmpty())
    }
    @Test fun jedesZielGibtEs() {
        val dir = File("src/main/java/com/grabermusik/fitness/ui"); val app = File(dir, "App.kt").readText(); val det = File(dir, "Detail.kt").readText()
        Search.PAGES.map { it.route.substringBefore(':') }.filter { it != "napfrage" && it != "stimmungneu" }.forEach { r -> assertTrue("Seite $r fehlt", "\"$r\" ->" in app || ", \"$r\" ->" in app) }
        Search.VALUES.forEach { assertTrue("Messwert ${it.title} fehlt", "MetricDef(\"${it.title}\"" in det) }
    }
}
