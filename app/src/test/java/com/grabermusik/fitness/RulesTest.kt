package com.grabermusik.fitness

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

/** Prüft die vereinbarten Regeln einzeln mit festen Beispielen. */
class RulesTest {
    private val zone = ZoneId.systemDefault()
    private fun at(day: LocalDate, h: Int, m: Int = 0) = day.atTime(h, m).atZone(zone).toInstant().toEpochMilli()
    private val today = LocalDate.now()

    @Test fun trainingNurEinmal() {
        val own = Workout("w1", "Laufen", at(today, 10), 60.0, source = "Eigene Eingabe")
        val watch = Workout("hc-1", "Laufen", at(today, 10, 2), 58.0, source = "Pixel Watch (Fitbit)")
        val ring = Workout("hc-2", "Gehen", at(today, 10, 5), 50.0, source = "Oura")
        val other = Workout("hc-3", "Radfahren", at(today, 17), 30.0, source = "Pixel Watch (Fitbit)")
        val m = WorkoutMerge.dedupe(listOf(ring, watch, own, other))
        assertEquals(2, m.size)
        assertTrue(m.any { it.id == "w1" }); assertTrue(m.any { it.id == "hc-3" })
        val w2 = WorkoutMerge.dedupe(listOf(ring, watch))
        assertEquals("Uhr vor Ring", "hc-1", w2.single().id)
    }

    @Test fun radNachKraftBleibtErhalten() {
        // 22.12.: Kraft 10:10 und 10:22 (11 min) auf der Uhr, Rad 10:27 (33 min) automatisch erkannt
        val k1 = Workout("w1", "Krafttraining", at(today, 10, 10), 10.0, kcal = 25.0); val k2 = Workout("w2", "Krafttraining", at(today, 10, 22), 11.5, kcal = 20.0, sets = 3)
        val rad = Workout("hc-1", "Indoor-Rad", at(today, 10, 27), 33.0, kcal = 139.0, source = "Pixel Watch (Fitbit)")
        val l = WorkoutMerge.dedupe(listOf(k1, k2, rad)); assertEquals(3, l.size)
        assertEquals("Überschneidung nur einmal", 48.0, WorkoutMerge.activeMin(l, today), 0.01)
        val kc = WorkoutMerge.dayKcal(61.0, l, today)!!; assertTrue("$kc", kc in 164.0..184.0)
        assertEquals("höherer Tageswert bleibt", 400.0, WorkoutMerge.dayKcal(400.0, l, today)!!, 0.01)
        assertEquals("179 gesamt sind rund 139 aktiv", 139.0, WorkoutMerge.activeOf(179.0, 33.0, 1750.0)!!, 1.0)
        assertEquals(null, WorkoutMerge.activeOf(41.0, 33.0, 1750.0))
        // kurzer Gang mitten im Krafttraining bleibt Teil davon
        assertEquals(1, WorkoutMerge.dedupe(listOf(Workout("w3", "Krafttraining", at(today, 15), 60.0), Workout("hc-2", "Gehen", at(today, 15, 20), 12.0))).size)
    }

    @Test fun aktiveMinutenOhneUeberschneidung() {
        val a = Workout("a", "Laufen", at(today, 10), 60.0); val b = Workout("b", "Laufen", at(today, 10, 30), 60.0)
        assertEquals(90.0, WorkoutMerge.activeMin(listOf(a, b), today), 0.01)
        val night = Workout("n", "Gehen", at(today.minusDays(1), 23, 30), 60.0)
        assertEquals("nur der Teil nach Mitternacht", 30.0, WorkoutMerge.activeMin(listOf(night), today), 0.01)
    }

    @Test fun tagschlafUeberallGleich() {
        val k = today.toString()
        val d = AppData(days = mapOf(k to Day(k, napMin = 30.0, napText = "13:00–13:30", napGuess = "15:00–15:45", napGuessMin = 45.0)),
            napOk = mapOf(k to true), manualNaps = mapOf(k to listOf("17:00–17:20")))
        // Liefert Health Connect Tagschlaf (z. B. von der Uhr), zählt die Puls-Schätzung nicht zusätzlich
        assertEquals(50.0, Daily.napTotal(d, k), 0.01)
        val noHc = d.copy(days = mapOf(k to d.day(k).copy(napMin = null, napText = null)))
        assertEquals(65.0, Daily.napTotal(noHc, k), 0.01)
        assertEquals(17, Daily.napInfo(d, k).second)
        assertEquals(17, Daily.napInfo(noHc, k).second)
        // Von Hand eingetragen und von der Uhr gemessen, gleiche Zeit → Mittelwert statt Summe
        val both = AppData(days = mapOf(k to Day(k, napMin = 56.0, napText = "14:00–15:04")), manualNaps = mapOf(k to listOf("13:00–15:40")))
        assertEquals((56.0 + 160.0) / 2, Daily.napTotal(both, k), 0.01)
        val apart = AppData(days = mapOf(k to Day(k, napMin = 56.0, napText = "14:00–15:04")), manualNaps = mapOf(k to listOf("17:00–17:30")))
        assertEquals(86.0, Daily.napTotal(apart, k), 0.01)
        assertEquals(40.0, NapEntry.minutes("23:30–00:10"), 0.01)
        assertEquals(0.0, NapEntry.minutes("25:00–26:00"), 0.01)
        assertEquals("Uhr zeigt dieselbe Schlafsumme", WearSync.state(d).sleepMin, Daily.napTotal(d, k), 0.01)
    }

    @Test fun zieleAusEinerQuelle() {
        val rest = LocalDate.now().dayOfWeek.value
        val d = AppData(settings = Settings(restDay = rest))
        assertEquals(0.6, Daily.factor(d), 0.001)
        assertEquals(Daily.goal(d, "Aktive Kalorien"), WearSync.state(d).kcalGoal, 0.01)
        assertEquals(Daily.goal(d, "Schritte"), WearSync.state(d).stepsGoal, 0.01)
        assertEquals("Schlafziel wird nicht gesenkt", 480.0, Daily.goal(d, "Schlaf"), 0.01)
        val off = AppData(settings = Settings(adaptGoals = false, goals = DEFAULT_GOALS + ("Schritte" to 0.0)))
        assertEquals(1.0, Daily.factor(off), 0.001)
        assertTrue("Ziel 0 fällt auf Standard zurück", Daily.goal(off, "Schritte") > 1)
    }

    @Test fun schlafenszeitNachMitternacht() {
        val days = (0L..20L).associate { i -> val k = today.minusDays(i).toString(); k to Day(k, bedH = 24.75, wakeH = 8.5, sleepMin = 420.0, sleepScore = 75, form = 70) }
        val d = AppData(days = days)
        val b = Insights.bedtime(d)
        assertTrue("Empfehlung vorhanden", b != null)
        assertTrue("zwischen 21 und 4 Uhr: ${b!!.from}", b.from in 20.5..28.5)
    }

    @Test fun messfehlerZaehlenNicht() {
        val k = today.toString()
        val d = AppData(days = mapOf(k to Day(k, restingHr = 0.0, hrv = -5.0, resp = 0.0, weight = 0.0)))
        val e = Eff(d.settings, d); val x = d.day(k)
        assertEquals(null, e.rhr(x)); assertEquals(null, e.hrv(x)); assertEquals(null, e.resp(x)); assertEquals(null, e.weight(x))
    }

    @Test fun stressAusEinerRechnung() {
        val days = (0L..20L).associate { i -> val k = today.minusDays(i).toString(); k to Day(k, stressMin = 60.0 + i, recoveryMin = 90.0, sleepScore = 80, restingHr = 55.0, hrv = 50.0) }
        val d = AppData(days = days)
        val a = Insights.stress(d); val r = StressLogic.resilience(d)
        assertEquals(r?.score, a.resilienceScore)
        assertEquals(StressLogic.cumulativeScore(d, LocalDate.now()), a.cumulativeScore)
    }

    @Test fun ruhepulsGegenLangzeitBasis() {
        // 60 Tage Ruhepuls 52, heute 56 → spürbar schlechter; heute 52 → volle Punkte
        val days = (1L..60L).associate { i -> val k = today.minusDays(i).toString(); k to Day(k, restingHr = 52.0) }
        val k = today.toString()
        val high = AppData(days = days + (k to Day(k, restingHr = 56.0)))
        val same = AppData(days = days + (k to Day(k, restingHr = 52.0)))
        val sh = Scores.compute(high, k).formParts.first { it.name == "Ruhepuls nachts" }.score
        val ss = Scores.compute(same, k).formParts.first { it.name == "Ruhepuls nachts" }.score
        assertEquals(100, ss); assertTrue("4 Schläge über der Basis kosten Punkte: $sh", sh in 60..85)
    }

    @Test fun erholungszustandAlsDauer() {
        val k = today.toString()
        val long = List(96) { i -> if (i in 10..60) 52 else 60 }   // gut 4 Std. tief
        val short = List(96) { i -> if (i in 10..20) 52 else 60 }  // knapp 1 Std. tief
        val l = Scores.compute(AppData(days = mapOf(k to Day(k, nightHr = long))), k).formParts.first { it.name == "Zeit im Erholungszustand" }.score
        val sh = Scores.compute(AppData(days = mapOf(k to Day(k, nightHr = short))), k).formParts.first { it.name == "Zeit im Erholungszustand" }.score
        assertEquals(100, l); assertTrue("kurze Erholung gibt weniger Punkte: $sh", sh < 60)
    }

    @Test fun hrvUndRuhepulsTiefIstAnpassung() {
        val base = (3L..63L).associate { i -> val k = today.minusDays(i).toString(); k to Day(k, restingHr = 52.0, hrv = 60.0) }
        fun last3(rhr: Double) = (0L..2L).associate { i -> val k = today.minusDays(i).toString(); k to Day(k, restingHr = rhr, hrv = 50.0) }
        val k = today.toString()
        val adapt = AppData(days = base + last3(49.0)); val tired = AppData(days = base + last3(55.0))
        assertTrue(Scores.adaptation(adapt, k)); assertTrue(!Scores.adaptation(tired, k))
        val a = Scores.compute(adapt, k).formParts.first { it.name == "HRV-Balance" }.score
        val t = Scores.compute(tired, k).formParts.first { it.name == "HRV-Balance" }.score
        assertTrue("Anpassung wird milder gewertet: $a vs $t", a > t)
    }

    @Test fun erhoehteTemperaturWieOura() {
        val k = today.toString()
        val base = (1L..20L).associate { i -> val x = today.minusDays(i).toString(); x to Day(x, restingHr = 52.0, hrv = 60.0, tempDev = 0.0) }
        val hot = AppData(days = base + (k to Day(k, restingHr = 52.0, hrv = 60.0, tempDev = 0.7)))
        assertEquals(2, Scores.monitor(hot, k).level)
        val f = Scores.compute(hot, k).form!!
        assertTrue("Tagesform bei +0,7 °C gedeckelt: $f", f <= 76)
        val ok = AppData(days = base + (k to Day(k, restingHr = 52.0, hrv = 60.0, tempDev = 0.2)))
        assertEquals(0, Scores.monitor(ok, k).level)
    }

    @Test fun gelernteRechnungFindetGewichtung() {
        // Oura = 10 + 0,6·Ruhepuls-Faktor + 0,3·HRV-Faktor: die gelernte Rechnung muss das im Mittel treffen
        val rnd = java.util.Random(7)
        val rows = (1L..90L).associate { i -> val k = today.minusDays(i).toString()
            k to Day(k, restingHr = 50.0 + rnd.nextInt(12), hrv = 40.0 + rnd.nextInt(40), sleepMin = 380.0 + rnd.nextInt(120), deepMin = 60.0 + rnd.nextInt(50), remMin = 70.0 + rnd.nextInt(50), inBedMin = 520.0) }
        var d = AppData(days = rows)
        d = d.copy(days = d.days.mapValues { (k, v) -> val p = Scores.compute(d, k, raw = true).formParts.associate { it.name to it.score }
            v.copy(ouraReadiness = (10 + 0.6 * (p["Ruhepuls nachts"] ?: 70) + 0.3 * (p["HRV-Balance"] ?: 70)).toInt().coerceIn(0, 100)) })
        val m = Model.fit(d, "form")
        assertTrue("Gelernte Rechnung muss gefunden werden", m != null)
        val err = d.days.keys.map { k -> kotlin.math.abs((Model.predict(m!!, Scores.compute(d, k, raw = true).formParts) ?: 0) - d.days[k]!!.ouraReadiness!!) }.average()
        assertTrue("Mittlere Abweichung zu groß: $err", err < 4.0)
    }

    @Test fun tagOhneUhrIstUnbekanntNichtFaul() {
        val k = today.toString()
        assertTrue(!Brain.watchWorn(Day(k, steps = 0)))
        assertTrue(Brain.watchWorn(Day(k, hourSteps = List(24) { if (it in 9..14) 300 else 0 })))
    }
}
