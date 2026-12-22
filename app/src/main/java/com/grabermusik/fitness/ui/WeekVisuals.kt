package com.grabermusik.fitness.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.grabermusik.fitness.*
import kotlin.math.abs
import kotlin.math.roundToInt

/** Farbe nach Wertung: besser grün, schlechter rot, sonst neutral – unabhängig von der Akzentfarbe. */
@Composable private fun verdictColor(v: Int): Color = when { v > 0 -> Good; v < 0 -> Low; else -> LocalPal.current.muted }

/** Kopf des Rückblicks: Überschrift und ein geteilter Balken besser / gleich / schlechter. */
@Composable fun WeekSummary(w: Review.Week) {
    val p = LocalPal.current
    CardBox(pad = 18.dp) {
        T(w.headline, 20, FontWeight.SemiBold)
        val total = (w.better + w.worse + w.same).coerceAtLeast(1)
        if (w.better + w.worse + w.same > 0) {
            Spacer(Modifier.height(14.dp))
            val anim = remember(w) { Animatable(0f) }
            LaunchedEffect(w) { anim.animateTo(1f, tween(700)) }
            Canvas(Modifier.fillMaxWidth().height(12.dp)) {
                val gap = 4.dp.toPx(); var x = 0f
                val parts = listOf(w.better to Good, w.same to p.line2, w.worse to Low).filter { it.first > 0 }
                val usable = size.width - gap * (parts.size - 1)
                parts.forEach { (n, c) ->
                    val wd = usable * n / total * anim.value
                    drawRoundRect(c, Offset(x, 0f), Size(wd, size.height), CornerRadius(size.height / 2)); x += wd + gap
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Legend(Good, "${w.better} besser"); Legend(p.line2, "${w.same} gleich"); Legend(Low, "${w.worse} schlechter")
            }
        }
    }
}

@Composable private fun Legend(c: Color, t: String) = Row(verticalAlignment = Alignment.CenterVertically) {
    Box(Modifier.size(8.dp).clip(RoundedCornerShape(4.dp)).background(c)); Spacer(Modifier.width(6.dp)); T(t, 13, color = LocalPal.current.muted)
}

/** Kacheln je Wert in zwei Spalten. */
@Composable fun WeekGrid(lines: List<Review.Line>) {
    lines.chunked(2).forEach { row ->
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.height(IntrinsicSize.Min)) {
            row.forEach { WeekTile(it, Modifier.weight(1f).fillMaxHeight()) }
            if (row.size == 1) Spacer(Modifier.weight(1f))
        }
    }
}

/** Eine Kachel: Wert, Veränderung als farbiges Kärtchen, 7 Tagesbalken und die Vorwoche als gestrichelte Linie. */
@Composable fun WeekTile(l: Review.Line, modifier: Modifier = Modifier) {
    val p = LocalPal.current
    val col = verdictColor(l.verdict)
    Column(modifier.clip(RoundedCornerShape(22.dp)).background(p.card).padding(14.dp)) {
        T(l.name, 13, color = p.muted)
        Spacer(Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            T(l.now, 24, FontWeight.SemiBold)
            if (l.unit.isNotEmpty()) { Spacer(Modifier.width(4.dp)); T(l.unit, 12, color = p.muted, modifier = Modifier.padding(bottom = 3.dp)) }
        }
        Spacer(Modifier.height(6.dp))
        val dl = l.delta
        val chip = when { dl == null -> "neu"; l.moved == 0 -> "→ gleich"; else -> (if (dl > 0) "↑ " else "↓ ") + abs(dl).de(l.dec) }
        Box(Modifier.clip(RoundedCornerShape(10.dp)).background(col.copy(alpha = 0.16f)).padding(horizontal = 8.dp, vertical = 3.dp)) {
            T(chip, 12, FontWeight.SemiBold, if (l.verdict == 0) p.text.copy(alpha = 0.75f) else col)
        }
        Spacer(Modifier.height(12.dp))
        WeekBars(l, Modifier.fillMaxWidth().height(54.dp))
        Spacer(Modifier.height(4.dp))
        Row(Modifier.fillMaxWidth()) { l.labels.forEach { T(it.take(1), 10, color = p.muted, modifier = Modifier.weight(1f), align = androidx.compose.ui.text.style.TextAlign.Center) } }
    }
}

@Composable private fun WeekBars(l: Review.Line, modifier: Modifier) {
    val p = LocalPal.current
    val anim = remember(l) { Animatable(0f) }
    LaunchedEffect(l) { anim.animateTo(1f, tween(650)) }
    // Bezug der gestrichelten Linie: Vorwoche als Tagesschnitt
    val ref = l.prev?.let { if (l.sum) it / 7 else it }
    val vals = l.daily.filterNotNull() + listOfNotNull(ref)
    val hi = (vals.maxOrNull() ?: 1.0).coerceAtLeast(1e-6)
    // Summenwerte (Belastung, Trainings) ab 0, Schnittwerte ab knapp unter dem kleinsten Wert – sonst sieht man bei Gewicht oder Puls keinen Unterschied
    val lo = if (l.sum) 0.0 else (vals.minOrNull() ?: 0.0).let { mn -> (mn - (hi - mn).coerceAtLeast(hi * 0.04) * 0.6).coerceAtLeast(0.0) }
    Canvas(modifier) {
        val n = l.daily.size.coerceAtLeast(1); val slot = size.width / n; val bw = slot * 0.56f
        fun y(v: Double) = size.height - ((v - lo) / (hi - lo).coerceAtLeast(1e-6)).toFloat().coerceIn(0.03f, 1f) * size.height
        l.daily.forEachIndexed { i, v ->
            val x = i * slot + (slot - bw) / 2
            if (v == null) { drawRoundRect(p.line, Offset(x, size.height - 3.dp.toPx()), Size(bw, 3.dp.toPx()), CornerRadius(2.dp.toPx())); return@forEachIndexed }
            val top = size.height - (size.height - y(v)) * anim.value
            drawRoundRect(p.accent.copy(alpha = if (i == n - 1) 1f else 0.55f), Offset(x, top), Size(bw, size.height - top), CornerRadius(bw / 2.6f))
        }
        ref?.let { r -> val yy = y(r)
            drawLine(p.text.copy(alpha = 0.55f), Offset(0f, yy), Offset(size.width, yy), 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))) }
    }
}

/** Wie oft du auf eine Art Hinweis reagierst – als Balken. */
@Composable fun RateBar(name: String, rate: Double, count: Int) {
    val p = LocalPal.current
    Column(Modifier.padding(vertical = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            T(name, 14, FontWeight.SemiBold, modifier = Modifier.weight(1f)); T("${(rate * 100).roundToInt()} % · $count×", 12, color = p.muted)
        }
        Spacer(Modifier.height(6.dp))
        Bar(rate.toFloat().coerceIn(0f, 1f), if (rate >= 0.5) Good else if (rate >= 0.25) Okay else Low, 6.dp)
    }
}
