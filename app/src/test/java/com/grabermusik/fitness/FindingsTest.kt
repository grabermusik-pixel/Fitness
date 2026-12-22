package com.grabermusik.fitness

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Befunde: ärztliche Vorgaben gelten überall, persönliche Angaben bleiben draußen. */
class FindingsTest {
    private val f = Finding("1", today(), "Rücken", "MRT LWS", advice = "Nicht schwer heben", spare = listOf("Rücken"), explained = "Bandscheibenvorfall L5/S1")
    private val a = AppData(findings = listOf(f), machines = listOf(Machine("1", "latzug", "Latzug"), Machine("2", "beinpresse", "Beinpresse"), Machine("3", "lat_fit", "Lat-fit")))

    @Test fun geschonteMuskelnInKeinemPlan() {
        for (goal in Gym.GOALS) for (g in listOf(emptyList(), listOf("Oberkörper"), listOf("Brust"), listOf("Po"))) {
            val p = Gym.plan(a, g, goal, 60)
            p.items.forEach { i -> val k = a.machines.firstOrNull { "m:" + it.id == i.key }?.let { Gym.kindOf(it) } ?: Gym.kind(i.kind)!!; assertFalse("${i.title} belastet den Rücken", "Rücken" in k.groups) }
            if (p.items.isNotEmpty() && goal != "Beweglichkeit") assertTrue(p.note, p.note!!.contains("Nicht schwer heben"))
        }
        assertTrue("nur Rücken gewählt: kein Plan", Gym.plan(a, listOf("Rücken"), "Kraft", 45).let { it.items.isEmpty() && "laut Arzt" in it.note!! })
        assertTrue("erledigt gibt wieder frei", Gym.plan(a.copy(findings = listOf(f.copy(active = false))), listOf("Rücken"), "Kraft", 45).items.any { it.title == "Latzug" })
    }
    @Test fun helferKenntDieVorgaben() {
        val x = Ki.facts(a, "Was soll ich heute trainieren?"); assertTrue(x, "Nicht schwer heben" in x && "Nicht trainieren: Rücken" in x)
        assertFalse("Rücken" in Findings.facts(a.copy(findings = listOf(f.copy(active = false)))))
    }
    @Test fun nameWirdEntfernt() {
        val t = Findings.question(f.copy(report = "Patient: Max Muster\ngeb. 01.02.1985\nMRT der LWS nativ\nVersichertennummer A123\nBeurteilung: Protrusion L4/5"))
        assertTrue("MRT der LWS" in t && "Protrusion" in t); for (w in listOf("Muster", "1985", "A123")) assertFalse(w, w in t)
        assertTrue("Notaufnahme" in Findings.alarm("Rücken")!!); assertEquals(null, Findings.alarm("Knie"))
    }
}
