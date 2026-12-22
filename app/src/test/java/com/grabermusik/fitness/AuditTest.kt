package com.grabermusik.fitness

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Widersprüche zwischen den Auswertungen, die beim Durchlesen des ganzen Codes gefunden wurden. */
class AuditTest {
    private val t = LocalDate.now().toString()
    private val y = LocalDate.now().minusDays(1).toString()
    private fun d(n: Long) = dateMinus(t, n)

    @Test fun analyseUndRadarGleicheStufe() {
        val base = (1L..30L).associate { n -> d(n) to Day(d(n), restingHr = 55.0 + n % 3, hrv = 60.0 + n % 5, resp = 14.0 + (n % 3) * 0.1, tempDev = 0.0) }
        for (temp in listOf(-0.2, 0.0, 0.35, 0.45, 0.55, 0.7, 1.2)) for (rhr in listOf(55.0, 58.0, 70.0)) for (hrv in listOf(62.0, 56.0, 30.0)) {
            val a = AppData(days = base + (t to Day(t, restingHr = rhr, hrv = hrv, resp = 14.1, tempDev = temp)))
            val radar = Scores.monitor(a, t).level
            val f = Brain.findings(a, emptyList(), t).filter { it.route == "monitor" }.maxOfOrNull { it.level } ?: 0
            if (radar >= 1) assertEquals("Temp $temp, Puls $rhr, HRV $hrv", radar, f) else assertTrue("Temp $temp, Puls $rhr, HRV $hrv: $f", f == 0)
        }
    }

    @Test fun nachMitternachtNichtsDoppelt() {
        val days = (1L..14L).associate { n -> d(n) to Day(d(n), sleepMin = 400.0, bedH = 23.5, wakeH = 7.0, sleepScore = 70, form = 70, stressMin = 40.0, recoveryMin = 30.0, tempDev = if (n <= 2) 0.45 else 0.0, activeKcal = 500.0) }
        val a = AppData(days = days + (t to Day(t, steps = 100)))
        val v = Situ.lateView(a, 1)
        assertTrue(v.day(t).carry)
        assertEquals("Schlafdefizit", Daily.sleepDebt(a, y)!!.second, Daily.sleepDebt(v)!!.second, 0.01)
        assertEquals("zwei warme Nächte bleiben zwei", Scores.monitor(a, y).level, Scores.monitor(v, t).level)
        assertEquals(StressLogic.cumulativeScore(Situ.stored(v), LocalDate.now()), StressLogic.cumulativeScore(v, LocalDate.now()))
        assertEquals("7 verschiedene Tage", "von 7 Tagen", Daily.activityScore(v)!!.second.first { it.name == "Tagesziele erreichen" }.value.substringAfter(' '))
    }

    @Test fun einschlafzeitDurchgehendeSkala() {
        assertEquals(23.5, Situ.bed(Day(t, bedH = 23.5, wakeH = 7.0))!!, 0.01)
        assertEquals(28.0, Situ.bed(Day(t, bedH = 28.0, wakeH = 11.0))!!, 0.01)
        assertEquals("Hauptschlaf ab 13 Uhr ist sehr spät, nicht sehr früh", 37.0, Situ.bed(Day(t, bedH = 13.0, wakeH = 18.0))!!, 0.01)
    }

    @Test fun stundenImSchlafSindNichtVerpasst() {
        val steps = List(24) { if (it in 12..17) 300 else 0 }
        val h = Activity.hourly(Day(y, hourSteps = steps, wakeH = 11.5))!!
        assertEquals(6, h.done); assertEquals("9–11 Uhr im Bett zählt nicht", 6, h.of)
        assertNull(Activity.hourly(Day(y, hourSteps = List(24) { 0 })))
    }

    @Test fun ruhetagUeberall() {
        val a = AppData(settings = Settings(restDay = LocalDate.now().dayOfWeek.value), days = mapOf(t to Day(t, form = 90)))
        assertEquals(6.0, Insights.strainTarget(a, 90).high, 0.01)
        assertTrue(Insights.strainTarget(a.copy(settings = a.settings.copy(adaptGoals = false)), 90).high > 10)
    }

    @Test fun radarSenktZielAuchOhneTagesform() {
        val a = AppData(settings = Settings(restDay = LocalDate.now().plusDays(1).dayOfWeek.value), days = mapOf(y to Day(y, tempDev = 0.8), t to Day(t)))
        assertEquals(0.7, Daily.factor(a), 0.001)
    }

    @Test fun durchgemachteNachtSpringtRueckblickendNicht() {
        val z = List(24) { 0.0 }
        val a = AppData(days = mapOf(d(2) to Day(d(2), energy = 30, form = 75), y to Day(y, hourLoad = z, hourStress = z, hourRec = z)), noSleep = listOf(y))
        val e = Scores.compute(a, y).energy!!
        assertTrue("30 minus ein ganzer wacher Tag, nicht neu aufgeladen: $e", e <= 2)
    }

    @Test fun nachtOhneRingBehaeltEnergie() {
        val z = List(24) { 0.0 }
        val days = (2L..10L).associate { n -> d(n) to Day(d(n), form = 80, sleepScore = 80) } + (y to Day(y, hourLoad = z, hourStress = z, hourRec = z))
        assertTrue(Scores.compute(AppData(days = days), y).energy!! in 40..85)
    }

    @Test fun gewichtPasstZumZiel() {
        val log = listOf(GymEntry(y, "m:1", List(4) { GymSet(100.0, 5) }))
        val a = AppData(gymLog = log)
        val kg = Gym.nextKg(a, "m:1", 5.0, 8, 12, false)!!
        assertTrue("100 kg × 5 → für 12 Wdh. deutlich leichter: $kg", kg in 75.0..85.0)
        assertEquals("gleiches Ziel, alles geschafft: eine Stufe mehr", 105.0, Gym.nextKg(a, "m:1", 5.0, 4, 5, false)!!, 0.01)
        assertEquals("gleiches Ziel, noch nicht alles geschafft", 100.0, Gym.nextKg(a, "m:1", 5.0, 4, 6, false)!!, 0.01)
    }

    @Test fun studioProtokollBleibtNebenUhr() {
        val s = System.currentTimeMillis() - 3600_000
        val m = WorkoutMerge.dedupe(listOf(Workout("w9", "Krafttraining", s - 60_000, 58.0), Workout("studio-1", "Krafttraining", s, 50.0, sets = 12)))
        assertEquals("studio-1", m.single().id)
    }

    @Test fun moeglicherGrundKeinDoppelterText() {
        val base = (1L..14L).associate { n -> d(n) to Day(d(n), restingHr = 55.0, hrv = 60.0, tempDev = 0.0) }
        val a = AppData(days = base + (t to Day(t, restingHr = 55.0, hrv = 60.0, tempDev = 0.8, form = 60)), journal = mapOf(y to listOf("Sauna")))
        assertFalse(Coach.briefing(a).text, Coach.briefing(a).text.contains("ähnlich wie bei „Möglicher"))
    }
}
