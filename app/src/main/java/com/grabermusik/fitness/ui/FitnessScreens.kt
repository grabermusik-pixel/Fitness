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

@Composable
fun FitnessTab(vm: MainVm, d: AppData, nav: Nav) {
    val p = LocalPal.current
    val since = LocalDate.now().minusDays(6).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
    val week = d.workouts.filter { it.start >= since }
    val days = (6L downTo 0L).map { LocalDate.now().minusDays(it) }
    val form = d.day(today()).form
    Page {
        Row(verticalAlignment = Alignment.CenterVertically) {
            H1("Fitness", Modifier.weight(1f))
            Box(Modifier.height(48.dp).clip(RoundedCornerShape(24.dp)).border(1.dp, p.line2, RoundedCornerShape(24.dp)).clickable { nav.go("verlauf") }.padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
                T("Verlauf", 14, FontWeight.SemiBold)
            }
            Spacer(Modifier.width(8.dp))
            CircleBtn(Icons.Filled.Add, true, "Training nachtragen") { nav.go("nachtragen:Training") }
        }
        StrainCard(d, nav, Modifier.rise(0))
        RunCoachCard(d, nav)
        if (week.isNotEmpty()) CardBox(Modifier.rise(0)) {
            Lbl("Letzte 7 Tage")
            Spacer(Modifier.height(8.dp))
            Row {
                listOf(week.size.toString() to "Trainings", hm(week.sumOf { it.durationMin }) to "Stunden", week.sumOf { it.distanceKm ?: 0.0 }.de(1) to "km", week.sumOf { it.kcal ?: 0.0 }.roundToInt().de() to "kcal").forEach { (v, l) ->
                    Column(Modifier.weight(1f)) { T(v, 18, FontWeight.SemiBold); Lbl(l) }
                }
            }
            Spacer(Modifier.height(12.dp))
            Bars(days.map { day -> week.filter { workoutDate(it).toLocalDate() == day }.sumOf { it.durationMin }.takeIf { it > 0 } }, days.map { if (it == LocalDate.now()) "Heute" else it.dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, Locale.GERMANY).take(2) }, p.accent, height = 84.dp)
        }
        val zones = week.flatMap { it.zoneMin.withIndex() }.groupBy { it.index }.mapValues { e -> e.value.sumOf { it.value } }
        if (zones.isNotEmpty()) CardBox(Modifier.rise(1), pad = 14.dp) {
            Lbl("Minuten in Pulszonen")
            Spacer(Modifier.height(10.dp))
            val cols = listOf(p.line2, p.blue2, p.blue, p.accent, p.warn)
            Row(Modifier.fillMaxWidth().height(12.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                (0..4).forEach { i -> val m = zones[i] ?: 0.0; if (m > 0) Box(Modifier.weight(m.toFloat()).fillMaxHeight().clip(RoundedCornerShape(4.dp)).background(cols[i])) }
            }
            Spacer(Modifier.height(6.dp))
            Row { (0..4).forEach { i -> Lbl("Z${i + 1} · ${(zones[i] ?: 0.0).roundToInt()}", modifier = Modifier.weight(1f)) } }
        }
        if (form != null) CardBox(Modifier.rise(2), onClick = { nav.go("form") }, pad = 14.dp) {
            Lbl("Empfehlung aus deiner Tagesform")
            T(when { form == null -> "Noch keine Tagesform. Locker trainieren geht immer."; form >= 85 -> "Tagesform $form: Heute ist ein intensives Training drin."; form >= 70 -> "Tagesform $form: Normales Training passt."; else -> "Tagesform $form: Heute lieber locker oder Ruhe." }, 14, FontWeight.SemiBold)
        }
        Box(Modifier.rise(3)) { BigButton("Training starten") { nav.go("training") } }
        Lbl("Letzte Trainings")
        if (d.workouts.isEmpty()) Lbl("Noch keine Trainings. Trainings der Pixel Watch kommen über Health Connect, eigene Trainings startest du hier oder auf der Uhr.")
        d.workouts.take(6).forEachIndexed { i, w ->
            CardBox(Modifier.rise(4 + i), onClick = { nav.go("workout:${w.id}") }, pad = 14.dp) { T(workoutTitle(w), 15, FontWeight.SemiBold); Lbl(workoutSub(w)) }
        }
    }
}

fun Modifier.clickableNoRipple(onClick: () -> Unit): Modifier = this.heightIn(min = 44.dp).clickable(onClick = onClick)

@Composable
fun TrainingStart(vm: MainVm, d: AppData, act: Actions, nav: Nav) {
    val p = LocalPal.current
    var sport by remember { mutableStateOf(d.settings.favorites.firstOrNull() ?: "Laufen") }
    var device by remember { mutableStateOf("Handy") }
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
        Segmented(listOf("Handy", "Uhr"), device) { device = it }
        if (device == "Uhr") {
            CardBox(pad = 14.dp) { T("Auf der Uhr starten", 15, FontWeight.SemiBold); Lbl("Öffne die Fitness-App auf der Pixel Watch und wische zu „Training“. Puls, GPS und Zonen misst die Uhr; das Training landet danach automatisch hier.") }
        } else {
            Lbl(if (sport in GPS_SPORTS) "Das Handy misst Zeit und Strecke per GPS. Lass den Bildschirm an." else "Das Handy misst die Zeit. Puls gibt es nur mit der Uhr.")
            BigButton("$sport starten") {
                if (sport in GPS_SPORTS) act.requestPerms(listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                nav.go("live:$sport")
            }
        }
    }
}

@Composable fun HorizontalDividerLine() = Box(Modifier.fillMaxWidth().height(1.dp).background(LocalPal.current.line))

@SuppressLint("MissingPermission")
@Composable
fun LiveTraining(vm: MainVm, d: AppData, sport: String, nav: Nav) {
    val p = LocalPal.current
    val ctx = LocalContext.current
    val view = LocalView.current
    var running by remember { mutableStateOf(true) }
    var activeMs by remember { mutableLongStateOf(0L) }
    var meters by remember { mutableDoubleStateOf(0.0) }
    var last by remember { mutableStateOf<Location?>(null) }
    var sets by remember { mutableIntStateOf(0) }
    val startedAt = remember { System.currentTimeMillis() }
    DisposableEffect(Unit) { view.keepScreenOn = true; onDispose { view.keepScreenOn = false } }
    LaunchedEffect(running) { while (running) { delay(1000); activeMs += 1000 } }
    DisposableEffect(sport) {
        val lm = ctx.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val l = LocationListener { loc ->
            if (running && loc.accuracy < 30f) { last?.let { prev -> val dd = prev.distanceTo(loc); if (dd in 2f..100f) meters += dd }; last = loc }
        }
        val ok = sport in GPS_SPORTS && ctx.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (ok) try { lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 2000L, 3f, l, Looper.getMainLooper()) } catch (_: Exception) { }
        onDispose { lm.removeUpdates(l) }
    }
    val km = meters / 1000
    val pace = if (km > 0.05) (activeMs / 60000.0) / km else null
    // Sprach-Coach: jeden Kilometer bzw. alle 5 Minuten, Bestmarke, Halbzeit des Plans
    val voice = remember { if (d.settings.voice) Voice(ctx) else null }
    DisposableEffect(Unit) { onDispose { voice?.stop() } }
    var lastKm by remember { mutableIntStateOf(0) }
    var lastMin by remember { mutableIntStateOf(0) }
    var bestSaid by remember { mutableStateOf(false) }
    val best = remember { d.workouts.filter { it.sport == sport }.maxOfOrNull { it.distanceKm ?: 0.0 } ?: 0.0 }
    LaunchedEffect(km.toInt(), (activeMs / 300_000).toInt()) {
        val v = voice ?: return@LaunchedEffect
        if (sport in GPS_SPORTS && km.toInt() > lastKm) { lastKm = km.toInt(); v.say("Kilometer $lastKm. Zeit ${Voice.timeWords(activeMs / 1000)}." + (pace?.let { " Tempo ${Voice.paceWords(it)}." } ?: "")) }
        else if (sport !in GPS_SPORTS && (activeMs / 300_000).toInt() > lastMin) { lastMin = (activeMs / 300_000).toInt(); v.say("${lastMin * 5} Minuten." + if (sets > 0) " $sets Sätze." else "") }
        if (!bestSaid && best > 1 && km > best) { bestSaid = true; v.say("Neue Bestmarke: deine längste Strecke beim $sport!") }
    }
    Page {
        BackRow("Abbrechen", nav.back)
        T(sport + if (running) " · läuft" else " · Pause", 14, FontWeight.SemiBold, if (running) p.accentText else p.warn)
        Box(Modifier.fillMaxWidth().padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
            Ring(((activeMs / 1000) % 60) / 60f, p.accent, 240.dp, 10.dp) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    val s = activeMs / 1000
                    T("%d:%02d:%02d".format(s / 3600, (s % 3600) / 60, s % 60), 44, FontWeight.Bold)
                    Lbl("aktive Zeit")
                }
            }
        }
        CardBox {
            Row {
                if (sport in GPS_SPORTS) {
                    Column(Modifier.weight(1f)) { T(km.de(2), 24, FontWeight.Bold); Lbl("km") }
                    val kmh = sportDef(sport)?.speed == true
                    Column(Modifier.weight(1f)) { T(pace?.let { if (kmh) (60 / it).de(1) else "%d:%02d".format(it.toInt(), ((it % 1) * 60).toInt()) } ?: "–", 24, FontWeight.Bold); Lbl(if (kmh) "km/h" else "min/km") }
                } else {
                    Column(Modifier.weight(1f)) { T("$sets", 24, FontWeight.Bold); Lbl(when (sportDef(sport)?.counter) { "Runde" -> "Runden"; "Route" -> "Routen"; "Abfahrt" -> "Abfahrten"; "Loch" -> "Löcher"; else -> "Sätze" }) }
                    RoundBtn("+") { sets++ }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlineButton(if (running) "Pause" else "Weiter", Modifier.weight(1f)) { running = !running }
            BigButton("Beenden", Modifier.weight(1f)) {
                val w = Workout(id = "ph-" + UUID.randomUUID(), sport = sport, start = startedAt, durationMin = activeMs / 60000.0, distanceKm = km.takeIf { it > 0.05 },
                    kcal = estimateKcal(sport, activeMs / 60000.0, currentWeight(d)), source = "Handy", sets = sets.takeIf { it > 0 })
                vm.update { it.copy(workouts = (listOf(w) + it.workouts).sortedByDescending { x -> x.start }) }
                nav.back(); nav.go("workout:${w.id}")
            }
        }
    }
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
            val cells = listOf(
                (w.distanceKm?.let { "${it.de(1)} km" } ?: "–") to "Distanz", hm(w.durationMin) to "Zeit",
                (pace?.let { if (sportDef(w.sport)?.speed == true) "${(60 / it).de(1)} km/h" else "%d:%02d".format(it.toInt(), ((it % 1) * 60).toInt()) } ?: "–") to (if (sportDef(w.sport)?.speed == true) "Tempo" else "min/km"),
                (w.avgHr?.roundToInt()?.toString() ?: "–") to "Ø Puls", (w.maxHr?.roundToInt()?.toString() ?: "–") to "Max. Puls", (w.kcal?.roundToInt()?.de() ?: "–") to "kcal",
            )
            cells.chunked(3).forEachIndexed { i, row ->
                if (i > 0) Spacer(Modifier.height(12.dp))
                Row { row.forEach { (v, l) -> Column(Modifier.weight(1f)) { T(v, 20, FontWeight.SemiBold); Lbl(l) } } }
            }
            w.sets?.let { Spacer(Modifier.height(10.dp)); Lbl("$it " + when (sportDef(w.sport)?.counter) { "Runde" -> "Runden"; "Route" -> "Routen"; "Abfahrt" -> "Abfahrten"; "Loch" -> "Löcher"; else -> "Sätze" }) }
        }
        if (w.zoneMin.isNotEmpty()) CardBox(pad = 14.dp) {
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
            val stats = listOfNotNull("Zeit" to hm(w.durationMin) + " Std.", pace?.let { "Tempo" to "%d:%02d /km".format(it.toInt(), ((it % 1) * 60).toInt()) },
                w.avgHr?.let { "Ø Puls" to "${it.roundToInt()} bpm" }, w.kcal?.let { "Kalorien" to "${it.roundToInt()} kcal" })
            val (big, unit) = w.distanceKm?.takeIf { it > 0.05 }?.let { it.de(2) to "km" } ?: (w.durationMin.roundToInt().toString() to "min")
            ShareCard.share(ctx, p.accent.toArgbInt(), newMiles.firstOrNull()?.let { "Neuer Meilenstein · ${it.mile.label}" } ?: dt.format(DateTimeFormatter.ofPattern("EEEE, d. MMMM", Locale.GERMANY)), w.sport, big, unit, stats)
        }
        if (!w.id.startsWith("hc-")) OutlineButton("Training löschen") { vm.update { a -> a.copy(workouts = a.workouts.filter { it.id != w.id }) }; nav.back() }
    }
}

@Composable
fun HistoryScreen(d: AppData, nav: Nav) {
    val p = LocalPal.current
    var filt by remember { mutableStateOf("Alle") }
    var month by remember { mutableStateOf(LocalDate.now().withDayOfMonth(1)) }
    val sports = listOf("Alle") + d.workouts.map { it.sport }.distinct().take(5)
    val list = d.workouts.filter { filt == "Alle" || it.sport == filt }
    val inMonth = list.filter { workoutDate(it).toLocalDate().withDayOfMonth(1) == month }
    val col = mapOf("Laufen" to p.accent, "Radfahren" to p.blue, "Krafttraining" to p.warn, "Schwimmen" to p.blue3, "Gehen" to p.blue2)
    Page {
        BackRow("Fitness", nav.back)
        H1("Verlauf")
        Pills(sports, { it == filt }) { filt = it }
        CardBox(pad = 10.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                RoundBtn("‹") { month = month.minusMonths(1) }
                T(month.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.GERMANY)), 15, FontWeight.SemiBold, modifier = Modifier.weight(1f), align = androidx.compose.ui.text.style.TextAlign.Center)
                RoundBtn("›") { month = month.plusMonths(1) }
            }
            Row(Modifier.padding(vertical = 6.dp)) { listOf("Mo", "Di", "Mi", "Do", "Fr", "Sa", "So").forEach { Lbl(it, modifier = Modifier.weight(1f).wrapContentWidth()) } }
            val offset = month.dayOfWeek.value - 1
            val len = month.lengthOfMonth()
            (0 until ((offset + len + 6) / 7)).forEach { r ->
                Row {
                    (0..6).forEach { c ->
                        val day = r * 7 + c - offset + 1
                        Column(Modifier.weight(1f).height(42.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                            if (day in 1..len) {
                                val date = month.withDayOfMonth(day)
                                val w = inMonth.firstOrNull { workoutDate(it).toLocalDate() == date }
                                Box(Modifier.size(30.dp).clip(RoundedCornerShape(15.dp)).border(2.dp, if (date == LocalDate.now()) p.text else Color.Transparent, RoundedCornerShape(15.dp)), contentAlignment = Alignment.Center) {
                                    T("$day", 13, FontWeight.SemiBold, if (date.isAfter(LocalDate.now())) p.muted else p.text)
                                }
                                Box(Modifier.size(6.dp).clip(RoundedCornerShape(3.dp)).background(if (w != null) col[w.sport] ?: p.accent else Color.Transparent))
                            }
                        }
                    }
                }
            }
        }
        CardBox(pad = 14.dp) {
            Row {
                listOf(inMonth.size.toString() to "Trainings", hm(inMonth.sumOf { it.durationMin }) to "Zeit", inMonth.sumOf { it.distanceKm ?: 0.0 }.de(1) + " km" to "Distanz").forEach { (v, l) -> Column(Modifier.weight(1f)) { T(v, 18, FontWeight.SemiBold); Lbl(l) } }
            }
        }
        CardBox(pad = 12.dp) {
            Lbl("Bestwerte")
            val bests = d.workouts.groupBy { it.sport }.mapNotNull { (s, ws) ->
                val bd = ws.maxByOrNull { it.distanceKm ?: 0.0 }?.distanceKm
                if (bd != null && bd > 0.1) "$s · längste Strecke" to "${bd.de(1)} km" else ws.maxByOrNull { it.durationMin }?.let { "$s · längste Einheit" to hm(it.durationMin) + " Std." }
            }
            if (bests.isEmpty()) Lbl("Noch keine Trainings.")
            bests.forEachIndexed { i, (a, b) -> Row2(a, b, i == bests.size - 1) }
        }
        list.take(30).forEach { w -> CardBox(onClick = { nav.go("workout:${w.id}") }, pad = 14.dp) { T(workoutTitle(w), 15, FontWeight.SemiBold); Lbl(workoutSub(w)) } }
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
            Field("Datum (JJJJ-MM-TT)", date, { date = it }, Modifier.weight(1f))
            Field("Uhrzeit", time, { time = it }, Modifier.weight(1f))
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
                vm.update { it.copy(workouts = (listOf(w) + it.workouts).sortedByDescending { x -> x.start }) }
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
