package com.grabermusik.fitness

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import kotlin.random.Random

/** Ausgleich: anstrengender Vortag → ruhigerer Tag und umgekehrt, mit gelernter persönlicher Reaktion. */
class BalanceTest {
    private val t = today()
    private fun d(n: Long) = dateMinus(t, n)
    private val worn = List(24) { if (it in 8..20) 300 else 0 }
    private val noRest = Settings(restDay = LocalDate.now().plusDays(3).dayOfWeek.value)

    /** 60 Tage Verlauf; gestern wird gesetzt. eb/es = wie stark Belastung/Stress die nächste Nacht dieser Person belasten. */
    private fun person(trimp: Double, stress: Double, form: Int? = 80, eb: Double = 0.4, es: Double = 0.2, days: Long = 60, jour: Map<String, List<String>> = emptyMap()): AppData {
        val r = Random(7); val m = mutableMapOf<String, Day>(); var pb = 0.0; var ps = 0.0
        for (n in days downTo 0L) {
            val b = if (n == 1L) 0.0 else r.nextDouble(-1.5, 1.5); val s = if (n == 1L) 0.0 else r.nextDouble(-1.5, 1.5)
            val resp = -(eb * pb + es * ps)
            m[d(n)] = Day(d(n), trimp = if (n == 1L) trimp else 80 + 30 * b, stressMin = if (n == 1L) stress else 90 + 40 * s, activeKcal = null, hourSteps = worn, hrv = 60 + 8 * resp, restingHr = 52 - 3 * resp,
                sleepMin = 440.0, form = if (n == 0L) form else (78 + 8 * resp).toInt().coerceIn(0, 100), wakeH = 7.0, bedH = 23.0)
            pb = b; ps = s
        }
        return AppData(days = m, settings = noRest, journal = jour)
    }

    @Test fun anstrengenderVortagMachtHeuteRuhiger() {
        val hard = person(260.0, 90.0); val normal = person(80.0, 90.0)
        assertTrue("Stufe ${Balance.state(hard)}", Balance.level(hard) >= 1); assertEquals("${Balance.state(normal)}", 0, Balance.level(normal))
        assertTrue("trotz guter Tagesform weniger", Daily.factor(hard) < Daily.factor(normal))
        assertTrue(Insights.strainTarget(hard, 80).high < Insights.strainTarget(normal, 80).high)
        assertTrue(Balance.text(hard)!!.startsWith("Gestern war"))
        val run = hard.copy(settings = noRest.copy(runGoal = "5 km", runDays = 5))
        RunCoach.today(run)?.let { assertTrue(it.title, it.steps.all { s -> s.kind == "run" }) }
    }

    @Test fun ruhigerVortagErlaubtMehrAberNurErholt() {
        fun rested(x: AppData) = x.copy(days = x.days + (t to x.day(t).copy(trimp = 4.0)) + (d(2) to x.day(d(2)).copy(trimp = 30.0)))
        val calm = rested(person(15.0, 20.0))
        assertEquals("läuft die Erholung noch, bleibt es beim normalen Ziel", 0, Balance.level(calm.copy(days = calm.days + (t to calm.day(t).copy(trimp = 200.0)))))
        assertEquals("${Balance.state(calm)}", -1, Balance.level(calm)); assertTrue(Daily.factor(calm) > 1.0)
        assertEquals("bei mäßiger Tagesform nicht mehr", 0, Balance.level(rested(person(15.0, 20.0, form = 60))))
        assertEquals("krank ist keine Erholung", 0, Balance.level(rested(person(15.0, 20.0, jour = mapOf(d(1) to listOf("Krank"))))))
    }

    @Test fun stressZaehltAuchOhneTraining() = assertTrue("${Balance.state(person(80.0, 330.0))}", Balance.level(person(80.0, 330.0)) >= 1)

    @Test fun lerntWerWoraufReagiert() {
        val sporty = Balance.learn(person(80.0, 90.0, eb = 0.7, es = 0.0, days = 110)); val stressy = Balance.learn(person(80.0, 90.0, eb = 0.0, es = 0.7, days = 110))
        assertTrue("$sporty", sporty.body > sporty.stress * 1.8); assertTrue("$stressy", stressy.stress > stressy.body * 1.3)
        // gleicher Tag, andere Person: viel Stress bremst nur den stark, dem Stress wirklich zusetzt
        fun load(eb: Double, es: Double) = Balance.state(person(80.0, 200.0, eb = eb, es = es, days = 110))!!.load
        assertTrue(load(0.0, 0.7) > load(0.7, 0.0))
    }

    @Test fun ohneDatenKeinRaten() {
        assertNull(Balance.state(AppData())); assertEquals(1.0, Balance.factor(AppData()), 0.0)
        assertTrue("Tag ohne Uhr ist unbekannt, nicht ruhig", Balance.level(person(80.0, 90.0).let { it.copy(days = it.days + (d(1) to Day(d(1)))) }) == 0)
        val fix = person(260.0, 90.0).let { it.copy(settings = it.settings.copy(adaptGoals = false)) }
        assertEquals("feste Ziele bleiben fest", 1.0, Daily.factor(fix), 0.0)
    }

    @Test fun nachMitternachtGiltDerselbeVortag() {
        val a = person(80.0, 90.0).let { it.copy(days = it.days - t + (d(2) to it.day(d(2)).copy(trimp = 260.0))) }
        val before = Balance.state(a, d(1))!!; val after = Balance.state(Situ.lateView(a, 1), t)!!
        assertEquals(before.load, after.load, 0.001)
    }
}
