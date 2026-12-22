package com.grabermusik.fitness.ui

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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.grabermusik.fitness.*
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

private fun wd(d: LocalDate) = d.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.GERMANY)

/** Kleine Überschrift wie in Google Health, mit Herkunft rechts. */
@Composable private fun CardHead(title: String, source: String? = null) {
    val p = LocalPal.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        T(title, 15, FontWeight.SemiBold, modifier = Modifier.weight(1f))
        if (source != null) Box(Modifier.clip(RoundedCornerShape(8.dp)).background(p.line).padding(horizontal = 8.dp, vertical = 2.dp)) { T(source, 11, color = p.muted) }
    }
}

// ================= Herzfrequenz heute (Uhr)
@Composable fun HeartTodayCard(d: AppData) {
    val p = LocalPal.current; val t = d.day(today())
    val lo = t.hrMin ?: return; val hi = t.hrMax ?: return
    val hs = t.hourHr
    CardBox(pad = 16.dp) {
        CardHead("Herzfrequenz heute", "Uhr")
        Row(verticalAlignment = Alignment.Bottom) { T("${lo.roundToInt()}–${hi.roundToInt()}", 30, FontWeight.Medium); T(" bpm", 14, color = p.muted, modifier = Modifier.padding(bottom = 5.dp)) }
        if (hs.size == 24 && hs.count { it > 0 } >= 2) {
            Spacer(Modifier.height(8.dp))
            val mn = hs.filter { it > 0 }.min() - 5; val mx = hs.max() + 5
            ScrubBox(hs.mapIndexed { i, v -> if (v > 0) (i + 0.5f) / 24f else null }, { i -> "$i–${i + 1} Uhr · Ø ${hs[i].roundToInt()} S/min" }, Modifier.fillMaxWidth().height(70.dp)) {
            Canvas(Modifier.fillMaxSize()) {
                val w = size.width / 24f
                hs.forEachIndexed { i, v -> if (v > 0) {
                    val y = (size.height * (1 - (v - mn) / (mx - mn))).toFloat()
                    drawRoundRect(Low.copy(alpha = 0.85f), Offset(i * w + w * 0.2f, y), Size(w * 0.6f, size.height - y), CornerRadius(3.dp.toPx()))
                } }
            }
            }
            Row(Modifier.fillMaxWidth()) { listOf("0", "6", "12", "18", "24").forEachIndexed { i, l -> T(l, 11, color = p.muted, modifier = Modifier.weight(1f), align = if (i == 4) TextAlign.End else TextAlign.Start) } }
        }
    }
}

// ================= Hauptschlafenszeiten der Woche
@Composable fun SleepTimesCard(d: AppData) {
    val p = LocalPal.current; val open = LocalOpen.current
    val days = (6L downTo 0L).map { LocalDate.now().minusDays(it) }
    val ns = days.map { d.day(it.toString()) }
    if (ns.count { it.bedH != null && it.wakeH != null } < 2) return
    val t = ns.last()
    CardBox(pad = 16.dp, onClick = { open("Schlaf") }) {
        CardHead("Hauptschlafenszeiten", "Ring")
        if (t.bedH != null && t.wakeH != null) T("${clockOf(t.bedH)} – ${clockOf(t.wakeH)} Uhr", 20, FontWeight.Medium)
        Spacer(Modifier.height(10.dp))
        // Zeitachse von 21 bis 11 Uhr
        val a = 21.0; val z = 35.0
        Row(Modifier.fillMaxWidth().height(110.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            ns.forEachIndexed { i, n ->
                Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Canvas(Modifier.width(12.dp).weight(1f)) {
                        val b = n.bedH; val w = n.wakeH?.let { it + 24 }
                        drawRoundRect(p.line, Offset.Zero, size, CornerRadius(6.dp.toPx()))
                        if (b != null && w != null) {
                            val y0 = ((b - a) / (z - a)).toFloat().coerceIn(0f, 1f) * size.height; val y1 = ((w - a) / (z - a)).toFloat().coerceIn(0f, 1f) * size.height
                            drawRoundRect(if (i == ns.size - 1) p.blue else p.blue.copy(alpha = 0.55f), Offset(0f, y0), Size(size.width, (y1 - y0).coerceAtLeast(4f)), CornerRadius(6.dp.toPx()))
                        }
                    }
                    Spacer(Modifier.height(4.dp)); T(wd(days[i]), 11, color = p.muted)
                }
            }
        }
    }
}

// ================= Woher die Werte kommen
@Composable fun SourcesCard(nav: Nav, d: AppData) {
    val p = LocalPal.current
    CardBox(pad = 16.dp, onClick = { nav.go("quellen") }) {
        CardHead("Woher deine Werte kommen")
        Spacer(Modifier.height(6.dp))
        Activity.sources(d).forEach { s ->
            Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.Top) {
                Box(Modifier.padding(top = 6.dp).size(8.dp).clip(CircleShape).background(if (s.pkg != null) Good else p.line2))
                Spacer(Modifier.width(10.dp))
                Column { T(s.device + if (s.pkg == null) " · noch keine Daten" else "", 14, FontWeight.SemiBold); Lbl(s.what) }
            }
        }
    }
}

// ================= Persönliche Rekorde
@Composable fun RecordsCard(d: AppData) {
    val rs = remember(d) { Activity.records(d) }
    if (rs.isEmpty()) return
    CardBox(pad = 16.dp) {
        CardHead("Persönliche Rekorde")
        Spacer(Modifier.height(4.dp))
        rs.forEachIndexed { i, r -> Row2("🏆  " + r.label, r.value, i == rs.size - 1, sub = fmtDate(r.date)) }
    }
}
