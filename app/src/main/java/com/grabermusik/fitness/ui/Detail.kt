package com.grabermusik.fitness.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.grabermusik.fitness.*
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.roundToInt

/** Beschreibung einer Kennzahl für die Detailansicht. */
class MetricDef(
    val key: String, val unit: String, val dec: Int, val higherBetter: Boolean?, val color: @Composable () -> androidx.compose.ui.graphics.Color,
    val sum: Boolean = false, val explain: String, val route: String? = null,
    val value: (AppData, Day) -> Double?,
    val parts: (AppData, Day) -> List<Pair<String, String>> = { _, _ -> emptyList() },
)

private fun fmtV(m: MetricDef, v: Double) = when (m.unit) { "Std." -> hm(v * 60); else -> v.de(m.dec) } + if (m.unit.isNotEmpty() && m.unit != "Std.") " ${m.unit}" else if (m.unit == "Std.") " Std." else ""

fun metricDefs(): Map<String, MetricDef> {
    val list = listOf(
        MetricDef("Tagesform", "", 0, true, { LocalPal.current.accent }, explain = "Wie erholt dein Körper heute ist – aus HRV, Ruhepuls, Temperatur, Atmung und Schlaf, verglichen mit deinem Üblichen der letzten Wochen.", route = "form",
            value = { _, d -> d.form?.toDouble() }, parts = { a, d -> Scores.compute(a, d.date).formParts.map { it.name to "${it.value} · ${it.score}" } }),
        MetricDef("Schlafwert", "", 0, true, { LocalPal.current.blue }, explain = "Qualität deiner letzten Nacht aus Dauer, Effizienz, Ruhe, REM, Tiefschlaf, Einschlafzeit und Timing.", route = "schlaf",
            value = { _, d -> d.sleepScore?.toDouble() }, parts = { a, d -> Scores.compute(a, d.date).sleepParts.map { it.name to "${it.value} · ${it.score}" } }),
        MetricDef("Energie", "%", 0, true, { LocalPal.current.warn }, explain = "Startet morgens aus Tagesform und Schlaf und sinkt mit Aktivität und wacher Zeit.",
            value = { _, d -> d.energy?.toDouble() }, parts = { a, d -> Scores.compute(a, d.date).energyParts.map { it.name to it.value } }),
        MetricDef("Schlaf", "Std.", 1, true, { LocalPal.current.blue }, explain = "Geschlafene Zeit ohne Wachphasen.", route = "schlaf",
            value = { a, d -> Eff(a.settings, a).sleep(d)?.div(60) }, parts = { a, d ->
                val e = Eff(a.settings, a); val sl = e.sleep(d); val deep = e.deep(d); val rem = e.rem(d)
                listOfNotNull(d.bedH?.let { "Eingeschlafen" to Insights.clock(it) }, d.wakeH?.let { "Aufgewacht" to Insights.clock(it) },
                    deep?.let { "Tiefschlaf" to hm(it) + " Std." + (sl?.let { s -> " · ${(it / s * 100).roundToInt()} %" } ?: "") },
                    rem?.let { "REM-Schlaf" to hm(it) + " Std." + (sl?.let { s -> " · ${(it / s * 100).roundToInt()} %" } ?: "") },
                    if (sl != null && deep != null && rem != null) "Leichtschlaf" to hm(sl - deep - rem) + " Std." else null,
                    e.awake(d)?.let { "Wach" to "${it.roundToInt()} min" }, e.latency(d)?.let { "Einschlafzeit" to "${it.roundToInt()} min" },
                    d.wakeUps?.let { "Unterbrechungen" to "$it" }, Daily.napTotal(a, d.date).takeIf { it > 0 }?.let { "Nickerchen ${d.napText ?: d.oNapText ?: ""}".trim() to hm(it) + " Std." }, Daily.napTotal(a, d.date).takeIf { it > 0 }?.let { n -> sl?.let { "Gesamt mit Nickerchen" to hm(it + n) + " Std." } }, e.inBed(d)?.let { ib -> sl?.let { "Effizienz" to "${(it / ib * 100).roundToInt()} %" } })
            }),
        MetricDef("Ruhepuls", "bpm", 0, false, { LocalPal.current.warn }, explain = "Niedrigster Puls im Schlaf. Steigt bei Krankheit, Alkohol, Stress und spätem Training.",
            value = { a, d -> Eff(a.settings, a).rhr(d) }),
        MetricDef("HRV", "ms", 0, true, { LocalPal.current.accent }, explain = "Herzfrequenzvariabilität in der Nacht. Höher heißt: das Nervensystem ist erholt.",
            value = { a, d -> Eff(a.settings, a).hrv(d) }),
        MetricDef("Atmung", "pro min", 1, null, { LocalPal.current.blue }, explain = "Atemzüge pro Minute im Schlaf. Ein Anstieg kann auf Infekte hinweisen.",
            value = { a, d -> Eff(a.settings, a).resp(d) }),
        MetricDef("SpO2", "%", 0, true, { LocalPal.current.blue }, explain = "Sauerstoffsättigung im Blut während der Nacht, gemessen vom Ring. Üblich sind 95 bis 100 %.",
            value = { _, d -> d.spo2 ?: d.oSpo2 }),
        MetricDef("VO2max", "", 1, true, { LocalPal.current.accent }, explain = "Maximale Sauerstoffaufnahme, geschätzt von der Uhr. Ein Maß für deine Ausdauer.",
            value = { _, d -> d.vo2 ?: d.oVo2 }),
        MetricDef("Temperatur", "°C", 1, null, { LocalPal.current.warn }, explain = "Abweichung der Hauttemperatur von deiner Basis.",
            value = { _, d -> d.tempDev }),
        MetricDef("Schritte", "", 0, true, { LocalPal.current.accent }, sum = true, explain = "Alle Schritte des Tages.", route = "tagesziele",
            value = { _, d -> d.steps?.toDouble() }, parts = { a, d ->
                listOfNotNull(d.distanceM?.let { "Distanz" to "${(it / 1000).de(1)} km" }, d.floors?.let { "Etagen" to "${it.roundToInt()}" },
                    d.activeKcal?.let { "Aktive Kalorien" to "${it.roundToInt().de()} kcal" }, d.totalKcal?.let { "Kalorien gesamt" to "${it.roundToInt().de()} kcal" },
                    d.activeMin?.let { "Trainingsminuten" to "${it.roundToInt()} min" }, Daily.goal(a, "Schritte", d.date).let { "Ziel" to it.roundToInt().de() })
            }),
        MetricDef("Aktive Kalorien", "kcal", 0, true, { LocalPal.current.warn }, sum = true, explain = "Kalorien durch Bewegung, ohne Grundumsatz.", value = { _, d -> d.activeKcal }),
        MetricDef("Aktive Minuten", "min", 0, true, { LocalPal.current.accent }, sum = true, explain = "Minuten in Trainings.", value = { _, d -> d.activeMin }),
        MetricDef("Etagen", "", 0, true, { LocalPal.current.blue }, sum = true, explain = "Gestiegene Stockwerke.", value = { _, d -> d.floors }),
        MetricDef("Distanz", "km", 1, true, { LocalPal.current.blue }, sum = true, explain = "Zurückgelegte Strecke.", value = { _, d -> d.distanceM?.div(1000) }),
        MetricDef("Belastung", "", 1, null, { LocalPal.current.blue }, explain = "Herz-Kreislauf-Belastung des Tages von 0 bis 21 – aus der Zeit in den Pulszonen.", route = "belastung",
            value = { _, d -> Insights.strain(d.trimpAll) }, parts = { a, d ->
                val z = d.zoneMin; val tg = Insights.strainTarget(a, d.form, d.date)
                listOf("Ziel heute" to "${tg.low.roundToInt()}–${tg.high.roundToInt()}") +
                    (if (z.size == 5) z.mapIndexed { i, m -> "Zone ${i + 1}" to "${m.roundToInt()} min" }.filter { !it.second.startsWith("0 ") } else emptyList()) +
                    wsOn(a, d.date).map { it.sport to hm(it.durationMin) + " Std." }
            }),
        MetricDef("Stress", "min", 0, false, { LocalPal.current.warn }, explain = "Minuten mit erhöhtem Puls in Ruhe, ohne Bewegung und Training.", route = "stress",
            value = { _, d -> d.stressNet }, parts = { _, d -> listOfNotNull(d.recoveryMin?.let { "Erholung" to "${it.roundToInt()} min" }) }),
        MetricDef("Gewicht", "kg", 1, null, { LocalPal.current.blue }, explain = "Gewicht der Waage oder eigene Eingabe.", route = "koerper",
            value = { a, d -> Eff(a.settings, a).weight(d) }, parts = { a, d -> Body.on(a, d.date).filter { it.key != "Gewicht" }.map { (k, v) -> k to Body.fmt(Body.def(k), v) } }),
    )
    val body = Body.METRICS.filter { it.key != "Gewicht" }.map { m ->
        MetricDef(m.key, m.unit, m.dec, if (m.better == 0) null else m.better > 0, { LocalPal.current.blue }, explain = m.hint, route = "koerper", value = { a, d -> Body.on(a, d.date)[m.key] })
    }
    return (list + body).associateBy { it.key }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DetailSheet(key: String, d: AppData, nav: Nav, close: () -> Unit) {
    val p = LocalPal.current
    if (key in setOf("Tagesform", "Schlafwert", "Energie")) { ScoreSheet(key, d, nav, close); return }
    val m = remember { metricDefs()[key] } ?: run { close(); return }
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = close, sheetState = state, containerColor = p.bg) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            var range by remember { mutableStateOf(7L) }
            val today = d.day(today())
            val latestDay = (0L..30L).map { d.day(dateMinus(today(), it)) }.firstOrNull { m.value(d, it) != null }
            val v = latestDay?.let { m.value(d, it) }
            T(m.key, 15, FontWeight.Medium, p.muted)
            if (v == null) { Lbl("Noch keine Werte."); return@Column }
            Row(verticalAlignment = Alignment.Bottom) {
                T(fmtV(m, v), 48, FontWeight.Light, m.color())
                if (latestDay.date != today.date) Lbl("  " + fmtDate(latestDay.date), modifier = Modifier.padding(bottom = 8.dp))
            }
            val vals = { n: Long, off: Long -> (off until off + n).mapNotNull { m.value(d, d.day(dateMinus(today(), it))) } }
            val a7 = vals(7, 1).takeIf { it.size >= 2 }?.average()
            val a30 = vals(30, 1).takeIf { it.size >= 4 }?.average()
            val all = vals(90, 0)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOfNotNull(a7?.let { "Ø 7 Tage" to it }, a30?.let { "Ø 30 Tage" to it }).forEach { (l, x) ->
                    val dv = v - x
                    val good = m.higherBetter?.let { if (it) dv >= 0 else dv <= 0 }
                    CardBox(Modifier.weight(1f), pad = 12.dp) {
                        Lbl(l); T(fmtV(m, x), 16, FontWeight.SemiBold)
                        if (abs(dv) >= 0.05) Lbl("heute ${if (dv >= 0) "+" else "−"}${abs(dv).de(m.dec)}", when (good) { true -> p.accentText; false -> p.warn; null -> p.muted })
                    }
                }
            }
            Segmented(listOf("7 Tage", "30 Tage", "90 Tage"), "${range} Tage") { range = it.substringBefore(" ").toLong() }
            CardBox(pad = 14.dp) {
                val series = ((range - 1) downTo 0L).map { m.value(d, d.day(dateMinus(today(), it))) }
                val now0 = LocalDate.now()
                val labels = if (range == 7L) (6L downTo 0L).map { now0.minusDays(it).let { x -> if (it == 0L) "Heute" else x.dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.GERMANY).take(2) } }
                    else listOf(now0.minusDays(range - 1), now0.minusDays(range / 2), now0).map { "%d.%d.".format(it.dayOfMonth, it.monthValue) }
                if (m.sum && range == 7L) Bars(series, labels, m.color(), height = 130.dp)
                else TrendChart(series, labels, m.color(), fmt = { x -> if (m.unit == "Std.") hm(x * 60) else x.de(m.dec) })
                if (all.size >= 5) {
                    Spacer(Modifier.height(8.dp))
                    Row {
                        Lbl("Tief ${fmtV(m, all.min())}", modifier = Modifier.weight(1f)); Lbl("Hoch ${fmtV(m, all.max())}", modifier = Modifier.weight(1f))
                        Lbl("${all.size} Tage", modifier = Modifier.weight(1f))
                    }
                }
            }
            if (m.key == "Schritte" && latestDay.hourSteps.size == 24) CardBox(pad = 14.dp) {
                Lbl("Je Stunde · Linie = dein üblicher Tag"); Spacer(Modifier.height(6.dp)); DayCurve(latestDay.hourSteps, Rhythm.profileFor(d, latestDay.date))
            }
            val parts = m.parts(d, latestDay)
            if (parts.isNotEmpty()) CardBox(pad = 12.dp) {
                Lbl("Darin enthalten")
                parts.forEachIndexed { i, (k, x) -> Row2(k, x, i == parts.size - 1) }
            }
            insight(m, v, a30, all)?.let { CardBox(pad = 14.dp) { Lbl("Einordnung"); T(it, 14) } }
            Lbl(m.explain)
            m.route?.let { r -> OutlineButton("Mehr dazu") { close(); nav.go(r) } }
        }
    }
}

private fun insight(m: MetricDef, v: Double, a30: Double?, all: List<Double>): String? {
    if (a30 == null || all.size < 7) return null
    val sd = kotlin.math.sqrt(all.sumOf { (it - a30) * (it - a30) } / all.size).coerceAtLeast(1e-6)
    val z = (v - a30) / sd
    val dir = if (z > 0) "über" else "unter"
    val good = m.higherBetter?.let { if (it) z > 0 else z < 0 }
    return when {
        abs(z) < 0.5 -> "Im üblichen Bereich deiner letzten Wochen."
        abs(z) < 1.5 -> "Etwas $dir deinem Schnitt" + when (good) { true -> " – gut so."; false -> ". Kein Grund zur Sorge, aber beobachten."; null -> "." }
        else -> "Deutlich $dir deinem Schnitt" + when (good) { true -> " – einer deiner besten Werte."; false -> ". Achte heute auf Erholung."; null -> "." }
    } + if (m.higherBetter == true && v >= all.max() && all.size >= 14) " Bestwert der letzten 90 Tage." else ""
}

/** Öffnet die Detailansicht einer Kennzahl. */
val LocalOpen = staticCompositionLocalOf<(String) -> Unit> { {} }
