package com.grabermusik.fitness

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

/** Verlauf: vollständig, richtig sortiert, richtig gezählt – und die Hinweise widersprechen sich nicht. */
class TimelineTest {
    private val t = LocalDate.now()
    private fun ms(n: Long, h: Int, m: Int = 0) = t.minusDays(n).atTime(h, m).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    private fun d(n: Long) = t.minusDays(n).toString()
    private val a = AppData(
        workouts = listOf(Workout("1", "Radfahren", ms(1, 10, 27), 33.0, kcal = 210.0, avgHr = 118.0), Workout("2", "Laufen", ms(3, 18), 40.0, distanceKm = 6.2), Workout("3", "Gehen", ms(1, 8), 20.0)),
        days = mapOf(d(1) to Day(d(1), sleepMin = 420.0, wakeH = 7.0, bedH = 23.5, sleepScore = 80, weight = 81.0), d(5) to Day(d(5), weight = 82.0)),
        journal = mapOf(d(2) to listOf("Sauna")), symptoms = mapOf(d(3) to listOf("Kopfschmerzen")), manualNaps = mapOf(d(1) to listOf("14:00–14:30")))

    @Test fun reihenfolgeUndInhalt() {
        val l = Timeline.entries(a, t.minusDays(6), t)
        assertEquals("neueste zuerst", l.map { it.date }.sortedDescending(), l.map { it.date })
        val y = l.filter { it.date == d(1) }.map { it.title }
        assertEquals(listOf("Tagschlaf", "Radfahren", "Gehen"), y.take(3)); assertTrue(y.toString(), "Nacht" in y && "Gewogen" in y)
        val ride = l.first { it.title == "Radfahren" }; assertEquals("10:27 · 33 min · Ø 118 bpm", ride.sub); assertEquals("210", ride.value); assertEquals("workout:1", ride.route)
        assertEquals("−1,0 kg zur letzten Messung", l.first { it.title == "Gewogen" && it.date == d(1) }.sub)
        assertTrue(l.any { it.title == "Sauna" } && l.any { it.title == "Kopfschmerzen" })
        assertEquals(listOf("Radfahren", "Gehen", "Laufen"), Timeline.entries(a, t.minusDays(6), t, "Training").map { it.title })
        assertTrue("Nächte nicht in der Kurzliste", Timeline.recent(a, 20).none { it.title == "Nacht" })
        assertTrue(Timeline.entries(AppData(), t.minusDays(6), t).isEmpty())
    }
    @Test fun summenStimmen() {
        assertEquals("zwei Trainings am selben Tag sind ein Trainingstag", 2.0, Timeline.total(a, t.minusDays(6), t, Timeline.Metric.TAGE), 0.0)
        assertEquals(93.0, Timeline.total(a, t.minusDays(6), t, Timeline.Metric.DAUER), 0.01); assertEquals(6.2, Timeline.total(a, t.minusDays(6), t, Timeline.Metric.DISTANZ), 0.01)
        assertEquals("Zukunft zählt nicht", 0.0, Timeline.total(a, t.plusDays(1), t.plusDays(7), Timeline.Metric.DAUER), 0.0)
    }
    @Test fun keinWiderspruchNachVollerWoche() {
        val worn = List(24) { if (it in 8..20) 300 else 0 }
        val b = AppData(settings = Settings(restDay = t.plusDays(3).dayOfWeek.value), days = (0L..40L).associate { n -> d(n) to Day(d(n), trimp = if (n == 1L) 5.0 else if (n in 2..6) 220.0 else 40.0, hourSteps = worn, hrv = 60.0, restingHr = 52.0, form = 82, sleepMin = 440.0, wakeH = 7.0, bedH = 23.0) })
        assertEquals("Viel trainiert", Insights.status(b).name)
        assertTrue("nicht gleichzeitig „mehr sein“ und „ruhiger Tag“", Balance.level(b) <= 0 && !(Balance.text(b) ?: "").contains("mehr sein"))
        assertTrue(!Insights.strainTarget(b, 82).text.contains("mehr sein"))
    }
}
