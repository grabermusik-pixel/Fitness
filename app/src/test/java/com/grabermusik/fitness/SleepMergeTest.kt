package com.grabermusik.fitness

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class SleepMergeTest {
    private val zone = ZoneId.systemDefault()
    private val d = LocalDate.of(2026, 12, 16)
    private fun at(day: LocalDate, h: Int, m: Int = 0) = day.atTime(h, m).atZone(zone).toInstant()
    private fun ep(src: String, s: java.time.Instant, e: java.time.Instant, sleep: Double, deep: Double? = null, rem: Double? = null, hyp: String? = null) =
        SleepMerge.Ep(src, s, e, sleep, deep, rem, 60.0, java.time.Duration.between(s, e).toMinutes().toDouble(), 10, 15.0, hyp)

    @Test fun gleicheNachtWirdGemittelt() {
        val ring = ep("com.ouraring.oura", at(d.minusDays(1), 23, 55), at(d, 8, 0), 390.0, 90.0, 105.0, "DDLLR")
        val watch = ep("com.google.android.apps.fitness", at(d, 0, 5), at(d, 7, 50), 410.0, 70.0, 95.0, "LLLLL")
        val (n, naps) = SleepMerge.merge(listOf(ring, watch), emptyList(), zone)
        assertEquals(400.0, n!!.sleep, 0.01)
        assertEquals(80.0, n.deep!!, 0.01); assertEquals(100.0, n.rem!!, 0.01)
        assertEquals("Hypnogramm vom Ring", "DDLLR", n.hyp)
        assertEquals(2, n.sources.size)
        assertEquals("ganze Spanne für Tageswerte", at(d.minusDays(1), 23, 55), n.spanStart)
        assertTrue(naps.isEmpty())
    }

    @Test fun phasenNurVonGeraetenMitPhasen() {
        val ring = ep("com.ouraring.oura", at(d.minusDays(1), 23, 0), at(d, 7, 0), 420.0, 90.0, 100.0)
        val watch = ep("com.fitbit", at(d.minusDays(1), 23, 10), at(d, 7, 0), 400.0)
        val (n, _) = SleepMerge.merge(listOf(ring, watch), emptyList(), zone)
        assertEquals("Uhr ohne Phasen zieht den Tiefschlaf nicht auf die Hälfte", 90.0, n!!.deep!!, 0.01)
    }

    @Test fun tagschlafVonZweiGeraetenEinmal() {
        val a = SleepMerge.Nap(at(d, 12, 40), at(d, 15, 20), 150.0)
        val b = SleepMerge.Nap(at(d, 12, 50), at(d, 15, 30), 160.0)
        val c = SleepMerge.Nap(at(d, 17, 0), at(d, 17, 30), 30.0)
        val (_, naps) = SleepMerge.merge(emptyList(), listOf(a, b, c), zone)
        assertEquals(2, naps.size)
        assertEquals(155.0 + 30.0, naps.sumOf { it.min }, 0.01)
    }

    @Test fun nurUhrMitTagschlaf() {
        val ring = ep("com.ouraring.oura", at(d.minusDays(1), 23, 55), at(d, 8, 0), 390.0)
        val watchNap = ep("com.fitbit", at(d, 12, 45), at(d, 15, 25), 160.0)
        val (n, naps) = SleepMerge.merge(listOf(ring, watchNap), emptyList(), zone)
        assertEquals("Nacht bleibt allein vom Ring", 390.0, n!!.sleep, 0.01)
        assertEquals(1, naps.size); assertEquals(160.0, naps[0].min, 0.01)
    }

    @Test fun leer() {
        val (n, naps) = SleepMerge.merge(emptyList(), emptyList(), zone)
        assertNull(n); assertTrue(naps.isEmpty())
    }
}
