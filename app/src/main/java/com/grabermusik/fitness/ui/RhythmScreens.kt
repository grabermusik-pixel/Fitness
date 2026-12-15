package com.grabermusik.fitness.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.grabermusik.fitness.*
import java.time.LocalTime
import kotlin.math.abs
import kotlin.math.roundToInt

/** Heute (Balken) gegen deinen üblichen Tag (Linie), kumuliert ist zu träge – hier je Stunde. */
@Composable
fun DayCurve(today: List<Int>, usual: DoubleArray?, modifier: Modifier = Modifier) {
    val p = LocalPal.current
    val nowH = LocalTime.now().hour
    Canvas(modifier.fillMaxWidth().height(110.dp)) {
        val mx = ((today.maxOrNull() ?: 0).toDouble()).coerceAtLeast(usual?.maxOrNull() ?: 0.0).coerceAtLeast(300.0)
        val bw = size.width / 24f
        today.forEachIndexed { i, v ->
            if (i > nowH) return@forEachIndexed
            val hgt = (v / mx * size.height * 0.92).toFloat()
            drawRoundRect(if (i == nowH) p.accent else p.accent.copy(alpha = 0.55f), Offset(i * bw + bw * 0.15f, size.height - hgt), Size(bw * 0.7f, hgt), CornerRadius(4f, 4f))
        }
        usual?.let { u ->
            val path = Path()
            u.forEachIndexed { i, v -> val x = i * bw + bw / 2; val y = (size.height - v / mx * size.height * 0.92).toFloat(); if (i == 0) path.moveTo(x, y) else path.lineTo(x, y) }
            drawPath(path, p.text.copy(alpha = 0.7f), style = Stroke(2.dp.toPx()))
        }
    }
    Row { listOf("0", "6", "12", "18", "24").forEach { Lbl(it, modifier = Modifier.weight(1f)) } }
}

@Composable
fun RhythmCard(d: AppData, nav: Nav, modifier: Modifier = Modifier) {
    val t = d.day(today())
    val usual = remember(d) { Rhythm.profileFor(d) } ?: return
    if (t.hourSteps.size != 24) return
    val exp = remember(d) { Rhythm.expectedNow(d) }
    val p = LocalPal.current
    CardBox(modifier, onClick = { nav.go("rhythmus") }, pad = 14.dp) {
        Lbl("Tagesrhythmus · heute gegen deinen üblichen ${java.time.LocalDate.now().dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.GERMANY)}")
        exp?.let { e -> val diff = (t.steps ?: 0) - e
            T(if (abs(diff) < 300) "Genau in deinem Rhythmus" else if (diff > 0) "${diff.roundToInt().de()} Schritte vor deinem üblichen Stand" else "${(-diff).roundToInt().de()} Schritte hinter deinem üblichen Stand", 15, FontWeight.SemiBold, if (diff >= -300) p.accentText else p.warn)
        }
        Spacer(Modifier.height(8.dp))
        DayCurve(t.hourSteps, usual)
    }
}

@Composable
fun RhythmScreen(d: AppData, nav: Nav) {
    val p = LocalPal.current
    val ins = remember(d) { Rhythm.insights(d) }
    val rows = remember(d) { (1..7).map { dw -> dw to Rhythm.profile(d, dow = dw) } }
    Page {
        BackRow("Gesundheit", nav.back)
        H1("Tagesrhythmus")
        RhythmCard(d, nav)
        if (rows.any { it.second != null }) CardBox(pad = 14.dp) {
            Lbl("Wann du dich bewegst · letzte 4 Wochen")
            Spacer(Modifier.height(8.dp))
            val mx = rows.mapNotNull { it.second?.maxOrNull() }.maxOrNull()?.coerceAtLeast(1.0) ?: 1.0
            rows.forEach { (dw, prof) ->
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Lbl(java.time.DayOfWeek.of(dw).getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.GERMANY).take(2), modifier = Modifier.width(28.dp))
                    Canvas(Modifier.weight(1f).height(22.dp)) {
                        val bw = size.width / 24f
                        for (h in 0 until 24) {
                            val v = prof?.get(h) ?: 0.0
                            drawRoundRect(if (prof == null) p.line else lerpC(p.line, p.accent, (v / mx).toFloat().coerceIn(0f, 1f)), Offset(h * bw + 1, 2f), Size(bw - 2, size.height - 4), CornerRadius(3f, 3f))
                        }
                    }
                }
            }
            Row { Spacer(Modifier.width(28.dp)); listOf("0", "6", "12", "18", "24").forEach { Lbl(it, modifier = Modifier.weight(1f)) } }
            Lbl("Je heller, desto mehr Schritte in dieser Stunde.")
        }
        ins.forEach { CardBox(pad = 14.dp) { Lbl(it.title); T(it.text, 14) } }
        if (ins.isEmpty()) Lbl("Nach etwa einer Woche mit der Uhr kennt die App deinen Rhythmus.")
        Lbl("Die App nutzt deinen Rhythmus für die Hinweise: Sie meldet sich nur in deiner wachen Zeit, erkennt deine typischen Sitzphasen und vergleicht deinen Stand mit deinem üblichen Tag statt mit einer festen Kurve. Neuere Tage zählen stärker, so passt sich das Modell an, wenn sich dein Alltag ändert.")
    }
}

private fun lerpC(a: Color, b: Color, t: Float) = androidx.compose.ui.graphics.lerp(a, b, t)
