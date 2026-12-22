package com.grabermusik.fitness

import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Lernt die Gewichtung der eigenen Faktoren so, dass aus deinen Messwerten im Mittel Ouras Wert herauskommt.
 *
 * Wert = b + Σ beta_i · Faktor_i   (beta ≥ 0)
 *
 * - Die Faktoren (Ruhepuls, HRV-Balance, Temperatur, Schlafdauer …) rechnet die App selbst aus Ring und Uhr.
 * - Gelernt wird nur, wie stark jeder Faktor zählt und wo die Skala liegt – Ouras Tageswert wird nie übernommen.
 * - Übernommen wird die gelernte Rechnung nur, wenn sie auf den jüngsten Tagen (die beim Lernen nicht benutzt wurden)
 *   näher an Oura liegt als die bisherige Rechnung. Sonst bleibt alles, wie es ist.
 */
object Model {
    data class Row(val x: Map<String, Double>, val y: Double, val prior: Double)

    private fun rows(d: AppData, key: String): List<Row> = (0L..180L).mapNotNull { n ->
        val k = dateMinus(today(), n); val day = d.days[k] ?: return@mapNotNull null
        val y = (if (key == "form") day.ouraReadiness else day.ouraSleep)?.toDouble() ?: return@mapNotNull null
        val r = Scores.compute(d, k, raw = true)
        val parts = if (key == "form") r.formParts else r.sleepParts
        val prior = (if (key == "form") r.form else r.sleep)?.toDouble() ?: return@mapNotNull null
        if (parts.isEmpty()) null else Row(parts.associate { it.name to it.score.toDouble() }, y, prior)
    }.reversed()   // alt → neu

    /** Fehlende Faktoren an einem Tag: mit dem Schnitt der vorhandenen Faktoren füllen, damit die Rechnung stabil bleibt */
    private fun vec(x: Map<String, Double>, names: List<String>): DoubleArray {
        val mean = if (x.isEmpty()) 75.0 else x.values.average()
        return DoubleArray(names.size) { x[names[it]] ?: mean }
    }

    /** Ridge-Regression mit beta ≥ 0, zur eigenen Gewichtung hingezogen (wenig Daten → kaum Änderung) */
    private fun solve(rows: List<Row>, names: List<String>, prior: DoubleArray): Pair<DoubleArray, Double> {
        val X = rows.map { vec(it.x, names) }; val y = rows.map { it.y }
        var beta = prior.copyOf(); var b = 0.0
        val lambda = 40.0 / rows.size.coerceAtLeast(1)     // Zug zur bisherigen Gewichtung
        val lr = 2e-5
        repeat(6000) {
            val g = DoubleArray(names.size); var gb = 0.0
            X.forEachIndexed { i, xi -> val e = b + xi.indices.sumOf { j -> beta[j] * xi[j] } - y[i]; for (j in xi.indices) g[j] += e * xi[j]; gb += e }
            for (j in beta.indices) { beta[j] = (beta[j] - lr * (g[j] / X.size + lambda * 100 * (beta[j] - prior[j]))).coerceAtLeast(0.0) }
            b -= lr * 400 * (gb / X.size)
        }
        return beta to b
    }

    fun predict(m: ScoreModel, parts: List<Contrib>): Int? {
        if (parts.isEmpty()) return null
        val present = parts.filter { it.name in m.beta }
        if (present.isEmpty()) return null
        // fehlende Faktoren: Gewichte der vorhandenen hochrechnen
        val all = m.beta.values.sum().coerceAtLeast(1e-6); val have = present.sumOf { m.beta[it.name]!! }.coerceAtLeast(1e-6)
        val v = m.b + present.sumOf { m.beta[it.name]!! * it.score } * (all / have)
        return v.coerceIn(0.0, 100.0).roundToInt()
    }

    private fun mae(pred: List<Double>, y: List<Double>) = pred.indices.map { abs(pred[it] - y[it]) }.average()

    /** Einfache Gerade (bisherige Kalibrierung) als Vergleich */
    private fun line(train: List<Row>): (Double) -> Double {
        val mx = train.map { it.prior }.average(); val my = train.map { it.y }.average()
        val vx = train.sumOf { (it.prior - mx) * (it.prior - mx) }
        val s = (if (vx > 1e-6) train.sumOf { (it.prior - mx) * (it.y - my) } / vx else 1.0).coerceIn(0.5, 1.5)
        return { x -> my + s * (x - mx) }
    }

    fun fit(d: AppData, key: String): ScoreModel? {
        val rs = rows(d, key)
        if (rs.size < 21) return null
        // nur Faktoren, die an den meisten Tagen vorkommen
        val names = rs.flatMap { it.x.keys }.groupingBy { it }.eachCount().filter { it.value >= rs.size * 0.6 }.keys.sorted()
        if (names.isEmpty()) return null
        // Ausgangspunkt: die bisherige Gewichtung der App (Anteile, Summe 1)
        // Gewichte aus den letzten Tagen mit Werten – heute fehlt die Nacht beim ersten Abgleich oft noch, dann wären alle Gewichte gleich
        val ref = mutableMapOf<String, Double>()
        (0L..30L).forEach { n -> val k = dateMinus(today(), n); if (names.any { it !in ref } && k in d.days)
            Scores.compute(d, k, raw = true).let { if (key == "form") it.formParts else it.sleepParts }.forEach { p -> if (p.weight > 0) ref.putIfAbsent(p.name, p.weight.toDouble()) } }
        val tot = names.sumOf { ref[it] ?: 5.0 }
        val prior = DoubleArray(names.size) { (ref[names[it]] ?: 5.0) / tot }
        // Prüfen auf den jüngsten 25 % der Tage, die beim Lernen nicht benutzt werden
        val cut = (rs.size * 0.75).toInt()
        val train = rs.subList(0, cut); val test = rs.subList(cut, rs.size)
        val (bt, bb) = solve(train, names, prior)
        val tm = ScoreModel(names.indices.associate { names[it] to bt[it] }, bb, train.size, 0.0, 0.0, today())
        val newErr = mae(test.map { r -> predict(tm, r.x.map { (k, v) -> Contrib(k, 0, v.roundToInt(), "") })?.toDouble() ?: r.prior }, test.map { it.y })
        val ln = line(train)
        val oldErr = mae(test.map { ln(it.prior) }, test.map { it.y })
        // Neu übernehmen nur bei klarem Vorteil; eine schon übernommene Rechnung fällt erst weg, wenn sie schlechter ist –
        // sonst springen alle Werte an Tagen hin und her, an denen der Vorteil knapp ist
        if (newErr > oldErr - (if (key in d.settings.models) 0.0 else 0.5)) return null
        val (beta, b) = solve(rs, names, prior)     // mit allen Tagen neu lernen
        return ScoreModel(names.indices.associate { names[it] to beta[it] }, b, rs.size, oldErr, newErr, today())
    }

    /** Lernt Tagesform und Schlafwert neu (höchstens einmal am Tag) und rechnet bei Änderung alle Tage neu */
    fun update(d: AppData): AppData {
        if (d.settings.models.values.any { it.at == today() }) return d
        val m = d.settings.models.toMutableMap()
        listOf("form", "sleep").forEach { k -> fit(d, k)?.let { m[k] = it } ?: m.remove(k) }
        if (m == d.settings.models) return d
        return Scores.recomputeAll(d.copy(settings = d.settings.copy(models = m)))
    }

    /** Ouras Einzelfaktoren ↔ eigene Faktoren – für die Erklärung „warum weicht es ab?“ */
    val MAP = mapOf(
        "Ruhepuls nachts" to "r_resting_heart_rate", "HRV-Balance" to "r_hrv_balance", "Körpertemperatur" to "r_body_temperature",
        "Zeit im Erholungszustand" to "r_recovery_index", "Schlafbilanz" to "r_sleep_balance",
        "Gesamtschlaf" to "s_total_sleep", "Effizienz" to "s_efficiency", "Einschlafzeit" to "s_latency", "REM-Schlaf" to "s_rem_sleep",
        "Tiefschlaf" to "s_deep_sleep", "Ruhe" to "s_restfulness", "Unterbrechungen" to "s_restfulness", "Timing" to "s_timing")
}
