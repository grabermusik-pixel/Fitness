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

/** Empfehlungen aus dem Bericht (erfundener Beispieltext). */
class CareTest {
    private val txt = "Kernspintomografie der LWS:\nVentrolisthese LWK 4/LWK 5 mit Spalt im Bogen. Hypertrophie der Facettengelenke. Osteochondrose mit ödema-\ntösen Veränderungen, Bandscheibenvorwölbung.\nBeurteilung:\nSpondylolyse in LWK 4/5 (Grad 2). Deutliche Einengungen der\nNeuroforamina."
    private val f = Finding("1", today(), "Rücken", "", report = txt)
    private val m = listOf("rueckenstrecker", "schulterpresse", "latzug", "beinpresse", "brustpresse", "ruecken_fit", "bauchmaschine").map { Machine(it, it, it) }
    private val a = AppData(findings = listOf(f), machines = m)

    @Test fun erkennt() {
        assertEquals(listOf("wirbelgleiten"), Care.rules(f).map { it.key }); assertEquals(2, Care.grade(txt)); assertTrue(Care.narrow(txt)); assertEquals(2, Care.notes(f).size)
        assertEquals("MRT Lendenwirbelsäule" to "Rücken", Care.guess(txt))
        val t = Care.terms(txt).map { it.first }.joinToString(); assertTrue(t, "Spondylolyse" in t && "Osteochondrose" in t && "Neuroforamen" in t && "Vorwölbung".lowercase() in t.lowercase()); assertFalse(t, "Vorfall".lowercase() in t.lowercase())
        assertTrue(Care.rules(f.copy(report = "Kein Hinweis auf eine Spondylolisthese. Kein Bandscheibenvorfall.")).isEmpty())
        assertEquals(null, Care.grade("Osteochondrose Grad 1"))
    }
    @Test fun plan() {
        for (g in Gym.GOALS) for (min in Gym.TIMES) for (gr in listOf(emptyList(), listOf("Rücken"), listOf("Schultern"))) { val p = Gym.plan(a, gr, g, min)
            assertTrue("$g", p.items.none { it.kind in setOf("rueckenstrecker", "schulterpresse", "ruecken_fit") })
            assertEquals("nichts doppelt", p.items.size, p.items.map { it.key }.distinct().size)
            if (g != "Beweglichkeit") { assertEquals("vierfuessler", p.items.first().kind); assertTrue(p.items.filter { !it.hold && it.kind !in Care.STABLE }.all { it.repLow >= 10 }); assertTrue("Wirbelgleiten" in p.note!!) } }
        val off = Gym.plan(a.copy(findings = listOf(f.copy(care = false))), listOf("Rücken"), "Kraft", 45); assertTrue(off.items.none { it.kind == "vierfuessler" })
        val pain = Gym.plan(a.copy(symptoms = mapOf(today() to listOf("Rückenschmerzen"))), emptyList(), "Kraft", 45); assertTrue(pain.items.all { it.kind in Care.STABLE })
        assertTrue(Gym.plan(a.copy(findings = listOf(f.copy(spare = listOf("Rücken")))), emptyList(), "Kraft", 45).items.none { it.kind == "vierfuessler" })
    }
    @Test fun coachUndHelfer() {
        assertTrue(Coach.recommendations(a).any { it.id == "ruecken" }); assertFalse(Coach.recommendations(AppData()).any { it.id == "ruecken" })
        val x = Ki.facts(a, "Was soll ich trainieren?"); assertTrue(x, "Wirbelgleiten" in x && "Vorerst meiden" in x)
        assertFalse("Muster" in Findings.anonym("Max MUSTER geb. am: 01.02.1980\nKonrad-Muster-str.16\n74172 Musterstadt\nSehr geehrter Herr Kollege Muster,\nDr. med. C. Muster"))
    }
}
