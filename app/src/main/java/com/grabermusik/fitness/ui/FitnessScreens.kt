package com.grabermusik.fitness.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Looper
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.grabermusik.fitness.*
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID
import kotlin.math.roundToInt

fun workoutDate(w: Workout): LocalDateTime = Instant.ofEpochMilli(w.start).atZone(ZoneId.systemDefault()).toLocalDateTime()
fun workoutTitle(w: Workout) = w.sport + (w.distanceKm?.let { " · ${it.de(1)} km" } ?: "")
fun workoutSub(w: Workout): String {
    val dt = workoutDate(w); val d = dt.toLocalDate()
    val day = when (d) { LocalDate.now() -> "Heute"; LocalDate.now().minusDays(1) -> "Gestern"; else -> d.format(DateTimeFormatter.ofPattern("EE, d. MMM", Locale.GERMANY)) }
    return "$day · ${w.durationMin.roundToInt()} min" + (w.avgHr?.let { " · Ø ${it.roundToInt()} bpm" } ?: "") + " · ${w.source}"
}

fun Modifier.clickableNoRipple(onClick: () -> Unit): Modifier = this.heightIn(min = 44.dp).clickable(onClick = onClick)

@Composable
fun TrainingStart(vm: MainVm, d: AppData, act: Actions, nav: Nav) {
    val p = LocalPal.current
    var sport by remember { mutableStateOf(d.settings.favorites.firstOrNull() ?: "Laufen") }
    val (fields, note) = fieldsOf(sport)
    val ms = Plan.nextMile(sport, d.workouts)
    Page {
        BackRow("Fitness", nav.back)
        H1("Training")
        Row { Lbl("Favoriten", modifier = Modifier.weight(1f)); T("Alle Sportarten", 12, FontWeight.SemiBold, p.accentText, Modifier.clickableNoRipple { nav.go("sportarten") }) }
        Pills((d.settings.favorites + d.settings.customSports).distinct(), { it == sport }) { sport = it }
        CardBox(pad = 14.dp) {
            Lbl("Das wird erfasst")
            Spacer(Modifier.height(8.dp))
            Pills(fields, { false }) { }
            Spacer(Modifier.height(8.dp)); Lbl(note)
            if (ms != null) {
                Spacer(Modifier.height(12.dp)); HorizontalDividerLine(); Spacer(Modifier.height(10.dp))
                Row { T("Nächster Meilenstein: ${ms.mile.label}", 13, FontWeight.SemiBold, modifier = Modifier.weight(1f)); Lbl("${(ms.frac * 100).roundToInt()} %") }
                Spacer(Modifier.height(8.dp)); Bar(ms.frac.toFloat()); Spacer(Modifier.height(6.dp)); Lbl(ms.haveText)
            }
        }
        CardBox(pad = 14.dp, border = p.accent) {
            T("Auf der Uhr starten", 16, FontWeight.SemiBold)
            Lbl("Trainings laufen ausschließlich auf der Pixel Watch: Fitness-App öffnen, zu „Training“ wischen und $sport wählen. Deine Favoriten stehen dort ganz oben.")
            Spacer(Modifier.height(6.dp))
            Lbl("Die Uhr misst Puls, Zonen, GPS und Kalorien und sagt Zwischenstände an. Nach dem Ende erscheint das Training automatisch hier.")
        }
        OutlineButton("Training von Hand nachtragen") { nav.go("nachtragen:Training") }
    }
}

private val ZoneColors = listOf(androidx.compose.ui.graphics.Color(0xFF63C3F2), androidx.compose.ui.graphics.Color(0xFF7ACF7F), androidx.compose.ui.graphics.Color(0xFFF2B84B), androidx.compose.ui.graphics.Color(0xFFE57368))

/** Pulskurve eines Trainings, in der Farbe der jeweiligen Zone. Antippen zeigt Uhrzeit und Puls. */
@Composable
private fun WorkoutPulse(w: Workout) {
    val p = LocalPal.current; val v = w.hr.filter { it > 0 }
    val lo = (v.min() - 8).toFloat(); val hi = (maxOf(v.max() + 8, (w.zoneLim.firstOrNull() ?: 0) + 5)).toFloat(); val n = (w.hr.size - 1).coerceAtLeast(1)
    fun clock(i: Int) = java.time.Instant.ofEpochMilli(w.start + i * w.hrStep * 1000L).atZone(java.time.ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("HH:mm"))
    Row {
        ScrubBox(w.hr.mapIndexed { i, x -> if (x > 0) i.toFloat() / n else null }, { i -> clock(i) + " · ${w.hr[i]} bpm" }, Modifier.weight(1f).height(170.dp)) {
            androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                fun y(b: Float) = size.height * (1 - (b - lo) / (hi - lo))
                fun x(i: Int) = size.width * i / n
                w.zoneLim.forEachIndexed { i, l -> if (l > lo && l < hi) drawLine(ZoneColors[i + 1].copy(alpha = 0.6f), androidx.compose.ui.geometry.Offset(0f, y(l.toFloat())), androidx.compose.ui.geometry.Offset(size.width, y(l.toFloat())), 1.dp.toPx(), pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(4f, 10f))) }
                val pts = w.hr.withIndex().filter { it.value > 0 }
                pts.zipWithNext().forEach { (a, b) -> if ((b.index - a.index) * w.hrStep <= 360) drawLine(ZoneColors[w.zoneLim.count { (a.value + b.value) / 2 >= it }.coerceAtMost(3)], androidx.compose.ui.geometry.Offset(x(a.index), y(a.value.toFloat())), androidx.compose.ui.geometry.Offset(x(b.index), y(b.value.toFloat())), 2.5.dp.toPx(), androidx.compose.ui.graphics.StrokeCap.Round) }
            }
        }
        Column(Modifier.height(170.dp).padding(start = 6.dp), verticalArrangement = Arrangement.SpaceBetween) { Lbl("${hi.toInt()}"); Lbl("${lo.toInt()}") }
    }
    Row(Modifier.fillMaxWidth().padding(top = 6.dp, end = 30.dp)) { Lbl(clock(0), modifier = Modifier.weight(1f)); Lbl(clock(n)) }
    if (w.zoneLim.size == 3) { Spacer(Modifier.height(4.dp)); Lbl("Mittel ab ${w.zoneLim[0]}, Intensiv ab ${w.zoneLim[1]}, Höchstleistung ab ${w.zoneLim[2]} bpm", color = p.muted) }
}

@Composable
fun WorkoutDetail(vm: MainVm, d: AppData, id: String, nav: Nav) {
    val p = LocalPal.current
    val w = d.workouts.firstOrNull { it.id == id } ?: run { Page { BackRow("Fitness", nav.back); Lbl("Training nicht gefunden.") }; return }
    val dt = workoutDate(w)
    val ms = Plan.milestones(w.sport, d.workouts)
    val before = Plan.milestones(w.sport, d.workouts.filter { it.id != w.id })
    val newMiles = ms.filterIndexed { i, m -> m.done && !before[i].done }
    Page {
        BackRow("Fitness", nav.back)
        H1(w.sport)
        Lbl("${dt.format(DateTimeFormatter.ofPattern("EEEE, d. MMMM, HH:mm", Locale.GERMANY))} · ${w.source}")
        newMiles.forEach { m -> CardBox(Modifier.rise(0), pad = 14.dp, border = p.accent) { T("Neuer Meilenstein", 13, FontWeight.SemiBold, p.accentText); T(m.mile.label, 18, FontWeight.Bold) } }
        CardBox(Modifier.rise(1)) {
            val pace = if ((w.distanceKm ?: 0.0) > 0.05) w.durationMin / w.distanceKm!! else null
            // Nur zeigen, was es gibt: auf dem Heimtrainer sind Strecke und Tempo leer oder ein Messrest
            val cells = listOf(
                (w.distanceKm?.takeIf { it > 0.05 }?.let { "${it.de(1)} km" } ?: "–") to "Distanz", dur(w.durationMin) to "Dauer",
                (pace?.let { if (sportDef(w.sport)?.speed == true) "${(60 / it).de(1)} km/h" else "%d:%02d".format(it.toInt(), ((it % 1) * 60).toInt()) } ?: "–") to (if (sportDef(w.sport)?.speed == true) "Tempo" else "min/km"),
                (w.avgHr?.roundToInt()?.toString() ?: "–") to "Ø Puls", (w.maxHr?.roundToInt()?.toString() ?: "–") to "Max. Puls", (w.kcal?.roundToInt()?.de() ?: "–") to "aktive kcal",
            ).filter { it.first != "–" }
            val per = if (cells.size == 4) 2 else 3
            cells.chunked(per).forEachIndexed { i, row ->
                if (i > 0) Spacer(Modifier.height(12.dp))
                Row { row.forEach { (v, l) -> Column(Modifier.weight(1f)) { T(v, 20, FontWeight.SemiBold); Lbl(l) } }; repeat(per - row.size) { Spacer(Modifier.weight(1f)) } }
            }
            w.sets?.let { Spacer(Modifier.height(10.dp)); Lbl("$it " + when (sportDef(w.sport)?.counter) { "Runde" -> "Runden"; "Route" -> "Routen"; "Abfahrt" -> "Abfahrten"; "Loch" -> "Löcher"; else -> "Sätze" }) }
        }
        if (w.hr.count { it > 0 } >= 3) CardBox(pad = 16.dp) {
            T("Puls im Verlauf", 17, FontWeight.SemiBold); Spacer(Modifier.height(10.dp)); WorkoutPulse(w)
        }
        if (w.zones.size == 4) CardBox(pad = 16.dp) {
            val sum = w.zones.sum().coerceAtLeast(0.1)
            T("Zeit in jeder Zone", 17, FontWeight.SemiBold)
            w.zones.indices.reversed().forEach { i -> Spacer(Modifier.height(12.dp))
                T("${Pulse.NAMES[i]} · ${(w.zones[i] / sum * 100).roundToInt()} % · ${w.zones[i].roundToInt()} Min.", 14, FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp)); Box(Modifier.fillMaxWidth().height(14.dp).clip(RoundedCornerShape(7.dp)).background(p.line2)) { Box(Modifier.fillMaxWidth((w.zones[i] / sum).toFloat().coerceIn(0f, 1f)).fillMaxHeight().clip(RoundedCornerShape(7.dp)).background(ZoneColors[i])) } }
            Spacer(Modifier.height(14.dp))
            Row { listOf(w.azm to "Zonenminuten", w.load to "Cardio-Belastung").forEach { (v, l) -> Column(Modifier.weight(1f)) { T(v?.roundToInt()?.toString() ?: "–", 20, FontWeight.SemiBold); Lbl(l) } } }
        }
        else if (w.zoneMin.isNotEmpty()) CardBox(pad = 14.dp) {
            Lbl("Minuten in Pulszonen"); Spacer(Modifier.height(8.dp))
            val cols = listOf(p.line2, p.blue2, p.blue, p.accent, p.warn)
            Row(Modifier.fillMaxWidth().height(12.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) { w.zoneMin.forEachIndexed { i, m -> if (m > 0) Box(Modifier.weight(m.toFloat()).fillMaxHeight().clip(RoundedCornerShape(4.dp)).background(cols[i.coerceAtMost(4)])) } }
            Spacer(Modifier.height(6.dp)); Row { w.zoneMin.forEachIndexed { i, m -> Lbl("Z${i + 1} · ${m.roundToInt()}", modifier = Modifier.weight(1f)) } }
        }
        Plan.nextMile(w.sport, d.workouts)?.let { m -> CardBox(pad = 14.dp, onClick = { nav.go("erfolge") }) {
            Row { T("Nächster Meilenstein: ${m.mile.label}", 13, FontWeight.SemiBold, modifier = Modifier.weight(1f)); Lbl("${(m.frac * 100).roundToInt()} %") }
            Spacer(Modifier.height(8.dp)); Bar(m.frac.toFloat()); Spacer(Modifier.height(6.dp)); Lbl(m.haveText)
        } }
        CardBox(pad = 14.dp) {
            T("Wie anstrengend war es?", 15, FontWeight.SemiBold); Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { (1..5).forEach { n -> Pill("$n", w.rpe == n, Modifier.weight(1f)) { vm.update { a -> a.copy(workouts = a.workouts.map { if (it.id == w.id) it.copy(rpe = n) else it }) } } } }
            Spacer(Modifier.height(8.dp))
            Lbl(w.rpe?.let { "$it von 5, ${listOf("", "sehr leicht", "leicht", "mittel", "hart", "sehr hart")[it]}. Fließt in deine Trainingsbelastung ein." } ?: "Tippe eine Zahl an.")
        }
        w.note?.takeIf { it.isNotBlank() }?.let { CardBox(pad = 14.dp) { Lbl("Notiz"); T(it, 14) } }
        SportPicker("Sportart ändern (jetzt: ${w.sport})") { n ->
            vm.update { a -> a.copy(workouts = a.workouts.map { if (it.id == w.id) it.copy(sport = n) else it }, sportOverride = a.sportOverride + (w.id to n)) }
            vm.toast = "Als $n gespeichert"
        }
        val ctx = androidx.compose.ui.platform.LocalContext.current
        BigButton("Als Bild teilen") {
            val pace = if ((w.distanceKm ?: 0.0) > 0.05) w.durationMin / w.distanceKm!! else null
            val stats = listOfNotNull("Zeit" to dur(w.durationMin), pace?.let { "Tempo" to "%d:%02d /km".format(it.toInt(), ((it % 1) * 60).toInt()) },
                w.avgHr?.let { "Ø Puls" to "${it.roundToInt()} bpm" }, w.kcal?.let { "Kalorien" to "${it.roundToInt()} kcal" })
            val (big, unit) = w.distanceKm?.takeIf { it > 0.05 }?.let { it.de(2) to "km" } ?: (w.durationMin.roundToInt().toString() to "min")
            ShareCard.share(ctx, p.accent.toArgbInt(), newMiles.firstOrNull()?.let { "Neuer Meilenstein · ${it.mile.label}" } ?: dt.format(DateTimeFormatter.ofPattern("EEEE, d. MMMM", Locale.GERMANY)), w.sport, big, unit, stats)
        }
        if (!w.id.startsWith("hc-")) OutlineButton("Training löschen") { vm.remove("Training gelöscht", { a -> if (a.workouts.any { it.id == w.id }) a else a.copy(workouts = (a.workouts + w).sortedByDescending { it.start }) }) { a -> a.copy(workouts = a.workouts.filter { it.id != w.id }) }; nav.back() }
    }
}

@Composable
fun AddEntry(vm: MainVm, d: AppData, start: String, nav: Nav) {
    var mode by remember { mutableStateOf(start) }
    var sport by remember { mutableStateOf("Laufen") }
    var date by remember { mutableStateOf(today()) }
    var time by remember { mutableStateOf(LocalTime.now().withSecond(0).withNano(0).toString()) }
    var dur by remember { mutableStateOf("45") }
    var dist by remember { mutableStateOf("") }
    var kcal by remember { mutableStateOf("") }
    var hr by remember { mutableStateOf("") }
    var weight by remember { mutableStateOf("") }
    var fat by remember { mutableStateOf("") }
    var rhr by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    val scale = remember { mutableStateMapOf<String, String>() }
    Page {
        BackRow("Zurück", nav.back)
        H1("Nachtragen")
        Segmented(listOf("Training", "Messwert"), mode) { mode = it }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val ctx = androidx.compose.ui.platform.LocalContext.current; val dd = LocalDate.parse(date); val tt = LocalTime.parse(time)
            OutlineButton(when (date) { today() -> "Heute"; dateMinus(today(), 1) -> "Gestern"; else -> fmtDate(date) }, Modifier.weight(1f)) {
                android.app.DatePickerDialog(ctx, { _, y, m, day -> date = LocalDate.of(y, m + 1, day).toString() }, dd.year, dd.monthValue - 1, dd.dayOfMonth).apply { datePicker.maxDate = System.currentTimeMillis() }.show() }
            OutlineButton("%02d:%02d Uhr".format(tt.hour, tt.minute), Modifier.weight(1f)) { android.app.TimePickerDialog(ctx, { _, h, m -> time = LocalTime.of(h, m).toString() }, tt.hour, tt.minute, true).show() }
        }
        if (mode == "Training") {
            Pills((mySports(d) + d.settings.customSports + sport).distinct().take(14), { it == sport }) { sport = it }
            SportPicker("Andere Sportart wählen") { sport = it }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Field("Dauer in Minuten", dur, { dur = it }, Modifier.weight(1f), KeyboardType.Number)
                Field("Distanz in km", dist, { dist = it }, Modifier.weight(1f), KeyboardType.Decimal)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Field("Kalorien", kcal, { kcal = it }, Modifier.weight(1f), KeyboardType.Number)
                Field("Ø Puls", hr, { hr = it }, Modifier.weight(1f), KeyboardType.Number)
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Field("Gewicht in kg", weight, { weight = it }, Modifier.weight(1f), KeyboardType.Decimal)
                Field("Körperfett in %", fat, { fat = it }, Modifier.weight(1f), KeyboardType.Decimal)
            }
            Field("Ruhepuls", rhr, { rhr = it }, keyboard = KeyboardType.Number)
            ScaleEntry(scale)
            Lbl("Wird als „Eigene Eingabe“ gespeichert. Welche Quelle zählt, legst du unter Quellen fest.")
        }
        Field("Notiz", note, { note = it }, singleLine = false)
        BigButton("Speichern") {
            val ld = try { LocalDate.parse(date.trim()) } catch (e: Exception) { null }
            val lt = try { LocalTime.parse(time.trim()) } catch (e: Exception) { LocalTime.NOON }
            if (ld == null) { vm.toast = "Datum bitte als JJJJ-MM-TT"; return@BigButton }
            if (mode == "Training") {
                val m = parseDe(dur) ?: run { vm.toast = "Dauer fehlt"; return@BigButton }
                val w = Workout("m-" + UUID.randomUUID(), sport, ld.atTime(lt).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(), m, parseDe(dist), parseDe(kcal) ?: estimateKcal(sport, m, currentWeight(d)), parseDe(hr), null, "Eigene Eingabe", note = note)
                vm.update { it.copy(workouts = WorkoutMerge.dedupe(listOf(w) + it.workouts)) }
            } else {
                val ms = Measure(ld.toString(), lt.toString(), parseDe(weight), parseDe(fat), parseDe(rhr), note, comp = scale.mapNotNull { (k, v) -> parseDe(v)?.let { k to it } }.toMap())
                if (ms.weight == null && ms.bodyFat == null && ms.restingHr == null) { vm.toast = "Bitte einen Wert eintragen"; return@BigButton }
                vm.update { it.copy(measures = it.measures + ms) }
            }
            vm.toast = "Gespeichert"; nav.back()
        }
    }
}

/** Aufklappbare Auswahl aus allen Sportarten, nach Gruppen und mit Suche. */
@Composable
fun SportPicker(label: String, onPick: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    var q by remember { mutableStateOf("") }
    OutlineButton(if (open) "Schließen" else label) { open = !open }
    if (open) CardBox(pad = 12.dp) {
        Field("Suchen", q, { q = it })
        SPORT_GROUPS.forEach { g ->
            val list = SPORT_CATALOG.filter { it.group == g && (q.isBlank() || it.name.contains(q.trim(), true)) }.map { it.name }
            if (list.isNotEmpty()) { Spacer(Modifier.height(8.dp)); Lbl(g); Spacer(Modifier.height(4.dp)); Pills(list, { false }) { onPick(it); open = false; q = "" } }
        }
    }
}

@Composable
fun SportsScreen(vm: MainVm, d: AppData, nav: Nav) {
    val p = LocalPal.current
    var custom by remember { mutableStateOf("") }
    var q by remember { mutableStateOf("") }
    fun toggle(s: String) = vm.update { it.copy(settings = it.settings.copy(favorites = if (s in it.settings.favorites) it.settings.favorites - s else it.settings.favorites + s)) }
    Page {
        BackRow("Zurück", nav.back)
        H1("Sportarten")
        Lbl("${SPORT_CATALOG.size} Aktivitäten in ${SPORT_GROUPS.size} Gruppen. Angetippte Sportarten sind Favoriten: Sie stehen beim Start auf Handy und Uhr ganz oben, und der Trainingsplan baut sie ein.")
        Field("Suchen, z. B. Tennis", q, { q = it })
        SPORT_GROUPS.forEach { g ->
            val list = SPORT_CATALOG.filter { it.group == g && (q.isBlank() || it.name.contains(q.trim(), true)) }
            if (list.isNotEmpty()) CardBox(pad = 12.dp) {
                Row { T(g, 15, FontWeight.SemiBold, modifier = Modifier.weight(1f)); Lbl("${list.count { it.name in d.settings.favorites }} Favoriten") }
                Spacer(Modifier.height(8.dp))
                Pills(list.map { it.name }, { it in d.settings.favorites }) { toggle(it) }
            }
        }
        if (d.settings.customSports.isNotEmpty()) CardBox(pad = 12.dp) {
            T("Eigene", 15, FontWeight.SemiBold); Spacer(Modifier.height(8.dp))
            Pills(d.settings.customSports, { it in d.settings.favorites }) { toggle(it) }
        }
        CardBox(pad = 14.dp) {
            T("Radfahrten der Pixel Watch zählen als", 15, FontWeight.SemiBold)
            Lbl("Die Uhr kennt nur „Radfahren“. Fährst du meist E-Bike, stell es hier um – dann stimmen Kalorien und Meilensteine.")
            Spacer(Modifier.height(8.dp))
            Pills(listOf("Radfahren", "E-Bike", "Rennrad", "Gravelbike", "Mountainbike", "E-Mountainbike"), { it == d.settings.bikeAs }) { b -> vm.update { it.copy(settings = it.settings.copy(bikeAs = b)) }; vm.sync() }
        }
        CardBox(pad = 14.dp) {
            T("Eigene Aktivität anlegen", 15, FontWeight.SemiBold); Spacer(Modifier.height(8.dp))
            Field("Name, z. B. Kegeln", custom, { custom = it })
            Spacer(Modifier.height(8.dp))
            BigButton("Anlegen", enabled = custom.isNotBlank()) {
                val n = custom.trim(); vm.update { it.copy(settings = it.settings.copy(customSports = (it.settings.customSports + n).distinct(), favorites = (it.settings.favorites + n).distinct())) }; custom = ""
            }
        }
        Lbl("Auto-Pause auf der Uhr")
        CardBox(pad = 12.dp) { Toggle("Auto-Pause", "Stoppt an der Ampel und startet von selbst", d.settings.autoPause) { v -> vm.update { it.copy(settings = it.settings.copy(autoPause = v)) } } }
    }
}

@Composable fun HorizontalDividerLine() = Box(Modifier.fillMaxWidth().height(1.dp).background(LocalPal.current.line))
