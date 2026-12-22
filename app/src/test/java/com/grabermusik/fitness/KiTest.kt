package com.grabermusik.fitness

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Der lokale Helfer: Fakten, Zahlenkontrolle, Einträge, Selbstprüfung – alles, was ohne Modell prüfbar ist. */
class KiTest {
    private val t = today()
    private fun d(n: Long) = dateMinus(t, n)
    private val data = AppData(days = (0L..60L).associate { n -> d(n) to Day(d(n), steps = if (n == 0L) 900 else 8000, sleepMin = 420.0, inBedMin = 460.0, restingHr = 52.0, hrv = 60.0, form = 80, sleepScore = 78, energy = 60, bedH = 23.0, wakeH = 6.7, weight = 80.0) },
        aiNotes = listOf("Montags ist Ruhetag"), settings = Settings(birthYear = 1985, heightCm = 180))
    // zwischen 0 und 4 Uhr zählt „heute“ zum laufenden Tag
    private val cur = Situ.currentDate(data)

    @Test fun faktenEnthaltenDatenUndPassenHinein() {
        for (q in listOf("Wie habe ich geschlafen?", "Was soll ich heute trainieren?", "Wie ist mein Gewicht?", "Hallo", "Wie war mein Montag?")) {
            val f = Ki.facts(data, q); assertTrue("$q: ${f.length}", f.length <= 6000)
            assertTrue(f, "Schritte: heute bisher 900" in f && "8.000" in f && "läuft noch" in f && "Montags ist Ruhetag" in f)
            assertTrue(Ki.facts(data, q, 3000).length <= 3000)
        }
        assertTrue("leere App stürzt nicht ab", Ki.facts(AppData(), "Wie geht es mir?").isNotBlank())
    }

    @Test fun erfundeneZahlenFallenAuf() {
        val src = "Schritte: gestern 8.123, Ruhepuls 52, Schlaf 7:00 Std., HRV 60,4 ms"
        assertEquals(emptyList<String>(), Ki.strangeNumbers("Du hattest 8.123 Schritte, Ruhepuls 52 und 7:00 Std. Schlaf, HRV rund 60.", src))
        assertEquals(listOf("9.500", "58"), Ki.strangeNumbers("Du hattest 9.500 Schritte und Ruhepuls 58.", src))
        assertEquals("allgemeine Tipps sind erlaubt", emptyList<String>(), Ki.strangeNumbers("Geh 20 Minuten spazieren, 3 Mal pro Woche.", src))
        assertEquals(listOf("6:15"), Ki.strangeNumbers("Du hast 6:15 geschlafen.", src))
    }

    @Test fun aktionenWerdenStrengGeprueft() {
        val a = Ki.parseAction("Mache ich.\nAKTION: gewicht | 82,3 | heute", "Trag bitte 82,3 kg ein", data)!!
        assertEquals(82.3, Ki.apply(data, a).measures.last().weight!!, 0.001)
        assertNull("erfundenes Gewicht", Ki.parseAction("AKTION: gewicht | 79,0 | heute", "Trag bitte 82,3 kg ein", data))
        assertNull(Ki.parseAction("AKTION: loeschen | alles", "x", data)); assertNull(Ki.parseAction("Alles gut.", "x", data))
        assertNull(Ki.parseAction("AKTION: tagebuch | Unsinn | heute", "x", data))
        assertEquals(dateMinus(cur, 1), Ki.parseAction("AKTION: tagebuch | alkohol | heute", "gestern gab es Alkohol", data)!!.date)
        assertEquals("Text ohne Technik", "Mache ich.", Ki.clean("**Mache ich.**\nAKTION: gewicht | 82,3 | heute"))
    }

    @Test fun klareSaetzeOhneModell() {
        assertEquals("gewicht", Ki.quick("Ich wiege 81,4 kg", data)?.type)
        assertEquals("Alkohol", Ki.quick("Ich habe gestern Bier getrunken", data)?.a)
        assertEquals("Kopfschmerzen", Ki.quick("Ich habe Kopfschmerzen", data)?.a)
        assertEquals("14:00–14:30", Ki.quick("Ich habe von 14:00 bis 14:30 geschlafen", data)?.a)
        assertEquals("ich montags frei habe", Ki.quick("Merk dir, dass ich montags frei habe", data)?.a)
        assertNull("Frage ist kein Eintrag", Ki.quick("Schadet mir Alkohol?", data)); assertNull(Ki.quick("Warum habe ich Kopfschmerzen", data))
        assertNull("Verneinung", Ki.quick("Ich habe keinen Alkohol getrunken", data))
        assertNull("Hantelgewicht ist kein Körpergewicht", Ki.quick("Ich habe 80 kg auf der Bank gedrückt", data))
    }

    @Test fun zeitenAusgeschrieben() {
        val f = Ki.facts(data, "Wie habe ich geschlafen?")
        assertTrue(f, "letzte Nacht 7 Stunden 0 Minuten" in f); assertTrue(f, Regex("\\d:\\d{2} Std").find(f) == null)
        assertEquals(emptyList<String>(), Ki.strangeNumbers("Du hast 5:52 Stunden geschlafen, also 5 Stunden 52 Minuten.", "Schlaf: letzte Nacht 5 Stunden 52 Minuten"))
        assertEquals("so hat sich das echte Modell verlesen", listOf("552"), Ki.strangeNumbers("Du hast 552 Minuten geschlafen.", "Schlaf: letzte Nacht 5 Stunden 52 Minuten"))
    }

    @Test fun eintragOderFrage() {
        assertTrue(Ki.isEntry("Notier dass ich spät Pizza hatte")); assertTrue(!Ki.isEntry("Warum war ich so müde")); assertTrue(!Ki.isEntry("Habe ich gut geschlafen?")); assertTrue(!Ki.isEntry("Was soll ich trainieren"))
        assertEquals("14:00–14:30", Ki.quick("Ich habe heute von 14 bis halb 3 geschlafen", data)?.a); assertEquals("82,4", Ki.quick("Ich wiege 82,4", data)?.a)
        assertNull("erfundene Uhrzeit des Modells", Ki.parseAction("AKTION: tagschlaf | 14:00–15:30 | heute", "Ich habe heute von 14 bis halb 3 geschlafen", data))
        assertEquals("Laufen", Ki.parseAction("AKTION: training | Joggen | 45 | gestern", "Ich war gestern 45 Minuten joggen", data)?.a)
        assertNull(Ki.parseAction("AKTION: keine", "Danke dir", data))
    }

    @Test fun selbstpruefungFindetWidersprueche() {
        fun texts(x: Day) = SelfCheck.run(AppData(days = mapOf(x.date to x))).joinToString { it.text }
        assertTrue("Mehr Schlaf" in texts(Day(d(5), sleepMin = 500.0, inBedMin = 400.0)))
        assertTrue("passt nicht zwischen" in texts(Day(d(5), sleepMin = 480.0, bedH = 25.0, wakeH = 6.0)))
        assertTrue("Stundenschritte" in texts(Day(d(5), steps = 1000, hourSteps = List(24) { 200 })))
        assertEquals("", texts(Day(d(5), sleepMin = 420.0, inBedMin = 460.0, bedH = 23.0, wakeH = 6.7, steps = 8000, restingHr = 52.0)))
        val calc = Scores.recomputeAll(data)
        assertEquals("frisch gerechnet ohne Widerspruch", emptyList<SelfCheck.Issue>(), SelfCheck.run(calc))
    }
}
