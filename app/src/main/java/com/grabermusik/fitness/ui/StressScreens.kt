package com.grabermusik.fitness.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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

/** Segmentierte Skala mit Punkt, wie bei Oura (z. B. Gering … Hoch). */
@Composable fun LevelScale(count: Int, active: Int, pos: Float, color: Color, left: String, right: String) {
    val p = LocalPal.current
    Column {
        Box(Modifier.fillMaxWidth().height(22.dp), contentAlignment = Alignment.CenterStart) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                (0 until count).forEach { i -> Box(Modifier.weight(1f).height(5.dp).clip(RoundedCornerShape(3.dp)).background(if (i == active) color else p.line2.copy(alpha = 0.6f))) }
            }
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val x = maxWidth * pos.coerceIn(0.02f, 0.98f)
                Box(Modifier.offset(x - 11.dp).size(22.dp).clip(CircleShape).background(Color(0xFFF3F1EC)), contentAlignment = Alignment.Center) { Box(Modifier.size(9.dp).clip(CircleShape).background(color)) }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp)) { Lbl(left, modifier = Modifier.weight(1f)); Lbl(right) }
    }
}

/** Stress über den Tag: Stufenlinie über vier Bahnen. */
@Composable fun StressDayChart(curve: List<Int>, modifier: Modifier = Modifier) {
    val p = LocalPal.current
    val first = curve.indexOfFirst { it >= 0 }
    if (first < 0) { Lbl("Noch keine Werte von heute."); return }
    val start = (first / 4) * 4
    val a by animateFloatAsStateCompat()
    Column(modifier) {
        Row {
            Canvas(Modifier.weight(1f).height(170.dp)) {
                val lane = size.height / 4f
                (0..4).forEach { i -> drawLine(p.line, Offset(0f, lane * i), Offset(size.width, lane * i), 1.dp.toPx()) }
                val n = (96 - start).coerceAtLeast(1)
                fun x(i: Int) = size.width * (i - start) / n
                fun y(l: Int) = lane * (3 - l) + lane / 2
                var prev: Pair<Int, Int>? = null
                clipRect(right = size.width * a) {
                    for (i in start until 96) {
                        val l = curve.getOrNull(i) ?: -1
                        if (l < 0) continue
                        val pt = Offset(x(i), y(l))
                        prev?.let { (pi, pl) ->
                            val gap = i - pi > 2
                            drawLine(p.text.copy(alpha = 0.9f), Offset(x(pi), y(pl)), pt, 2.dp.toPx(), StrokeCap.Round, if (gap) PathEffect.dashPathEffect(floatArrayOf(8f, 8f)) else null)
                        }
                        drawCircle(when (l) { 3 -> StressPink; 2 -> StressPink.copy(alpha = 0.7f); 1 -> RestBlue.copy(alpha = 0.8f); else -> RestBlue }, 4.dp.toPx(), pt)
                        prev = i to l
                    }
                }
            }
            Column(Modifier.height(170.dp).padding(start = 8.dp), verticalArrangement = Arrangement.SpaceAround) { StressLogic.LEVELS.reversed().forEach { Lbl(it) } }
        }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp, end = 70.dp)) {
            Lbl("%d:00".format(start / 4), modifier = Modifier.weight(1f)); Lbl("12 Uhr", modifier = Modifier.weight(1f)); Lbl("18 Uhr", modifier = Modifier.weight(1f)); Lbl("0 Uhr")
        }
    }
}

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
    val mx = xs.maxOfOrNull { maxOf((it.stressMin ?: 0.0) + (it.stressAfterMin ?: 0.0), it.recoveryMin ?: 0.0) }?.coerceAtLeast(60.0) ?: 60.0
    val a by animateFloatAsStateCompat()
    Column {
        Canvas(Modifier.fillMaxWidth().height(150.dp)) {
            val slot = size.width / 7f; val bw = slot * 0.16f
            listOf(0.33f, 0.66f, 1f).forEach { f -> drawLine(p.line, Offset(0f, size.height * (1 - f)), Offset(size.width, size.height * (1 - f)), 1.dp.toPx()) }
            xs.forEachIndexed { i, x ->
                val cx = slot * i + slot / 2
                val s = ((x.stressMin ?: 0.0) / mx).toFloat() * size.height * a; val af = ((x.stressAfterMin ?: 0.0) / mx).toFloat() * size.height * a; val r = ((x.recoveryMin ?: 0.0) / mx).toFloat() * size.height * a
                if (af > 1) {
                    val top = size.height - af
                    drawRoundRect(StressPink.copy(alpha = 0.35f), Offset(cx - bw * 1.1f, top), Size(bw, af), CornerRadius(bw / 2))
                    var yy = size.height; while (yy > top) { drawLine(StressPink, Offset(cx - bw * 1.1f, yy), Offset(cx - bw * 0.1f, maxOf(top, yy - bw)), 1.5f); yy -= bw * 0.8f }
                }
                if (s > 1) drawRoundRect(StressPink, Offset(cx - bw * 1.1f, size.height - af - s), Size(bw, s), CornerRadius(bw / 2))
                if (r > 1) drawRoundRect(RestBlue, Offset(cx + bw * 0.1f, size.height - r), Size(bw, r), CornerRadius(bw / 2))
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

/** Verlauf mit Stufen rechts (kumulativer Stress oder Resilienz). */
@Composable fun LevelTrend(values: List<Int?>, levels: List<String>, color: Color, xLabels: List<String>) {
    val p = LocalPal.current
    val pts = values.withIndex().filter { it.value != null }.map { it.index to it.value!! }
    if (pts.size < 2) { Lbl("Für den Verlauf braucht es ein paar Wochen Daten."); return }
    val a by animateFloatAsStateCompat()
    Column {
        Row {
            Canvas(Modifier.weight(1f).height(160.dp)) {
                val n = (values.size - 1).coerceAtLeast(1); val band = size.height / levels.size
                (1 until levels.size).forEach { i -> drawLine(p.line, Offset(0f, band * i), Offset(size.width, band * i), 1.dp.toPx()) }
                fun x(i: Int) = size.width * i / n
                fun y(v: Int) = size.height * (1 - v / 100f)
                val path = Path()
                pts.forEachIndexed { k, (i, v) -> if (k == 0) path.moveTo(x(i), y(v)) else { val (pi, pv) = pts[k - 1]; val cx = (x(pi) + x(i)) / 2; path.cubicTo(cx, y(pv), cx, y(v), x(i), y(v)) } }
                clipRect(right = size.width * a) { drawPath(path, color, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)) }
                val (li, lv) = pts.last()
                drawLine(p.text.copy(alpha = 0.7f), Offset(x(li), 0f), Offset(x(li), size.height), 1.dp.toPx())
                drawCircle(color, 7.dp.toPx() * a, Offset(x(li), y(lv))); drawCircle(p.card, 3.dp.toPx() * a, Offset(x(li), y(lv)))
            }
            Column(Modifier.height(160.dp).padding(start = 8.dp), verticalArrangement = Arrangement.SpaceAround) { levels.reversed().forEach { Lbl(it) } }
        }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp, end = 90.dp)) { xLabels.forEachIndexed { i, l -> T(l, 11, color = p.muted, modifier = Modifier.weight(1f), align = if (i == xLabels.size - 1) TextAlign.End else TextAlign.Start) } }
    }
}

// ================= Startseite: Stress kompakt
@Composable fun StressHomeCard(d: AppData, nav: Nav) {
    val p = LocalPal.current
    val t = d.day(today())
    val now = remember(d) { StressLogic.now(d) }
    val v = remember(d) { StressLogic.verdict(d) }
    if (now == null && t.stressMin == null && v == null) return
    CardBox(pad = 16.dp, onClick = { nav.go("stress") }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                T("STRESS TAGSÜBER", 11, FontWeight.SemiBold, p.muted)
                T(now?.let { StressLogic.LEVELS[it.first] } ?: "–", 22, FontWeight.Medium)
            }
            v?.let { Column(horizontalAlignment = Alignment.End) { T(it.tag, 11, FontWeight.SemiBold, RestBlue); Lbl(it.title) } }
        }
        now?.let { (l, _) -> Spacer(Modifier.height(10.dp)); LevelScale(4, l, (l + 0.5f) / 4f, if (l >= 2) StressPink else RestBlue, "Ruhe", "Stress") }
        Spacer(Modifier.height(10.dp))
        Row {
            Column(Modifier.weight(1f)) { Lbl("Stress"); T("${(t.stressMin ?: 0.0).roundToInt()} Min.", 16, FontWeight.SemiBold, StressPink) }
            Column(Modifier.weight(1f)) { Lbl("Ruhe"); T("${(t.recoveryMin ?: 0.0).roundToInt()} Min.", 16, FontWeight.SemiBold, RestBlue) }
            Column(Modifier.weight(1f)) { Lbl("nach Aktivität"); T("${(t.stressAfterMin ?: 0.0).roundToInt()} Min.", 16, FontWeight.SemiBold) }
        }
    }
}

// ================= Seite: Stress und Stressbewältigung
@Composable
fun StressScreen(d: AppData, nav: Nav) {
    val p = LocalPal.current
    val t = d.day(today())
    val v = remember(d) { StressLogic.verdict(d) }
    val res = remember(d) { StressLogic.resilience(d) }
    val cum = remember(d) { StressLogic.cumulativeScore(d, LocalDate.now()) }
    val now = remember(d) { StressLogic.now(d) }
    var tab by remember { mutableStateOf("Kumulativer Stress") }
    Page {
        BackRow("Gesundheit", nav.back)
        H1("Stress")
        // Stress tagsüber
        CardBox(pad = 18.dp) {
            T("STRESS TAGSÜBER", 12, FontWeight.SemiBold, p.muted)
            Spacer(Modifier.height(8.dp))
            StressDayChart(t.stressCurve)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatTile("Stress", "${(t.stressMin ?: 0.0).roundToInt()} Min.", modifier = Modifier.weight(1f))
            StatTile("Ruhe", "${(t.recoveryMin ?: 0.0).roundToInt()} Min.", modifier = Modifier.weight(1f))
        }
        BigButton("Atemübung starten") { nav.go("atem:" + if ((now?.first ?: 0) >= 2) "Entspannen" else "Fokus") }
        CardBox(pad = 18.dp) {
            T("Letzte Tage", 18, FontWeight.Medium)
            Spacer(Modifier.height(10.dp))
            StressDaysChart(d)
        }
        // Stressbewältigung
        if (v != null) {
            Spacer(Modifier.height(4.dp))
            T(v.tag, 13, FontWeight.SemiBold, RestBlue)
            Headline(v.title, 30)
            T(v.text, 15, color = p.text.copy(alpha = 0.85f), lh = 1.45f)
        }
        Segmented(listOf("Kumulativer Stress", "Resilienz"), tab) { tab = it }
        CardBox(pad = 16.dp) {
            if (tab == "Kumulativer Stress") {
                val tr = remember(d) { StressLogic.cumulativeTrend(d) }
                val now0 = LocalDate.now()
                LevelTrend(tr, StressLogic.CUM, RestBlue, listOf(now0.minusWeeks(15), now0.minusWeeks(8), now0).map { it.month.getDisplayName(TextStyle.SHORT, Locale.GERMANY) })
            } else {
                val tr = remember(d) { StressLogic.resilienceTrend(d, 30) }
                LevelTrend(tr, StressLogic.RES, Good, listOf("vor 30 T.", "vor 15 T.", "heute"))
            }
        }
        T("Wichtige Messwerte", 18, FontWeight.Medium, modifier = Modifier.padding(top = 6.dp))
        cum?.let { c ->
            val l = StressLogic.cumulativeLevel(c)
            CardBox(pad = 18.dp) {
                T("KUMULATIVER STRESS · DIESE WOCHE", 11, FontWeight.SemiBold, p.muted)
                T(StressLogic.CUM[l], 24, FontWeight.Medium)
                Spacer(Modifier.height(8.dp))
                LevelScale(3, l, c / 100f, if (l == 0) RestBlue else StressPink, "Gering", "Hoch")
            }
        }
        res?.let { r ->
            CardBox(pad = 18.dp) {
                T("RESILIENZ · 14 TAGE", 11, FontWeight.SemiBold, p.muted)
                T(StressLogic.RES[r.level], 24, FontWeight.Medium)
                Spacer(Modifier.height(8.dp))
                LevelScale(5, r.level, r.score / 100f, Good, "Gering", "Hervorragend")
                Spacer(Modifier.height(10.dp))
                T("Resilienzfaktoren", 15, FontWeight.SemiBold)
                r.factors.forEach { f -> ContribRow(f.name, "${f.score}", f.score) }
            }
        }
        now?.let { (l, i) ->
            CardBox(pad = 18.dp) {
                Row { T("STRESS TAGSÜBER", 11, FontWeight.SemiBold, p.muted, modifier = Modifier.weight(1f)); Lbl("%d:%02d Uhr".format(i / 4, (i % 4) * 15)) }
                T(StressLogic.LEVELS[l], 24, FontWeight.Medium)
                Spacer(Modifier.height(8.dp))
                LevelScale(4, l, (l + 0.5f) / 4f, if (l >= 2) StressPink else RestBlue, "Ruhe", "Stress")
            }
        }
        Lbl("Stress zählt, wenn dein Puls in Ruhe deutlich über deinem Ruhepuls liegt. Bewegung und Training werden herausgerechnet, der erhöhte Puls kurz danach zählt als „nach Aktivität“. Tagsüber misst die Uhr, die Erholung nachts der Ring.")
    }
}
