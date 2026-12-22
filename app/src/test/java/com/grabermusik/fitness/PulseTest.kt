package com.grabermusik.fitness

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PulseTest {
    @Test fun kurveUndZonen() {
        // 33 Minuten: 15 min locker (100), 18 min mittel (128), alle 5 Sekunden ein Wert; Grenzen bei Ruhepuls 69, Maximalpuls 186
        val st = 1_700_000_000_000L; val s = (0 until 33 * 12).map { st + it * 5000L to if (it < 15 * 12) 100 else 128 }
        val r = Pulse.of(s, st, st + 33 * 60_000L, 69.0, 186.0)!!
        assertEquals(15.0, r.zones[0], 0.2); assertEquals(18.0, r.zones[1], 0.2); assertEquals(0.0, r.zones[2] + r.zones[3], 0.01)
        assertEquals(18.0, r.azm, 0.2); assertEquals(listOf(116, 139, 168), r.limits); assertEquals(66, r.curve.size); assertEquals(128.0, r.max, 0.0); assertEquals(115.3, r.avg, 0.5)
        assertTrue("${r.load}", r.load in 10.0..25.0)
        val w = Pulse.apply(Workout("hc-1", "Indoor-Rad", st, 33.0), r)
        assertEquals("bleibt beim nächsten Abgleich", w.hr, Pulse.keep(Workout("hc-1", "Indoor-Rad", st, 33.0), w).hr)
        assertTrue("andere Dauer: neu rechnen", Pulse.keep(Workout("hc-1", "Indoor-Rad", st, 40.0), w).hr.isEmpty())
        assertEquals(null, Pulse.of(emptyList(), st, st + 60_000, 60.0, 186.0))
    }
}
