package com.grabermusik.fitness

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Schild lesen und Dehngeräte im Studio. */
class StretchTest {
    @Test fun schildWirdErkannt() {
        assertEquals("po_fit", Gym.byLabel("Po-fit\neXtrafit\nwww.extrafit.net")?.key)
        assertEquals("po_fit", Gym.byLabel("Po fit eXtrafit")?.key)
        assertEquals("hueft_fit", Gym.byLabel("HÜFT-FIT")?.key)
        assertEquals("beinpresse", Gym.byLabel("LEG\nPRESS")?.key)
        assertEquals("Muskelnamen auf dem Schild verwirren nicht", "brustpresse", Gym.byLabel("Chest Press\nTriceps\nPectoralis\nAbdominal")?.key)
        assertNull("nur der Hersteller reicht nicht", Gym.byLabel("eXtrafit")); assertNull(Gym.byLabel("Technogym")); assertNull(Gym.byLabel(""))
    }
    private val a = AppData(machines = listOf(Machine("1", "po_fit", "Po-fit"), Machine("2", "beinpresse", "Beinpresse"), Machine("3", "brust_fit", "Brust-fit")))

    @Test fun dehnenIstKeinKrafttraining() {
        val p = Gym.plan(a, listOf("Unterkörper"), "Muskelaufbau", 45)
        val po = p.items.single { it.title == "Po-fit" }
        assertTrue(po.hold); assertEquals("zum Schluss", po, p.items.last()); assertNull(po.kg); assertEquals(30, po.repLow)
        assertTrue("Brust passt nicht zu Unterkörper", p.items.none { it.title == "Brust-fit" })
        assertTrue(p.items.first { it.title == "Beinpresse" }.let { !it.hold })
    }
    @Test fun beweglichkeitNurDehngeraete() {
        val p = Gym.plan(a, emptyList(), "Beweglichkeit", 30); assertEquals(listOf("Po-fit", "Brust-fit"), p.items.map { it.title })
        val done = a.copy(gymPlan = p.copy(items = p.items.map { it.copy(done = listOf(GymSet(0.0, 30))) }))
        val f = Gym.finish(done, "leicht"); assertEquals("Dehnen", f.workouts.first().sport); assertTrue("kein Gewichtsverlauf", f.gymLog.isEmpty())
        assertTrue(Gym.plan(AppData(), emptyList(), "Beweglichkeit", 30).let { it.items.isEmpty() && it.note != null })
    }
}
