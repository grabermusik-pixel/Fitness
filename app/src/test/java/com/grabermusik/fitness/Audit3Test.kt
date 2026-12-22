package com.grabermusik.fitness

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

/** Dritte Durchsicht: Empfehlungen widersprechen sich nicht, Zufall wird nicht als Wirkung verkauft. */
class Audit3Test {
    private fun k(n: Long) = dateMinus(today(), n)
    private fun at(n: Long, h: Int, m: Int = 0) = LocalDate.now().minusDays(n).atTime(h, m).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    private val hr = List(24) { if (it in 8..21) 70.0 else 0.0 }; private val st = List(24) { if (it in 8..21) 300 else 0 }

    @Test fun gewichtstrendBrauchtAbstand() {
        fun w(vararg v: Pair<Long, Double>) = AppData(days = v.associate { (n, x) -> k(n) to Day(k(n), weight = x) })
        assertNull("vier Tage sind kein Wochentempo", Coach.weightTrend(w(0L to 78.0, 1L to 78.4, 2L to 78.6, 3L to 79.0)))
        assertNotNull(Coach.weightTrend(w(0L to 78.0, 5L to 78.2, 10L to 78.4, 15L to 78.6)))
        val stabil = w(0L to 78.0, 7L to 78.0, 14L to 78.0, 21L to 78.02).copy(goal = Goal(target = 75.0))
        assertTrue(Coach.weightTrend(stabil)!!.text, "stabil" in Coach.weightTrend(stabil)!!.text); assertFalse(Coach.recommendations(stabil).any { it.id == "gewicht" })
    }
    @Test fun zufallIstKeineWirkung() {
        fun a(eff: Double) = AppData(days = (0L..30L).associate { n -> k(n) to Day(k(n), hrv = 50.0 + (n * 7 % 11) - 5 + (if (n in 1L..29L && (n + 1) % 5 == 0L) eff else 0.0)) },
            journal = (1L..30L).associate { n -> k(n) to (if (n % 5 == 0L) listOf("Alkohol") else emptyList()) })
        assertTrue("reines Auf und Ab", Insights.effects(a(0.0)).none { it.hrv != null })
        val e = Insights.effects(a(-15.0)).first { it.habit == "Alkohol" }; assertTrue("${e.hrv}", e.hrv!! < -8)
    }
    @Test fun ruhetagIstKeinTraining() {
        val rest = AppData(settings = Settings(restDay = LocalDate.now().dayOfWeek.value), days = mapOf(today() to Day(today(), form = 80, steps = 3000)))
        assertFalse(Coach.trainedToday(rest)); assertTrue(Coach.dayPlan(rest).none { it.title == "Training" })
        val done = AppData(settings = Settings(restDay = 0), days = mapOf(today() to Day(today(), form = 80, activeMin = 45.0)))
        assertTrue(Coach.trainedToday(done)); assertTrue("kein zweites Training", Coach.dayPlan(done).none { it.title == "Training" })
    }
    @Test fun schonenOhneWiderspruch() {
        // erhöhte Temperatur seit drei Nächten, zugleich wenig trainiert
        val a = AppData(days = (0L..40L).associate { n -> k(n) to Day(k(n), form = 78, hourHr = hr, hourSteps = st, steps = 5000, trimp = if (n < 9) 5.0 else 90.0, restingHr = 52.0, hrv = 60.0, tempDev = if (n < 3) 0.7 else 0.0) })
        assertTrue(Coach.calmToday(a)); val r = Coach.recommendations(a).map { it.id }
        assertTrue("$r", r.none { it in setOf("mehrtraining", "ziel-belastung", "anpassung") }); assertTrue(r.none { it == "trinken" || it == "eiweiss" })
        assertTrue(Coach.dayPlan(a).none { it.title == "Training" })
    }
    @Test fun zuFruehBeendet() {
        // auf der Uhr nach 10 Minuten beendet, die Uhr hat daneben 45 Minuten derselben Sportart erkannt
        val l = WorkoutMerge.dedupe(listOf(Workout("w1", "Krafttraining", at(1, 17), 10.0, kcal = 40.0, sets = 3, rpe = 4), Workout("hc-1", "Krafttraining", at(1, 17, 2), 45.0, kcal = 210.0)))
        assertEquals(1, l.size); assertEquals("w1", l[0].id); assertEquals(47.0, l[0].durationMin, 0.01); assertEquals(210.0, l[0].kcal!!, 0.0); assertEquals(3, l[0].sets)
        assertEquals("beim nächsten Abgleich unverändert", 47.0, WorkoutMerge.dedupe(l + Workout("hc-1", "Krafttraining", at(1, 17, 2), 45.0))[0].durationMin, 0.01)
    }
    @Test fun trendUndVeraenderungGleich() {
        val a = AppData(settings = Settings(heightCm = 170), days = (0L..40L step 2).associate { n -> k(n) to Day(k(n), weight = 78.0 + n * 0.05 + (n % 3) * 0.3, bodyFat = 20.0 + n * 0.03) })
        val t = Body.trends(a); val r = Body.recomp(a)!!; assertEquals(t["Fettmasse"]!!.delta, r.fat, 1e-9); assertEquals(t["Fettfreie Masse"]!!.delta, r.lean, 1e-9)
    }
    @Test fun planMitRueckenbefund() {
        val a = AppData(findings = listOf(Finding("1", today(), report = "Ventrolisthese LWK 4/5"))); val g = Goal(target = 75.0, startDate = today(), endDate = LocalDate.now().plusWeeks(12).toString(), daysPerWeek = 5)
        assertTrue(Plan.week(g, a).none { it.sport == "Laufen" }); assertTrue(Plan.week(g, AppData()).any { it.sport == "Laufen" })
        assertEquals("33 min", dur(33.4)); assertEquals("1:05 Std.", dur(65.0)); assertEquals("1:00 Std.", dur(59.7))
    }
    @Test fun kraftTageStattAufzeichnungen() {
        val a = AppData(settings = Settings(birthYear = 1990), days = (0L..29L).associate { k(it) to Day(k(it), restingHr = 55.0, hrv = 50.0, sleepMin = 450.0) },
            workouts = (1L..4L).flatMap { n -> listOf(Workout("a$n", "Krafttraining", at(n * 6, 10), 10.0), Workout("b$n", "Krafttraining", at(n * 6, 11), 11.0)) })
        assertTrue(Insights.bioAge(a)!!.parts.first { it.name == "Krafttraining" }.value.startsWith("1,0"))
    }
    @Test fun eineZahlJeGroesse() {
        // Waage und eigene Eingabe am selben Tag: überall dasselbe Gewicht, BMI passend dazu
        val a = AppData(settings = Settings(heightCm = 170), days = mapOf(today() to Day(today(), weight = 81.0)), measures = listOf(Measure(today(), weight = 78.0, comp = mapOf("Gewicht" to 78.0, "BMI" to 27.0, "Körperfett" to 21.0))))
        val b = Body.on(a, today()); val w = Eff(a.settings, a).weight(a.day(today()))!!; assertEquals(w, b["Gewicht"]!!, 1e-9); assertEquals(w / 1.7 / 1.7, b["BMI"]!!, 1e-9)
        assertEquals("81,0", Timeline.entries(a, LocalDate.now(), LocalDate.now()).first { it.title == "Gewogen" }.value)
        // Schlafdefizit: Schlafenszeit und Vitalwerte nennen dieselbe Zahl
        val s = AppData(days = (0L..20L).associate { n -> k(n) to Day(k(n), sleepMin = 380.0 + n % 3 * 10, wakeH = 7.0, bedH = 23.5, inBedMin = 440.0, form = 70, sleepScore = 65) })
        assertEquals(Daily.sleepDebt(s)!!.second, Insights.bedtime(s)!!.debt, 1e-9)
    }
    @Test fun lesbareTexte() {
        assertEquals("Temperatur gerade nicht abrufbar", readableError("Temperatur: Unsupported record type class androidx.health.connect.X"))
        assertEquals("Health Connect ist nicht verfügbar", readableError("Health Connect ist nicht verfügbar")); assertEquals("Oura: Anmeldung abgelaufen", readableError("Oura: Anmeldung abgelaufen"))
    }
}
