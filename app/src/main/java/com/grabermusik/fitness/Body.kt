package com.grabermusik.fitness

import java.time.LocalDate
import kotlin.math.abs

/** Körperzusammensetzung wie in der Fitdays-App, mit Normbereichen und abgeleiteten Werten. */
object Body {
    /** low/high = Normbereich (Männer; bei Frauen wird verschoben), better = welche Richtung besser ist (+1 höher, −1 niedriger, 0 im Bereich). */
    data class M(val key: String, val unit: String, val low: Double?, val high: Double?, val better: Int, val dec: Int = 1, val hint: String)

    val METRICS = listOf(
        M("Gewicht", "kg", null, null, 0, 1, "Wird mit deiner Größe zum BMI"),
        M("BMI", "", 18.5, 24.9, 0, 1, "18,5 bis 24,9 normal"),
        M("Körperfett", "%", 11.0, 21.0, -1, 1, "Anteil Fett am Gewicht"),
        M("Fettmasse", "kg", null, null, -1, 1, "Gewicht × Körperfett"),
        M("Fettfreie Masse", "kg", null, null, 1, 1, "Alles außer Fett"),
        M("Muskelmasse", "kg", null, null, 1, 1, "Inklusive Wasser in den Muskeln"),
        M("Muskelrate", "%", 70.0, 85.0, 1, 1, "Muskelmasse am Gewicht"),
        M("Skelettmuskulatur", "%", 49.0, 59.0, 1, 1, "Bewegungsmuskeln am Gewicht"),
        M("Knochenmasse", "kg", 2.9, 4.0, 1, 1, "Mineralgehalt der Knochen"),
        M("Eiweißmenge", "kg", null, null, 1, 1, "Protein im Körper"),
        M("Proteine", "%", 16.0, 20.0, 1, 1, "Proteinanteil am Gewicht"),
        M("Wassergehalt", "kg", null, null, 0, 1, "Körperwasser in kg"),
        M("Körperwasser", "%", 55.0, 65.0, 0, 1, "Wasseranteil am Gewicht"),
        M("Unterhautfett", "%", 8.6, 16.7, -1, 1, "Fett direkt unter der Haut"),
        M("Viszerales Fett", "", 1.0, 9.9, -1, 1, "Bauchfett um die Organe, unter 10 gut"),
        M("Grundumsatz", "kcal", null, null, 1, 0, "Energie in völliger Ruhe"),
        M("Stoffwechselalter", "Jahre", null, null, -1, 0, "Alter, zu dem dein Grundumsatz passt"),
        M("Idealgewicht", "kg", null, null, 0, 1, "Laut Waage für deine Größe"),
    )
    fun def(k: String) = METRICS.first { it.key == k }

    /** Normbereich passend zum Geschlecht. */
    fun range(m: M, s: Settings): Pair<Double?, Double?> {
        if (s.sex != "Weiblich") return m.low to m.high
        return when (m.key) {
            "Körperfett" -> 21.0 to 31.0
            "Muskelrate" -> 60.0 to 75.0
            "Skelettmuskulatur" -> 40.0 to 50.0
            "Körperwasser" -> 45.0 to 60.0
            "Unterhautfett" -> 18.5 to 26.7
            "Knochenmasse" -> 2.2 to 3.2
            else -> m.low to m.high
        }
    }

    /** 0 = im Bereich, 1 = leicht außerhalb, 2 = deutlich außerhalb. */
    fun status(m: M, v: Double, s: Settings): Int {
        val (lo, hi) = range(m, s)
        val span = if (lo != null && hi != null) hi - lo else (hi ?: lo ?: 1.0) * 0.2
        return when {
            hi != null && v > hi -> if (m.better > 0) 0 else if (v > hi + span * 0.4) 2 else 1
            lo != null && v < lo -> if (m.better < 0 && m.key != "Körperfett") 0 else if (v < lo - span * 0.4) 2 else 1
            else -> 0
        }
    }

    /** Alle Werte eines Tages: eigene Eingabe vor Health Connect, fehlende Werte werden berechnet. */
    fun on(data: AppData, date: String): Map<String, Double> {
        val day = data.day(date)
        val e = Eff(data.settings, data)
        val manual = data.measures.filter { it.date == date }.sortedBy { it.time }
        val out = linkedMapOf<String, Double>()
        // stand jemand anderes auf der Waage, gehören auch Muskel-, Wasser- und Fettwerte nicht dir
        if (date !in data.weightIgnore) day.comp.forEach { (k, v) -> out[k] = v }
        manual.forEach { m -> m.comp.forEach { (k, v) -> out[k] = v } }
        // Gewicht und Körperfett überall nach derselben Quellenwahl – sonst stehen auf einer Seite zwei verschiedene Gewichte
        val w = e.weight(day) ?: out["Gewicht"]
        w?.let { out["Gewicht"] = it }
        val bf = e.bodyFat(day) ?: out["Körperfett"]
        bf?.let { out["Körperfett"] = it }
        if (w != null) {
            val h = data.settings.heightCm
            if (h > 0) out["BMI"] = w / (h / 100.0 * h / 100.0)
            if (bf != null) {
                out.putIfAbsent("Fettmasse", w * bf / 100)
                out.putIfAbsent("Fettfreie Masse", w - w * bf / 100)
            }
            out["Muskelmasse"]?.let { out.putIfAbsent("Muskelrate", it / w * 100) }
            out["Wassergehalt"]?.let { out.putIfAbsent("Körperwasser", it / w * 100) }
            out["Körperwasser"]?.let { out.putIfAbsent("Wassergehalt", w * it / 100) }
            out["Eiweißmenge"]?.let { out.putIfAbsent("Proteine", it / w * 100) }
            out["Proteine"]?.let { out.putIfAbsent("Eiweißmenge", w * it / 100) }
            if ("Grundumsatz" !in out) out["Fettfreie Masse"]?.let { out["Grundumsatz"] = 370 + 21.6 * it }  // Katch-McArdle
        }
        return METRICS.mapNotNull { m -> out[m.key]?.let { m.key to it } }.toMap()
    }

    /** Letzter bekannter Wert je Kennzahl, mit Datum. */
    fun latest(data: AppData, back: Long = 120): Map<String, Pair<String, Double>> {
        val res = linkedMapOf<String, Pair<String, Double>>()
        for (n in 0L..back) {
            val k = dateMinus(today(), n)
            on(data, k).forEach { (m, v) -> res.putIfAbsent(m, k to v) }
            if (res.size == METRICS.size) break
        }
        return res
    }

    /** Wert ungefähr [days] Tage vor dem letzten Wert (für den Trend). */
    fun before(data: AppData, key: String, fromDate: String, days: Long): Double? {
        val base = LocalDate.parse(fromDate)
        for (n in days..days + 21) { on(data, base.minusDays(n).toString())[key]?.let { return it } }
        return null
    }

    /** Veränderung bis zur letzten Messung. good: günstig, ungünstig oder null = unverändert bzw. ohne Wertung */
    data class Trend(val delta: Double, val since: String, val days: Int, val good: Boolean?)
    /** Verglichen wird mit der Messung vor rund 4 Wochen; gibt es keine so alte, mit der ältesten davor. Fehlt nur bei einer einzigen Messung. */
    fun trends(data: AppData): Map<String, Trend> {
        val all = (0L..120L).map { dateMinus(today(), it) }.map { it to on(data, it) }.filter { it.second.isNotEmpty() }   // neueste zuerst
        val goal = data.goal?.takeIf { it.type == "Gewicht" }?.target
        val out = HashMap<String, Trend>()
        for (m in METRICS) {
            val (date, v) = all.firstNotNullOfOrNull { (k, x) -> x[m.key]?.let { k to it } } ?: continue
            val older = all.mapNotNull { (k, x) -> x[m.key]?.let { k to it } }.filter { it.first < date }; if (older.isEmpty()) continue
            val at = LocalDate.parse(date); fun age(k: String) = java.time.temporal.ChronoUnit.DAYS.between(LocalDate.parse(k), at).toInt()
            val (since, v0) = older.filter { age(it.first) in 21..42 }.minByOrNull { abs(age(it.first) - 28) } ?: older.filter { age(it.first) < 21 }.maxByOrNull { age(it.first) } ?: older.first()
            // Einzelne Messungen schwanken (Wasser, Tageszeit). Bei genug Abstand zählt darum der Schnitt der letzten Woche gegen den Schnitt um den Vergleichstag
            fun avg(from: Int, to: Int) = all.filter { age(it.first) in from..to }.mapNotNull { it.second[m.key] }.average()
            val far = age(since) >= 21; val n = if (far) avg(0, 6) else v; val o = if (far) avg(age(since) - 5, age(since) + 5) else v0
            val step = if (m.dec == 0) 1.0 else 0.1; val dv = Math.round((n - o) / step) * step
            // Abstand zum Ziel: null = keine Wertung möglich
            val (lo, hi) = range(m, data.settings)
            fun off(x: Double): Double? = when {
                m.key == "Gewicht" && goal != null -> abs(x - goal)
                m.key == "Gewicht" -> data.settings.heightCm.takeIf { it > 0 }?.let { h -> val q = h / 100.0 * h / 100.0; maxOf(18.5 * q - x, x - 24.9 * q, 0.0) }
                m.key == "BMI" && goal != null && data.settings.heightCm > 0 -> abs(x - goal / (data.settings.heightCm / 100.0 * data.settings.heightCm / 100.0))
                lo != null && x < lo -> lo - x
                m.better < 0 -> x - (if (lo != null && m.key != "Viszerales Fett") lo else 0.0)
                m.better > 0 -> -x
                lo != null && hi != null -> maxOf(x - hi, 0.0)
                else -> null }
            val a = off(o); val b = off(n)
            val good = if (abs(dv) < step / 2 || a == null || b == null) null
                else if (m.better > 0) n > o else if (abs(a - b) < 1e-6) null else b < a
            out[m.key] = Trend(if (abs(dv) < step / 2) 0.0 else dv, since, age(since), good)
        }
        return out
    }

    fun fmt(m: M, v: Double) = v.de(m.dec) + if (m.unit.isNotEmpty()) " ${m.unit}" else ""

    /** Rekomposition: wie sich Fett und fettfreie Masse über ~30 Tage verändert haben. */
    data class Recomp(val fat: Double, val lean: Double, val text: String, val since: String = "")
    fun recomp(data: AppData): Recomp? {
        // Dieselben Zahlen wie in der Liste darunter, damit beide nie Verschiedenes sagen. Unter zwei Wochen Abstand ist es meist nur Wasser.
        val t = trends(data); val f = t["Fettmasse"]?.takeIf { it.days >= 14 } ?: return null; val l = t["Fettfreie Masse"]?.takeIf { it.days >= 14 } ?: return null
        val df = f.delta; val dl = l.delta
        val text = when {
            df < -0.3 && dl > -0.2 -> "Ideal: Du verlierst Fett und hältst deine Muskeln."
            df < -0.3 && dl < -0.5 -> "Du nimmst ab, verlierst aber auch Muskeln. Mehr Krafttraining und Eiweiß."
            df < -0.3 -> "Du nimmst vor allem Fett ab, dazu etwas fettfreie Masse. Eiweiß und Krafttraining halten die Muskeln."
            df > 0.3 && dl > 0.3 -> "Du baust Masse auf – Muskeln und etwas Fett."
            df > 0.3 -> "Die Fettmasse steigt. Mehr Bewegung im Alltag hilft."
            abs(df) <= 0.3 && dl > 0.3 -> "Rekomposition: mehr Muskeln bei gleichem Fett."
            dl < -0.5 -> "Die fettfreie Masse sinkt, das Fett bleibt gleich. Krafttraining und Eiweiß helfen – oder es ist nur weniger Wasser."
            else -> "Stabil."
        }
        return Recomp(df, dl, text, f.since)
    }
}
