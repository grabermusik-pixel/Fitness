package com.grabermusik.fitness

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import java.util.Locale
import kotlin.math.roundToInt

private fun de1(v: Double) = String.format(Locale.GERMANY, "%.1f", v)
private fun de0(v: Double) = String.format(Locale.GERMANY, "%,d", v.roundToInt())
private fun hm(min: Double) = "${(min / 60).toInt()}:${"%02d".format((min % 60).toInt())}"

/** Eine Zeile: Bezeichnung links, Wert rechts. */
@Composable private fun Line(label: String, value: String) {
    val p = LocalW.current
    Row(Modifier.fillMaxWidth(0.8f).padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        WText(label, 13, color = p.muted, modifier = Modifier.weight(1f), align = androidx.compose.ui.text.style.TextAlign.Start, maxLines = 1)
        WText(value, 14, FontWeight.SemiBold, maxLines = 1)
    }
}

/** Großer Ring mit Zahl – Kopf jeder Detailseite. */
@Composable private fun Hero(title: String, value: String, unit: String, frac: Float?, color: Color, sub: String? = null) {
    val p = LocalW.current
    val a = animIn(frac ?: 0f, 100)
    Box(Modifier.fillMaxWidth().height(150.dp), contentAlignment = Alignment.Center) {
        if (frac != null) Canvas(Modifier.size(140.dp)) {
            val sw = 9.dp.toPx(); val o = sw / 2
            drawArc(p.line, 135f, 270f, false, Offset(o, o), Size(size.width - sw, size.height - sw), style = Stroke(sw, cap = StrokeCap.Round))
            if (a > 0.01f) drawArc(color, 135f, 270f * a.coerceAtMost(1f), false, Offset(o, o), Size(size.width - sw, size.height - sw), style = Stroke(sw, cap = StrokeCap.Round))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            WText(title, 12, FontWeight.SemiBold, color, maxLines = 1)
            WText(value, 34, FontWeight.Bold, maxLines = 1)
            if (unit.isNotEmpty()) WText(unit, 11, color = p.muted, maxLines = 1)
            if (sub != null) WText(sub, 11, FontWeight.SemiBold, p.muted, maxLines = 1)
        }
    }
}

/** Eigene Seite für einen Wert vom Zifferblatt. */
@Composable
fun InfoScreen(s: WatchState, key: String, go: (String) -> Unit) {
    val p = LocalW.current
    ScalingLazyColumn(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        when (key) {
            "schritte" -> {
                val left = s.stepsGoal - s.steps
                item { Hero("Schritte", de0(s.steps.toDouble()), "von ${de0(s.stepsGoal)}", (s.steps / s.stepsGoal).toFloat(), p.accent, if (left > 0) "noch ${de0(left)}" else "Ziel erreicht") }
                item { Line("Strecke", "${de1(s.distKm)} km") }
                item { Line("Etagen", s.floors.roundToInt().toString()) }
                item { Line("Kalorien", "${de0(s.kcal)} kcal") }
                item { Line("Aktive Minuten", "${s.activeMin.roundToInt()} min") }
                if (left > 0) item { WText("Etwa ${(left / 110).roundToInt()} Minuten Gehen bis zum Ziel.", 12, color = p.muted, modifier = Modifier.fillMaxWidth(0.8f).padding(top = 6.dp), maxLines = 3) }
            }
            "kalorien" -> {
                item { Hero("Kalorien", de0(s.kcal), "von ${de0(s.kcalGoal)} kcal aktiv", (s.kcal / s.kcalGoal).toFloat(), p.warn) }
                item { Line("Schritte", de0(s.steps.toDouble())) }
                item { Line("Aktive Minuten", "${s.activeMin.roundToInt()} min") }
            }
            "aktiv" -> {
                item { Hero("Aktive Minuten", "${s.activeMin.roundToInt()}", "von ${s.activeGoal.roundToInt()} min", (s.activeMin / s.activeGoal).toFloat(), p.blue) }
                item { Line("Belastung", s.strain?.let { de1(it) } ?: "–") }
                item { Line("Ziel heute", "${s.strainLow.roundToInt()}–${s.strainHigh.roundToInt()}") }
            }
            "strecke" -> {
                item { Hero("Strecke", de1(s.distKm), "von ${de1(s.distGoal)} km", (s.distKm / s.distGoal).toFloat(), p.blue2) }
                item { Line("Schritte", de0(s.steps.toDouble())) }
                item { Line("Etagen", s.floors.roundToInt().toString()) }
            }
            "form" -> {
                item { Hero("Tagesform", s.form?.toString() ?: "–", "", s.form?.let { it / 100f }, if ((s.form ?: 0) >= 70) p.accent else p.warn,
                    when { s.form == null -> null; s.form >= 85 -> "Optimal"; s.form >= 70 -> "Gut erholt"; s.form >= 55 -> "Halte Maß"; else -> "Schonen" }) }
                item { Line("Schlafwert", s.sleepScore?.toString() ?: "–") }
                item { Line("Energie", s.energy?.let { "$it %" } ?: "–") }
                item { Line("Ruhepuls", s.restingHr?.let { "${it.roundToInt()} bpm" } ?: "–") }
                item { Line("HRV", s.hrv?.let { "${it.roundToInt()} ms" } ?: "–") }
                s.coachTitle?.let { t -> item { WText(t, 12, FontWeight.SemiBold, p.accentText, Modifier.fillMaxWidth(0.8f).padding(top = 6.dp), maxLines = 3) } }
            }
            "energie" -> {
                item { Hero("Energie", s.energy?.let { "$it" } ?: "–", "Prozent", s.energy?.let { it / 100f }, p.warn) }
                item { Line("Tagesform", s.form?.toString() ?: "–") }
                item { Line("Belastung", s.strain?.let { de1(it) } ?: "–") }
                item { Line("Stress", s.stressMin?.let { "${it.roundToInt()} min" } ?: "–") }
                item { Line("Erholung", s.recMin?.let { "${it.roundToInt()} min" } ?: "–") }
                s.bedtime?.let { b -> item { Line("Ins Bett ab", b) } }
            }
            "schlaf" -> {
                item { Hero("Schlafwert", s.sleepScore?.toString() ?: "–", hm(s.sleepMin) + " Std.", s.sleepScore?.let { it / 100f }, p.blue) }
                item { Line("Schlafziel", hm(s.sleepGoal) + " Std.") }
                item { Line("Ruhepuls", s.restingHr?.let { "${it.roundToInt()} bpm" } ?: "–") }
                item { Line("HRV", s.hrv?.let { "${it.roundToInt()} ms" } ?: "–") }
                s.bedtime?.let { b -> item { Line("Heute ins Bett", b) } }
                item { WText("Gemessen vom Ring", 11, color = p.muted, modifier = Modifier.padding(top = 6.dp)) }
            }
            "ruhepuls", "hrv" -> {
                val rhr = key == "ruhepuls"
                item { Hero(if (rhr) "Ruhepuls" else "HRV", (if (rhr) s.restingHr else s.hrv)?.roundToInt()?.toString() ?: "–", if (rhr) "bpm" else "ms", null, p.warn) }
                item { Line(if (rhr) "HRV" else "Ruhepuls", (if (rhr) s.hrv?.let { "${it.roundToInt()} ms" } else s.restingHr?.let { "${it.roundToInt()} bpm" }) ?: "–") }
                item { Line("Tagesform", s.form?.toString() ?: "–") }
                item { WText("Nachts vom Ring gemessen. " + if (rhr) "Niedriger ist erholter." else "Höher ist erholter.", 11, color = p.muted, modifier = Modifier.fillMaxWidth(0.8f).padding(top = 6.dp), maxLines = 3) }
            }
            "belastung" -> {
                val st = s.strain
                item { Hero("Belastung", st?.let { de1(it) } ?: "–", "Ziel ${s.strainLow.roundToInt()}–${s.strainHigh.roundToInt()}", st?.let { (it / 21).toFloat() }, p.blue,
                    st?.let { when { it > s.strainHigh + 1 -> "genug für heute"; it >= s.strainLow -> "im Ziel"; else -> "da geht noch was" } }) }
                item { Line("Aktive Minuten", "${s.activeMin.roundToInt()} min") }
                item { Line("Tagesform", s.form?.toString() ?: "–") }
                item { CapButton("Training starten", p.accent, p.onAccent, Modifier.fillMaxWidth(0.7f).padding(top = 6.dp)) { go("sports") } }
            }
            "stress" -> {
                item { Hero("Stress", s.stressMin?.roundToInt()?.toString() ?: "–", "Minuten heute", s.stressMin?.let { (it / 180).toFloat() }, p.warn) }
                item { Line("Erholung", s.recMin?.let { "${it.roundToInt()} min" } ?: "–") }
                item { Line("Energie", s.energy?.let { "$it %" } ?: "–") }
                item { CapButton("Atemübung", p.accent, p.onAccent, Modifier.fillMaxWidth(0.7f).padding(top = 6.dp)) { go("atem") } }
            }
            "gewicht" -> {
                item { Hero("Gewicht", s.weight?.let { de1(it) } ?: "–", "kg", null, p.blue) }
                s.weightGoal?.let { g -> item { Line("Ziel", "${de1(g)} kg") } }
                if (s.weight != null && s.weightGoal != null) item { Line("Noch", "${de1(kotlin.math.abs(s.weight - s.weightGoal))} kg") }
                s.bioAge?.let { b -> item { Line("Biologisches Alter", de1(b)) } }
                item { WText("Von der Waage", 11, color = p.muted, modifier = Modifier.padding(top = 6.dp)) }
            }
            "plan" -> {
                item { WText("Dein Tag", 14, FontWeight.SemiBold, p.accentText) }
                s.plan.ifEmpty { listOf("Noch kein Tagesplan") }.forEach { l -> item { WText(l, 13, modifier = Modifier.fillMaxWidth(0.8f).padding(vertical = 3.dp), maxLines = 2) } }
                s.bedtime?.let { b -> item { Line("Ins Bett ab", b) } }
            }
            else -> item { WText("Keine Daten", 14) }
        }
    }
}
