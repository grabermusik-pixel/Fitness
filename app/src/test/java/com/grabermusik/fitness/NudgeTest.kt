package com.grabermusik.fitness

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

/** Hinweise: selten, abwechslungsreich, und ein weggeklickter kommt nicht gleich wieder. */
class NudgeTest {
    private val t = today()
    private fun at(ago: Long, h: Int) = LocalDate.now().minusDays(ago).atTime(h, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    private val still = Day(t, steps = 2500, form = 75, hourSteps = List(24) { if (it == 9) 2000 else if (it in 10..15) 20 else 0 })
    private val a = AppData(settings = Settings(restDay = 0), days = mapOf(t to still))

    @Test fun sitzenNurSelten() {
        assertTrue("drei stille Stunden", Nudges.candidates(a, 15, 20).any { it.type == "sitzen" })
        assertNotNull(Nudges.choose(a, 15, 20, at(0, 15)))
        for (days in 0L..2L) assertFalse("vor $days Tagen gesehen", Nudges.due(a.copy(nudges = listOf(NudgeLog(at(days, 11), "sitzen", 2000, false))), "sitzen", at(0, 15)))
        assertTrue(Nudges.due(a.copy(nudges = listOf(NudgeLog(at(3, 11), "sitzen", 2000, false))), "sitzen", at(0, 15)))
        // viermal ohne Wirkung: doppelter Abstand
        val oft = a.copy(nudges = (0L..4L).map { NudgeLog(at(3 + it * 3, 11), "sitzen", 2000, false) }); assertFalse(Nudges.due(oft, "sitzen", at(0, 15))); assertTrue(Nudges.due(oft, "sitzen", at(-3, 15)))
        assertFalse("„Seltener“ schaltet stumm", Nudges.due(a.copy(nudgePause = mapOf("sitzen" to at(-10, 8))), "sitzen", at(0, 15)))
    }
    @Test fun tagschlafIstKeinSitzen() {
        assertTrue(Nudges.candidates(a.copy(days = mapOf(t to still.copy(oNapText = "13:37–14:30"))), 15, 20).none { it.type == "sitzen" })
        assertTrue("Tagschlaf am Vormittag stört nicht", Nudges.candidates(a.copy(days = mapOf(t to still.copy(napText = "8:00–9:10"))), 15, 20).any { it.type == "sitzen" })
        assertTrue("abends nicht mehr", Nudges.candidates(a, 21, 20).none { it.type == "sitzen" })
    }
    @Test fun hoechstensZweiAmTag() {
        fun log(vararg x: Pair<Int, String>) = a.copy(nudges = x.map { (h, ty) -> NudgeLog(at(0, h), ty, 1000) })
        assertNull("Abstand vier Stunden", Nudges.choose(log(13 to "stress"), 15, 20, at(0, 15)))
        assertNull("zwei gab es schon", Nudges.choose(log(8 to "waage", 9 to "erholung"), 15, 20, at(0, 15)))
        assertTrue("ein Schritt-Hinweis am Tag genügt", Nudges.choose(log(9 to "tempo"), 15, 20, at(0, 15))?.type !in setOf("sitzen", "tempo", "abend", "bestwert"))
    }
    @Test fun neueArten() {
        val ruecken = a.copy(findings = listOf(Finding("1", t, report = "Ventrolisthese LWK 4/5")))
        assertEquals("Rücken geht vor Sitzen", "ruecken", Nudges.choose(ruecken, 15, 20, at(0, 15))!!.type)
        val done = ruecken.copy(gymLog = (0L..2L).map { GymEntry(dateMinus(t, it), "k:plank", emptyList()) }); assertTrue(Nudges.candidates(done, 15, 20).none { it.type == "ruecken" })
        val w = AppData(days = (9L..20L).associate { dateMinus(t, it).let { k -> k to Day(k, weight = 78.0) } }); assertTrue(Nudges.candidates(w, 9, 100).any { it.type == "waage" })
        val best = AppData(settings = Settings(restDay = 0), days = (1L..20L).associate { dateMinus(t, it).let { k -> k to Day(k, steps = 9000, form = 80) } } + (t to Day(t, steps = 8000, form = 80, hourSteps = List(24) { 330 })))
        assertTrue(Nudges.candidates(best, 18, 300).any { it.type == "bestwert" })
    }
}
