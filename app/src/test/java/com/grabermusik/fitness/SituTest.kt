package com.grabermusik.fitness

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

/** Rückfragen, Auftritt, durchgemachte Nacht, Krafttraining, Waage: feste Beispiele mit erwarteten Zahlen. */
class SituTest {
    private val t = LocalDate.now().toString()
    private val y = LocalDate.now().minusDays(1).toString()
    private fun hours(vararg p: Pair<IntRange, Double>) = List(24) { h -> p.firstOrNull { h in it.first }?.second ?: 0.0 }
    private fun steps(vararg p: Pair<IntRange, Int>) = List(24) { h -> p.firstOrNull { h in it.first }?.second ?: 0 }

    @Test fun auftrittAendertKeineMesswerte() {
        val a = AppData(days = mapOf(
            y to Day(y, stressMin = 150.0, hourStress = hours(20..23 to 30.0, 10..10 to 30.0)),
            t to Day(t, stressMin = 100.0, hourStress = hours(0..2 to 30.0, 9..9 to 10.0))),
            journal = mapOf(y to listOf(Situ.GIG)))
        val b = Situ.apply(a)
        assertEquals("Stress ist Stress – auch am Abend des Auftritts", 150.0, b.day(y).stressNet!!, 0.01)
        assertEquals("… und nach Mitternacht", 100.0, b.day(t).stressNet!!, 0.01)
        assertEquals("nur als Erklärung vermerkt", "nach Auftritt", Situ.note(b, t))
        assertFalse("keine Rückfrage zum Auftritt", Situ.open(b.copy(journal = emptyMap())).any { it.id.startsWith("gig") })
        // Timing zählt immer mit vollem Gewicht – auch nach Auftritt oder auf Reise
        val late = AppData(days = mapOf(t to Day(t, sleepMin = 420.0, sleepMid = 8.0)))
        val plain = Scores.compute(late, t, raw = true).sleepParts.single { it.name == "Timing" }
        val trip = Scores.compute(late.copy(journal = mapOf(y to listOf("Reise", Situ.GIG))), t, raw = true).sleepParts.single { it.name == "Timing" }
        assertEquals(plain.score, trip.score); assertEquals(15, trip.weight); assertTrue(trip.score < 60)
    }

    @Test fun durchgemachteNachtAusVortagUndDefizit() {
        // sechs Nächte genau am Ziel (480 × 0,9 = 432 min), gestern eine Stunde zu wenig → Defizit 60 min = 2 Punkte
        val days = (2L..7L).associate { n -> dateMinus(t, n).let { it to Day(it, sleepMin = 432.0) } } +
            (y to Day(y, sleepMin = 372.0, form = 75)) + (t to Day(t))
        val a = AppData(days = days, noSleep = listOf(t))
        val r = Scores.compute(a, t)
        assertEquals("Schlafwert", 0, r.sleep)
        assertEquals("75 − 30 für die Nacht − 2 für das Defizit", 43, r.form)
        // ohne Markierung bleibt der Tag ohne Werte (fehlende Daten, nicht 0)
        assertNull(Scores.compute(a.copy(noSleep = emptyList()), t).sleep)
        // sehr gute Vorwoche: Obergrenze 50, sehr schlechte: Untergrenze 10
        assertEquals(50, Scores.compute(a.copy(days = days + (y to Day(y, sleepMin = 480.0, form = 95))), t).form)
        assertEquals(10, Scores.compute(a.copy(days = days + (y to Day(y, sleepMin = 100.0, form = 30))), t).form)
    }

    @Test fun spaetInsBettIstNichtDurchgemacht() {
        // bis 4 Uhr unterwegs, danach Ruhe: der Schlaf ist nur noch nicht übertragen
        val late = AppData(days = mapOf(y to Day(y, hourSteps = steps(0..4 to 200, 13..20 to 300))))
        assertFalse(y in Daily.detectNoSleep(late).noSleep)
        // die ganze Nacht und den Vormittag in Bewegung, kein Schlaf: durchgemacht
        val awake = AppData(days = mapOf(y to Day(y, hourSteps = steps(0..20 to 200))))
        assertTrue(y in Daily.detectNoSleep(awake).noSleep)
        // widersprochen („Doch geschlafen“): wird nicht wieder gesetzt
        assertFalse(y in Daily.detectNoSleep(awake.copy(noSleep = listOf("!$y"))).noSleep)
        // kommt der Schlaf später an, verschwindet die Markierung
        val arrived = awake.copy(days = mapOf(y to awake.day(y).copy(sleepMin = 300.0)), noSleep = listOf(y))
        assertFalse(y in Daily.detectNoSleep(arrived).noSleep)
        // nur der Ring: Pulswerte in drei Nachtstunden als „wach“ gekennzeichnet
        assertTrue(y in Daily.detectNoSleep(AppData(days = mapOf(y to Day(y, oAwakeNightH = 4)))).noSleep)
    }

    @Test fun krafttrainingBekommtZuschlag() {
        val start = LocalDate.now().atTime(10, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val a = AppData(days = mapOf(t to Day(t, trimp = 20.0)), workouts = listOf(Workout("k1", "Krafttraining", start, 60.0)))
        assertTrue(Situ.open(a).any { it.id == "kraft:k1" })
        assertEquals("ohne Antwort kein Zuschlag", 20.0, Situ.apply(a).day(t).trimpAll!!, 0.01)
        assertEquals("hart: 60 min × 1,4", 104.0, Situ.answer(a, "kraft:k1", "hart").day(t).trimpAll!!, 0.01)
        assertEquals("leicht: 60 min × 0,3", 38.0, Situ.answer(a, "kraft:k1", "leicht").day(t).trimpAll!!, 0.01)
        assertEquals("Pulswert bleibt unverändert", 20.0, Situ.answer(a, "kraft:k1", "hart").day(t).trimp!!, 0.01)
    }

    @Test fun fremdePersonAufDerWaage() {
        val days = (1L..5L).associate { n -> dateMinus(t, n).let { it to Day(it, weight = 80.0) } } + (t to Day(t, weight = 95.0))
        val a = AppData(days = days)
        assertTrue(Situ.open(a).any { it.id == "gewicht:$t" })
        assertEquals(95.0, Eff(a.settings, a).weight(a.day(t))!!, 0.01)
        val no = Situ.answer(a, "gewicht:$t", "nein")
        assertNull("fällt aus dem Verlauf", Eff(no.settings, no).weight(no.day(t)))
        val yes = Situ.answer(a, "gewicht:$t", "ja")
        assertEquals(95.0, Eff(yes.settings, yes).weight(yes.day(t))!!, 0.01)
        // kleine Schwankung: keine Frage
        assertFalse(Situ.open(a.copy(days = days + (t to Day(t, weight = 81.5)))).any { it.id.startsWith("gewicht") })
    }

    @Test fun krankeTageNichtInDenNormalwerten() {
        val days = (1L..10L).associate { n -> dateMinus(t, n).let { it to Day(it, restingHr = if (n <= 3) 70.0 else 55.0) } }
        val a = AppData(days = days)
        assertEquals(59.5, Scores.baseline(a, t) { it.restingHr }.average(), 0.01)
        val sick = a.copy(journal = (1L..3L).associate { dateMinus(t, it) to listOf("Krank") })
        assertEquals("ohne die drei kranken Tage", 55.0, Scores.baseline(sick, t) { it.restingHr }.average(), 0.01)
    }

    @Test fun ringZaehltNurSolangeWach() {
        // normale Nacht 23:30–7:00
        val n = mapOf(t to Day(t, bedH = 23.5, wakeH = 7.0))
        assertTrue(Situ.asleep(n, t, 3.5)); assertFalse(Situ.asleep(n, t, 7.5))
        assertTrue("Abend davor ab 23:30", Situ.asleep(n, y, 23.9)); assertFalse(Situ.asleep(n, y, 22.5))
        // nach dem Auftritt um 4 Uhr ins Bett (intern 28), auf um 11
        val g = mapOf(t to Day(t, bedH = 28.0, wakeH = 11.0))
        assertFalse("bis 4 Uhr wach", Situ.asleep(g, t, 2.5)); assertTrue(Situ.asleep(g, t, 6.5)); assertFalse(Situ.asleep(g, t, 11.5))
        assertFalse("am Vorabend wach", Situ.asleep(g, y, 23.5))
        // Nacht durchgemacht, Hauptschlaf 13–18 Uhr
        val dsl = mapOf(t to Day(t, bedH = 13.0, wakeH = 18.0))
        assertFalse(Situ.asleep(dsl, t, 3.5)); assertTrue(Situ.asleep(dsl, t, 15.5)); assertFalse(Situ.asleep(dsl, y, 20.5))
        // kein Schlaf bekannt: nie „schläft“
        assertFalse(Situ.asleep(emptyMap(), t, 3.5))
    }

    @Test fun fahrtStattSchritte() {
        val d = Day(y, hourSteps = steps(14..15 to 900, 9..9 to 400), ringHours = listOf(9, 14, 15))
        assertEquals(Triple(14, 15, 1800), Situ.ringBlock(d))
        val a = AppData(days = mapOf(y to d))
        val q = Situ.open(a).single { it.id.startsWith("fahrt:") }
        assertEquals("fahrt:$y:14-15", q.id)
        val b = Situ.answer(a, q.id, "fahrt")
        assertEquals(setOf("$y|14", "$y|15"), Situ.rideHours(b))
        assertTrue("zu Fuß: nichts wird gestrichen", Situ.rideHours(Situ.answer(a, q.id, "fuss")).isEmpty())
        assertFalse("abgeschaltet: keine Frage mehr", Situ.open(Situ.answer(a, q.id, "aus").copy(days = mapOf(t to d.copy(date = t)))).any { it.id.startsWith("fahrt") })
        // unter 1.000 Schritten keine Frage
        assertNull(Situ.ringBlock(Day(y, hourSteps = steps(14..14 to 600), ringHours = listOf(14))))
    }

    @Test fun radarBleibtNachAlkoholOderSauna() {
        val base = (1L..10L).associate { n -> dateMinus(t, n).let { it to Day(it, restingHr = 55.0, hrv = 60.0, resp = 14.0) } }
        val a = AppData(days = base + (t to Day(t, restingHr = 55.0, hrv = 60.0, resp = 14.0, tempDev = 0.45)))
        assertEquals("Temperatur +0,45 allein: Stufe 1", 1, Scores.monitor(a, t).level)
        val sauna = Scores.monitor(a.copy(journal = mapOf(y to listOf("Sauna"))), t)
        assertEquals("nach Sauna: Stufe bleibt", 1, sauna.level); assertEquals("Möglicher Grund: Sauna gestern", sauna.looksLike)
        val hot = a.copy(days = base + (t to Day(t, restingHr = 55.0, hrv = 60.0, resp = 14.0, tempDev = 0.7)))
        assertEquals(2, Scores.monitor(hot, t).level)
        assertEquals("nach Alkohol: Stufe bleibt", 2, Scores.monitor(hot.copy(journal = mapOf(y to listOf("Alkohol"))), t).level)
    }

    @Test fun aktivitaetOhneWidersprueche() {
        val zone = ZoneId.systemDefault()
        // vier Tage je 40 Minuten Gehen (vom Ring erkannt), keine Pulszonen der Uhr
        val w = (1L..4L).map { n -> Workout("oura-$n", "Gehen", LocalDate.now().minusDays(n).atTime(12, 0).atZone(zone).toInstant().toEpochMilli(), 40.0) }
        val days = (0L..6L).associate { n -> dateMinus(t, n).let { it to Day(it, steps = 8000, activeKcal = 400.0, hourSteps = steps(8..20 to 300)) } }
        val parts = Daily.activityScore(AppData(days = days, workouts = w), y)!!.second.associateBy { it.name }
        assertTrue("Umfang zählt die Trainings: " + parts["Trainingsumfang"]!!.value, parts["Trainingsumfang"]!!.value.startsWith("160 "))
        assertTrue(parts["Trainingshäufigkeit"]!!.value.startsWith("4 Tage"))
        assertEquals("jede Stunde bewegt", 100, parts["Regelmäßig bewegen"]!!.score)
        // sechs ruhige Stunden: 4 frei, 2 × 9 Punkte Abzug
        val calm = days + (y to days[y]!!.copy(hourSteps = steps(8..16 to 300), wakeH = 7.0))
        val p2 = Daily.activityScore(AppData(days = calm, workouts = w), y)!!.second.associateBy { it.name }
        assertEquals(p2["Aktiv bleiben"]!!.value, 82, p2["Aktiv bleiben"]!!.score)
    }

    @Test fun eingenicktIstNichtDieNacht() {
        // 23:30–0:20 auf dem Sofa eingenickt, um 1 Uhr noch wach
        val doze = AppData(days = mapOf(t to Day(t, sleepMin = 45.0, wakeH = 0.3, restingHr = 67.0), y to Day(y, energy = 70)))
        assertTrue(Situ.nightPending(doze, t, 1))
        assertFalse("ab Mittag gilt, was gemessen wurde", Situ.nightPending(doze, t, 12))
        // richtige Nacht, auch eine kurze, die erst am Morgen endet
        assertFalse(Situ.nightPending(AppData(days = mapOf(t to Day(t, sleepMin = 400.0, wakeH = 7.0))), t, 8))
        assertFalse(Situ.nightPending(AppData(days = mapOf(t to Day(t, sleepMin = 150.0, wakeH = 6.5))), t, 8))
        assertTrue("noch gar kein Schlaf: die Nacht steht aus", Situ.nightPending(AppData(days = mapOf(t to Day(t))), t, 1))
        if (java.time.LocalTime.now().hour < 12) {
            val r = Scores.compute(doze, t)
            assertNull(r.form); assertNull(r.sleep)
            assertTrue("Energie läuft vom Vorabend weiter: " + r.energy, r.energy!! in 40..70)
            assertEquals(0, Scores.monitor(doze, t).level)
        }
    }

    @Test fun energieLaeuftVomVortagWeiter() {
        // gleiche Nacht, gleicher Schlafwert – nur der Vorabend unterscheidet sich
        fun startOf(prev: Int?): Int {
            val days = mapOf(t to Day(t, sleepMin = 450.0, bedH = 23.5, wakeH = 7.0, sleepMid = 3.2, restingHr = 55.0, hrv = 60.0)) +
                (if (prev != null) mapOf(y to Day(y, energy = prev)) else emptyMap())
            return Scores.compute(AppData(days = days), t, raw = true).energyParts.first { it.name == "Start am Morgen" }.score
        }
        val low = startOf(10); val high = startOf(60); val none = startOf(null)
        assertTrue("leerer Vorabend → niedrigerer Start ($low < $high)", low < high)
        assertTrue("ohne Vortag wie bisher aus Tagesform und Schlaf ($none)", none in 50..100)
        // spät ins Bett kostet zusätzlich
        fun late(bed: Double) = Scores.compute(AppData(days = mapOf(y to Day(y, energy = 20),
            t to Day(t, sleepMin = 450.0, bedH = bed, wakeH = 11.0, sleepMid = 3.2, restingHr = 55.0, hrv = 60.0))), t, raw = true).energyParts.first { it.name == "Start am Morgen" }.score
        assertTrue("4 Uhr statt 23:30: ${late(28.0)} < ${late(23.5)}", late(28.0) < late(23.5))
    }

    @Test fun energieSpringtUmMitternachtNicht() {
        // 0:13 Uhr: der neue Tag hat schon Temperatur und Sauerstoff, aber keinen Schlaf, und dazu eine viel zu tiefe gespeicherte Energie
        val yd = Day(y, form = 80, sleepScore = 80, energy = 38, wakeH = 9.0)
        val td = Day(t, tempDev = 0.8, spo2 = 91.0, energy = 7, hourLoad = List(24) { if (it == 0) 0.5 else 0.0 }, hourStress = List(24) { if (it == 0) 3.0 else 0.0 })
        val a = AppData(days = mapOf(y to yd, t to td))
        assertEquals("nur der echte Verbrauch", 37, Situ.lateView(a, 0, 13).day(t).energy)
        assertTrue("nach drei Stunden rund 4 weniger", Situ.lateView(a, 3, 0).day(t).energy!! in 33..35)
        assertTrue("keine Tagesform ohne Nacht", Situ.nightPending(a, t, 0)); assertTrue(Situ.nightPending(a, t, 9)); assertFalse("ab Mittag gilt, was da ist", Situ.nightPending(a, t, 12))
        // viel getanzt nach Mitternacht kostet weiterhin mehr
        val hard = a.copy(days = a.days + (t to td.copy(hourLoad = List(24) { if (it < 2) 40.0 else 0.0 }))); assertTrue(Situ.lateView(hard, 2, 0).day(t).energy!! < 22)
        assertFalse(Situ.nightPending(a.copy(asked = mapOf("schlaf:$t" to "ringlos")), t, 9))
    }

    @Test fun tagLaeuftNachMitternachtWeiter() {
        val yd = Day(y, steps = 9000, activeKcal = 600.0, form = 75, sleepScore = 84, sleepMin = 430.0, stressMin = 40.0, energy = 35, wakeH = 7.0)
        val a = AppData(days = mapOf(y to yd, t to Day(t, steps = 400, activeKcal = 25.0, stressMin = 5.0, energy = 31, hrLast = 72.0)))
        val v = Situ.lateView(a, 1, 30).day(t)
        assertTrue(v.carry)
        assertEquals("Schritte laufen weiter", 9400L, v.steps); assertEquals(625.0, v.activeKcal!!, 0.01); assertEquals(45.0, v.stressMin!!, 0.01)
        assertEquals("Tagesform und Schlaf vom laufenden Tag", 75, v.form); assertEquals(84, v.sleepScore)
        assertEquals("Energie: 35 minus anderthalb wache Stunden", 33, v.energy); assertEquals(72.0, v.hrLast!!, 0.01)
        // gespeicherte Daten bleiben unberührt, ab 4 Uhr beginnt der neue Tag
        assertEquals(400L, a.day(t).steps); assertEquals(400L, Situ.lateView(a, 4).day(t).steps)
        // früh ins Bett und um 3 Uhr wieder auf: der neue Tag hat schon begonnen
        val slept = a.copy(days = a.days + (t to Day(t, steps = 50, sleepMin = 300.0, wakeH = 3.0)))
        assertFalse(Situ.lateView(slept, 3).day(t).carry)
        // nur eingenickt: Tag läuft weiter
        val doze = a.copy(days = a.days + (t to Day(t, steps = 50, sleepMin = 40.0, wakeH = 0.4)))
        assertTrue(Situ.lateView(doze, 1).day(t).carry)
        // zweimal angewendet ändert nichts
        assertEquals(9400L, Situ.lateView(Situ.lateView(a, 1), 1).day(t).steps)
    }

    @Test fun tagesformOhneTagschlafMitFragmentierungUndRadarDreiNaechte() {
        // Tagschlaf zählt im Schlafwert, aber nicht beim Gesamtschlaf der Tagesform
        val a = AppData(days = mapOf(t to Day(t, sleepMin = 418.0, napMin = 156.0)))
        val r = Scores.compute(a, t, raw = true)
        assertTrue(r.formParts.single { it.name == "Gesamtschlaf" }.value.startsWith("6:58"))
        assertTrue(r.sleepParts.single { it.name == "Gesamtschlaf" }.value.contains("Tagschlaf"))
        // Fragmentierung aus dem Hypnogramm: ruhige Nacht besser als unruhige
        val calm = "W" + "L".repeat(20) + "D".repeat(20) + "L".repeat(20) + "R".repeat(20) + "W"
        val busy = "W" + "LDLRLDLRLW".repeat(8) + "W"
        assertTrue(Scores.frag(Day(t, hyp = busy))!! > Scores.frag(Day(t, hyp = calm))!!)
        fun fs(h: String) = Scores.compute(AppData(days = mapOf(t to Day(t, sleepMin = 400.0, hyp = h))), t, raw = true).formParts.single { it.name == "Schlaffragmentierung" }.score
        assertTrue(fs(calm) > fs(busy))
        // drei Nächte in Folge +0,4 °C: starke Anzeichen; nur heute: leichte
        val base = (3L..12L).associate { n -> dateMinus(t, n).let { it to Day(it, restingHr = 55.0, hrv = 60.0, resp = 14.0) } }
        fun lvl(vararg temps: Double) = Scores.monitor(AppData(days = base + temps.withIndex().associate { (i, v) -> dateMinus(t, i.toLong()).let { it to Day(it, restingHr = 55.0, hrv = 60.0, resp = 14.0, tempDev = v) } }), t).level
        assertEquals(2, lvl(0.45, 0.42, 0.41))
        assertEquals(1, lvl(0.45, 0.1, 0.42))
    }
}
