package com.grabermusik.fitness.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.grabermusik.fitness.*
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

val StressPink = Color(0xFFE5739B)
val RestBlue = Color(0xFF6FB3E8)

@Composable private fun animateFloatAsStateCompat(): State<Float> {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    return androidx.compose.animation.core.animateFloatAsState(if (shown) 1f else 0f, androidx.compose.animation.core.tween(1100), label = "sd")
}

/** Letzte Tage: Stress, Stress nach Aktivität und Ruhe je Tag. */
@Composable fun StressDaysChart(d: AppData) {
    val p = LocalPal.current
    val days = (6L downTo 0L).map { LocalDate.now().minusDays(it) }
    val xs = days.map { d.day(it.toString()) }
    val mx = xs.maxOfOrNull { maxOf((it.stressNet ?: 0.0) + (it.stressAfterMin ?: 0.0), it.recoveryMin ?: 0.0) }?.coerceAtLeast(60.0) ?: 60.0
    val a by animateFloatAsStateCompat()
    Column {
        ScrubBox(days.indices.map { (it + 0.5f) / 7f }, { i -> val x = xs[i]; (if (days[i] == LocalDate.now()) "Heute" else days[i].dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.GERMANY).take(2) + " %d.%d.".format(days[i].dayOfMonth, days[i].monthValue)) +
            " · Stress ${(x.stressNet ?: 0.0).roundToInt()} · Ruhe ${(x.recoveryMin ?: 0.0).roundToInt()}" + ((x.stressAfterMin ?: 0.0).takeIf { it >= 1 }?.let { " · nach Aktivität ${it.roundToInt()}" } ?: "") + " Min." }, Modifier.fillMaxWidth().height(150.dp)) {
        Canvas(Modifier.fillMaxSize()) {
            val slot = size.width / 7f; val bw = slot * 0.16f
            listOf(0.33f, 0.66f, 1f).forEach { f -> drawLine(p.line, Offset(0f, size.height * (1 - f)), Offset(size.width, size.height * (1 - f)), 1.dp.toPx()) }
            xs.forEachIndexed { i, x ->
                val cx = slot * i + slot / 2
                val s = ((x.stressNet ?: 0.0) / mx).toFloat() * size.height * a; val af = ((x.stressAfterMin ?: 0.0) / mx).toFloat() * size.height * a; val r = ((x.recoveryMin ?: 0.0) / mx).toFloat() * size.height * a
                if (af > 1) {
                    val top = size.height - af
                    drawRoundRect(StressPink.copy(alpha = 0.35f), Offset(cx - bw * 1.1f, top), Size(bw, af), CornerRadius(bw / 2))
                    var yy = size.height; while (yy > top) { drawLine(StressPink, Offset(cx - bw * 1.1f, yy), Offset(cx - bw * 0.1f, maxOf(top, yy - bw)), 1.5f); yy -= bw * 0.8f }
                }
                if (s > 1) drawRoundRect(StressPink, Offset(cx - bw * 1.1f, size.height - af - s), Size(bw, s), CornerRadius(bw / 2))
                if (r > 1) drawRoundRect(RestBlue, Offset(cx + bw * 0.1f, size.height - r), Size(bw, r), CornerRadius(bw / 2))
            }
        }
        }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp)) { days.forEach { T(if (it == LocalDate.now()) "Heute" else it.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.GERMANY).take(2), 11, color = p.muted, modifier = Modifier.weight(1f), align = TextAlign.Center) } }
        Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            listOf("Stress" to StressPink, "nach Aktivität" to StressPink.copy(alpha = 0.45f), "Ruhe" to RestBlue).forEach { (l, c) ->
                Row(verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(width = 16.dp, height = 7.dp).clip(RoundedCornerShape(4.dp)).background(c)); Spacer(Modifier.width(6.dp)); Lbl(l) }
            }
        }
    }
}


// ================= Bausteine im Stil der übrigen App
private val Cream = Color(0xFFF3EEEA)

@Composable private fun Head(title: String, top: Color, onBack: () -> Unit) {
    val p = LocalPal.current
    Box(Modifier.fillMaxWidth().background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(top, p.bg))).padding(horizontal = 14.dp, vertical = 12.dp)) {
        T("←", 26, color = p.text, modifier = Modifier.align(Alignment.CenterStart).clip(CircleShape).clickable(onClick = onBack).padding(8.dp))
        T(title, 17, modifier = Modifier.align(Alignment.Center))
    }
}

@Composable private fun DayTabs(yesterday: Boolean, onChange: (Boolean) -> Unit) {
    val p = LocalPal.current
    Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
        listOf(true to "Gestern", false to "Heute").forEach { (y, l) ->
            Column(Modifier.weight(1f).clickable { onChange(y) }, horizontalAlignment = Alignment.CenterHorizontally) {
                T(l, 17, color = if (yesterday == y) p.text else p.muted); Spacer(Modifier.height(10.dp))
                Box(Modifier.width(100.dp).height(2.dp).background(if (yesterday == y) p.text else Color.Transparent))
            }
        }
    }
}

@Composable private fun Segment(options: List<String>, sel: Int, onSel: (Int) -> Unit) {
    val p = LocalPal.current
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(30.dp)).background(p.card).padding(4.dp)) {
        options.forEachIndexed { i, o ->
            Box(Modifier.weight(1f).clip(RoundedCornerShape(26.dp)).background(if (i == sel) Cream else Color.Transparent).clickable { onSel(i) }.padding(vertical = 14.dp), contentAlignment = Alignment.Center) {
                T(o, 16, color = if (i == sel) Color(0xFF1A1A1A) else p.text) }
        }
    }
}

@Composable private fun Tile(title: String, value: String, modifier: Modifier) {
    val p = LocalPal.current
    Column(modifier.clip(RoundedCornerShape(22.dp)).background(p.card).padding(horizontal = 18.dp, vertical = 18.dp)) {
        T(title.uppercase(), 13, FontWeight.SemiBold, p.text.copy(alpha = 0.7f)); Spacer(Modifier.height(6.dp)); T(value, 22)
    }
}

/** Stresskurve des Tages: Punkte je Viertelstunde, gestrichelt über Lücken, ab dem Aufstehen bis Mitternacht */
@Composable fun StressDayChart(curve: List<Int>, wakeH: Double?, modifier: Modifier = Modifier, afterQ: List<Int> = emptyList(), fine: List<Int> = emptyList()) {
    val afterC = androidx.compose.ui.graphics.Color(0xFF8CC7B8); val aq = afterQ.toSet()
    val p = LocalPal.current
    // Feine Kurve (5 Min., stufenlos 0–400), sonst die Viertelstunden-Stufen als Mitte ihrer Stufe
    val hasFine = fine.size == 288 && fine.any { it >= 0 }
    val res = if (hasFine) 12 else 4                       // Punkte je Stunde
    val vals: List<Int> = if (hasFine) fine else curve.map { if (it < 0) -1 else it * 100 + 50 }
    // Beginnt bei der ersten Messung im Wachzustand – warst du nach Mitternacht noch unterwegs, sind diese Stunden dabei,
    // sonst bei der Aufwachzeit. Die Schlafzeit dazwischen bleibt leer.
    val first = vals.indexOfFirst { it >= 0 }.takeIf { it >= 0 }?.let { it / res.toDouble() }
    val startH = listOfNotNull(wakeH, first).minOrNull()?.toInt()?.coerceIn(0, 20) ?: 7
    val q0 = startH * res; val n = 24 * res - q0
    val pts = vals.withIndex().filter { it.index >= q0 && it.value >= 0 }.map { it.index to it.value }
    fun isAfter(i: Int) = (i * 4 / res) in aq
    fun label(v: Int) = StressLogic.LEVELS[(v / 100).coerceIn(0, 3)]
    Column(modifier) {
        ScrubBox(vals.indices.map { i -> if (i >= q0 && vals[i] >= 0) 0.80f * (i - q0) / n else null },
            { i -> val m0 = i * 60 / res; val m1 = (i + 1) * 60 / res
                "%d:%02d–%d:%02d Uhr · %s".format(m0 / 60, m0 % 60, m1 / 60 % 24, m1 % 60, label(vals[i]) + if (isAfter(i)) " (nach Aktivität)" else "") }, Modifier.fillMaxWidth().height(260.dp)) {
            Canvas(Modifier.fillMaxSize()) {
                val lane = size.height / 4; val w = size.width * 0.80f
                (0..4).forEach { i -> drawLine(p.line2.copy(alpha = 0.5f), Offset(0f, lane * i), Offset(size.width, lane * i), 1.dp.toPx()) }
                fun x(i: Int) = w * (i - q0) / n
                fun y(v: Int) = size.height - (v / 400f) * size.height
                val maxGap = 2 * res; val dash = res / 2 + 1
                for (k in 1 until pts.size) {
                    val (i0, v0) = pts[k - 1]; val (i1, v1) = pts[k]
                    if (i1 - i0 > maxGap) continue          // über 2 Std. ohne Messung (Schlaf): nicht verbinden
                    val gap = i1 - i0 > dash
                    drawLine(Cream.copy(alpha = if (gap) 0.7f else 0.95f), Offset(x(i0), y(v0)), Offset(x(i1), y(v1)), 2.dp.toPx(), StrokeCap.Round,
                        if (gap) PathEffect.dashPathEffect(floatArrayOf(8f, 8f)) else null)
                }
                val r = if (hasFine) 2.6.dp.toPx() else 4.dp.toPx()
                pts.forEach { (i, v) -> drawCircle(if (isAfter(i)) afterC else Cream, if (isAfter(i)) r * 1.25f else r, Offset(x(i), y(v))) }
            }
            Column(Modifier.align(Alignment.CenterEnd).fillMaxHeight(), verticalArrangement = Arrangement.SpaceEvenly, horizontalAlignment = Alignment.End) {
                StressLogic.LEVELS.reversed().forEach { T(it, 15, color = p.text.copy(alpha = 0.8f)) }
            }
        }
        // Stundenpunkte wie bei Oura
        Canvas(Modifier.fillMaxWidth().height(14.dp)) {
            val w = size.width * 0.80f
            (startH + 1..24).forEach { h -> drawCircle(p.text.copy(alpha = 0.6f), 2.dp.toPx(), Offset(w * (h * res - q0) / n, size.height / 2)) }
        }
        Box(Modifier.fillMaxWidth().padding(top = 6.dp)) {
            T("%d:00".format(startH), 14, color = p.text.copy(alpha = 0.7f))
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val w = maxWidth * 0.80f
                listOf(12, 18).filter { it > startH }.forEach { h -> T("$h Uhr", 14, color = p.text.copy(alpha = 0.7f), modifier = Modifier.offset(w * ((h * res - q0).toFloat() / n) - 20.dp)) }
                T("00 Uhr", 14, color = p.text.copy(alpha = 0.7f), modifier = Modifier.offset(w - 24.dp))
            }
        }
    }
}

/** Langzeitverlauf mit Stufen rechts, Monatsachse und Hinweis am letzten Punkt (wie bei Oura) */
@Composable private fun LongChart(values: List<Int?>, dates: List<LocalDate>, cuts: List<Int>, levels: List<String>, line: Color, fill: Boolean, tip: String, back: List<Int?>? = null, backCuts: List<Int>? = null, pointLabel: (Int) -> String = { "" }) {
    val p = LocalPal.current
    val a by animateFloatAsStateCompat()
    val pts = values.withIndex().filter { it.value != null }.map { it.index to it.value!! }
    if (pts.size < 2) { T("Für den Verlauf braucht es ein paar Wochen Daten.", 14, color = p.muted); return }
    val lanes = levels.size
    // Wert → Höhe: jede Stufe bekommt eine gleich hohe Bahn
    fun frac(v: Int, c: List<Int>): Float { val edges = listOf(0) + c + listOf(100); val i = (edges.size - 2 downTo 0).first { v >= edges[it] }.coerceAtMost(edges.size - 2)
        return (i + (v - edges[i]).toFloat() / (edges[i + 1] - edges[i]).coerceAtLeast(1)) / (edges.size - 1) }
    val lastIdx = pts.last().first; val n = (values.size - 1).coerceAtLeast(1)
    // Antippen oder Wischen wählt einen Punkt; ohne Auswahl steht der Hinweis am letzten Punkt
    var sel by remember(values.size) { mutableStateOf<Int?>(null) }
    var bw by remember { mutableStateOf(1) }
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    fun nearest(px: Float): Int? { val f = px / bw.coerceAtLeast(1); return pts.minByOrNull { kotlin.math.abs(0.74f * it.first / n - f) }?.first }
    fun select(i: Int?) { if (i != null && i != sel) haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove); sel = i }
    val shown = sel ?: lastIdx
    Column {
        Box(Modifier.fillMaxWidth().height(300.dp).onSizeChanged { bw = it.width }
            .pointerInput(pts) { detectTapGestures(onTap = { o -> val i = nearest(o.x); sel = if (i == sel) null else i.also { select(it) } }) }
            .pointerInput(pts) { detectHorizontalDragGestures(onDragStart = { o -> select(nearest(o.x)) }) { ch, _ -> ch.consume(); select(nearest(ch.position.x)) } }) {
            Canvas(Modifier.fillMaxSize().padding(top = 60.dp)) {
                val w = size.width * 0.74f; val h = size.height
                (1 until lanes).forEach { i -> drawLine(p.line2.copy(alpha = 0.5f), Offset(0f, h * i / lanes), Offset(size.width, h * i / lanes), 1.dp.toPx()) }
                drawLine(p.line2.copy(alpha = 0.5f), Offset(0f, h), Offset(size.width, h), 1.dp.toPx())
                fun x(i: Int) = w * i / n
                fun path(ps: List<Pair<Int, Int>>, c: List<Int>): Path { val pa = Path()
                    ps.forEachIndexed { k, (i, v) -> val xx = x(i); val yy = h * (1 - frac(v, c) * a)
                        if (k == 0) pa.moveTo(xx, yy) else { val (pi, pv) = ps[k - 1]; val px = x(pi); val py = h * (1 - frac(pv, c) * a); val cx = (px + xx) / 2; pa.cubicTo(cx, py, cx, yy, xx, yy) } }
                    return pa }
                // Hintergrundfläche (z. B. kumulativer Stress hinter der Resilienz)
                back?.let { bv -> val bp = bv.withIndex().filter { it.value != null }.map { it.index to it.value!! }
                    if (bp.size >= 2) { val pa = path(bp, backCuts!!); pa.lineTo(x(bp.last().first), h); pa.lineTo(x(bp.first().first), h); pa.close(); drawPath(pa, Color.White.copy(alpha = 0.06f)) } }
                val pa = path(pts, cuts)
                if (fill) { val fp = path(pts, cuts); fp.lineTo(x(pts.last().first), h); fp.lineTo(x(pts.first().first), h); fp.close(); drawPath(fp, Color.Black.copy(alpha = 0.25f)) }
                drawPath(pa, line, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round))
                drawLine(Cream, Offset(x(shown), -20.dp.toPx()), Offset(x(shown), h), 1.5.dp.toPx())
                values.getOrNull(shown)?.let { v -> drawCircle(Cream, 5.dp.toPx(), Offset(x(shown), h * (1 - frac(v, cuts) * a))) }
            }
            // Stufen rechts
            Column(Modifier.align(Alignment.BottomEnd).height(240.dp), horizontalAlignment = Alignment.End) {
                val cur = pts.last().second; val curLane = (cuts.indexOfLast { cur >= it } + 1)
                levels.indices.reversed().forEach { i -> Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) { T(levels[i], 15, if (i == curLane) FontWeight.SemiBold else FontWeight.Normal, if (i == curLane) p.text else p.text.copy(alpha = 0.6f)) } }
            }
            // Hinweis am letzten Punkt
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val xLast = maxWidth * 0.74f * (shown.toFloat() / n)
                Box(Modifier.offset(x = (xLast - 100.dp).coerceIn(0.dp, maxWidth - 200.dp)).width(200.dp), contentAlignment = Alignment.Center) {
                    Box(Modifier.clip(RoundedCornerShape(20.dp)).background(Cream).padding(horizontal = 16.dp, vertical = 9.dp)) { T(sel?.let(pointLabel) ?: tip, 15, color = Color(0xFF1A1A1A), maxLines = 1) }
                }
            }
        }
        // Monatsachse
        BoxWithConstraints(Modifier.fillMaxWidth().height(28.dp).padding(top = 8.dp)) {
            val w = maxWidth * 0.74f
            dates.withIndex().filter { (i, dt) -> dt.dayOfMonth <= 7 && (i == 0 || dates[i - 1].month != dt.month) || (i == 0 && dt.dayOfMonth <= 20) }.forEach { (i, dt) ->
                T(dt.month.getDisplayName(TextStyle.SHORT, Locale.GERMANY).removeSuffix("."), 14, color = p.text.copy(alpha = 0.7f), modifier = Modifier.offset(w * (i.toFloat() / n)))
            }
        }
    }
}

// ================= Startseite: Stress tagsüber
@Composable fun StressHomeCard(d: AppData, nav: Nav) {
    val p = LocalPal.current
    val t = d.day(today())
    val now = remember(d) { StressLogic.now(d) }
    val v = remember(d) { StressLogic.verdict(d) }
    if (now == null && t.stressNet == null && v == null) return
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(p.card).clickable { nav.go("stress") }.padding(20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            GlyphIcon(Glyph.WAVES, p.text, 20.dp); Spacer(Modifier.width(10.dp)); T("Stress tagsüber", 16, modifier = Modifier.weight(1f))
            now?.let { (_, i) -> T("%d:%02d Uhr".format(i / 4, (i % 4) * 15), 13, color = p.muted) }
        }
        Spacer(Modifier.height(14.dp))
        T(now?.let { StressLogic.LEVELS[it.first] } ?: "–", 34, FontWeight.Light)
        now?.let { (l, _) -> Spacer(Modifier.height(12.dp)); Segs(4, l, if (l >= 2) StressPink else Color(0xFF8DA2F5), (l + 0.5f) / 4f) }
        Spacer(Modifier.height(14.dp))
        Row {
            Column(Modifier.weight(1f)) { T("Stress", 13, color = p.muted); T("${(t.stressNet ?: 0.0).roundToInt()} Min.", 18) }
            Column(Modifier.weight(1f)) { T("Ruhe", 13, color = p.muted); T("${(t.recoveryMin ?: 0.0).roundToInt()} Min.", 18) }
            v?.let { Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) { T(it.tag, 12, FontWeight.SemiBold, RestBlue); T(it.title, 13, color = p.muted) } }
        }
    }
}

// ================= Seite: Stress tagsüber
@Composable
fun StressScreen(d: AppData, nav: Nav) {
    val p = LocalPal.current
    var yesterday by remember { mutableStateOf(false) }
    val date = if (yesterday) dateMinus(today(), 1) else today()
    val t = d.day(date)
    androidx.compose.foundation.layout.Column(Modifier.fillMaxSize().androidx_scroll()) {
        Head("Stress tagsüber", Color(0xFF3A2C52), nav.back)
        Column(Modifier.padding(horizontal = 16.dp)) {
            DayTabs(yesterday) { yesterday = it }
            Spacer(Modifier.height(24.dp))
            if (t.stressCurve.size == 96 && t.stressCurve.any { it >= 0 }) StressDayChart(t.stressCurve, t.wakeH, afterQ = t.stressAfterQ, fine = t.stressFine)
            if (t.stressAfterQ.isNotEmpty()) T("● Grüne Punkte: Puls erhöht direkt nach Bewegung – zählt nicht als Alltagsstress", 13, color = androidx.compose.ui.graphics.Color(0xFF8CC7B8), modifier = Modifier.padding(top = 8.dp))
            else T("Für diesen Tag gibt es noch keinen Tagespuls. Trag die Uhr tagsüber, dann erscheint hier deine Kurve.", 15, color = p.muted, lh = 1.4f)
            Spacer(Modifier.height(18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Tile("Stress", "${(t.stressNet ?: 0.0).roundToInt()} Min.", Modifier.weight(1f))
                Tile("Ruhe", "${(t.recoveryMin ?: 0.0).roundToInt()} Min.", Modifier.weight(1f))
            }
            // Woher die Einstufung kommt: die Grenze in Zahlen, damit sie nachvollziehbar ist
            t.stressThr?.let { th -> Spacer(Modifier.height(10.dp))
                T("Stress ab ${th.roundToInt()} bpm im Sitzen" + (t.hrUsual?.let { u -> " · dein üblicher Puls im Sitzen ${u.roundToInt()} bpm" } ?: "") +
                    (t.hrDay?.let { h -> " · heute ${h.roundToInt()} bpm" } ?: ""), 12, color = p.muted, lh = 1.3f) }
            if ((t.stressAfterMin ?: 0.0) >= 1) { Spacer(Modifier.height(12.dp)); Tile("Erhöht nach Aktivität", "${t.stressAfterMin!!.roundToInt()} Min.", Modifier.fillMaxWidth()) }
            t.stressGigMin?.takeIf { it >= 1 }?.let { Spacer(Modifier.height(12.dp)); Tile("Auftritt – nicht als Stress gezählt", "${it.roundToInt()} Min.", Modifier.fillMaxWidth()) }
            remember(d.days) { Daily.longStress(d) }?.let { ls ->
                val col = listOf(Color(0xFF8CC7B8), Color(0xFFE8C36A), Color(0xFFE58A6B))[ls.level]
                Spacer(Modifier.height(16.dp))
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(p.card).padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) { T("Langzeit-Stress · 4 Wochen", 13, FontWeight.SemiBold, p.muted, Modifier.weight(1f)); T(ls.label, 16, FontWeight.SemiBold, col) }
                    Spacer(Modifier.height(6.dp)); T(ls.text, 14, lh = 1.35f)
                    Spacer(Modifier.height(10.dp))
                    ls.parts.forEach { (a, b) -> Row(Modifier.padding(vertical = 3.dp)) { T(a, 13, color = p.muted, modifier = Modifier.weight(1f)); T(b, 13) } }
                    Spacer(Modifier.height(6.dp)); T("Wird jeden Montag neu berechnet.", 12, color = p.muted)
                }
            }
            Spacer(Modifier.height(16.dp))
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(Cream).clickable { nav.go("atem:" + if ((StressLogic.now(d)?.first ?: 0) >= 2) "Entspannen" else "Fokus") }.padding(vertical = 16.dp), contentAlignment = Alignment.Center) {
                T("Atemübung starten", 16, FontWeight.SemiBold, Color(0xFF1A1A1A)) }
            Spacer(Modifier.height(24.dp))
            T("Letzte Tage", 20); Spacer(Modifier.height(12.dp))
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(p.card).padding(18.dp)) { StressDaysChart(d) }
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(p.card).clickable { nav.go("stressbew") }.padding(horizontal = 20.dp, vertical = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { T("Stressbewältigung", 17); T("Kumulativer Stress und Resilienz", 13, color = p.muted) }
                T("›", 24, color = p.muted)
            }
            Spacer(Modifier.height(40.dp))
        }
    }
}

// ================= Seite: Stressbewältigung (kumulativer Stress und Resilienz)
@Composable
fun StressCopingScreen(d: AppData, nav: Nav) {
    val p = LocalPal.current
    var tab by remember { mutableStateOf(0) }
    val v = remember(d) { StressLogic.verdict(d) }
    val weeks = 16
    val cum = remember(d) { StressLogic.cumulativeTrend(d, weeks) }
    val cumDates = remember { (weeks - 1 downTo 0).map { LocalDate.now().minusWeeks(it.toLong()) } }
    val days = weeks * 7
    val res = remember(d) { StressLogic.resilienceTrend(d, days) }
    val resDates = remember { (days - 1 downTo 0).map { LocalDate.now().minusDays(it.toLong()) } }
    // Kumulativer Stress in Tagesauflösung als Hintergrund der Resilienz
    val cumDaily = remember(d) { resDates.map { dt -> cum.getOrNull(weeks - 1 - (java.time.temporal.ChronoUnit.DAYS.between(dt, LocalDate.now()) / 7).toInt()) } }
    val r = remember(d) { StressLogic.resilience(d) }
    val c = remember(d) { StressLogic.cumulativeScore(d, LocalDate.now()) }
    androidx.compose.foundation.layout.Column(Modifier.fillMaxSize().androidx_scroll()) {
        Head("Stressbewältigung", Color(0xFF26323C), nav.back)
        Column(Modifier.padding(horizontal = 16.dp)) {
            Spacer(Modifier.height(18.dp))
            v?.let { T(it.tag, 14, FontWeight.SemiBold, RestBlue); Spacer(Modifier.height(10.dp)); Headline(it.title, 38); Spacer(Modifier.height(12.dp)); T(it.text, 16, color = p.text.copy(alpha = 0.9f), lh = 1.45f) }
                ?: T("Für die Stressbewältigung braucht es mindestens drei Tage mit Tagespuls.", 15, color = p.muted)
            Spacer(Modifier.height(24.dp))
            Segment(listOf("Kumulativer Stress", "Resilienz"), tab) { tab = it }
            Spacer(Modifier.height(16.dp))
            if (tab == 0) LongChart(cum, cumDates, listOf(40, 65), StressLogic.CUM, RestBlue, true,
                (c?.let { StressLogic.CUM[StressLogic.cumulativeLevel(it)] } ?: "–") + ", Aktuelle Woche",
                pointLabel = { i -> (cum[i]?.let { StressLogic.CUM[StressLogic.cumulativeLevel(it)] } ?: "–") + ", Woche bis " + cumDates[i].let { "%d.%d.".format(it.dayOfMonth, it.monthValue) } })
            else LongChart(res, resDates, listOf(45, 58, 70, 82), StressLogic.RES, Cream, false,
                (r?.let { StressLogic.RES[it.level] } ?: "–") + ", Heute", back = cumDaily, backCuts = listOf(40, 65),
                pointLabel = { i -> (res[i]?.let { v -> StressLogic.RES[when { v >= 82 -> 4; v >= 70 -> 3; v >= 58 -> 2; v >= 45 -> 1; else -> 0 }] } ?: "–") + ", " + resDates[i].let { "%d.%d.".format(it.dayOfMonth, it.monthValue) } })
            Spacer(Modifier.height(28.dp))
            T("Wichtige Messparameter", 22); Spacer(Modifier.height(12.dp))
            c?.let { score -> val l = StressLogic.cumulativeLevel(score)
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(p.card).padding(20.dp)) {
                    Row { T("KUMULATIVER STRESS", 13, FontWeight.SemiBold, p.text.copy(alpha = 0.7f), modifier = Modifier.weight(1f)); T("Aktuelle Woche", 13, color = p.muted) }
                    Spacer(Modifier.height(10.dp)); T(StressLogic.CUM[l], 30); Spacer(Modifier.height(14.dp))
                    Segs(3, l, RestBlue, ((score.coerceIn(0, 100)) / 100f))
                    Row(Modifier.padding(top = 8.dp)) { T("Gering", 14, color = p.muted, modifier = Modifier.weight(1f)); T("Hoch", 14, color = p.muted) }
                }
            }
            r?.let { rr -> Spacer(Modifier.height(12.dp))
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(p.card).padding(20.dp)) {
                    Row { T("RESILIENZ", 13, FontWeight.SemiBold, p.text.copy(alpha = 0.7f), modifier = Modifier.weight(1f)); T("14 Tage", 13, color = p.muted) }
                    Spacer(Modifier.height(10.dp)); T(StressLogic.RES[rr.level], 30); Spacer(Modifier.height(8.dp))
                    rr.factors.forEach { f -> ContribRow(f.name, f.label, f.score) }
                }
            }
            Spacer(Modifier.height(40.dp))
        }
    }
}

@Composable private fun Modifier.androidx_scroll(): Modifier = this.verticalScroll(androidx.compose.foundation.rememberScrollState())
