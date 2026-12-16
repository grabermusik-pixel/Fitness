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

// ================= Vitalwerte vom Ring
@Composable fun VitalsCard(d: AppData) {
    val p = LocalPal.current; val open = LocalOpen.current
    val vs = remember(d) { Activity.vitals(d) }
    val have = vs.filter { it.ok != null }
    if (vs.none { it.value != "–" }) return
    CardBox(pad = 16.dp) {
        CardHead("Vitalwerte", "Ring · Nacht")
        Spacer(Modifier.height(2.dp))
        if (have.isNotEmpty()) T("${have.count { it.ok == true }} von ${have.size} im üblichen Bereich", 20, FontWeight.Medium, if (have.all { it.ok == true }) Good else Okay)
        Spacer(Modifier.height(10.dp))
        vs.forEach { v ->
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { open(v.key) }.padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(when (v.ok) { true -> Good; false -> Low; null -> p.line2 }))
                Spacer(Modifier.width(10.dp))
                T(v.label, 14, modifier = Modifier.weight(1f))
                Column(horizontalAlignment = Alignment.End) { T(v.value, 14, FontWeight.SemiBold); Lbl(v.note) }
            }
        }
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
            Canvas(Modifier.fillMaxWidth().height(70.dp)) {
                val w = size.width / 24f
                hs.forEachIndexed { i, v -> if (v > 0) {
                    val y = (size.height * (1 - (v - mn) / (mx - mn))).toFloat()
                    drawRoundRect(Low.copy(alpha = 0.85f), Offset(i * w + w * 0.2f, y), Size(w * 0.6f, size.height - y), CornerRadius(3.dp.toPx()))
                } }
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

// ================= Fitness: Wöchentliches Cardioziel
@Composable fun CardioWeekCard(d: AppData) {
    val p = LocalPal.current
    val c = remember(d) { Activity.cardioWeek(d) }
    val mon = LocalDate.now().with(java.time.DayOfWeek.MONDAY)
    CardBox(pad = 16.dp) {
        CardHead("Wöchentliches Cardioziel", "Uhr")
        Row(verticalAlignment = Alignment.CenterVertically) {
            Ring((c.minutes.toFloat() / c.goal).coerceAtMost(1f), Good, 96.dp, 9.dp, track = p.line) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) { T("${(c.minutes * 100 / c.goal.coerceAtLeast(1))} %", 20, FontWeight.Medium); Lbl("${c.minutes} von ${c.goal}") }
            }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Lbl("Aktivzonenminuten diese Woche. Hohe Zone zählt doppelt.")
                Spacer(Modifier.height(8.dp))
                val mx = (c.perDay.filterNotNull().maxOrNull() ?: 1).coerceAtLeast(10)
                Row(Modifier.fillMaxWidth().height(54.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.Bottom) {
                    c.perDay.forEach { v -> Box(Modifier.weight(1f).fillMaxHeight(((v ?: 0).toFloat() / mx).coerceIn(0.06f, 1f)).clip(RoundedCornerShape(4.dp)).background(if (v == null) p.line.copy(alpha = 0.4f) else if (v > 0) Good else p.line)) }
                }
                Row(Modifier.fillMaxWidth().padding(top = 4.dp)) { (0L..6L).forEach { T(wd(mon.plusDays(it)), 11, color = p.muted, modifier = Modifier.weight(1f), align = TextAlign.Center) } }
            }
        }
    }
}

// ================= Fitness: Verbrannte Kalorien (Uhr)
@Composable fun CaloriesCard(d: AppData) {
    val p = LocalPal.current; val open = LocalOpen.current
    val days = (6L downTo 0L).map { LocalDate.now().minusDays(it) }
    val vals = days.map { d.day(it.toString()).totalKcal }
    val t = d.day(today())
    val tot = t.totalKcal ?: t.activeKcal ?: return
    CardBox(pad = 16.dp, onClick = { open("Aktive Kalorien") }) {
        CardHead("Verbrannte Kalorien", "Uhr")
        Row(verticalAlignment = Alignment.Bottom) { T(tot.roundToInt().de(), 30, FontWeight.Medium); T(" kcal", 14, color = p.muted, modifier = Modifier.padding(bottom = 5.dp)) }
        t.activeKcal?.let { Lbl("davon aktiv ${it.roundToInt().de()} kcal") }
        if (vals.count { it != null } >= 2) { Spacer(Modifier.height(10.dp)); Bars(vals, days.map { if (it == LocalDate.now()) "Heute" else wd(it) }, Good, height = 70.dp) }
    }
}

// ================= Fitness: Tägliche Aktivität
@Composable fun DailyActivityCard(d: AppData, nav: Nav) {
    val p = LocalPal.current; val open = LocalOpen.current
    val t = d.day(today())
    val goal = d.settings.goals["Schritte"] ?: 10000.0
    val h = Activity.hourly(t)
    val (td, tg) = Activity.trainingDays(d)
    CardBox(pad = 16.dp) {
        CardHead("Tägliche Aktivität", "Uhr")
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { open("Schritte") }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Lbl("Schritte"); T((t.steps ?: 0L).toInt().de(), 26, FontWeight.Medium) }
            val left = goal - (t.steps ?: 0L)
            Lbl(if (left > 0) "Noch ${left.roundToInt().de()}" else "Ziel erreicht ✓", if (left > 0) p.muted else Good)
        }
        Bar(((t.steps ?: 0L) / goal).toFloat(), Good, 6.dp)
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(Modifier.weight(1f).clickable { open("Distanz") }) { Lbl("Distanz"); T("${((t.distanceM ?: 0.0) / 1000).de(1)} km", 16, FontWeight.SemiBold) }
            Column(Modifier.weight(1f).clickable { open("Etagen") }) { Lbl("Etagen"); T("${(t.floors ?: 0.0).roundToInt()}", 16, FontWeight.SemiBold) }
            Column(Modifier.weight(1f)) { Lbl("Trainingstage"); T("$td von $tg", 16, FontWeight.SemiBold, if (td >= tg) Good else p.text) }
        }
        if (h != null) {
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) { Lbl("Stündliche Aktivität", modifier = Modifier.weight(1f)); T("${h.done} von ${h.of}", 13, FontWeight.SemiBold) }
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                h.hours.forEach { ok -> Box(Modifier.weight(1f).height(22.dp).clip(RoundedCornerShape(6.dp)).background(when (ok) { true -> Good; false -> p.line; null -> p.line.copy(alpha = 0.35f) })) }
            }
            Row(Modifier.fillMaxWidth().padding(top = 3.dp)) { Lbl("9 Uhr", modifier = Modifier.weight(1f)); Lbl("17 Uhr") }
            Lbl("Je Stunde mindestens 250 Schritte.")
        }
    }
}

// ================= Fitness: Cardio-Fitness-Werte
@Composable fun CardioFitnessCard(d: AppData) {
    val p = LocalPal.current; val open = LocalOpen.current
    val e = Eff(d.settings, d); val t = d.day(today())
    val vo2 = (0L..60L).firstNotNullOfOrNull { d.day(dateMinus(today(), it)).vo2 }
    val run = Activity.runKmWeek(d)
    val tiles = listOfNotNull(
        e.rhr(t)?.let { Triple("Ruhepuls", "${it.roundToInt()} bpm", "Ruhepuls") },
        e.hrv(t)?.let { Triple("HRV", "${it.roundToInt()} ms", "HRV") },
        vo2?.let { Triple("VO2max", it.de(1), "VO2max") },
        Triple("Laufen diese Woche", "${run.de(1)} km", null),
    )
    CardBox(pad = 16.dp) {
        CardHead("Cardio-Fitness")
        Spacer(Modifier.height(8.dp))
        tiles.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(vertical = 4.dp)) {
                row.forEach { (l, v, k) -> Column(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(p.line.copy(alpha = 0.45f)).then(if (k != null) Modifier.clickable { open(k) } else Modifier).padding(12.dp)) { Lbl(l); T(v, 18, FontWeight.SemiBold) } }
                if (row.size == 1) Spacer(Modifier.weight(1f))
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
