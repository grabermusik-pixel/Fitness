package com.grabermusik.fitness

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class MoodTest {
    private val t = LocalDate.now()
    private fun m(n: Long, l: Int, h: Int = 12, f: List<String> = emptyList(), tags: List<String> = emptyList()) =
        MoodEntry("$n-$h", t.minusDays(n).atTime(h, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(), t.minusDays(n).toString(), l, f, tags)

    @Test fun einTippSpeichertUndKorrigiert() {
        val (a, i) = Mood.tap(AppData(), 4, today(), 1_000_000L, "a"); assertEquals("a", i); assertEquals(4, a.moods.single().level)
        val (b, j) = Mood.tap(a, 2, today(), 1_300_000L, "b"); assertEquals("nach 5 Minuten Korrektur", "a", j); assertEquals(2, b.moods.single().level)
        assertEquals("nach 15 Minuten neuer Eintrag", 2, Mood.tap(b, 5, today(), 1_900_001L, "c").first.moods.size)
    }
    @Test fun tagZaehltEinmal() {
        val by = Mood.byDay(listOf(m(1, 1, 8), m(1, 1, 9), m(1, 1, 10), m(2, 5))); assertEquals(3.0, by.values.average(), 0.001)
    }
    @Test fun vergleichNurMitGenugTagen() {
        val ref = LocalDate.of(2026, 6, 28); fun x(day: LocalDate, l: Int) = MoodEntry("$day", 0, "$day", l)   // Sonntag
        val one = AppData(moods = listOf(x(ref, 5))); assertTrue(Mood.rate(one, Mood.Range.WOCHE, 0, ref)!!.text.contains("mindestens 3"))
        val two = AppData(moods = (0L..6L).map { x(ref.minusDays(it), 4) } + (7L..13L).map { x(ref.minusDays(it), 2) })
        Mood.rate(two, Mood.Range.WOCHE, 0, ref)!!.let { assertEquals("Im Schnitt gut", it.title); assertTrue(it.text, it.text.contains("Besser als in der Woche davor")) }
        assertNull(Mood.rate(two, Mood.Range.WOCHE, 5, ref))
    }
    @Test fun ausloeserNurBeiKlaremUnterschied() {
        val clear = AppData(moods = (0L..19L).map { m(it, if (it % 2 == 0L) 5 else 2, tags = listOf(if (it % 2 == 0L) "Musik" else "Zeitdruck")) })
        val e = Mood.triggers(clear).associate { it.name to it.diff }; assertTrue(e["Musik"]!! > 0); assertTrue(e["Zeitdruck"]!! < 0)
        assertTrue("gleiche Stimmung", Mood.triggers(AppData(moods = (0L..19L).map { m(it, 3, tags = listOf(if (it % 2 == 0L) "Musik" else "Arbeit")) })).isEmpty())
        assertTrue("zu wenig", Mood.triggers(AppData(moods = (0L..5L).map { m(it, if (it < 3) 5 else 1, tags = listOf(if (it < 3) "Musik" else "Arbeit")) })).isEmpty())
    }
    @Test fun schlafZusammenhang() {
        val a = AppData(days = (1L..30L).associate { n -> dateMinus(today(), n) to Day(dateMinus(today(), n), sleepMin = if (n % 2 == 0L) 480.0 else 330.0) }, moods = (1L..30L).map { m(it, if (it % 2 == 0L) 4 else 2) })
        assertTrue(Mood.body(a).toString(), Mood.body(a).any { it.contains("längeren Nächten") && it.contains("besser") })
    }
    @Test fun schwereWochen() {
        assertTrue(Mood.low(AppData(moods = (0L..8L).map { m(it, 2) }))); assertFalse("zu wenige", Mood.low(AppData(moods = (0L..4L).map { m(it, 1) })))
        assertFalse("gemischt", Mood.low(AppData(moods = (0L..9L).map { m(it, if (it % 2 == 0L) 2 else 4) }))); assertFalse("lange her", Mood.low(AppData(moods = (5L..13L).map { m(it, 1) })))
    }
    @Test fun aendertKeinenMesswert() {
        val base = AppData(days = (0L..30L).associate { n -> dateMinus(today(), n) to Day(dateMinus(today(), n), sleepMin = 430.0 + n, restingHr = 55.0 + n % 3, hrv = 60.0 - n % 4, steps = 8000) })
        assertEquals(Scores.recomputeAll(base).days, Scores.recomputeAll(base.copy(moods = (0L..30L).map { m(it, 1) })).days)
    }
    @Test fun sicherungBehaeltStimmung() {
        val a = AppData(moods = listOf(m(0, 2, f = listOf("Angst"), tags = listOf("Streit")))); assertEquals(a.moods, J.decodeFromString(AppData.serializer(), J.encodeToString(AppData.serializer(), a)).moods)
    }
    @Test fun begriffeEindeutig() {
        val f = Mood.GOOD + Mood.MID + Mood.BAD; assertEquals(f.size, f.distinct().size); val g = Mood.TAGS.flatMap { it.second }; assertEquals(g.size, g.distinct().size)
        (1..5).forEach { l -> assertTrue(Mood.feelings(l).all { it in f }) }
    }
}
