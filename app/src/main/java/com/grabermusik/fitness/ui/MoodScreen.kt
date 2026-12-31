package com.grabermusik.fitness.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.grabermusik.fitness.*
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID
import kotlin.math.roundToInt

private val MOOD_COLORS = listOf(Color(0xFFAF93EA), Color(0xFF86ABEE), Color(0xFF9DBDB8), Color(0xFF6CCFAE), Color(0xFFF4C963))
fun moodColor(l: Double) = MOOD_COLORS[l.roundToInt().coerceIn(1, 5) - 1]

/** Gezeichnetes Gesicht: der Mund zeigt die Stufe */
@Composable fun MoodFace(level: Int, size: Dp, modifier: Modifier = Modifier, dim: Boolean = false) = Canvas(modifier.size(size).semantics { contentDescription = Mood.name(level) }) {
    val w = this.size.width; val ink = Color(0xFF1B2024); val c = moodColor(level.toDouble())
    drawCircle(if (dim) c.copy(alpha = 0.35f) else c)
    drawCircle(ink, w * 0.055f, Offset(w * 0.34f, w * 0.40f)); drawCircle(ink, w * 0.055f, Offset(w * 0.66f, w * 0.40f))
    val bend = (level - 3) * w * 0.115f; val y = w * 0.66f - bend * 0.35f
    drawPath(Path().apply { moveTo(w * 0.29f, y); quadraticBezierTo(w * 0.5f, y + bend * 1.5f, w * 0.71f, y) }, ink, style = Stroke(w * 0.06f, cap = StrokeCap.Round))
}

/** Fünf Gesichter in einer Reihe. Ein Tipp genügt. */
@Composable fun MoodRow(sel: Int?, text: Color, onPick: (Int) -> Unit) = Row(Modifier.fillMaxWidth()) {
    (1..5).forEach { l ->
        Column(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).clickable { onPick(l) }.padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(48.dp).then(if (sel == l) Modifier.border(2.dp, text, CircleShape) else Modifier), contentAlignment = Alignment.Center) { MoodFace(l, 40.dp, dim = sel != null && sel != l) }
            Spacer(Modifier.height(4.dp)); T(Mood.name(l), 11, if (sel == l) FontWeight.SemiBold else FontWeight.Normal, text, align = TextAlign.Center, maxLines = 2)
        }
    }
}

/** Ein Tipp speichert sofort; danach öffnet sich die Auswahl für Gefühle und Auslöser. */
fun MainVm.addMood(level: Int, date: String) { val now = System.currentTimeMillis(); val id = UUID.randomUUID().toString().take(8); var open = id
    update { a -> Mood.tap(a, level, date, now, id).let { (n, k) -> open = k; n } }; mood = open }

/** Startseite: „Wie fühlst du dich?“ */
@Composable fun MoodGlass(vm: MainVm, d: AppData, nav: Nav) {
    val k = Situ.currentDate(d); val last = remember(d.moods, k) { Mood.of(d, k).lastOrNull() }; val w = Color.White
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 14.dp).clip(RoundedCornerShape(22.dp)).background(Color.Black.copy(alpha = 0.38f)).padding(horizontal = 10.dp, vertical = 12.dp)) {
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { nav.go("stimmung") }.padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            T("Wie fühlst du dich?", 16, FontWeight.SemiBold, w, Modifier.weight(1f)); T("Verlauf ›", 13, color = w.copy(alpha = 0.85f)) }
        Spacer(Modifier.height(6.dp)); MoodRow(null, w) { vm.addMood(it, k) }
        last?.let { m -> Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { vm.mood = m.id }.padding(horizontal = 6.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            MoodFace(m.level, 20.dp); Spacer(Modifier.width(8.dp)); T("${Mood.clock(m.time)} · " + (listOf(Mood.name(m.level)) + m.feelings).joinToString(", "), 13, color = w.copy(alpha = 0.85f), maxLines = 1) } }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable private fun Chips(l: List<String>, on: List<String>, color: Color, toggle: (String) -> Unit) { val p = LocalPal.current
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { l.forEach { x -> val s = x in on
        Box(Modifier.clip(RoundedCornerShape(20.dp)).background(if (s) color else p.card).border(1.dp, if (s) color else p.line2, RoundedCornerShape(20.dp)).clickable { toggle(x) }.padding(horizontal = 14.dp, vertical = 10.dp)) {
            T(x, 14, FontWeight.Medium, if (s) Color(0xFF1B2024) else p.text) } } }
}

/** Eintrag ansehen und ergänzen. Jede Auswahl ist sofort gespeichert. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable fun MoodSheet(vm: MainVm, d: AppData) {
    val id = vm.mood ?: return; val p = LocalPal.current; val ctx = LocalContext.current; val e = d.moods.firstOrNull { it.id == id }
    fun set(f: (MoodEntry) -> MoodEntry) = vm.update { a -> Mood.edit(a, id, f) }
    fun flip(l: List<String>, x: String) = if (x in l) l - x else l + x
    ModalBottomSheet({ vm.mood = null }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = p.bg) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 18.dp, end = 18.dp, bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            T("Wie fühlst du dich?", 20, FontWeight.SemiBold)
            MoodRow(e?.level, p.text) { l -> if (e == null) vm.addMood(l, Situ.currentDate(d)) else set { it.copy(level = l) } }
            if (e != null) {
                val col = moodColor(e.level.toDouble()); var all by remember(id) { mutableStateOf(false) }
                val main = Mood.feelings(e.level); val rest = (Mood.GOOD + Mood.MID + Mood.BAD).filter { it !in main }
                T("Was beschreibt es am besten?", 16, FontWeight.SemiBold, modifier = Modifier.padding(top = 4.dp))
                // Schon Gewähltes bleibt sichtbar, auch wenn die Stufe danach geändert wurde
                Chips(main + (if (all) rest else rest.filter { it in e.feelings }), e.feelings, col) { x -> set { it.copy(feelings = flip(it.feelings, x)) } }
                if (!all) T("Weitere Gefühle", 14, FontWeight.SemiBold, p.accentText, Modifier.clip(RoundedCornerShape(8.dp)).clickable { all = true }.padding(vertical = 6.dp))
                T("Was ist gerade passiert?", 16, FontWeight.SemiBold, modifier = Modifier.padding(top = 4.dp))
                Mood.TAGS.forEach { (g, l) -> Lbl(g); Chips(l, e.tags, col) { x -> set { it.copy(tags = flip(it.tags, x)) } } }
                val z = Instant.ofEpochMilli(e.time).atZone(ZoneId.systemDefault())
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    T("${Timeline.dayName(z.toLocalDate().toString())}, ${Mood.clock(e.time)} Uhr", 14, color = p.muted, modifier = Modifier.weight(1f))
                    T("Zeit ändern", 14, FontWeight.SemiBold, p.accentText, Modifier.clickable {
                        android.app.DatePickerDialog(ctx, { _, y, m, day -> android.app.TimePickerDialog(ctx, { _, h, mi ->
                            val n = LocalDate.of(y, m + 1, day).atTime(h, mi).atZone(ZoneId.systemDefault())
                            if (n.toInstant().toEpochMilli() > System.currentTimeMillis()) vm.toast = "Die Zeit liegt in der Zukunft" else set { it.copy(time = n.toInstant().toEpochMilli(), date = n.toLocalDate().toString()) }
                        }, z.hour, z.minute, true).show() }, z.year, z.monthValue - 1, z.dayOfMonth).apply { datePicker.maxDate = System.currentTimeMillis() }.show() }.padding(8.dp))
                    T("Löschen", 14, FontWeight.SemiBold, p.warn, Modifier.clickable { vm.mood = null; vm.remove("Stimmung gelöscht", { a -> if (a.moods.any { it.id == e.id }) a else a.copy(moods = a.moods + e) }) { a -> a.copy(moods = a.moods.filter { it.id != e.id }) } }.padding(8.dp))
                }
                BigButton("Fertig") { vm.mood = null }
            }
        }
    }
}

/** Stimmung über Woche, Monat und Jahr */
@Composable fun MoodScreen(vm: MainVm, d: AppData, nav: Nav) {
    val p = LocalPal.current; var r by rememberSaveable { mutableStateOf(Mood.Range.MONAT) }; var back by rememberSaveable { mutableStateOf(0) }
    val now = Situ.currentDate(d); var day by rememberSaveable { mutableStateOf(now) }
    val (a, b) = Mood.span(r, back); val list = remember(d.moods, r, back) { Mood.between(d, a, b) }; val byDay = remember(list) { Mood.byDay(list) }
    fun f(x: LocalDate, s: String) = x.format(DateTimeFormatter.ofPattern(s, Locale.GERMANY))
    Page {
        BackRow("Zurück", nav.back)
        Headline("Stimmung", 32)
        CardBox(pad = 12.dp) { T("Wie fühlst du dich gerade?", 16, FontWeight.SemiBold, modifier = Modifier.padding(start = 4.dp, bottom = 6.dp)); MoodRow(null, p.text) { vm.addMood(it, now) } }
        if (remember(d.moods) { Mood.low(d) }) CardBox(border = MOOD_COLORS[1]) {
            T("Zwei schwere Wochen", 17, FontWeight.SemiBold); Spacer(Modifier.height(4.dp))
            T("An den meisten Tagen ging es dir zuletzt nicht gut. Sprich mit jemandem, dem du vertraust. Hält es an oder fällt dir der Alltag schwer, hilft auch ein Gespräch in deiner Hausarztpraxis.", 15, lh = 1.4f) }
        Segmented(Mood.Range.entries.map { it.label }, r.label) { l -> r = Mood.Range.entries.first { it.label == l }; back = 0 }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            RoundBtn("‹") { back++ }
            T(when (r) { Mood.Range.WOCHE -> "${f(a, "d. MMM")} – ${f(b, "d. MMM yyyy")}"; Mood.Range.MONAT -> f(a, "MMMM yyyy"); Mood.Range.JAHR -> "${a.year}" }, 16, FontWeight.SemiBold, modifier = Modifier.weight(1f), align = TextAlign.Center)
            if (back > 0) RoundBtn("›") { back-- } else Spacer(Modifier.width(44.dp))
        }
        CardBox {
            val rate = remember(d.moods, r, back) { Mood.rate(d, r, back) }
            if (rate == null) T("Für diesen Zeitraum gibt es noch keine Einträge.", 15, color = p.muted)
            else { Row(verticalAlignment = Alignment.CenterVertically) { MoodFace(rate.avg.roundToInt(), 40.dp); Spacer(Modifier.width(12.dp)); Column { T(rate.title, 18, FontWeight.SemiBold); T(rate.text, 13, color = p.muted) } } }
            Spacer(Modifier.height(14.dp))
            when (r) {
                Mood.Range.WOCHE -> MoodWeek(list, a, day) { day = it }
                Mood.Range.MONAT -> MoodMonth(byDay, a, b, day) { day = it }
                Mood.Range.JAHR -> MoodYear(byDay, a) { m -> val t = LocalDate.now(); back = ((t.year - a.year) * 12 + t.monthValue - m).coerceAtLeast(0); r = Mood.Range.MONAT }
            }
            if (r == Mood.Range.JAHR) { Spacer(Modifier.height(8.dp)); Lbl("Tippe auf einen Monat, um ihn zu öffnen.") }
        }
        if (r != Mood.Range.JAHR && day >= a.toString() && day <= b.toString()) CardBox {
            T(Timeline.dayName(day), 16, FontWeight.SemiBold)
            val l = Mood.of(d, day); if (l.isEmpty()) { Spacer(Modifier.height(4.dp)); Lbl("Kein Eintrag") }
            l.reversed().forEach { m -> Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { vm.mood = m.id }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                MoodFace(m.level, 34.dp); Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) { T((listOf(Mood.name(m.level)) + m.feelings).joinToString(", "), 15, FontWeight.Medium); T((listOf(Mood.clock(m.time)) + m.tags).joinToString(" · "), 13, color = p.muted) }
                T("›", 18, color = p.muted) } }
        }
        listOf("Häufigste Gefühle" to Mood.counts(list) { it.feelings }, "Häufigste Auslöser" to Mood.counts(list) { it.tags }).forEach { (t, c) -> if (c.isNotEmpty()) CardBox {
            T(t, 16, FontWeight.SemiBold); val max = c.first().second
            c.take(6).forEach { (n, k) -> val av = list.filter { n in it.feelings || n in it.tags }.map { it.level }.average()
                Row(Modifier.fillMaxWidth().padding(top = 10.dp)) { T(n, 14, modifier = Modifier.weight(1f)); T("$k-mal", 13, color = p.muted) }
                Spacer(Modifier.height(4.dp)); Bar(k / max.toFloat(), moodColor(av)) } } }
        val tr = remember(d.moods) { Mood.triggers(d) }; val bd = remember(d.moods, d.days, d.workouts) { Mood.body(d) }
        CardBox {
            T("Was deine Stimmung beeinflusst", 16, FontWeight.SemiBold)
            if (tr.isEmpty() && bd.isEmpty()) { Spacer(Modifier.height(4.dp)); T("Noch zu wenig Einträge oder kein klarer Unterschied. Je Auslöser braucht es mindestens vier Einträge mit und vier ohne ihn.", 14, color = p.muted, lh = 1.4f) }
            listOf("Tut dir gut" to tr.filter { it.diff > 0 }, "Belastet dich" to tr.filter { it.diff < 0 }).forEach { (h, l) -> if (l.isNotEmpty()) {
                Lbl(h, modifier = Modifier.padding(top = 10.dp)); l.take(4).forEach { x -> Row(Modifier.fillMaxWidth().padding(top = 6.dp)) { T(x.name, 15, FontWeight.Medium, modifier = Modifier.weight(1f)); T("${x.n} Einträge", 13, color = p.muted) } } } }
            bd.forEach { T(it, 14, modifier = Modifier.padding(top = 10.dp), lh = 1.4f) }
            if (tr.isNotEmpty() || bd.isNotEmpty()) { Spacer(Modifier.height(10.dp)); Lbl("Aus den letzten 180 Tagen. Ein Zusammenhang ist noch kein Beweis für die Ursache.") }
        }
        CardBox(pad = 14.dp) { Toggle("Abends erinnern", "Zwischen 18 und 21 Uhr, nur wenn du an dem Tag noch nichts eingetragen hast", d.settings.notif["Stimmung"] == true) { on -> vm.update { x -> x.copy(settings = x.settings.copy(notif = x.settings.notif + ("Stimmung" to on))) } } }
        Lbl("Deine Stimmung ändert keinen Messwert. Sie ist zum Verfolgen gedacht und stellt keine Diagnose.")
        Spacer(Modifier.height(40.dp))
    }
}

/** Woche: jeder Eintrag ein Punkt, dazu die Spanne des Tages */
@Composable private fun MoodWeek(l: List<MoodEntry>, from: LocalDate, sel: String, pick: (String) -> Unit) { val p = LocalPal.current
    Row(Modifier.fillMaxWidth()) { (0L..6L).forEach { n -> val x = from.plusDays(n); val k = x.toString(); val e = l.filter { it.date == k }
        Column(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(if (k == sel) p.line else Color.Transparent).clickable(enabled = x <= LocalDate.now()) { pick(k) }.padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Canvas(Modifier.fillMaxWidth().height(150.dp)) {
                val c = size.width / 2; val r = 6.dp.toPx(); fun y(v: Int) = size.height - r * 1.5f - (v - 1) / 4f * (size.height - r * 3)
                (1..5).forEach { v -> drawLine(p.line2.copy(alpha = 0.5f), Offset(0f, y(v)), Offset(size.width, y(v)), 1f) }
                if (e.size > 1) { val hi = y(e.maxOf { it.level }); val lo = y(e.minOf { it.level }); drawRoundRect(p.muted.copy(alpha = 0.35f), Offset(c - r * 1.4f, hi - r * 1.4f), Size(r * 2.8f, lo - hi + r * 2.8f), CornerRadius(r * 1.4f)) }
                e.map { it.level }.distinct().forEach { v -> drawCircle(moodColor(v.toDouble()), r, Offset(c, y(v))) }
            }
            Spacer(Modifier.height(6.dp)); T(Plan.dayName(x.dayOfWeek), 12, color = p.muted); T("${x.dayOfMonth}", 12, FontWeight.SemiBold)
        } } }
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) { Lbl("oben sehr gut, unten sehr schlecht"); Lbl("${l.size} Einträge") }
}

/** Monat: Kalender mit einem Gesicht je Tag */
@Composable private fun MoodMonth(m: Map<String, Double>, from: LocalDate, to: LocalDate, sel: String, pick: (String) -> Unit) { val p = LocalPal.current
    Row(Modifier.fillMaxWidth()) { listOf("Mo", "Di", "Mi", "Do", "Fr", "Sa", "So").forEach { T(it, 12, color = p.muted, modifier = Modifier.weight(1f), align = TextAlign.Center) } }
    val lead = from.dayOfWeek.value - 1; val n = to.dayOfMonth
    (0 until (lead + n + 6) / 7).forEach { w -> Row(Modifier.fillMaxWidth().padding(top = 6.dp)) { (0..6).forEach { c -> val i = w * 7 + c - lead + 1
        if (i !in 1..n) Spacer(Modifier.weight(1f)) else { val x = from.withDayOfMonth(i); val k = x.toString(); val v = m[k]
            Column(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(if (k == sel) p.line else Color.Transparent).clickable(enabled = x <= LocalDate.now()) { pick(k) }.padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                if (v != null) MoodFace(v.roundToInt(), 30.dp) else Box(Modifier.size(30.dp).border(1.dp, p.line2.copy(alpha = if (x <= LocalDate.now()) 0.8f else 0.25f), CircleShape))
                T("$i", 11, color = if (x == LocalDate.now()) p.accentText else p.muted) } } } } }
}

/** Jahr: Schnitt je Monat */
@Composable private fun MoodYear(m: Map<String, Double>, from: LocalDate, open: (Int) -> Unit) { val p = LocalPal.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) { (1..12).forEach { mo -> val x = from.withMonth(mo); val v = m.filterKeys { it.startsWith(x.toString().take(7)) }.values.takeIf { it.isNotEmpty() }?.average()
        Column(Modifier.weight(1f).clickable(enabled = v != null) { open(mo) }, horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.height(130.dp), contentAlignment = Alignment.BottomCenter) { Box(Modifier.width(14.dp).height(if (v == null) 3.dp else (130 * v / 5).dp).clip(RoundedCornerShape(7.dp)).background(if (v == null) p.line2 else moodColor(v))) }
            Spacer(Modifier.height(6.dp)); T(x.format(DateTimeFormatter.ofPattern("MMM", Locale.GERMANY)).take(1), 12, color = p.muted) } } }
}
