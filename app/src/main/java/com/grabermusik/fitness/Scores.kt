package com.grabermusik.fitness

import java.time.LocalDate
import java.time.LocalTime
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Wählt je Wert die Quelle, die du unter „Quellen“ festgelegt hast. */
class Eff(private val s: Settings, private val data: AppData? = null) {
    // Messfehler (0, negativ, unendlich) zählen nicht als Wert
    private fun pos(v: Double?) = v?.takeIf { it.isFinite() && it > 0 }
    private fun nn(v: Double?) = v?.takeIf { it.isFinite() && it >= 0 }
    private fun pick(metric: String, hc: Double?, oura: Double?): Double? =
        // Mit Direktverbindung zählen Ouras eigene Nachtwerte (wie in der Oura-App); Schlaf bleibt über alle Geräte gemittelt
        if (s.sources[metric] == OURA_API || (s.ouraAccess.isNotBlank() && metric in setOf("Ruhepuls", "HRV", "Atmung"))) oura ?: hc else hc ?: oura
    fun rhr(d: Day) = pick("Ruhepuls", pos(d.restingHr), pos(d.oRhr))?.takeIf { it in 25.0..140.0 }
    fun hrv(d: Day) = pick("HRV", pos(d.hrv), pos(d.oHrv))?.takeIf { it <= 400 }
    fun resp(d: Day) = pick("Atmung", pos(d.resp), pos(d.oResp))?.takeIf { it in 4.0..40.0 }
    // Durchgemachte Nacht: 0 Minuten Schlaf sind ein echter Wert, keine Datenlücke
    fun sleep(d: Day) = pick("Schlaf", nn(d.sleepMin), nn(d.oSleepMin)) ?: (if (data?.noSleep?.contains(d.date) == true) 0.0 else null)
    fun deep(d: Day) = pick("Schlaf", nn(d.deepMin), nn(d.oDeepMin))
    fun rem(d: Day) = pick("Schlaf", nn(d.remMin), nn(d.oRemMin))
    fun awake(d: Day) = pick("Schlaf", nn(d.awakeMin), nn(d.oAwakeMin))
    fun inBed(d: Day) = pick("Schlaf", nn(d.inBedMin), nn(d.oInBedMin))
    fun latency(d: Day) = pick("Schlaf", nn(d.latencyMin), nn(d.oLatencyMin))
    fun weight(d: Day): Double? {
        val m = data?.measures?.lastOrNull { it.date == d.date && it.weight != null }?.weight
        val w = d.weight?.takeIf { data?.weightIgnore?.contains(d.date) != true }   // jemand anderes auf der Waage
        return pos(if (s.sources["Gewicht"] == MANUAL) m ?: w else w ?: m)
    }
    fun bodyFat(d: Day): Double? {
        val m = data?.measures?.lastOrNull { it.date == d.date && it.bodyFat != null }?.bodyFat
        val bf = d.bodyFat?.takeIf { data?.weightIgnore?.contains(d.date) != true }
        return pos(if (s.sources["Körperfett"] == MANUAL) m ?: bf else bf ?: m)
    }
}

data class Contrib(val name: String, val weight: Int, val score: Int, val value: String)
data class ScoreResult(val form: Int?, val sleep: Int?, val energy: Int?, val formParts: List<Contrib>, val sleepParts: List<Contrib>, val energyParts: List<Contrib>)

private fun clamp(v: Double) = if (v.isNaN()) 50.0 else v.coerceIn(0.0, 100.0)
private fun List<Double>.mean() = if (isEmpty()) null else average()
private fun List<Double>.sd(): Double? { if (size < 4) return null; val m = average(); return sqrt(sumOf { (it - m) * (it - m) } / (size - 1)) }

object Scores {
    // Kranke Tage gehören nicht in deine Normalwerte – sonst wirkt nach einer Krankheit jeder normale Tag zu gut
    fun baseline(data: AppData, date: String, f: (Day) -> Double?): List<Double> =
        (1L..21L).filterNot { Situ.sickDay(data, dateMinus(date, it)) }.take(14).mapNotNull { data.days[dateMinus(date, it)]?.let(f) }
    /** Langzeit-Basis wie bei Oura (rund zwei bis drei Monate) */
    fun longBase(data: AppData, date: String, days: Long, f: (Day) -> Double?): Double? =
        (1L..days).filterNot { Situ.sickDay(data, dateMinus(date, it)) }.mapNotNull { data.days[dateMinus(date, it)]?.let(f) }.takeIf { it.size >= 10 }?.sorted()?.let { l -> l.subList(l.size / 10, l.size - l.size / 10).average() }
    /** HRV und Ruhepuls der letzten drei Nächte liegen beide unter der Langzeit-Basis (HRV ≥ 5 %, Ruhepuls ≥ 2 Schläge). */
    fun adaptation(data: AppData, date: String, e: Eff = Eff(data.settings, data)): Boolean {
        val days = (0L..2L).map { data.day(dateMinus(date, it)) }
        val hrv = days.mapNotNull { e.hrv(it) }.takeIf { it.size >= 2 }?.average() ?: return false
        val rhr = days.mapNotNull { e.rhr(it) }.takeIf { it.size >= 2 }?.average() ?: return false
        val hb = longBase(data, dateMinus(date, 2), 60) { e.hrv(it) } ?: return false
        val rb = longBase(data, dateMinus(date, 2), 60) { e.rhr(it) } ?: return false
        return hrv <= hb * 0.95 && rhr <= rb - 2
    }
    /** Gewichteter 14-Tage-Schnitt einschließlich heute – die letzten Tage zählen stärker */
    fun recent14(data: AppData, date: String, f: (Day) -> Double?): Double? {
        val xs = (0L..13L).mapNotNull { i -> data.days[dateMinus(date, i)]?.let(f)?.let { it to (14 - i).toDouble() } }
        return if (xs.size < 3) null else xs.sumOf { it.first * it.second } / xs.sumOf { it.second }
    }

    private fun weighted(parts: List<Contrib>): Int? {
        val w = parts.sumOf { it.weight }
        return if (w == 0) null else (parts.sumOf { it.score * it.weight }.toDouble() / w).roundToInt()
    }

    fun compute(data: AppData, date: String, raw: Boolean = false): ScoreResult {
        // Selbst-Kalibrierung: gelernte Korrektur, damit die Werte Ouras Skala treffen
        fun cal(key: String, v: Int?): Int? = if (raw || v == null) v else data.settings.calib[key]?.takeIf { it.size >= 2 }?.let { (it[0] + it[1] * v).roundToInt().coerceIn(0, 100) } ?: v
        val e = Eff(data.settings, data)
        val d = data.day(date)
        if (d.carry) {
            // Anzeige nach Mitternacht: Bausteine vom laufenden Tag (gestern), Energie vom aktuellen Stand
            val r = compute(Situ.stored(data), dateMinus(date, 1), raw); val diff = (r.energy ?: 0) - (d.energy ?: r.energy ?: 0)
            return r.copy(energy = d.energy ?: r.energy, energyParts = if (diff > 0) r.energyParts + Contrib("Seit Mitternacht wach", 0, diff, "−$diff") else r.energyParts)
        }
        if (Situ.nightPending(data, date)) {
            // Nach Mitternacht, die Nacht kommt erst noch: keine Werte aus einem kurzen Schlafstück. Die Energie läuft vom Vorabend weiter.
            val en0 = mutableListOf<Contrib>(); var energy0: Int? = null
            data.days[dateMinus(date, 1)]?.energy?.let { y ->
                val now = LocalTime.now(); var drain = 0.0
                for (h in 0..now.hour) { val fr = if (h == now.hour) now.minute / 60.0 else 1.0
                    drain += 1.3 * fr + d.hourLoad.getOrElse(h) { 0.0 } * 0.22 + d.hourStress.getOrElse(h) { 0.0 } * 0.08 - d.hourRec.getOrElse(h) { 0.0 } * 0.03 }
                energy0 = clamp(y - drain).roundToInt()
                en0 += Contrib("Stand gestern Abend", 0, y, "$y %")
                en0 += Contrib("Seit Mitternacht wach", 0, drain.roundToInt().coerceIn(0, 100), "−${drain.roundToInt()}")
            }
            return ScoreResult(null, null, energy0, emptyList(), emptyList(), en0)
        }
        val f = mutableListOf<Contrib>()
        e.rhr(d)?.let { v ->
            val b = longBase(data, date, 60) { e.rhr(it) } ?: baseline(data, date) { e.rhr(it) }.mean()
            val sc = if (b == null) clamp(100 - max(0.0, v - 55) * 2.5)
                     else clamp(100 - max(0.0, v - b - 1) * 8 - max(0.0, b - v - 10) * 4)
            f += Contrib("Ruhepuls nachts", 15, sc.roundToInt(), "${v.roundToInt()} bpm" + (b?.let { " · Basis ${it.roundToInt()}" } ?: ""))
        }
        e.hrv(d)?.let { v ->
            val b = longBase(data, date, 90) { e.hrv(it) } ?: baseline(data, date) { e.hrv(it) }.mean()
            val r14 = recent14(data, date) { e.hrv(it) }
            val ratio = if (b == null) null else ((r14 ?: v) / b) * 0.7 + (v / b) * 0.3
            // Wie bei Whoop: sinken HRV und Ruhepuls gemeinsam, ist das eher Anpassung (z. B. nach einem Trainingsblock) als Ermüdung
            val adapt = ratio != null && ratio < 0.97 && adaptation(data, date, e)
            val sc = if (ratio == null) 80.0 else clamp(60 + ((if (adapt) 0.97 - (0.97 - ratio) / 2 else ratio) - 0.85) / 0.3 * 40)
            f += Contrib("HRV-Balance", 15, sc.roundToInt(), "${v.roundToInt()} ms" + (b?.let { " · Basis ${it.roundToInt()}" } ?: "") + (if (adapt) " · Ruhepuls auch tief: eher Anpassung" else ""))
        }
        // Temperatur wie bei Oura: bis ±0,3 °C normal, darüber fällt der Wert schnell (0,5 → 60, 0,7 → 30)
        d.tempDev?.let { v -> f += Contrib("Körpertemperatur", 10, clamp(100 - max(0.0, abs(v) - 0.3) * (if (v > 0) 175.0 else 100.0)).roundToInt(), (if (v >= 0) "+" else "") + v.de(1) + " °C" + (d.tempSrc?.let { " · $it" } ?: "")) }
        // Zeit im Erholungszustand wie bei Oura: wie lange der Puls im Schlaf in seinem tiefen Erholungsbereich lag
        // (bis knapp über dem Nachtdurchschnitt, höchstens 4 Schläge über dem Tiefstwert). Ab 3 Std. optimal.
        d.nightHr.filter { it > 0 }.takeIf { it.size >= 24 }?.let { bins ->
            val low = bins.sorted().let { l -> l[l.size / 20] }          // robuster Tiefstwert
            val avg = bins.average()
            val lim = minOf(avg, low + 4.0)
            val min = bins.count { it <= lim } * 5.0                       // 5-Minuten-Abschnitte
            f += Contrib("Zeit im Erholungszustand", 7, clamp(if (min >= 180) 100.0 else 40 + (min - 60).coerceAtLeast(0.0) / 120 * 60).roundToInt(),
                "${hm(min)} Std.")
        }
        // Nächtliche Atmung: wie bei Oura über den Atemaussetzer-Index, sonst über die Sauerstoffsättigung
        if (d.bdi != null) d.bdi.let { b -> f += Contrib("Nächtliche Atmung", 4, clamp(if (b < 5) 100.0 else 100 - (b - 5) * 6).roundToInt(),
            when { b < 5 -> "Konstant"; b < 15 -> "Überwiegend konstant"; b < 30 -> "Schwankend"; else -> "Stark schwankend" }) }
        else (d.spo2 ?: d.oSpo2)?.takeIf { it in 70.0..100.0 }?.let { v -> f += Contrib("Nächtliche Atmung", 4, clamp(100 - max(0.0, 96 - v) * 12).roundToInt(), "SpO₂ ${v.roundToInt()} %") }
        val sl = e.sleep(d)
        // Tagschlaf: aus Health Connect, oder aus dem Puls erkannt und von dir bestätigt
        val nap = Daily.napTotal(data, date)
        val napNote = if (nap > 0) " inkl. ${hm(nap)} Tagschlaf" else ""
        // Tagesform bewertet die Nacht wie Oura: Tagschlaf zählt hier nicht mit (nur im Schlafwert und bei der Energie)
        sl?.let { v -> f += Contrib("Gesamtschlaf", 15, sleepTotalScore(v).roundToInt(), hm(v) + " Std. in der Nacht") }
        if (sl != null && e.deep(d) != null && e.rem(d) != null) {
            val r = (e.deep(d)!! + e.rem(d)!!) / max(1.0, sl)
            f += Contrib("Erholsamer Schlaf", 10, clamp(r / 0.45 * 100).roundToInt(), hm(e.deep(d)!! + e.rem(d)!!) + " Std. Tief + REM")
        }
        e.awake(d)?.let { v -> f += Contrib("Wachzeit", 8, clamp(100 - max(0.0, v - 30) * 0.9).roundToInt(), "${v.roundToInt()} min") }
        d.wakeUps?.let { v -> f += Contrib("Unterbrechungen", 5, restScore(v).roundToInt(), "$v in der Nacht") }
        // Schlaffragmentierung: wie oft die Schlafphase wechselt, je Stunde – gemessen an deinen eigenen Nächten
        frag(d)?.let { x ->
            val own = (1L..30L).mapNotNull { data.days[dateMinus(date, it)]?.let { o -> frag(o) } }
            val sc = if (own.size >= 7) { val m = own.sorted()[own.size / 2]; clamp(85 - (x - m) * 12) } else clamp(100 - max(0.0, x - 4) * 12)
            f += Contrib("Schlaffragmentierung", 5, sc.roundToInt(), String.format(java.util.Locale.GERMANY, "%.1f Wechsel je Std.", x))
        }
        e.resp(d)?.let { v ->
            val b = baseline(data, date) { e.resp(it) }.mean()
            f += Contrib("Atemfrequenz", 8, (if (b == null) 90.0 else clamp(100 - abs(v - b) * 25)).roundToInt(), v.de(1) + " pro min")
        }
        // Deutlich erhöhte Temperatur (Infekt, Belastung) deckelt die Tagesform – Oura senkt die Readiness dann ebenfalls kräftig
        val tempCap = d.tempDev?.takeIf { it > 0.3 && it < 5.0 }?.let { (100 - (it - 0.3) * 60).roundToInt().coerceIn(0, 100) }
        // Die Temperatur-Obergrenze gilt für beide Rechenwege – auch die gelernte Rechnung darf bei Fieber nicht „optimal“ melden
        val awakeAllNight = date in data.noSleep && d.sleepMin == null && d.oSleepMin == null
        val form0 = ((if (!raw) data.settings.models["form"]?.let { Model.predict(it, f) } else null) ?: cal("form", weighted(f)))
            ?.let { v -> if (tempCap != null) minOf(v, tempCap) else v }
        // Nacht durchgemacht: Ausgangspunkt ist die Tagesform von gestern (sonst dein Schnitt der letzten 14 Tage).
        // Davon gehen 30 Punkte für die fehlende Nacht ab und bis zu 20 weitere für Schlaf, der schon vorher fehlte (1 Punkt je 30 Min.).
        val form = if (awakeAllNight) {
            val y = dateMinus(date, 1)
            val before = data.days[y]?.form ?: (1L..14L).mapNotNull { data.days[dateMinus(date, it)]?.form }.takeIf { it.isNotEmpty() }?.average()?.roundToInt() ?: 70
            val debt = ((Daily.sleepDebt(data, y)?.second ?: 0.0) / 30).coerceAtMost(20.0)
            val cap = (before - 30 - debt).roundToInt().coerceIn(10, 50)
            f += Contrib("Nacht durchgemacht", 0, cap, "Gestern $before · −30 für die Nacht" + (if (debt >= 1) " · −${debt.roundToInt()} für Schlafdefizit" else ""))
            // Ohne Nacht gibt es keine Nachtwerte – die übrigen Bausteine (allein „Gesamtschlaf 0“) würden die Tagesform auf fast 0 drücken.
            // Darum gilt hier allein die Rechnung aus Vortag und Abzügen.
            cap
        } else form0

        val s = mutableListOf<Contrib>()
        sl?.let { v -> s += Contrib("Gesamtschlaf", 35, sleepTotalScore(v + nap).roundToInt(), hm(v + nap) + " Std." + napNote) }
        val ib = e.inBed(d)
        if (sl != null && ib != null && ib > 0) { val eff = sl / ib * 100; s += Contrib("Effizienz", 10, effScore(eff).roundToInt(), "${eff.roundToInt()} % der Bettzeit") }
        d.wakeUps?.let { v -> s += Contrib("Ruhe", 15, restScore(v).roundToInt(), "$v Unterbrechungen") }
        e.rem(d)?.let { v -> s += Contrib("REM-Schlaf", 10, clamp(v / 115 * 100).roundToInt(), hm(v) + " Std.") }
        e.deep(d)?.let { v -> s += Contrib("Tiefschlaf", 10, clamp(v / 90 * 100).roundToInt(), hm(v) + " Std.") }
        e.latency(d)?.let { v -> s += Contrib("Einschlafzeit", 10, (if (v < 5) 80.0 else clamp(100 - max(0.0, v - 15) * 3)).roundToInt(), "${v.roundToInt()} min") }
        d.sleepMid?.let { v ->
            val dist = max(0.0, abs(v - 2.5) - 1.5) * 1.6   // Schlafmitte zwischen 1 und 4 Uhr gilt als optimal
            val hh = ((v + 24) % 24); val t = "%02d:%02d".format(hh.toInt(), ((hh % 1) * 60).toInt())
            // Gemessen ist gemessen: auch auf Reise zählt das Timing. Deine Angabe erscheint nur als Erklärung.
            s += Contrib("Timing", 15, clamp(100 - dist * 16).roundToInt(), "Schlafmitte $t" + (Situ.note(data, date)?.let { " · $it" } ?: ""))
        }
        // Gelernte Rechnung (gleiche Gewichtung wie Oura, aus deinen Faktoren) – sonst die eigene mit Skalen-Angleichung
        val sleep = if (awakeAllNight) 0 else (if (!raw) data.settings.models["sleep"]?.let { Model.predict(it, s) } else null) ?: cal("sleep", weighted(s))
        // Wie Oura: Wert der Nacht allein, das Nickerchen kommt als Bonus dazu
        if (nap > 0 && sl != null && sleep != null) {
            // gleicher Rechenweg wie der Schlafwert selbst – sonst stimmt der ausgewiesene Bonus nicht
            val sNight = s.map { if (it.name == "Gesamtschlaf") it.copy(score = sleepTotalScore(sl).roundToInt()) else it }
            val night = (if (!raw) data.settings.models["sleep"]?.let { Model.predict(it, sNight) } else null) ?: cal("sleep", weighted(sNight))
            if (night != null) s += Contrib("Nickerchen ${d.napText ?: d.oNapText ?: ""}".trim(), 0, 100, "Nacht $night · +${(sleep - night).coerceAtLeast(0)}")
        }

        val en = mutableListOf<Contrib>()
        var energy: Int? = null
        if (awakeAllNight) {
            // Ohne Schlaf wurde nichts aufgeladen: das Energie-Konto von gestern läuft den ganzen Tag weiter
            // (auch rückblickend – sonst springt der Wert am nächsten Tag nach oben)
            val y = data.days[dateMinus(date, 1)]?.energy ?: 40
            val now = if (date == today()) LocalTime.now() else LocalTime.of(23, 59); var drain = 0.0
            for (h in 0..now.hour) { val fr = if (h == now.hour) now.minute / 60.0 else 1.0
                drain += 1.3 * fr + d.hourLoad.getOrElse(h) { 0.0 } * 0.22 + d.hourStress.getOrElse(h) { 0.0 } * 0.08 - d.hourRec.getOrElse(h) { 0.0 } * 0.03 }
            val napGain = (nap * 0.2).coerceAtMost(30.0)
            energy = clamp(y - drain + napGain).roundToInt()
            en += Contrib("Stand gestern Abend", 0, y, "$y %")
            en += Contrib("Durchgehend wach", 0, drain.roundToInt().coerceIn(0, 100), "−${drain.roundToInt()}")
            if (nap > 0) en += Contrib("Nickerchen", 0, napGain.roundToInt(), "+${napGain.roundToInt()}")
        } else if (form != null || sleep != null) {
            // Energie ist ein Konto, das weiterläuft: Stand vom Vorabend, minus die Zeit, die du nach Mitternacht noch wach warst,
            // plus das, was der Schlaf aufgeladen hat (rund 9 Punkte je Stunde bei sehr gutem Schlaf). Damit sich über Wochen
            // kein Fehler aufschaukelt, wird das zur Hälfte mit dem Wert aus Tagesform und Schlafwert verrechnet.
            val startScores = min(100.0, 0.6 * (form ?: sleep!!) + 0.4 * (sleep ?: form!!) + 5)
            val sleepH = (e.sleep(d) ?: 0.0) / 60
            val carried = data.days[dateMinus(date, 1)]?.energy?.takeIf { sleepH > 0 }?.let { prev ->
                val lateH = Situ.bed(d)?.let { if (it >= 24) it - 24 else 0.0 } ?: 0.0
                // wach nach Mitternacht: Belastung und Stress dieser Stunden zehren genauso wie am Tag
                val lateUse = (0 until lateH.toInt().coerceAtMost(24)).sumOf { h -> d.hourLoad.getOrElse(h) { 0.0 } * 0.22 + d.hourStress.getOrElse(h) { 0.0 } * 0.08 - d.hourRec.getOrElse(h) { 0.0 } * 0.03 }
                clamp(prev - 1.3 * lateH - lateUse + sleepH * 9 * ((sleep ?: form ?: 70) / 100.0)) }
            val start = if (carried != null) (startScores + carried) / 2 else startScores
            val act = (d.activeKcal ?: 0.0) / 30 + (d.activeMin ?: 0.0) * 0.15
            val wake = d.wakeH ?: 7.0
            val hours = if (date == today()) max(0.0, LocalTime.now().hour + LocalTime.now().minute / 60.0 - wake) else 16.0
            val time = hours * 1.8
            val napGain = (nap * 0.2).coerceAtMost(30.0)
            val ni = Daily.napInfo(data, date)
            val bank = Insights.energyBank(d, start, date == today(), ni.first, ni.second)
            if (bank != null) {
                // Energie-Konto aus dem Tagespuls: Belastung und Stress zehren, Erholung und Nickerchen laden
                energy = bank.now.roundToInt()
                en += Contrib("Start am Morgen", 0, start.roundToInt(), "${start.roundToInt()} %")
                en += Contrib("Belastung", 0, bank.load.roundToInt(), "−${bank.load.roundToInt()}")
                en += Contrib("Stress", 0, bank.stress.roundToInt(), "−${bank.stress.roundToInt()}")
                en += Contrib("Wachzeit", 0, bank.base.roundToInt(), "−${bank.base.roundToInt()}")
                if (bank.rec >= 0.5) en += Contrib("Erholung tagsüber", 0, bank.rec.roundToInt(), "+${bank.rec.roundToInt()}")
                if (bank.nap > 0) en += Contrib("Nickerchen", 0, bank.nap.coerceAtMost(100.0).roundToInt(), "+${bank.nap.roundToInt()}")
            } else {
            energy = clamp(start - act - time + napGain).roundToInt()
            en += Contrib("Start am Morgen", 0, start.roundToInt(), "${start.roundToInt()} %")
            en += Contrib("Aktivität", 0, act.roundToInt(), "−${act.roundToInt()}")
            en += Contrib("Wachzeit", 0, time.roundToInt(), "−${time.roundToInt()}")
            if (nap > 0) en += Contrib("Nickerchen", 0, napGain.coerceIn(0.0, 100.0).roundToInt(), "+${napGain.roundToInt()}")
            }
        } else if (d.hourLoad.size == 24 && (date != today() || LocalTime.now().hour >= 12 || data.asked["schlaf:$date"] == "ringlos")) {
            // Nacht ohne Messung (Ring nicht getragen): Startwert aus deinem Schnitt der letzten 14 Tage, damit das Konto nicht abreißt
            val fa = (1L..14L).mapNotNull { data.days[dateMinus(date, it)]?.form?.toDouble() }; val sa = (1L..14L).mapNotNull { data.days[dateMinus(date, it)]?.sleepScore?.toDouble() }
            if (fa.size >= 3 && sa.size >= 3) {
                val start = min(100.0, 0.6 * fa.average() + 0.4 * sa.average() + 5); val ni = Daily.napInfo(data, date)
                Insights.energyBank(d, start, date == today(), ni.first, ni.second)?.let { b ->
                    energy = b.now.roundToInt()
                    en += Contrib("Start am Morgen", 0, start.roundToInt(), "≈ ${start.roundToInt()} % (Nacht ohne Messung)")
                    en += Contrib("Belastung", 0, b.load.roundToInt(), "−${b.load.roundToInt()}")
                    en += Contrib("Stress", 0, b.stress.roundToInt(), "−${b.stress.roundToInt()}")
                    en += Contrib("Wachzeit", 0, b.base.roundToInt(), "−${b.base.roundToInt()}")
                    if (b.rec >= 0.5) en += Contrib("Erholung tagsüber", 0, b.rec.roundToInt(), "+${b.rec.roundToInt()}")
                    if (b.nap > 0) en += Contrib("Nickerchen", 0, b.nap.coerceAtMost(100.0).roundToInt(), "+${b.nap.roundToInt()}")
                }
            }
        } else if (date == today() && LocalTime.now().hour < 15) {
            // Noch nicht geschlafen (lange Nacht, Auftritt): das Energie-Konto von gestern läuft weiter, statt leer zu bleiben
            data.days[dateMinus(date, 1)]?.energy?.let { y ->
                val now = LocalTime.now(); var drain = 0.0
                for (h in 0..now.hour) { val fr = if (h == now.hour) now.minute / 60.0 else 1.0
                    drain += 1.3 * fr + d.hourLoad.getOrElse(h) { 0.0 } * 0.22 + d.hourStress.getOrElse(h) { 0.0 } * 0.08 - d.hourRec.getOrElse(h) { 0.0 } * 0.03 }
                energy = clamp(y - drain).roundToInt()
                en += Contrib("Stand gestern Abend", 0, y, "$y %")
                en += Contrib("Seit Mitternacht wach", 0, drain.roundToInt().coerceIn(0, 100), "−${drain.roundToInt()}")
            }
        }
        fun fit(l: List<Contrib>) = l.map { it.copy(score = it.score.coerceIn(0, 100)) }
        return ScoreResult(form, sleep, energy, fit(f), fit(s), fit(en))
    }

    // Kurven an Oura-Werten kalibriert (Oura veröffentlicht die genauen Formeln nicht)
    private fun sleepTotalScore(min: Double): Double {
        val h = min / 60
        val sc = when {
            h >= 8.25 -> 100.0
            h >= 7 -> 65 + 35 * (h - 7) / 1.25
            h >= 6 -> 45 + 20 * (h - 6)
            else -> 45 - 20 * (6 - h)
        }
        return clamp(sc - max(0.0, h - 9.5) * 15)
    }
    private fun effScore(eff: Double) = clamp(when { eff >= 95 -> 100.0; eff >= 85 -> 85 + 1.5 * (eff - 85); else -> 85 - 3 * (85 - eff) })
    private fun restScore(ups: Int) = clamp(100.0 - ups * 5.5)

    /** Phasenwechsel je Schlafstunde aus dem Hypnogramm (eine Stelle je 5 Min.), ohne Einschlafen und Aufwachen am Rand. */
    fun frag(d: Day): Double? {
        val h = d.hyp ?: return null; val a = h.indexOfFirst { it != 'W' }; val b = h.indexOfLast { it != 'W' }
        if (a < 0 || b - a < 24) return null
        val core = h.substring(a, b + 1); val changes = (1 until core.length).count { core[it] != core[it - 1] }
        return changes / (core.count { it != 'W' } * 5 / 60.0)
    }

    /** Nur die letzten Tage neu rechnen – ältere Werte ändern sich nicht mehr. */
    fun recomputeRecent(data: AppData, n: Long = 3): AppData {
        val days = data.days.toMutableMap()
        var cur = data
        ((n - 1) downTo 0L).map { dateMinus(today(), it) }.filter { it in data.days }.forEach { k ->
            val r = compute(cur, k)
            val old = days[k]!!
            if (old.form != r.form || old.sleepScore != r.sleep || old.energy != r.energy) { days[k] = old.copy(form = r.form, sleepScore = r.sleep, energy = r.energy); cur = cur.copy(days = days.toMap()) }
        }
        return cur
    }

    fun recomputeAll(data: AppData): AppData {
        val days = data.days.toMutableMap()
        var cur = data
        data.days.keys.sorted().forEach { k ->
            val r = compute(cur, k)
            days[k] = days[k]!!.copy(form = r.form, sleepScore = r.sleep, energy = r.energy)
            cur = cur.copy(days = days.toMap())
        }
        return cur
    }

    // ---------- Monitor
    data class Signal(val name: String, val value: String, val z: Double, val bad: Double)
    data class Monitor(val level: Int, val unusual: Boolean, val signals: List<Signal>, val looksLike: String?)

    @Volatile private var monCache: Triple<Any, String, Monitor>? = null
    @Volatile private var monJournal: Any? = null
    fun monitor(data: AppData, date: String): Monitor {
        // Nach Mitternacht läuft der Vortag weiter: sein Befund gilt, er zählt nicht als zusätzliche Nacht
        if (data.days[date]?.carry == true) return monitor(Situ.stored(data), dateMinus(date, 1))
        monCache?.let { (k, dt, m) -> if (k === data.days && monJournal === data.journal && dt == date) return m }
        return monitorCalc(data, date).also { monCache = Triple(data.days, date, it); monJournal = data.journal }
    }
    private fun monitorCalc(data: AppData, date: String): Monitor {
        val e = Eff(data.settings, data)
        // Steht die Nacht noch aus, gibt es keine Nachtwerte zu beurteilen – ein eingenickter Abend ist kein erhöhter Ruhepuls
        val d = data.day(date).let { if (Situ.nightPending(data, date)) Day(it.date) else it }
        val sig = mutableListOf<Signal>()
        fun z(name: String, v: Double?, f: (Day) -> Double?, badSign: Int, unit: String, minSd: Double) {
            if (v == null) return
            val b = Scores.baseline(data, date, f)
            val m = b.mean() ?: return
            val sd = max(b.sd() ?: minSd, minSd)
            val zz = (v - m) / sd
            val diff = v - m
            sig += Signal(name, "${v.de(if (unit == "°C" || unit == "pro min") 1 else 0)} $unit · ${if (diff >= 0) "+" else "−"}${abs(diff).de(if (unit == "°C" || unit == "pro min") 1 else 0)}", zz, zz * badSign)
        }
        z("Ruhepuls nachts", e.rhr(d), { e.rhr(it) }, 1, "bpm", 1.5)
        z("HRV", e.hrv(d), { e.hrv(it) }, -1, "ms", 4.0)
        d.tempDev?.let { sig += Signal("Körpertemperatur", (if (it >= 0) "+" else "−") + abs(it).de(1) + " °C", it / 0.2, it / 0.2) }
        z("Atemfrequenz", e.resp(d), { e.resp(it) }, 1, "pro min", 0.4)
        val bad = sig.count { it.bad > 1.5 }
        // Erhöhte Temperatur ist das deutlichste Einzelsignal: ab +0,4 °C leichte, ab +0,6 °C (oder +0,3 °C mit einem weiteren Signal) starke Anzeichen
        val t = d.tempDev ?: 0.0
        var tempLevel = when { t >= 0.6 || (t >= 0.3 && bad >= 2) -> 2; t >= 0.4 -> 1; else -> 0 }
        // Drei Nächte in Folge mindestens +0,4 °C: starke Anzeichen (wie Oura, das mehrere Tage zusammen betrachtet)
        if (t >= 0.4 && (1L..2L).all { (data.days[dateMinus(date, it)]?.tempDev ?: 0.0) >= 0.4 }) tempLevel = 2
        // Heute noch keine Temperatur (Oura hat noch nicht abgeglichen)? Dann gilt der gestrige Befund weiter – „weiterhin“ wie bei Oura
        // (auch die Regel „drei Nächte in Folge“ gilt dann für gestern)
        if (d.tempDev == null) data.days[dateMinus(date, 1)]?.tempDev?.let { y ->
            val three = y >= 0.4 && (2L..3L).all { (data.days[dateMinus(date, it)]?.tempDev ?: 0.0) >= 0.4 }
            tempLevel = maxOf(tempLevel, when { y >= 0.6 || three -> 2; y >= 0.4 -> 1; else -> 0 }) }
        // Alkohol oder Sauna am Vorabend ändern die Stufe nicht – erhöht ist erhöht. Sie stehen nur als möglicher Grund dabei.
        val yTags = data.journal[dateMinus(date, 1)].orEmpty()
        val reason = listOf("Alkohol", "Sauna").filter { it in yTags }.takeIf { it.isNotEmpty() }?.joinToString(" und ")?.let { "Möglicher Grund: $it gestern" }
        val level = maxOf(tempLevel, when { bad >= 3 -> 2; bad == 2 -> 1; else -> 0 })
        val formBase = baseline(data, date) { it.form?.toDouble() }.mean()
        val formDrop = if (formBase != null && d.form != null) formBase - d.form else 0.0
        val unusual = sig.any { abs(it.z) > 2.0 } || formDrop > 15 || level > 0
        return Monitor(level, unusual, sig, if (unusual) (reason ?: looksLike(data, sig)) else null)
    }

    /** Vergleicht das heutige Muster mit Tagen, die du schon erklärt hast. */
    private fun looksLike(data: AppData, now: List<Signal>): String? {
        val byTag = mutableMapOf<String, MutableList<List<Signal>>>()
        data.tags.forEach { t -> val m = monitor(data.copy(tags = emptyList()), t.date).signals; t.tags.forEach { byTag.getOrPut(it) { mutableListOf() } += m } }
        var best: Pair<String, Double>? = null
        byTag.filter { it.value.size >= 2 }.forEach { (tag, list) ->
            val dist = now.sumOf { s -> val avg = list.mapNotNull { l -> l.firstOrNull { it.name == s.name }?.z }.average().takeIf { !it.isNaN() } ?: 0.0; (s.z - avg) * (s.z - avg) }
            if (best == null || dist < best!!.second) best = tag to dist
        }
        return best?.takeIf { it.second < 4.0 }?.first
    }

    fun pendingQuestion(data: AppData): String? = (0L..3L).map { dateMinus(today(), it) }.firstOrNull { d ->
        data.days[d] != null && d !in data.dismissed && data.tags.none { it.date == d } && monitor(data, d).unusual &&
            // schon auf der Startseite beantwortet oder als krank/Beschwerde eingetragen: nicht ein zweites Mal fragen
            data.asked["grund:$d"].let { it == null || it == "skip" } && !Situ.has(data, d, "Krank") && data.symptoms[d].isNullOrEmpty()
    }

    data class Learned(val tag: String, val count: Int, val text: String)
    fun learned(data: AppData): List<Learned> {
        val e = Eff(data.settings, data)
        val by = mutableMapOf<String, MutableList<String>>()
        data.tags.forEach { t -> t.tags.forEach { by.getOrPut(it) { mutableListOf() } += t.date } }
        return by.map { (tag, dates) ->
            val rhr = dates.mapNotNull { d -> val v = e.rhr(data.day(d)); val b = baseline(data, d) { e.rhr(it) }.mean(); if (v != null && b != null) v - b else null }
            val form = dates.mapNotNull { d -> val v = data.day(d).form; val b = baseline(data, d) { it.form?.toDouble() }.mean(); if (v != null && b != null) v - b else null }
            val rec = dates.mapNotNull { d -> val b = baseline(data, d) { it.form?.toDouble() }.mean() ?: return@mapNotNull null
                (1L..7L).firstOrNull { n -> val f = data.days[LocalDate.parse(d).plusDays(n).toString()]?.form; f != null && f >= b - 5 } }
            val parts = mutableListOf<String>()
            rhr.mean()?.let { parts += "Ruhepuls ${if (it >= 0) "+" else "−"}${abs(it).de(0)} bpm" }
            form.mean()?.let { parts += "Tagesform ${if (it >= 0) "+" else "−"}${abs(it).de(0)}" }
            rec.map { it.toDouble() }.mean()?.let { parts += "erholt nach ${it.de(0)} ${if (it.roundToInt() == 1) "Tag" else "Tagen"}" }
            Learned(tag, dates.size, if (parts.isEmpty()) "Noch zu wenig Daten" else parts.joinToString(", "))
        }.sortedByDescending { it.count }
    }
}
