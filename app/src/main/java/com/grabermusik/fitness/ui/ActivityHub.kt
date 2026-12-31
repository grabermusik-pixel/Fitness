package com.grabermusik.fitness.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.grabermusik.fitness.*
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

private val DE = Locale.GERMANY
private fun kindLook(e: Timeline.Entry): Pair<Glyph, Color> = when (e.kind) {
    Timeline.Kind.TRAINING -> (if (e.title.contains("Kraft") || e.title.contains("Studio")) Glyph.FLAME else if (e.title == "Dehnen" || e.title == "Yoga") Glyph.SPROUT else Glyph.RUN) to Color(0xFF6CCFAE)
    Timeline.Kind.SCHLAF -> Glyph.MOON to Color(0xFF6FB3E8)
    Timeline.Kind.KOERPER -> Glyph.LEAF to Color(0xFFE2D58A)
    Timeline.Kind.TAGEBUCH -> Glyph.FLAG to Color(0xFFB9A7E8)
    Timeline.Kind.STIMMUNG -> Glyph.SMILE to Color(0xFFF4C963)
    Timeline.Kind.BESCHWERDEN -> Glyph.PULSE to Color(0xFFE9967A)
}

/** Merkt sich den Reiter, damit „Zurück“ aus einem Training wieder dort landet, wo du warst. */
private object HubReturn { var tab: String? = null }

/** Eine Zeile im Verlauf: Symbol, was, wann, Wert. */
@Composable
fun EntryRow(e: Timeline.Entry, nav: Nav, withDay: Boolean = false, tab: String? = null) {
    val p = LocalPal.current; val (g, c) = kindLook(e)
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).then(if (e.route != null) Modifier.clickable { HubReturn.tab = tab; nav.go(e.route) } else Modifier).padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(42.dp).clip(CircleShape).background(c.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) { GlyphIcon(g, c, 20.dp) }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) { T(e.title, 16, FontWeight.SemiBold, maxLines = 2); T((if (withDay) Timeline.dayName(e.date) + " · " else "") + e.sub, 13, color = p.muted, maxLines = 2) }
        if (e.value.isNotEmpty()) Column(horizontalAlignment = Alignment.End, modifier = Modifier.padding(start = 10.dp)) { T(e.value, 19, FontWeight.Medium); if (e.unit.isNotEmpty()) Lbl(e.unit) }
    }
}

/** Sieben Tage als Kreise mit Haken an Trainingstagen. Antippen wählt den Tag. */
@Composable
fun WeekStrip(d: AppData, monday: LocalDate, sel: LocalDate? = null, onDay: ((LocalDate) -> Unit)? = null) {
    val p = LocalPal.current; val t = LocalDate.now()
    val done = remember(d.workouts, monday) { (0L..6L).map { Timeline.trained(d, monday.plusDays(it)) } }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        (0L..6L).forEach { i -> val x = monday.plusDays(i); val on = done[i.toInt()]
            Column(Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).then(if (onDay != null && x <= t) Modifier.clickable { onDay(x) } else Modifier).padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.widthIn(max = 52.dp).fillMaxWidth().aspectRatio(1f).clip(CircleShape).background(if (on) Good else p.line.copy(alpha = if (x > t) 0.35f else 1f))
                    .border(2.dp, if (x == sel) p.text else if (x == t) p.muted else Color.Transparent, CircleShape), contentAlignment = Alignment.Center) { if (on) T("✓", 18, FontWeight.Bold, Color(0xFF10201A)) }
                Spacer(Modifier.height(4.dp)); T(x.dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, DE).take(2), 12, if (x == t) FontWeight.Bold else FontWeight.Normal, if (x == t) p.text else p.muted)
            } }
    }
}

/** „Zuletzt gemacht“ – auf der Startseite und im Reiter Fitness. */
@Composable
fun RecentCard(d: AppData, nav: Nav, n: Int = 3) {
    val list = rememberAsync(d) { Timeline.recent(d, n) } ?: return
    val (td, goal) = remember(d.workouts) { Activity.trainingDays(d) }
    CardBox(pad = 18.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) { T("Zuletzt gemacht", 18, FontWeight.SemiBold, modifier = Modifier.weight(1f)); Lbl("$td von $goal Trainingstagen") }
        Spacer(Modifier.height(10.dp)); WeekStrip(d, LocalDate.now().with(DayOfWeek.MONDAY)) { nav.go("verlauf") }
        Spacer(Modifier.height(6.dp))
        if (list.isEmpty()) Lbl("Noch nichts in den letzten zwei Wochen. Trainings der Uhr erscheinen hier von selbst.")
        list.forEach { EntryRow(it, nav, true) }
        Spacer(Modifier.height(6.dp)); OutlineButton("Ganzen Verlauf ansehen") { nav.go("verlauf") }
    }
}

/** Dieselbe Kurzliste auf dem Foto der Startseite, direkt unter dem Hauptthema. */
@Composable
fun RecentGlass(d: AppData, nav: Nav) {
    val list = rememberAsync(d) { Timeline.recent(d, 3) } ?: return
    if (list.isEmpty()) return
    val w = Color.White
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 14.dp).clip(RoundedCornerShape(22.dp)).background(Color.Black.copy(alpha = 0.38f)).padding(horizontal = 16.dp, vertical = 12.dp)) {
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { nav.go("verlauf") }, verticalAlignment = Alignment.CenterVertically) { T("Zuletzt gemacht", 16, FontWeight.SemiBold, w, Modifier.weight(1f)); T("Verlauf ›", 13, color = w.copy(alpha = 0.75f)) }
        list.forEach { e -> val (g, c) = kindLook(e)
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).then(if (e.route != null) Modifier.clickable { nav.go(e.route) } else Modifier).padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                GlyphIcon(g, c, 20.dp); Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) { T(e.title, 15, FontWeight.Medium, w, maxLines = 1); T(Timeline.dayName(e.date) + " · " + e.sub, 13, color = w.copy(alpha = 0.75f), maxLines = 1) }
                if (e.value.isNotEmpty()) T(e.value + if (e.unit.isNotEmpty()) " ${e.unit}" else "", 14, color = w.copy(alpha = 0.9f), modifier = Modifier.padding(start = 8.dp))
            } }
    }
}

/** Aktivität, Verlauf und Belastung auf einer Seite. */
@Composable
fun ActivityHub(d: AppData, nav: Nav, start: String) {
    var tab by remember { mutableStateOf(HubReturn.tab ?: start) }
    LaunchedEffect(Unit) { HubReturn.tab = null }
    Page {
        BackRow("Zurück", nav.back)
        Headline("Aktivität", 32)
        Segmented(listOf("Heute", "Verlauf", "Belastung"), tab) { tab = it }
        when (tab) { "Heute" -> HubToday(d, nav); "Verlauf" -> HubHistory(d, nav); else -> HubStrain(d, nav) }
        Spacer(Modifier.height(70.dp))
    }
}

@Composable
private fun Goal(label: String, now: Double, goal: Double, fmt: (Double) -> String, onClick: () -> Unit) {
    val p = LocalPal.current; val left = goal - now
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(vertical = 6.dp)) {
        Row(verticalAlignment = Alignment.Bottom) { Column(Modifier.weight(1f)) { Lbl(label); T(fmt(now), 26, FontWeight.Medium) }; T(if (left > 0) "noch ${fmt(left)}" else "Ziel erreicht ✓", 13, color = if (left > 0) p.muted else Good) }
        Spacer(Modifier.height(6.dp)); Bar((now / goal.coerceAtLeast(1.0)).toFloat(), Good, 8.dp)
    }
}

@Composable
private fun ColumnScope.HubToday(d: AppData, nav: Nav) {
    val p = LocalPal.current; val open = LocalOpen.current; val t = d.day(today())
    val act = remember(d) { Daily.activityScore(d) }; val (head, why) = remember(d) { Daily.targetText(d) }
    CardBox(pad = 18.dp) {
        act?.let { (s, _) -> Row(verticalAlignment = Alignment.CenterVertically) { T("$s", 48, FontWeight.Light); Spacer(Modifier.width(12.dp)); Column { T(statusOf(s).first, 15, FontWeight.SemiBold, statusOf(s).second); Lbl("Aktivitätswert der letzten 7 Tage") } }; Spacer(Modifier.height(4.dp)) }
        T(head, 20, FontWeight.SemiBold); T(why, 14, color = p.text.copy(alpha = 0.85f), lh = 1.4f)
    }
    CardBox(pad = 18.dp) {
        T("Bewegung heute", 17, FontWeight.SemiBold); Spacer(Modifier.height(6.dp))
        Goal("Schritte", (t.steps ?: 0L).toDouble(), Daily.goal(d, "Schritte"), { it.roundToInt().de() }) { open("Schritte") }
        Goal("Aktive Kalorien", t.activeKcal ?: 0.0, Daily.kcalTarget(d), { "${it.roundToInt().de()} kcal" }) { open("Aktive Kalorien") }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(Modifier.weight(1f).clickable { open("Distanz") }) { Lbl("Distanz"); T("${((t.distanceM ?: 0.0) / 1000).de(1)} km", 16, FontWeight.SemiBold) }
            Column(Modifier.weight(1f).clickable { open("Etagen") }) { Lbl("Etagen"); T("${(t.floors ?: 0.0).roundToInt()}", 16, FontWeight.SemiBold) }
            Column(Modifier.weight(1f)) { Lbl("Verbrauch gesamt"); T(t.totalKcal?.let { "${it.roundToInt().de()} kcal" } ?: "–", 16, FontWeight.SemiBold) }
        }
        Activity.hourly(t)?.let { h ->
            Spacer(Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically) { Lbl("In Bewegung je Stunde", modifier = Modifier.weight(1f)); T("${h.done} von ${h.of}", 13, FontWeight.SemiBold) }
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) { h.hours.forEach { ok -> Box(Modifier.weight(1f).height(20.dp).clip(RoundedCornerShape(6.dp)).background(when (ok) { true -> Good; false -> p.line; null -> p.line.copy(alpha = 0.35f) })) } }
            Row(Modifier.fillMaxWidth().padding(top = 3.dp)) { Lbl("9 Uhr", modifier = Modifier.weight(1f)); Lbl("17 Uhr") }
        }
    }
    val list = rememberAsync(d) { Timeline.entries(d, LocalDate.now(), LocalDate.now()).filter { it.title != "Nacht" } }.orEmpty()
    CardBox(pad = 18.dp) {
        T("Heute gemacht", 17, FontWeight.SemiBold)
        if (list.isEmpty()) Lbl("Noch nichts eingetragen oder aufgezeichnet.")
        list.forEach { EntryRow(it, nav, tab = "Heute") }
        Spacer(Modifier.height(6.dp)); OutlineButton("Etwas nachtragen") { nav.go("nachtragen:Training") }
    }
    act?.let { (_, parts) -> var all by remember { mutableStateOf(false) }
        CardBox(pad = 18.dp) {
            T("Was deinen Aktivitätswert bestimmt", 17, FontWeight.SemiBold)
            if (!all) Lbl("Hier ist am meisten drin:"); Spacer(Modifier.height(4.dp))
            (if (all) parts else parts.sortedBy { it.score }.take(2)).forEach { c -> ContribRow(c.name, c.value, c.score) }
            T(if (all) "Weniger zeigen" else "Alle ${parts.size} zeigen", 14, FontWeight.SemiBold, p.accentText, Modifier.clip(RoundedCornerShape(10.dp)).clickable { all = !all }.padding(vertical = 8.dp))
        } }
}

@Composable
private fun ColumnScope.HubHistory(d: AppData, nav: Nav) {
    val p = LocalPal.current; val t = LocalDate.now()
    var mode by remember { mutableStateOf("Woche") }; var back by remember { mutableStateOf(0L) }
    var metric by remember { mutableStateOf(Timeline.Metric.TAGE) }; var filter by remember { mutableStateOf("Alles") }; var sel by remember { mutableStateOf<LocalDate?>(null) }
    val week = mode == "Woche"
    val from = if (week) t.with(DayOfWeek.MONDAY).minusWeeks(back) else t.withDayOfMonth(1).minusMonths(back)
    val to = if (week) from.plusDays(6) else from.plusMonths(1).minusDays(1)
    val prevFrom = if (week) from.minusWeeks(1) else from.minusMonths(1)
    CardBox(pad = 18.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                T(if (week) (when (back) { 0L -> "Diese Woche"; 1L -> "Letzte Woche"; else -> "${from.dayOfMonth}.${from.monthValue}. – ${to.dayOfMonth}.${to.monthValue}." }) else from.format(DateTimeFormatter.ofPattern("MMMM yyyy", DE)), 19, FontWeight.SemiBold)
                T(if (week) "Monat zeigen" else "Woche zeigen", 13, FontWeight.SemiBold, p.accentText, Modifier.clip(RoundedCornerShape(8.dp)).clickable { mode = if (week) "Monat" else "Woche"; back = 0; sel = null }.padding(vertical = 4.dp))
            }
            RoundBtn("‹") { back++; sel = null }; Spacer(Modifier.width(8.dp))
            if (back > 0) RoundBtn("›") { back--; sel = null } else Spacer(Modifier.width(44.dp))
        }
        Spacer(Modifier.height(10.dp))
        val goal = Daily.base(d, "Trainingstage").roundToInt(); val sum = remember(d, from, metric, mode) { Timeline.total(d, from, to, metric) }; val prev = remember(d, from, metric, mode) { Timeline.total(d, prevFrom, from.minusDays(1), metric) }
        if (metric == Timeline.Metric.TAGE) Row(verticalAlignment = Alignment.Bottom) { T("${sum.roundToInt()}", 44, FontWeight.Medium); T(if (week) " von $goal Trainingstagen" else " Trainingstage", 16, FontWeight.SemiBold, modifier = Modifier.padding(bottom = 9.dp)) }
        else T(Timeline.fmt(sum, metric), 36, FontWeight.Medium)
        Lbl((if (week) "Woche davor: " else "Monat davor: ") + Timeline.fmt(prev, metric) + if (metric == Timeline.Metric.TAGE) " Trainingstage" else "")
        Spacer(Modifier.height(12.dp))
        if (!week) MonthGrid(d, from, sel) { sel = if (sel == it) null else it }
        else if (metric == Timeline.Metric.TAGE) WeekStrip(d, from, sel) { sel = if (sel == it) null else it }
        else { val days = (0L..6L).map { from.plusDays(it) }
            Bars(days.map { if (it > t) null else Timeline.value(d, it, metric) }, days.map { if (it == t) "Heute" else it.dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, DE).take(2) }, Good, height = 90.dp, fmt = { v -> when (metric) { Timeline.Metric.DAUER -> hm(v); Timeline.Metric.DISTANZ, Timeline.Metric.LAST -> v.de(1); else -> v.roundToInt().de() } }) }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) { Timeline.Metric.entries.forEach { m -> Chip(m.label, m == metric) { metric = m } } }
    }
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) { Timeline.FILTERS.forEach { f -> Chip(f, f == filter) { filter = f } } }
    val list = rememberAsync(listOf(d, from, filter, sel, mode)) { Timeline.entries(d, sel ?: from, sel ?: minOf(to, t), filter) } ?: return
    if (list.isEmpty()) Lbl(if (sel != null) "An diesem Tag ist nichts eingetragen." else "In diesem Zeitraum ist nichts eingetragen.")
    list.groupBy { it.date }.forEach { (k, l) ->
        T(Timeline.dayName(k), 17, FontWeight.SemiBold, modifier = Modifier.padding(top = 6.dp, start = 4.dp))
        CardBox(pad = 14.dp) { l.forEach { EntryRow(it, nav, tab = "Verlauf") } }
    }
    if (!week) RecordsCard(d)
}

@Composable
private fun Chip(label: String, on: Boolean, onClick: () -> Unit) { val p = LocalPal.current
    Box(Modifier.clip(RoundedCornerShape(18.dp)).background(if (on) p.text else p.line).clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 9.dp)) { T(label, 14, if (on) FontWeight.SemiBold else FontWeight.Normal, if (on) p.bg else p.text) } }

@Composable
private fun MonthGrid(d: AppData, month: LocalDate, sel: LocalDate?, onDay: (LocalDate) -> Unit) {
    val p = LocalPal.current; val t = LocalDate.now(); val off = month.dayOfWeek.value - 1; val len = month.lengthOfMonth()
    val done = remember(d.workouts, month) { (0 until len).map { Timeline.trained(d, month.plusDays(it.toLong())) } }
    Row { listOf("Mo", "Di", "Mi", "Do", "Fr", "Sa", "So").forEach { T(it, 12, color = p.muted, modifier = Modifier.weight(1f), align = TextAlign.Center) } }
    (0 until (off + len + 6) / 7).forEach { r -> Row { (0..6).forEach { c -> val i = r * 7 + c - off
        Box(Modifier.weight(1f).padding(3.dp), contentAlignment = Alignment.Center) { if (i in 0 until len) { val x = month.plusDays(i.toLong())
            Box(Modifier.size(38.dp).clip(CircleShape).background(if (done[i]) Good else Color.Transparent).border(2.dp, if (x == sel) p.text else if (x == t) p.muted else Color.Transparent, CircleShape).clickable(enabled = x <= t) { onDay(x) }, contentAlignment = Alignment.Center) {
                T("${i + 1}", 14, if (done[i]) FontWeight.Bold else FontWeight.Normal, if (done[i]) Color(0xFF10201A) else if (x > t) p.muted.copy(alpha = 0.5f) else p.text) } } } } } }
}

@Composable
private fun ColumnScope.HubStrain(d: AppData, nav: Nav) {
    val p = LocalPal.current; val t = d.day(today()); val open = LocalOpen.current
    val st = remember(d) { Insights.status(d) }; val tg = remember(d) { Insights.strainTarget(d, t.form) }; val s = Insights.strain(t.trimpAll)
    val cardio = remember(d) { Activity.cardioWeek(d) }
    val days = (6L downTo 0L).map { LocalDate.now().minusDays(it) }
    CardBox(pad = 18.dp, onClick = { open("Belastung") }) {
        T("Heute", 17, FontWeight.SemiBold); Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Ring(((s ?: 0.0) / 21).toFloat(), p.blue, 100.dp, 10.dp) { Column(horizontalAlignment = Alignment.CenterHorizontally) { T(s?.de(1) ?: "–", 25, FontWeight.Bold); Lbl("von 21") } }
            Spacer(Modifier.width(18.dp))
            Column(Modifier.weight(1f)) { Lbl("Ziel heute"); T("${tg.low.de(0)} bis ${tg.high.de(0)}", 22, FontWeight.Bold); T(tg.text, 14, lh = 1.35f) }
        }
        if (s == null) { Spacer(Modifier.height(8.dp)); Lbl("Für heute liegt noch kein Tagespuls vor. Er kommt mit dem nächsten Abgleich von der Uhr.") }
        Spacer(Modifier.height(14.dp))
        Row { Column(Modifier.weight(1f)) { Lbl("Erholung"); T(if (st.recoveryH == 0) "abgeschlossen" else "noch ${st.recoveryH} Std.", 17, FontWeight.SemiBold, if (st.recoveryH == 0) Good else p.text) }
            Column(Modifier.weight(1f)) { Lbl("Cardio diese Woche"); T("${cardio.minutes} von ${cardio.goal} Min.", 17, FontWeight.SemiBold, if (cardio.minutes >= cardio.goal) Good else p.text) } }
    }
    CardBox(pad = 18.dp, border = when (st.name) { "Überlastung", "Angestrengt", "Abbau" -> p.warn; else -> null }) {
        T("Letzte 7 Tage: ${st.name}", 17, FontWeight.SemiBold); T(st.text, 14, lh = 1.4f, modifier = Modifier.padding(top = 4.dp)); Spacer(Modifier.height(12.dp))
        Bars(days.map { Insights.strain(d.day(it.toString()).trimpAll) }, days.map { if (it == LocalDate.now()) "Heute" else it.dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, DE).take(2) }, p.blue, height = 90.dp)
        st.ratio?.let { r -> Spacer(Modifier.height(8.dp)); Lbl("${(r * 100).roundToInt()} % deiner üblichen Wochenbelastung · günstig sind 85 bis 130 %") }
    }
    var more by remember { mutableStateOf(false) }
    if (!more) OutlineButton("Mehr Details") { more = true }
    else {
        if (st.focus.isNotEmpty()) CardBox(pad = 18.dp) {
            T("Wie du trainierst · 4 Wochen", 17, FontWeight.SemiBold); Spacer(Modifier.height(8.dp))
            listOf(Triple("Locker", st.focus[0], 0.70), Triple("Zügig", st.focus[1], 0.22), Triple("Sehr hart", st.focus[2], 0.08)).forEachIndexed { i, (n, v, goal) ->
                Row { T(n, 14, FontWeight.SemiBold, modifier = Modifier.weight(1f)); T("${(v * 100).roundToInt()} %", 14); Lbl("  Ziel ${(goal * 100).roundToInt()} %") }
                Bar(v.toFloat(), listOf(p.blue2, p.accent, p.warn)[i]); Spacer(Modifier.height(8.dp)) }
            Lbl(when { st.focus[0] < 0.55 -> "Zu wenig lockere Grundlage – mehr ruhige Einheiten in Zone 2."; st.focus[1] < 0.12 -> "Es fehlen zügige Einheiten. Eine pro Woche bringt Fortschritt, sobald du erholt bist."; st.focus[2] > 0.15 -> "Viel sehr intensives Training – das kostet Erholung."; else -> "Gut verteilt." })
        }
        BalanceCard(d)
        CardBox(pad = 18.dp, onClick = { open("VO2max") }) {
            T("Ausdauer (VO₂max)", 17, FontWeight.SemiBold); T(st.vo2?.de(1) ?: "–", 28, FontWeight.Bold)
            st.vo2?.let { Lbl(Daily.endurance(it) + if (st.vo2Estimated) " · geschätzt aus Ruhepuls und Alter" else "") }
            if (Insights.age(d.settings) == null) Lbl("Trag dein Geburtsjahr in den Einstellungen ein, dann werden Zonen und VO₂max genauer.", p.warn)
        }
    }
}
