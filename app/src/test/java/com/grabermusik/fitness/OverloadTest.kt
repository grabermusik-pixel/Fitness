package com.grabermusik.fitness

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** „Überlastet“ nur, wenn viel Training und ein Zeichen des Körpers zusammenkommen. */
class OverloadTest {
    private val worn = List(24) { if (it in 8..20) 300 else 0 }
    private fun data(hrvNow: Double = 60.0, rhrNow: Double = 52.0, formNow: Int = 78) = AppData(days = (0L..40L).associate { n -> val k = dateMinus(today(), n)
        k to Day(k, trimp = if (n <= 7) 160.0 else 40.0, hourSteps = worn, hrv = if (n <= 6) hrvNow else 60.0, restingHr = if (n <= 6) rhrNow else 52.0, form = if (n <= 2) formNow else 78, sleepMin = 440.0, wakeH = 7.0, bedH = 23.0) })
    private fun state(a: AppData) = Insights.status(a)

    @Test fun vielTrainiertUndErholtIstKeineUeberlastung() {
        val s = state(data()); assertTrue("${s.ratio}", s.ratio!! > 1.5); assertEquals("Viel trainiert", s.name)
        assertFalse(Coach.briefing(data()).title.contains("überlastet"))
        assertTrue("trotzdem locker bleiben", Insights.strainTarget(data(), 78).high <= 12.0)
    }
    @Test fun mitZeichenDesKoerpersSchon() {
        for (a in listOf(data(hrvNow = 40.0), data(rhrNow = 60.0), data(formNow = 55))) assertEquals(state(a).text, "Überlastung", state(a).name)
        assertTrue(state(data(formNow = 55)).text, "Tagesform lässt nach" in state(data(formNow = 55)).text)
    }
}
