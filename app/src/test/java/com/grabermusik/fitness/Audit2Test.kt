package com.grabermusik.fitness

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

/** Lauf-Coach, Beschwerden, Körperwerte, Auszeichnungen, Wochenplan und Fragen. */
class Audit2Test {
    private val t = LocalDate.now().toString()
    private fun d(n: Long) = dateMinus(t, n)
    private fun ms(n: Long, h: Int = 12) = LocalDate.now().minusDays(n).atTime(h, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    private val otherRest = LocalDate.now().plusDays(1).dayOfWeek.value

    @Test fun lauftempoAusVo2IstRealistisch() {
        fun p(v: Double) = RunCoach.pace5k(AppData(days = mapOf(t to Day(t, vo2 = v)))).first
        assertTrue("VO₂max 50 → rund 4:10–4:20: ${p(50.0)}", p(50.0) in 4.0..4.4)
        assertTrue("VO₂max 35 → rund 5:30–5:45: ${p(35.0)}", p(35.0) in 5.4..5.8)
        val gps = AppData(days = mapOf(t to Day(t, vo2 = 40.0)), workouts = listOf(Workout("x", "Laufen", ms(3), 10.0, distanceKm = 10.0)))
        assertTrue("1 min/km ist kein Lauf", RunCoach.pace5k(gps).first > 4.0)
    }

    @Test fun laufplanRespektiertRuhetagUndRadar() {
        for (n in 2..5) for (r in 1..7) { val ds = RunCoach.runDays(n, r); assertEquals(n, ds.distinct().size); assertFalse("Ruhetag $r bei $n Läufen", ds.any { it.value == r }) }
        val s = Settings(runGoal = "10 km", runDays = 5, restDay = otherRest)
        val ill = AppData(settings = s, days = mapOf(t to Day(t, form = 80, tempDev = 0.9)))
        assertNull("bei deutlicher Belastung kein Lauf", RunCoach.today(ill))
    }

    @Test fun wochenplanSteigertHoechstensZehnProzent() {
        val g = Goal(type = "Meilenstein", sport = "Laufen", target = 21.1, startDate = d(56), endDate = LocalDate.now().plusDays(56).toString(), daysPerWeek = 4)
        val a = AppData(settings = Settings(restDay = 7), workouts = listOf(Workout("a", "Laufen", ms(4), 60.0, distanceKm = 10.0)))
        val long = Plan.week(g, a).first { it.sub == "lange Einheit" }
        assertTrue(long.text, long.text.contains("11,0 km"))
        assertTrue("nicht am Ruhetag", Plan.week(g, a).none { it.day.value == 7 })
        val fresh = Plan.week(g, a.copy(workouts = emptyList())).first { it.sub == "lange Einheit" }
        assertFalse("ohne Läufe nicht 0 km: ${fresh.text}", fresh.text.contains(" 0,0 km"))
    }

    @Test fun zunehmenIstNichtSchonErreicht() {
        val g = Goal(type = "Gewicht", target = 80.0, startValue = 75.0, startDate = t, endDate = LocalDate.now().plusDays(140).toString())
        assertFalse(Plan.check(g, 75.0).verdict == "Schon erreicht")
        assertEquals("Schon erreicht", Plan.check(g.copy(startValue = 90.0), 79.0).verdict)
    }

    @Test fun beschwerdeSchonEingetragen() {
        val a = AppData(days = mapOf(d(1) to Day(d(1), restingHr = 70.0)), symptoms = mapOf(d(1) to listOf("Fieber"), d(2) to listOf("Rückenschmerzen")))
        assertTrue(Situ.sickDay(a, d(1))); assertFalse("Rückenschmerzen sind kein Infekt", Situ.sickDay(a, d(2)))
    }

    @Test fun fremdeWaagenwerteGanzRaus() {
        val a = AppData(days = mapOf(t to Day(t, weight = 60.0, bodyFat = 30.0, comp = mapOf("Muskelmasse" to 40.0))), weightIgnore = listOf(t))
        assertTrue("auch Muskelmasse gehört nicht dir", Body.on(a, t).isEmpty())
    }

    @Test fun koerperTrendTexte() {
        fun days(w0: Double, f0: Double, w1: Double, f1: Double) = AppData(days = ((25L..38L).associate { d(it) to Day(d(it), weight = w0, bodyFat = f0) }) + ((0L..6L).associate { d(it) to Day(d(it), weight = w1, bodyFat = f1) }))
        assertTrue(Body.recomp(days(80.0, 20.0, 78.5, 18.8))!!.text.contains("Fett"))          // Fett −1,2 / Magermasse −0,26
        assertFalse("Fettverlust ist nicht „stabil“", Body.recomp(days(80.0, 20.0, 78.5, 18.8))!!.text == "Stabil.")
        assertTrue(Body.recomp(days(80.0, 20.0, 78.5, 20.4))!!.text.startsWith("Die fettfreie Masse sinkt"))
    }

    @Test fun serieBrichtSofort() {
        val on = (1L..10L).associate { d(it) to Day(d(it), bedH = 23.0, wakeH = 7.0, sleepMin = 420.0) }
        fun bed(h: Double) = Badges.streaks(AppData(days = on + (t to Day(t, bedH = h, wakeH = 9.0, sleepMin = 420.0)))).first { it.name == "Regelmäßig ins Bett" }.days
        assertEquals(11, bed(23.2)); assertEquals("letzte Nacht 2 Stunden später: Serie vorbei", 0, bed(25.0))
    }

    @Test fun fragenOhneHalbenTag() {
        val a = AppData(days = (0L..14L).associate { n -> d(n) to Day(d(n), steps = if (n == 0L) 200L else 8000L) })
        val low = Ask.answer("Was waren meine wenigsten Schritte?", a)
        assertFalse("heute ist noch nicht vorbei: $low", low.contains("200 "))
        assertTrue(Ask.answer("Wie viele Schritte im Schnitt diese Woche?", a).contains("8.000"))
    }

    @Test fun tagschlafNachMitternachtBleibt() {
        val y = d(1)
        val a = AppData(days = mapOf(y to Day(y, sleepMin = 400.0, wakeH = 7.0), t to Day(t)), manualNaps = mapOf(y to listOf("14:00–14:30")))
        assertEquals(30.0, Daily.napTotal(Situ.lateView(a, 1), t), 0.01)
    }
}
