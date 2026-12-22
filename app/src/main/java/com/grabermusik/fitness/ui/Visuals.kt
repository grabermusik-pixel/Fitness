package com.grabermusik.fitness.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.grabermusik.fitness.R
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

// ================= Schriften
val AppFont = FontFamily(
    Font(R.font.outfit_light, FontWeight.Light), Font(R.font.outfit_regular, FontWeight.Normal), Font(R.font.outfit_medium, FontWeight.Medium),
    Font(R.font.outfit_semibold, FontWeight.SemiBold), Font(R.font.outfit_bold, FontWeight.Bold),
)
val SerifFont = FontFamily(Font(R.font.playfair, FontWeight.Normal))

/** Überschrift wie ein Satz aus einem Magazin. */
@Composable fun Headline(text: String, size: Int = 28, align: TextAlign? = null, modifier: Modifier = Modifier, color: Color = LocalPal.current.text) =
    androidx.compose.material3.Text(text, modifier, color = color, fontSize = size.sp, fontFamily = SerifFont, lineHeight = (size * 1.18).sp, textAlign = align)

// ================= Bewertungsstufen
val Good = Color(0xFF6CCFAE)
val Okay = Color(0xFFE2C98A)
val Low = Color(0xFFE9967A)

fun statusOf(score: Int?): Pair<String, Color> = when {
    score == null -> "–" to Color.Gray
    score >= 85 -> "Optimal" to Good
    score >= 70 -> "Gut" to Good
    score >= 55 -> "Mittelmäßig" to Okay
    else -> "Luft nach oben" to Low
}

@Composable private fun animTo(v: Float, ms: Int = 900, label: String = "a"): Float {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    val a by animateFloatAsState(if (shown) v else 0f, tween(ms, easing = FastOutSlowInEasing), label = label)
    return a
}

// ================= Großer Bogen in Abschnitten (wie bei Oura): jeder Abschnitt ist eine Gruppe
data class GaugePart(val label: String, val icon: String, val score: Int?)

@Composable fun SegmentGauge(parts: List<GaugePart>, center: @Composable ColumnScope.() -> Unit, modifier: Modifier = Modifier, compact: Boolean = false) {
    val icon = if (compact) 24f else 36f; val inset = if (compact) 20f else 30f; val sw = if (compact) 8.dp else 11.dp
    val p = LocalPal.current
    val a = animTo(1f, 1100, "gauge")
    Box(modifier.fillMaxWidth().aspectRatio(1.55f), contentAlignment = Alignment.BottomCenter) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = sw.toPx()
            val r = min(size.width / 2f, size.height * 0.92f) - stroke
            val c = Offset(size.width / 2f, size.height * 0.95f)
            val total = 180f; val gap = 7f; val n = parts.size.coerceAtLeast(1)
            val seg = (total - gap * (n - 1)) / n
            parts.forEachIndexed { i, part ->
                val start = 180f + i * (seg + gap)
                val tl = Offset(c.x - r, c.y - r); val sz = Size(r * 2, r * 2)
                drawArc(p.line, start, seg, false, tl, sz, style = Stroke(stroke, cap = StrokeCap.Round))
                val f = ((part.score ?: 0) / 100f).coerceIn(0f, 1f) * a
                if (f > 0.01f) drawArc(Brush.sweepGradient(listOf(statusOf(part.score).second.copy(alpha = 0.55f), statusOf(part.score).second), c), start, seg * f, false, tl, sz, style = Stroke(stroke, cap = StrokeCap.Round))
            }
        }
        // Symbole über den Abschnitten
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val w = maxWidth; val h = maxHeight
            val n = parts.size.coerceAtLeast(1); val seg = (180f - 7f * (n - 1)) / n
            parts.forEachIndexed { i, part ->
                val mid = Math.toRadians((180.0 + i * (seg + 7f) + seg / 2))
                val r = min(w.value / 2f, h.value * 0.92f) - sw.value - inset
                val x = w.value / 2f + (r * cos(mid)).toFloat(); val y = h.value * 0.95f + (r * sin(mid)).toFloat()
                Box(Modifier.offset((x - icon / 2).dp, (y - icon / 2).dp).size(icon.dp).clip(CircleShape).background(p.line.copy(alpha = 0.9f)), contentAlignment = Alignment.Center) {
                    T(part.icon, if (compact) 11 else 15, color = p.text)
                }
            }
        }
        Column(Modifier.padding(bottom = 4.dp), horizontalAlignment = Alignment.CenterHorizontally, content = center)
    }
}

// ================= Bewertungszeile mit feinem Balken
@Composable fun ContribRow(name: String, value: String, score: Int, showBar: Boolean = true, onClick: (() -> Unit)? = null) {
    val p = LocalPal.current
    val (st, col) = statusOf(score)
    val a = animTo(score / 100f, 800, "cr")
    Column(Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(vertical = 10.dp)) {
        T(name, 13, color = p.muted)
        Row(verticalAlignment = Alignment.CenterVertically) {
            T(value, 16, FontWeight.Medium, modifier = Modifier.weight(1f), maxLines = 1)
            T(st, 15, FontWeight.Medium, col)
            if (onClick != null) T("  ›", 16, color = p.muted)
        }
        if (showBar) {
            Spacer(Modifier.height(8.dp))
            Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(p.line)) {
                Box(Modifier.fillMaxWidth(a).fillMaxHeight().clip(RoundedCornerShape(2.dp)).background(if (score >= 70) p.text.copy(alpha = 0.9f) else col))
            }
        }
    }
}

/** Aufklappbare Gruppe wie „Erholung · Gut“. */
@Composable fun GroupCard(title: String, icon: String, score: Int?, startOpen: Boolean = true, content: @Composable ColumnScope.() -> Unit) {
    val p = LocalPal.current
    var open by remember { mutableStateOf(startOpen) }
    val rot by animateFloatAsState(if (open) 180f else 0f, label = "rot")
    CardBox(pad = 0.dp) {
        Row(Modifier.fillMaxWidth().clickable { open = !open }.padding(horizontal = 18.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            T(icon, 20); Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                T(title.uppercase(), 12, FontWeight.SemiBold, p.muted, modifier = Modifier.padding(bottom = 2.dp))
                T(statusOf(score).first, 17, FontWeight.Medium, statusOf(score).second)
            }
            T("⌄", 22, color = p.muted, modifier = Modifier.graphicsLayerRotate(rot))
        }
        androidx.compose.animation.AnimatedVisibility(open) {
            Column(Modifier.padding(start = 18.dp, end = 18.dp, bottom = 10.dp), content = content)
        }
    }
}

private fun Modifier.graphicsLayerRotate(deg: Float) = this.then(Modifier.graphicsLayer(rotationZ = deg))

// ================= Verlaufskurve mit üblichem Bereich und Schnittlinie
@Composable fun TrendChart(values: List<Double?>, labels: List<String>, color: Color, modifier: Modifier = Modifier, height: Dp = 150.dp, fmt: (Double) -> String = { it.toInt().toString() }) {
    val p = LocalPal.current
    val pts = values.withIndex().filter { it.value != null }.map { it.index to it.value!! }
    if (pts.size < 2) { Lbl("Für eine Kurve braucht es mindestens zwei Tage."); return }
    val vs = pts.map { it.second }
    val mean = vs.average(); val sd = kotlin.math.sqrt(vs.sumOf { (it - mean) * (it - mean) } / vs.size)
    val lo = min(vs.min(), mean - sd); val hi = max(vs.max(), mean + sd)
    val pad = ((hi - lo) * 0.15).coerceAtLeast(1.0)
    val y0 = lo - pad; val y1 = hi + pad
    val a = animTo(1f, 1200, "trend")
    Column(modifier) {
        Row {
            val nn = (values.size - 1).coerceAtLeast(1)
            ScrubBox(values.mapIndexed { i, v -> if (v == null) null else i.toFloat() / nn }, { i -> dayOfSeries(i, values.size) + " · " + fmt(values[i] ?: 0.0) }, Modifier.weight(1f).height(height)) {
            Canvas(Modifier.fillMaxSize()) {
                val n = (values.size - 1).coerceAtLeast(1)
                fun x(i: Int) = size.width * i / n
                fun y(v: Double) = (size.height * (1 - (v - y0) / (y1 - y0))).toFloat()
                // üblicher Bereich (Schnitt ± Streuung)
                drawRect(color.copy(alpha = 0.08f), Offset(0f, y(mean + sd)), Size(size.width, y(mean - sd) - y(mean + sd)))
                drawLine(p.muted.copy(alpha = 0.7f), Offset(0f, y(mean)), Offset(size.width, y(mean)), 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)))
                val path = Path(); val fill = Path()
                pts.forEachIndexed { k, (i, v) ->
                    val px = x(i); val py = y(v)
                    if (k == 0) { path.moveTo(px, py); fill.moveTo(px, size.height); fill.lineTo(px, py) }
                    else {
                        val (pi, pv) = pts[k - 1]; val cx = (x(pi) + px) / 2
                        path.cubicTo(cx, y(pv), cx, py, px, py); fill.cubicTo(cx, y(pv), cx, py, px, py)
                    }
                }
                fill.lineTo(x(pts.last().first), size.height); fill.close()
                clipRect(right = size.width * a) {
                    drawPath(fill, Brush.verticalGradient(listOf(color.copy(alpha = 0.32f), color.copy(alpha = 0f))))
                    drawPath(path, color, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
                val (li, lv) = pts.last()
                drawCircle(color, 6.dp.toPx() * a, Offset(x(li), y(lv)))
                drawCircle(p.card, 3.dp.toPx() * a, Offset(x(li), y(lv)))
            }
            }
            Column(Modifier.height(height).padding(start = 6.dp), verticalArrangement = Arrangement.SpaceBetween) {
                Lbl(fmt(y1)); Lbl("Ø " + fmt(mean), p.text); Lbl(fmt(y0))
            }
        }
        if (labels.isNotEmpty()) Row(Modifier.fillMaxWidth().padding(top = 6.dp, end = 34.dp)) {
            labels.forEachIndexed { i, l -> T(l, 11, color = p.muted, modifier = Modifier.weight(1f), align = when (i) { 0 -> TextAlign.Start; labels.size - 1 -> TextAlign.End; else -> TextAlign.Center }, maxLines = 1) }
        }
    }
}

// ================= Schlafphasen
val StageColors = mapOf('W' to Color(0xFFEDE4D3), 'R' to Color(0xFF8DC2FF), 'L' to Color(0xFF4F86E0), 'D' to Color(0xFF2E4FA8))

/** Schlafphasen über die Nacht, vier Bahnen wie bei Oura. */
@Composable fun Hypnogram(hyp: String, startH: Double, modifier: Modifier = Modifier) {
    val p = LocalPal.current
    val lanes = listOf('W' to "Wach", 'R' to "REM", 'L' to "Leicht", 'D' to "Tief")
    val a = animTo(1f, 1300, "hyp")
    Column(modifier) {
        Row {
            Column(Modifier.height(132.dp).padding(end = 8.dp), verticalArrangement = Arrangement.SpaceAround) { lanes.forEach { Lbl(it.second) } }
            val stageName = mapOf('W' to "Wach", 'R' to "REM", 'L' to "Leichtschlaf", 'D' to "Tiefschlaf")
            ScrubBox(hyp.indices.map { (it + 0.5f) / hyp.length.coerceAtLeast(1) }, { i -> clockOf(startH + i * 5 / 60.0) + "–" + clockOf(startH + (i + 1) * 5 / 60.0) + " · " + (stageName[hyp[i]] ?: "") }, Modifier.weight(1f).height(132.dp)) {
            Canvas(Modifier.fillMaxSize()) {
                val n = hyp.length.coerceAtLeast(1); val laneH = size.height / 4f; val w = size.width / n
                lanes.forEachIndexed { li, _ -> drawLine(p.line, Offset(0f, laneH * li + laneH / 2), Offset(size.width, laneH * li + laneH / 2), 1.dp.toPx()) }
                var i = 0
                while (i < n) {
                    val c = hyp[i]; var j = i; while (j < n && hyp[j] == c) j++
                    val li = lanes.indexOfFirst { it.first == c }.coerceAtLeast(0)
                    if (i / n.toFloat() <= a) {
                        val top = laneH * li + laneH * 0.18f
                        drawRoundRect(StageColors[c] ?: p.muted, Offset(i * w, top), Size(max((j - i) * w, 2f), laneH * 0.64f), CornerRadius(4.dp.toPx()))
                    }
                    i = j
                }
            }
            }
        }
        val endH = startH + hyp.length * 5 / 60.0
        Row(Modifier.fillMaxWidth().padding(start = 52.dp, top = 6.dp)) {
            Lbl(clockOf(startH), modifier = Modifier.weight(1f)); Lbl(clockOf((startH + endH) / 2), modifier = Modifier.weight(1f), ); Lbl(clockOf(endH))
        }
    }
}

fun clockOf(h: Double): String { val x = ((h % 24) + 24) % 24; return "%d:%02d".format(x.toInt(), ((x % 1) * 60).toInt()) }

/** Anteile der Schlafphasen als ein Balken mit Legende. */
@Composable fun StageBar(deep: Double, rem: Double, light: Double, awake: Double) {
    val p = LocalPal.current
    val total = (deep + rem + light + awake).coerceAtLeast(1.0)
    val items = listOf(Triple("Tief", deep, 'D'), Triple("REM", rem, 'R'), Triple("Leicht", light, 'L'), Triple("Wach", awake, 'W')).filter { it.second > 0 }
    val a = animTo(1f, 900, "sb")
    Column {
        Row(Modifier.fillMaxWidth().height(14.dp).clip(RoundedCornerShape(7.dp)), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            items.forEach { (_, v, c) -> Box(Modifier.weight((v / total).toFloat().coerceAtLeast(0.01f)).fillMaxHeight().graphicsLayer(scaleX = a, transformOrigin = TransformOrigin(0f, 0.5f)).background(StageColors[c]!!)) }
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth()) {
            items.forEach { (l, v, c) ->
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(8.dp).clip(CircleShape).background(StageColors[c]!!)); Spacer(Modifier.width(6.dp)); Lbl(l) }
                    T(com.grabermusik.fitness.hm(v), 16, FontWeight.SemiBold); Lbl("${(v / total * 100).toInt()} %")
                }
            }
        }
    }
}

// ================= Puls der Nacht mit Tiefpunkt und Schnitt
@Composable fun NightHrChart(bins: List<Int>, startH: Double, color: Color, modifier: Modifier = Modifier) {
    val p = LocalPal.current
    val pts = bins.withIndex().filter { it.value > 0 }
    if (pts.size < 4) return
    val vs = pts.map { it.value }
    val mn = vs.min(); val mx = vs.max(); val avg = vs.average()
    val y0 = mn - 4.0; val y1 = mx + 4.0
    val a = animTo(1f, 1300, "nhr")
    Column(modifier) {
        Row(verticalAlignment = Alignment.Bottom) {
            T("$mn", 34, FontWeight.Light); T(" S/min tiefster Wert", 13, color = p.muted, modifier = Modifier.padding(bottom = 6.dp))
        }
        Lbl("Durchschnitt ${avg.toInt()} S/min")
        Spacer(Modifier.height(10.dp))
        Row {
            val bn = (bins.size - 1).coerceAtLeast(1)
            ScrubBox(bins.mapIndexed { i, v -> if (v > 0) i.toFloat() / bn else null }, { i -> clockOf(startH + i * 5 / 60.0) + " · ${bins[i]} S/min" }, Modifier.weight(1f).height(120.dp)) {
            Canvas(Modifier.fillMaxSize()) {
                val n = (bins.size - 1).coerceAtLeast(1)
                fun x(i: Int) = size.width * i / n
                fun y(v: Double) = (size.height * (1 - (v - y0) / (y1 - y0))).toFloat()
                drawLine(p.muted.copy(alpha = 0.6f), Offset(0f, y(avg)), Offset(size.width, y(avg)), 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)))
                val path = Path()
                pts.forEachIndexed { k, (i, v) -> if (k == 0) path.moveTo(x(i), y(v.toDouble())) else path.lineTo(x(i), y(v.toDouble())) }
                clipRect(right = size.width * a) { drawPath(path, color, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)) }
                val low = pts.minBy { it.value }
                drawCircle(color, 6.dp.toPx() * a, Offset(x(low.index), y(low.value.toDouble())))
                drawCircle(p.card, 3.dp.toPx() * a, Offset(x(low.index), y(low.value.toDouble())))
            }
            }
            Column(Modifier.height(120.dp).padding(start = 6.dp), verticalArrangement = Arrangement.SpaceBetween) { Lbl("${y1.toInt()}"); Lbl("${y0.toInt()}") }
        }
        val endH = startH + bins.size * 5 / 60.0
        Row(Modifier.fillMaxWidth().padding(top = 6.dp, end = 24.dp)) { Lbl(clockOf(startH), modifier = Modifier.weight(1f)); Lbl(clockOf(endH)) }
    }
}

// ================= Energie über den Tag als Fläche
@Composable fun EnergyArea(curve: List<Double?>, color: Color, modifier: Modifier = Modifier) {
    val p = LocalPal.current
    val pts = curve.withIndex().filter { it.value != null }.map { it.index to it.value!! }
    if (pts.size < 2) return
    val first = pts.first().first; val last = pts.last().first
    val a = animTo(1f, 1200, "ea")
    Column(modifier) {
        ScrubBox(curve.mapIndexed { h, v -> if (v == null) null else (h - 5) / 19f }, { h -> "$h:00 Uhr · ${(curve[h] ?: 0.0).toInt()} %" }, Modifier.fillMaxWidth().height(140.dp)) {
        Canvas(Modifier.fillMaxSize()) {
            fun x(h: Int) = size.width * (h - 5) / 19f
            fun y(v: Double) = (size.height * (1 - v / 100.0)).toFloat()
            listOf(25.0, 50.0, 75.0).forEach { g -> drawLine(p.line, Offset(0f, y(g)), Offset(size.width, y(g)), 1.dp.toPx()) }
            val path = Path(); val fill = Path()
            pts.forEachIndexed { k, (h, v) ->
                if (k == 0) { path.moveTo(x(h), y(v)); fill.moveTo(x(h), size.height); fill.lineTo(x(h), y(v)) }
                else { val (ph, pv) = pts[k - 1]; val cx = (x(ph) + x(h)) / 2; path.cubicTo(cx, y(pv), cx, y(v), x(h), y(v)); fill.cubicTo(cx, y(pv), cx, y(v), x(h), y(v)) }
            }
            fill.lineTo(x(last), size.height); fill.close()
            clipRect(left = x(first), right = x(first) + (x(last) - x(first)) * a) {
                drawPath(fill, Brush.verticalGradient(listOf(color.copy(alpha = 0.45f), color.copy(alpha = 0.02f))))
                drawPath(path, color, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
            }
            drawCircle(color, 6.dp.toPx() * a, Offset(x(last), y(pts.last().second)))
            drawCircle(p.card, 3.dp.toPx() * a, Offset(x(last), y(pts.last().second)))
        }
        }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp)) { listOf("6", "10", "14", "18", "22 Uhr").forEach { T(it, 11, color = p.muted, modifier = Modifier.weight(1f), maxLines = 1) } }
    }
}

/** Kleine Kennzahl-Kachel. */
@Composable fun StatTile(label: String, value: String, sub: String? = null, subColor: Color = LocalPal.current.muted, modifier: Modifier = Modifier) {
    CardBox(modifier, pad = 14.dp) {
        T(label.uppercase(), 11, FontWeight.SemiBold, LocalPal.current.muted); Spacer(Modifier.height(4.dp))
        T(value, 19, FontWeight.Medium); if (sub != null) Lbl(sub, subColor)
    }
}
