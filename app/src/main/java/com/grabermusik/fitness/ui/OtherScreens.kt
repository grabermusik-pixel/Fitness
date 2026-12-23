package com.grabermusik.fitness.ui

import kotlinx.coroutines.launch
import android.Manifest
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.SliderDefaults
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.grabermusik.fitness.*
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

// ---------------- Analyse
data class Metric(val name: String, val sum: Boolean, val unit: String, val get: (AppData, String) -> Double?, val fmt: (Double) -> String)

fun metrics(area: String): List<Metric> = if (area == "Gesundheit") listOf(
    Metric("Tagesform", false, "Punkte", { d, k -> d.days[k]?.form?.toDouble() }, { it.roundToInt().toString() }),
    Metric("Schlafwert", false, "Punkte", { d, k -> d.days[k]?.sleepScore?.toDouble() }, { it.roundToInt().toString() }),
    Metric("Schlaf", false, "Std.", { d, k -> d.days[k]?.let { Eff(d.settings, d).sleep(it) } }, { hm(it) }),
    Metric("Ruhepuls", false, "bpm", { d, k -> d.days[k]?.let { Eff(d.settings, d).rhr(it) } }, { it.roundToInt().toString() }),
    Metric("HRV", false, "ms", { d, k -> d.days[k]?.let { Eff(d.settings, d).hrv(it) } }, { it.roundToInt().toString() }),
    Metric("Schritte", false, "pro Tag", { d, k -> d.days[k]?.steps?.toDouble() }, { it.roundToInt().de() }),
    Metric("Gewicht", false, "kg", { d, k -> Eff(d.settings, d).weight(d.day(k)) }, { it.de(1) }),
) else listOf(
    Metric("Zeit", true, "Std. Training", { d, k -> wsOn(d, k).sumOf { it.durationMin }.takeIf { it > 0 } }, { hm(it) }),
    Metric("Distanz", true, "km", { d, k -> wsOn(d, k).sumOf { it.distanceKm ?: 0.0 }.takeIf { it > 0 } }, { it.de(1) }),
    Metric("Kalorien", true, "kcal aktiv", { d, k -> d.days[k]?.activeKcal }, { it.roundToInt().de() }),
    Metric("Trainings", true, "Einheiten", { d, k -> wsOn(d, k).size.toDouble().takeIf { it > 0 } }, { it.roundToInt().toString() }),
)

fun wsOn(d: AppData, k: String): List<Workout> { val day = LocalDate.parse(k); return d.workouts.filter { workoutDate(it).toLocalDate() == day } }

private fun agg(m: Metric, vals: List<Double?>): Double? { val v = vals.filterNotNull(); return if (v.isEmpty()) null else if (m.sum) v.sum() else v.average() }

@Composable
fun AnalyseTab(d: AppData, nav: Nav? = null) {
    val p = LocalPal.current
    var area by remember { mutableStateOf("Gesundheit") }
    var period by remember { mutableStateOf("Woche") }
    val ms = metrics(area)
    var mName by remember(area) { mutableStateOf(ms.first().name) }
    val m = ms.firstOrNull { it.name == mName } ?: ms.first()
    val now = LocalDate.now()
    Page {
        nav?.let { BackRow("Zurück", it.back) }
        H1("Analyse")
        Segmented(listOf("Gesundheit", "Fitness"), area) { area = it }
        Segmented(listOf("Tag", "Woche", "Monat", "Jahr"), period) { period = it }
        if (period == "Tag") {
            CardBox(pad = 12.dp) {
                Row { Lbl("Wert", modifier = Modifier.weight(1.4f)); Lbl("Heute", modifier = Modifier.weight(1f)); Lbl("Gestern", modifier = Modifier.weight(1f)); Lbl("Ø 7 Tage", modifier = Modifier.weight(1f)) }
                ms.forEach { x ->
                    val t = x.get(d, now.toString()); val y = x.get(d, now.minusDays(1).toString())
                    val avg = (1L..7L).mapNotNull { x.get(d, now.minusDays(it).toString()) }.takeIf { it.isNotEmpty() }?.average()
                    Spacer(Modifier.height(10.dp))
                    Row { T(x.name, 14, FontWeight.SemiBold, modifier = Modifier.weight(1.4f)); listOf(t, y, avg).forEach { v -> T(v?.let(x.fmt) ?: "–", 14, modifier = Modifier.weight(1f)) } }
                }
            }
            return@Page
        }
        Pills(ms.map { it.name }, { it == m.name }) { mName = it }
        val (cur, prev, labels) = when (period) {
            "Woche" -> Triple((6L downTo 0L).map { m.get(d, now.minusDays(it).toString()) }, (13L downTo 7L).map { m.get(d, now.minusDays(it).toString()) },
                (6L downTo 0L).map { now.minusDays(it).dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, Locale.GERMANY).take(2) })
            "Monat" -> Triple((29L downTo 0L).map { m.get(d, now.minusDays(it).toString()) }, (59L downTo 30L).map { m.get(d, now.minusDays(it).toString()) },
                (29L downTo 0L).map { i -> if (i % 7 == 0L) now.minusDays(i).dayOfMonth.toString() else "" })
            else -> {
                fun month(y: Int, mm: Int): Double? { val s = LocalDate.of(y, mm, 1); return agg(m, (0 until s.lengthOfMonth()).map { m.get(d, s.plusDays(it.toLong()).toString()) }) }
                val months = (11 downTo 0).map { now.withDayOfMonth(1).minusMonths(it.toLong()) }
                Triple(months.map { month(it.year, it.monthValue) }, months.map { month(it.year - 1, it.monthValue) }, months.map { it.month.getDisplayName(java.time.format.TextStyle.NARROW, Locale.GERMANY) })
            }
        }
        val a = agg(m, cur); val b = agg(m, prev)
        val prevName = when (period) { "Woche" -> "Vorwoche"; "Monat" -> "Vormonat"; else -> "Vorjahr" }
        CardBox {
            Lbl((if (m.sum) "Summe " else "Durchschnitt ") + when (period) { "Woche" -> "letzte 7 Tage"; "Monat" -> "letzte 30 Tage"; else -> "letzte 12 Monate" })
            Big(a?.let(m.fmt) ?: "–", m.unit, 36)
            if (a != null && b != null) {
                val diff = a - b
                val good = when (m.name) { "Ruhepuls", "Gewicht" -> diff <= 0; else -> diff >= 0 }
                Lbl("${if (diff >= 0) "+" else "−"}${m.fmt(abs(diff))} gegenüber $prevName", if (good) p.accentText else p.warn)
            }
            Spacer(Modifier.height(14.dp))
            Bars(cur, labels, p.accent, prev, 140.dp)
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).clip(RoundedCornerShape(3.dp)).background(p.accent)); Lbl("  Aktuell    ")
                Box(Modifier.size(10.dp).clip(RoundedCornerShape(3.dp)).background(p.line2)); Lbl("  $prevName")
            }
        }
        val cmp: List<Pair<String, Double?>> = when (m.name) {
            "Ruhepuls" -> listOf("Health Connect" to agg(m, (0L..6L).map { d.days[now.minusDays(it).toString()]?.restingHr }), "Oura-Export" to agg(m, (0L..6L).map { d.days[now.minusDays(it).toString()]?.oRhr }))
            "HRV" -> listOf("Health Connect" to agg(m, (0L..6L).map { d.days[now.minusDays(it).toString()]?.hrv }), "Oura-Export" to agg(m, (0L..6L).map { d.days[now.minusDays(it).toString()]?.oHrv }))
            "Schlaf" -> listOf("Health Connect" to agg(m, (0L..6L).map { d.days[now.minusDays(it).toString()]?.sleepMin }), "Oura-Export" to agg(m, (0L..6L).map { d.days[now.minusDays(it).toString()]?.oSleepMin }))
            "Tagesform" -> listOf("Eigene Berechnung" to agg(m, (0L..6L).map { d.days[now.minusDays(it).toString()]?.form?.toDouble() }), "Oura-App" to agg(m, (0L..6L).map { d.days[now.minusDays(it).toString()]?.ouraReadiness?.toDouble() }))
            else -> emptyList()
        }
        if (cmp.any { it.second != null }) CardBox(pad = 12.dp) {
            Lbl("Quellen im Vergleich · letzte 7 Tage")
            cmp.forEachIndexed { i, (n, v) -> Row2(n, v?.let(m.fmt) ?: "–", i == cmp.size - 1) }
        }
    }
}

// ---------------- Quellen
val SOURCE_METRICS = listOf("Schritte", "Distanz", "Kalorien", "Etagen", "Training", "Ruhepuls", "HRV", "Schlaf", "Atmung", "Gewicht", "Körperfett")

@Composable
fun SourcesTab(vm: MainVm, d: AppData, act: Actions, nav: Nav) {
    val p = LocalPal.current
    val total = com.grabermusik.fitness.HealthRepo.PERMISSIONS.size
    Page {
        BackRow("Einstellungen", nav.back)
        H1("Datenquellen")
        Lbl("Alles läuft über Health Connect zusammen: Pixel Watch (über Fitbit), Oura und Fitdays. Liefern zwei Geräte dasselbe, bestimmst du, welches zählt.")
        CardBox(pad = 14.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    T("Health Connect", 16, FontWeight.SemiBold)
                    Lbl(if (!vm.health.available) "Nicht installiert" else "${vm.granted.size} von $total Freigaben", if (vm.granted.size >= total - 1) p.accentText else p.warn)
                }
                Box(Modifier.height(44.dp).clip(RoundedCornerShape(22.dp)).background(p.accent).clickable { act.requestHealth() }.padding(horizontal = 16.dp), contentAlignment = Alignment.Center) { T("Zugriff", 14, FontWeight.SemiBold, p.onAccent) }
            }
            Spacer(Modifier.height(10.dp))
            SyncLine(vm, d)
        }
        Lbl("Welche Quelle zählt? Tippen zum Wechseln")
        CardBox(pad = 12.dp) {
            SOURCE_METRICS.forEachIndexed { i, m ->
                val opts = listOf("auto") + d.origins[m].orEmpty().filter { it != "com.grabermusik.fitness" } +
                    (if (m in setOf("Ruhepuls", "HRV", "Schlaf", "Atmung") && d.settings.ouraImported > 0) listOf(OURA_API) else emptyList()) +
                    (if (m in setOf("Gewicht", "Körperfett")) listOf(MANUAL) else emptyList())
                val cur = d.settings.sources[m] ?: "auto"
                Row2(m, sourceName(cur), i == SOURCE_METRICS.size - 1, sub = if (opts.size > 1) "${opts.size} Quellen verfügbar" else "Eine Quelle", rightColor = p.accentText) {
                    val next = opts[(opts.indexOf(cur) + 1) % opts.size]
                    vm.update { it.copy(settings = it.settings.copy(sources = it.settings.sources + (m to next))) }; vm.sync()
                }
            }
        }
        CardBox(onClick = { nav.go("oura") }, pad = 14.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { T("Oura Ring", 16, FontWeight.SemiBold); Lbl("Health Connect und Oura-Datenexport") }
                T(if (d.origins.values.flatten().any { it.contains("ouraring") } || d.settings.ouraImported > 0) "Aktiv" else "Einrichten", 13, FontWeight.SemiBold, p.accentText)
            }
        }
        CardBox(pad = 14.dp) {
            T("Pixel Watch", 16, FontWeight.SemiBold)
            Lbl("Die Uhr-App zeigt deine Tagesziele und Tagesform und schickt Trainings, Gewicht und Antworten hierher. Beide Apps müssen installiert sein.")
            Spacer(Modifier.height(10.dp)); OutlineButton("Jetzt an die Uhr senden") { WearSync.push(vm.getApplication<android.app.Application>()); vm.toast = "An die Uhr gesendet" }
        }
    }
}

@Composable
fun OuraScreen(vm: MainVm, d: AppData, act: Actions, nav: Nav) {
    val p = LocalPal.current
    val hc = d.origins.values.flatten().any { it.contains("ouraring") }
    val imp = d.settings.ouraImported
    var raw by remember { mutableStateOf<List<String>?>(null) }
    val rawScope = rememberCoroutineScope()
    Page {
        BackRow("Zurück", nav.back)
        H1("Oura Ring")
        CardBox(pad = 14.dp) {
            T("Schlaf-Rohdaten prüfen", 16, FontWeight.SemiBold)
            Lbl("Zeigt, welche Schlaf-Einträge der letzten 3 Tage wirklich in Health Connect liegen.")
            Spacer(Modifier.height(6.dp))
            OutlineButton("Anzeigen") { rawScope.launch { raw = vm.health.rawSleep() } }
            raw?.forEach { Spacer(Modifier.height(6.dp)); T(it, 13) }
        }
        OuraApiCard(vm, d, act)
        Lbl("Die laufenden Werte kommen über Health Connect. Temperatur und Ouras eigene Werte kommen über die direkte Verbindung oder den Datenexport.")
        CardBox(pad = 14.dp, border = if (hc) p.accent else null) {
            T("1 · Health Connect", 16, FontWeight.SemiBold)
            Lbl(if (hc) "Aktiv – Oura liefert Puls, HRV, Schlaf und Ruhepuls automatisch." else "Noch keine Oura-Daten gefunden.", if (hc) p.accentText else p.warn)
            Spacer(Modifier.height(6.dp))
            Lbl("In der Oura-App: ☰ › Einstellungen › Health Connect › alle Schalter für „Exportieren“ an.")
            Spacer(Modifier.height(10.dp))
            OutlineButton("Jetzt abgleichen") { vm.sync() }
        }
        CardBox(pad = 14.dp, border = if (imp > 0) p.accent else null) {
            T("2 · Oura-Datenexport", 16, FontWeight.SemiBold)
            Lbl(if (imp > 0) "Zuletzt importiert: " + java.text.SimpleDateFormat("dd.MM.yyyy HH:mm", java.util.Locale.GERMANY).format(java.util.Date(imp)) else "Ergänzt Hauttemperatur, Atemfrequenz und Ouras Tagesform- und Schlafwert zum Vergleich.")
            Spacer(Modifier.height(6.dp))
            Lbl("1. Oura-Konto im Browser öffnen › Profil › Daten exportieren › Daten anfordern.\n2. Oura schickt eine Mail, sobald die ZIP-Datei fertig ist (kann einige Tage dauern).\n3. ZIP herunterladen und hier auswählen. Nicht entpacken nötig.")
            Spacer(Modifier.height(10.dp))
            OutlineButton("Oura-Konto öffnen") { act.openUrl("https://membership.ouraring.com/") }
            Spacer(Modifier.height(8.dp))
            BigButton("Export-Datei auswählen") { act.importOura() }
        }
        listOf("form" to "Tagesform", "sleep" to "Schlafwert").forEach { (k, n) ->
            Calibrate.info(d.settings, k)?.let { c -> CardBox(pad = 14.dp, border = p.accent) {
                T("$n an Oura angeglichen", 15, FontWeight.SemiBold)
                Lbl("Gelernt aus ${c.n} Tagen. Abweichung zu Oura vorher ±${c.before.de(1)}, jetzt ±${c.after.de(1)} Punkte.")
            } }
        }
        if (d.settings.ouraImported > 0 && d.settings.calib.isEmpty()) Lbl("Für den automatischen Abgleich mit Ouras Werten braucht die App mindestens 14 gemeinsame Tage im Export.")
        Lbl("Den Export kannst du jederzeit neu anfordern und wieder einlesen – vorhandene Tage werden aktualisiert.")
    }
}

// ---------------- Einstellungen
@Composable
fun SettingsScreen(vm: MainVm, d: AppData, nav: Nav) {
    val s = d.settings
    var height by remember { mutableStateOf(if (s.heightCm > 0) s.heightCm.toString() else "") }
    var year by remember { mutableStateOf(if (s.birthYear > 0) s.birthYear.toString() else "") }
    Page {
        BackRow("Zurück", nav.back)
        H1("Einstellungen")
        OutlineButton("Alles durchsuchen") { nav.go("suche") }
        // Wichtigstes zuerst: läuft alles?
        CardBox(pad = 12.dp) { Row2("Einrichtungs-Check", "›", true, "Health Connect, Oura, Hinweise, Hintergrund-Abgleich, Uhr") { nav.go("check") } }
        CardBox(pad = 14.dp) {
            T("Profil", 15, FontWeight.SemiBold); Lbl("Für Kalorien, Pulszonen und BMI")
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Field("Größe in cm", height, { height = it; it.toIntOrNull()?.let { h -> vm.update { a -> a.copy(settings = a.settings.copy(heightCm = h)) } } }, Modifier.weight(1f), KeyboardType.Number)
                Field("Geburtsjahr", year, { year = it; it.toIntOrNull()?.takeIf { y -> y in 1920..2020 }?.let { y -> vm.update { a -> a.copy(settings = a.settings.copy(birthYear = y)) } } }, Modifier.weight(1f), KeyboardType.Number)
            }
            Spacer(Modifier.height(8.dp))
            Pills(listOf("Männlich", "Weiblich", "Keine Angabe"), { it == s.sex }) { x -> vm.update { it.copy(settings = it.settings.copy(sex = x)) } }
        }
        // Übersichtlich in drei Gruppen statt einer langen Liste
        listOf(
            "Ziele und Training" to listOf("tagesziele" to ("Tagesziele" to "Werte, Ruhetag, Anpassung an Tagesform"), "sportarten" to ("Sportarten" to "Favoriten und eigene Aktivitäten"), "analyse" to ("Analyse" to "Tag, Woche, Monat und Jahr vergleichen")),
            "Daten und Geräte" to listOf("quellen" to ("Datenquellen und Oura" to "Uhr, Ring, Waage, Oura-Verbindung"), "labor" to ("Laborwerte" to "Blutdruck und Blutwerte"), "export" to ("Sicherung und Export" to "CSV, JSON, auf die NAS")),
            "App" to listOf("hinweise" to ("Benachrichtigungen" to "Coach, Monitor und Nachfragen"), "darstellung" to ("Darstellung" to "Farben, Hell/Dunkel, Startseite")),
        ).forEach { (head, rows) ->
            T(head, 13, FontWeight.SemiBold, LocalPal.current.muted, Modifier.padding(start = 4.dp, top = 6.dp))
            CardBox(pad = 12.dp) { rows.forEachIndexed { i, (r, t) -> Row2(t.first, "›", i == rows.size - 1, t.second) { nav.go(r) } } }
        }
        OutlineButton("Einrichtung wiederholen") { vm.update { it.copy(settings = it.settings.copy(onboarded = false)) } }
        Lbl("Fitness · Version ${vm.getApplication<android.app.Application>().packageManager.getPackageInfo(vm.getApplication<android.app.Application>().packageName, 0).versionName}")
    }
}

@Composable
fun DisplayScreen(vm: MainVm, d: AppData, nav: Nav) {
    val p = LocalPal.current
    val s = d.settings
    var hue by remember { mutableFloatStateOf(80f) }
    Page {
        BackRow("Einstellungen", nav.back)
        H1("Darstellung")
        Lbl("Gilt für Handy und Uhr und wird synchronisiert.")
        Segmented(listOf("Hell", "Dunkel", "Automatisch"), when (s.mode) { 1 -> "Hell"; 2 -> "Dunkel"; else -> "Automatisch" }) { m ->
            vm.update { it.copy(settings = it.settings.copy(mode = when (m) { "Hell" -> 1; "Dunkel" -> 2; else -> 0 })) }
        }
        Lbl(if (s.mode == 0) "Folgt dem Systemmodus deines Handys." else "Tagesmodus für draußen, Nachtmodus schont Augen und Akku.")
        CardBox(pad = 16.dp) {
            Lbl("Akzentfarbe")
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable { vm.update { it.copy(settings = it.settings.copy(autoAccent = !s.autoAccent)) } }.padding(vertical = 6.dp)) {
                Column(Modifier.weight(1f)) {
                    T("Automatisch nach Tagesform", 15, FontWeight.SemiBold)
                    Lbl("Grün bei guter Form, über Gelb und Orange bis Rot, wenn du Erholung brauchst. Gilt auch für die Uhr.")
                }
                Switch(s.autoAccent, { v -> vm.update { it.copy(settings = it.settings.copy(autoAccent = v)) } })
            }
            Spacer(Modifier.height(10.dp))
            ACCENTS.chunked(6).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    row.forEach { c ->
                        val on = !s.autoAccent && c == s.accent
                        Box(Modifier.size(46.dp).clip(RoundedCornerShape(23.dp)).border(2.dp, if (on) p.text else Color.Transparent, RoundedCornerShape(23.dp)).padding(4.dp).clip(RoundedCornerShape(19.dp)).background(Color(c))
                            .clickable { vm.update { it.copy(settings = it.settings.copy(accent = c, autoAccent = false)) } })
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
            Lbl("Eigene Farbe")
            Slider(hue, { hue = it }, valueRange = 0f..360f, onValueChangeFinished = {
                val c = Color.hsv(hue, 0.65f, 0.95f).toArgb().toLong() and 0xFFFFFFFFL
                vm.update { it.copy(settings = it.settings.copy(accent = c, autoAccent = false)) }
            }, colors = SliderDefaults.colors(thumbColor = Color.hsv(hue, 0.65f, 0.95f), activeTrackColor = Color.hsv(hue, 0.65f, 0.95f)))
        }
        CardBox {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Ring(0.74f, p.accent, 96.dp, 10.dp) { T("74 %", 18, FontWeight.Bold) }
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) { Lbl("Vorschau"); T("Gewicht 82,4 kg", 18, FontWeight.Bold); Lbl("−0,6 kg in 7 Tagen", p.accentText); Spacer(Modifier.height(8.dp)); BigButton("Knopf") { } }
            }
        }
    }
}

@Composable
fun NotifScreen(vm: MainVm, d: AppData, act: Actions, nav: Nav) {
    val p = LocalPal.current
    Page {
        BackRow("Einstellungen", nav.back)
        H1("Hinweise")
        if (Build.VERSION.SDK_INT >= 33) OutlineButton("Benachrichtigungen erlauben") { act.requestPerms(listOf(Manifest.permission.POST_NOTIFICATIONS)) }
        CardBox(pad = 12.dp) {
            listOf("Nachfrage" to "„Was war los?“ bei ungewöhnlichen Tagen", "Ungewöhnliche Werte" to "Leichte und deutliche Anzeichen von Belastung", "Schlafenszeit" to "45 Minuten vor deiner idealen Schlafenszeit",
                "Coach-Check-ins" to "Der Coach meldet sich morgens, mittags und abends von selbst",
                "Bewegungshinweise" to "Höchstens zwei am Tag, dieselbe Art frühestens nach zwei bis sieben Tagen: Rücken, Schlaf, Training, Bewegung, Atempause",
                "Wochenrückblick" to "Sonntagabend: deine Woche im Vergleich", "Ziele wachsen mit" to "Montags passen sich Schritte, Minuten und Kalorien an").forEach { (k, sub) ->
                Toggle(k, sub, d.settings.notif[k] != false) { v -> vm.update { it.copy(settings = it.settings.copy(notif = it.settings.notif + (k to v))) } }
            }
        }
        Lbl("Die App gleicht alle drei Stunden im Hintergrund ab und meldet sich nur, wenn etwas auffällt. Zielfeiern zeigt die Uhr.")
    }
}

@Composable
fun ExportScreen(d: AppData, act: Actions, nav: Nav, vm: MainVm? = null) {
    var fmt by remember { mutableStateOf("Tageswerte") }
    val p = LocalPal.current
    Page {
        BackRow("Einstellungen", nav.back)
        H1("Sicherung")
        CardBox(pad = 14.dp, border = if (d.settings.backupUri.isNotBlank()) p.accent else null) {
            T("Automatische Sicherung", 16, FontWeight.SemiBold)
            Lbl(if (d.settings.backupUri.isBlank()) "Wähle einen Ordner. Die App legt dort jeden Tag eine Sicherung mit allen Daten ab und behält die letzten 7. Nimm einen Ordner, den deine NAS oder Cloud abgleicht."
                else "Aktiv. Letzte Sicherung: " + (d.settings.lastBackup.takeIf { it.isNotBlank() }?.let { fmtDate(it) } ?: "noch keine"))
            Spacer(Modifier.height(10.dp))
            BigButton(if (d.settings.backupUri.isBlank()) "Ordner wählen" else "Anderen Ordner wählen") { act.pickBackupFolder() }
            if (d.settings.backupUri.isNotBlank() && vm != null) { Spacer(Modifier.height(8.dp)); OutlineButton("Jetzt sichern") { vm.backupNow() } }
        }
        CardBox(pad = 14.dp) {
            T("Wiederherstellen", 16, FontWeight.SemiBold)
            Lbl("Spielt eine Sicherungsdatei zurück, etwa auf einem neuen Handy. Die aktuellen Daten werden dabei ersetzt.")
            Spacer(Modifier.height(10.dp))
            OutlineButton("Sicherungsdatei auswählen") { act.restore() }
        }
        CardBox(pad = 14.dp) {
            T("Export", 16, FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            Pills(listOf("Tageswerte", "Trainings", "Komplett"), { it == fmt }) { fmt = it }
            Spacer(Modifier.height(8.dp))
            Lbl(when (fmt) { "Tageswerte" -> "Alle Tageswerte als Tabelle (CSV), etwa für Excel."; "Trainings" -> "Alle Trainings als Tabelle (CSV)."; else -> "Alles als JSON-Datei, zum Sichern und Wiederherstellen." })
            Spacer(Modifier.height(10.dp))
            BigButton("Exportieren") {
                val stamp = LocalDate.now().toString()
                when (fmt) { "Tageswerte" -> act.export("CSV", "Fitness-Tageswerte-$stamp.csv"); "Trainings" -> act.export("Trainings", "Fitness-Trainings-$stamp.csv"); else -> act.export("JSON", "Fitness-Sicherung-$stamp.json") }
            }
        }
        CardBox(pad = 14.dp) {
            T("Auf die NAS", 15, FontWeight.SemiBold)
            Lbl("Beim Speichern öffnet sich die Dateiauswahl. Ist die Synology-Drive- oder DS-File-App installiert, kannst du dort direkt einen NAS-Ordner wählen.")
        }
        Lbl("${d.days.size} Tage · ${d.workouts.size} Trainings gespeichert")
    }
}

// ---------------- Einrichtung
@Composable
fun Onboarding(vm: MainVm, d: AppData, act: Actions) {
    val p = LocalPal.current
    var step by remember { mutableIntStateOf(1) }
    var height by remember { mutableStateOf("") }
    var year by remember { mutableStateOf("") }
    var weight by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().systemBarsPadding().padding(20.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { (1..4).forEach { n -> Box(Modifier.weight(1f).height(6.dp).clip(RoundedCornerShape(3.dp)).background(if (n <= step) p.accent else p.line)) } }
        Spacer(Modifier.height(8.dp)); Lbl("Schritt $step von 4")
        Column(Modifier.weight(1f).padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            when (step) {
                1 -> {
                    H1("Willkommen")
                    T("Die App sammelt die Daten von Pixel Watch, Oura Ring und Fitdays-Waage, berechnet deine Tagesform und plant dein Training. Das dauert zwei Minuten.", 15)
                    CardBox(pad = 12.dp) { Row2("Pixel Watch", "über Fitbit"); Row2("Oura Ring", "über Health Connect"); Row2("Fitdays-Waage", "über Health Connect", true) }
                    Lbl("Wichtig: In Fitbit, Oura und Fitdays jeweils das Teilen mit Health Connect einschalten.")
                }
                2 -> {
                    H1("Über dich"); Lbl("Nötig für Kalorien, Pulszonen und BMI.")
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Field("Größe in cm", height, { height = it }, Modifier.weight(1f), KeyboardType.Number)
                        Field("Gewicht in kg", weight, { weight = it }, Modifier.weight(1f), KeyboardType.Decimal)
                    }
                    Field("Geburtsjahr", year, { year = it }, keyboard = KeyboardType.Number)
                    Pills(listOf("Männlich", "Weiblich", "Keine Angabe"), { it == d.settings.sex }) { x -> vm.update { it.copy(settings = it.settings.copy(sex = x)) } }
                }
                3 -> {
                    H1("Deine Ziele"); Lbl("Mehrfachauswahl, du kannst alles später ändern.")
                    Pills(listOf("Fitter werden", "Abnehmen", "Besser schlafen", "Ausdauer", "Kraft", "Stress senken"), { it in d.settings.focus }) { x ->
                        vm.update { it.copy(settings = it.settings.copy(focus = if (x in it.settings.focus) it.settings.focus - x else it.settings.focus + x)) }
                    }
                    CardBox(pad = 14.dp) { T("Tagesziele", 15, FontWeight.SemiBold); Lbl("Start mit 10.000 Schritten, 650 aktiven kcal, 30 aktiven Minuten, 10 Etagen, 7 km und 8 Stunden Schlaf.") }
                }
                else -> {
                    H1("Zugriff erlauben")
                    Lbl("Die App liest deine Daten aus Health Connect. Du kannst jeden Zugriff später einzeln entziehen.")
                    BigButton("Health Connect freigeben") { act.requestHealth() }
                    if (Build.VERSION.SDK_INT >= 33) OutlineButton("Benachrichtigungen erlauben") { act.requestPerms(listOf(Manifest.permission.POST_NOTIFICATIONS)) }
                    Lbl(if (vm.granted.isNotEmpty()) "${vm.granted.size} Freigaben erteilt" else "Noch keine Freigabe", if (vm.granted.isNotEmpty()) p.accentText else p.muted)
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (step > 1) OutlineButton("Zurück", Modifier.weight(0.4f).height(56.dp)) { step-- }
            BigButton(if (step == 4) "Fertig" else "Weiter", Modifier.weight(1f)) {
                if (step == 2) {
                    vm.update { a -> a.copy(settings = a.settings.copy(heightCm = height.toIntOrNull() ?: a.settings.heightCm, birthYear = year.toIntOrNull() ?: a.settings.birthYear),
                        measures = parseDe(weight)?.let { w -> a.measures + Measure(today(), weight = w) } ?: a.measures) }
                }
                if (step == 4) { vm.update { it.copy(settings = it.settings.copy(onboarded = true)) }; vm.sync() } else step++
            }
        }
    }
}


/** Direkte Verbindung zur Oura-Schnittstelle mit eigener API-Anwendung (Client-ID und -Secret aus cloud.ouraring.com). */
@Composable
private fun OuraApiCard(vm: MainVm, d: AppData, act: Actions) {
    val p = LocalPal.current
    val s = d.settings
    val on = Oura.connected(s)
    var id by remember { mutableStateOf(s.ouraClientId) }
    var secret by remember { mutableStateOf(s.ouraSecret) }
    CardBox(pad = 14.dp, border = if (on) p.accent else null) {
        T("Direkte Verbindung (automatisch)", 16, FontWeight.SemiBold)
        Lbl(if (on) "Verbunden – bei jedem Abgleich kommen Temperatur, Ouras Tagesform und Schlafwert dazu." else "Holt Temperatur und Ouras eigene Werte automatisch. Braucht eine eigene API-Anwendung bei Oura und eine aktive Mitgliedschaft.",
            if (on) p.accentText else p.muted)
        Spacer(Modifier.height(8.dp))
        if (!on) {
            Lbl("1. cloud.ouraring.com › API Applications › New Application\n2. Redirect URI: ${Oura.REDIRECT}\n3. Client ID und Client Secret hier einfügen, dann verbinden.")
            Spacer(Modifier.height(8.dp))
            Field("Client ID", id, { id = it.trim() })
            Spacer(Modifier.height(6.dp))
            Field("Client Secret", secret, { secret = it.trim() })
            Spacer(Modifier.height(10.dp))
            BigButton("Mit Oura verbinden", enabled = id.isNotBlank() && secret.isNotBlank()) {
                vm.update { x -> x.copy(settings = x.settings.copy(ouraClientId = id, ouraSecret = secret)) }
                act.openUrl(Oura.authUrl(id))
            }
        } else {
            // Was zuletzt von Oura ankam – zum schnellen Prüfen
            val t = d.day(today())
            val y = d.day(dateMinus(today(), 1))
            fun n(v: Double?, unit: String, dec: Int = 0) = v?.let { (if (unit == "°C" && it >= 0) "+" else "") + it.de(dec) + " " + unit } ?: "–"
            if (s.ouraError.isNotBlank()) Lbl("Fehler beim letzten Abruf: ${s.ouraError}", p.warn)
            Lbl(if (s.ouraSyncedAt > 0) "Zuletzt abgerufen: " + java.text.SimpleDateFormat("dd.MM. HH:mm", java.util.Locale.GERMANY).format(java.util.Date(s.ouraSyncedAt)) else "Noch kein Abruf – tippe auf „Jetzt abgleichen“.")
            Spacer(Modifier.height(6.dp))
            listOf(
                "Ouras Tagesform heute" to (t.ouraReadiness?.toString() ?: "–"),
                "Ouras Schlafwert heute" to (t.ouraSleep?.toString() ?: "–"),
                "Temperatur" to n(t.tempDevOura, "°C", 1),
                "HRV (Nacht)" to n(t.oHrv, "ms"),
                "Stress / Erholt" to ((y.oStressMin ?: t.oStressMin)?.let { "${it.roundToInt()} / ${((y.oRecMin ?: t.oRecMin) ?: 0.0).roundToInt()} min" } ?: "–"),
                "Resilienz" to ((t.oResilience ?: y.oResilience)?.let { StressLogic.RES[it] } ?: "–"),
                "Herz-Alter" to ((0L..30L).firstNotNullOfOrNull { d.day(dateMinus(today(), it)).oVascAge }?.let { "${it.roundToInt()} Jahre" } ?: "–"),
            ).forEach { (k, v) -> Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) { T(k, 13, color = p.muted, modifier = Modifier.weight(1f)); T(v, 13, FontWeight.SemiBold) } }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlineButton("Jetzt abgleichen", Modifier.weight(1f)) { vm.sync() }
            OutlineButton("Trennen", Modifier.weight(1f)) { vm.update { x -> x.copy(settings = x.settings.copy(ouraAccess = "", ouraRefresh = "", ouraExpires = 0, ouraFull = false)) } }
            }
        }
    }
}
