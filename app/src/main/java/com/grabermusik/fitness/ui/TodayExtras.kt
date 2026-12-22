package com.grabermusik.fitness.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.grabermusik.fitness.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlin.math.abs
import kotlin.math.roundToInt

private val Glass = Color.Black.copy(alpha = 0.38f)

@Composable
private fun Pill(text: String, filled: Boolean, onClick: () -> Unit) =
    Box(Modifier.clip(RoundedCornerShape(20.dp)).background(if (filled) Color.White else Color.White.copy(alpha = 0.14f)).clickable(onClick = onClick)
        .padding(horizontal = 16.dp, vertical = 9.dp)) { T(text, 14, FontWeight.SemiBold, if (filled) Color(0xFF1A1A1A) else Color.White) }

// ================= Erkannte Aktivitäten: bestätigen, bearbeiten oder verwerfen (wie in der Oura-App)
@Composable
fun DetectedCards(vm: MainVm, d: AppData) {
    val open = d.detected.filter { it.id !in d.detectedDone }.sortedByDescending { it.start }
    if (open.isEmpty()) return
    var edit by remember { mutableStateOf<Detected?>(null) }
    val fmt = SimpleDateFormat("HH:mm", Locale.GERMANY)
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (open.size > 1) T("${open.size} Aktivitäten erkannt", 13, color = Color.White.copy(alpha = 0.8f))
        open.take(2).forEach { x ->
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Glass).border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(22.dp)).padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    T(x.sport, 17, FontWeight.SemiBold, Color.White, Modifier.weight(1f))
                    Box(Modifier.size(30.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.12f)).clickable { dismiss(vm, x) }, contentAlignment = Alignment.Center) { T("✕", 13, color = Color.White) }
                }
                T(listOfNotNull(fmt.format(Date(x.start)), "${x.durationMin.roundToInt()} Min.", x.kcal?.let { "${it.roundToInt()} kcal" }, "erkannt von ${x.source}").joinToString(" · "), 13, color = Color.White.copy(alpha = 0.8f))
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Pill("Bestätigen", true) { confirm(vm, x) }
                    Pill("Bearbeiten", false) { edit = x }
                }
            }
        }
    }
    edit?.let { x -> EditDetected(x, { edit = null }) { y -> confirm(vm, y); edit = null } }
}

private fun confirm(vm: MainVm, x: Detected) {
    vm.update { a -> a.copy(
        workouts = a.workouts + Workout("d-" + UUID.randomUUID(), x.sport, x.start, x.durationMin, kcal = x.kcal, source = "${x.source} (bestätigt)"),
        detectedDone = (a.detectedDone + x.id).takeLast(200), detected = a.detected.filter { it.id != x.id }) }
    vm.toast = "${x.sport} gespeichert"
}
private fun dismiss(vm: MainVm, x: Detected) = vm.update { a -> a.copy(detectedDone = (a.detectedDone + x.id).takeLast(200), detected = a.detected.filter { it.id != x.id }) }

@Composable
private fun EditDetected(x: Detected, close: () -> Unit, save: (Detected) -> Unit) {
    var sport by remember { mutableStateOf(x.sport) }
    var min by remember { mutableStateOf(x.durationMin.roundToInt()) }
    val sports = (listOf(x.sport, "Gehen", "Laufen", "Radfahren", "Wandern", "Krafttraining", "Tanzen", "Yoga", "Sonstiges")).distinct()
    androidx.compose.material3.AlertDialog(onDismissRequest = close,
        title = { androidx.compose.material3.Text("Aktivität bearbeiten") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    sports.forEach { sp -> OutlineButton(if (sp == sport) "✓ $sp" else sp) { sport = sp } }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlineButton("−5", Modifier.width(64.dp)) { min = (min - 5).coerceAtLeast(1) }
                    androidx.compose.material3.Text("$min Min.", Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    OutlineButton("+5", Modifier.width(64.dp)) { min += 5 }
                }
            }
        },
        confirmButton = { androidx.compose.material3.TextButton(onClick = {
            save(x.copy(sport = sport, durationMin = min.toDouble(), kcal = x.kcal?.let { it * min / x.durationMin.coerceAtLeast(1.0) }))
        }) { androidx.compose.material3.Text("Speichern") } },
        dismissButton = { androidx.compose.material3.TextButton(onClick = close) { androidx.compose.material3.Text("Abbrechen") } })
}

// ================= Tags mit einem Tipp – und was sie bei dir bewirken
private val QUICK = listOf("Alkohol", "Koffein nach 14 Uhr", "Spät gegessen", "Training am Abend", "Auftritt / lange Nacht", "Bildschirm im Bett", "Sauna", "Krank")

@Composable
fun QuickTags(vm: MainVm, d: AppData) {
    // nach Mitternacht gehört „Alkohol“ zum laufenden Tag – sonst würde die Wirkung der falschen Nacht zugeschrieben
    val k = Situ.currentDate(d); val on = d.journal[k].orEmpty()
    val effects = remember(d.journal, d.days.size) { Insights.effects(d) }
    Column(Modifier.fillMaxWidth().padding(top = 14.dp)) {
        T("Heute markieren", 13, color = Color.White.copy(alpha = 0.8f), modifier = Modifier.padding(start = 20.dp))
        Spacer(Modifier.height(6.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            QUICK.forEach { h ->
                val sel = h in on
                Box(Modifier.clip(RoundedCornerShape(18.dp)).background(if (sel) Color.White else Glass).border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(18.dp))
                    .clickable { vm.update { a -> val cur = a.journal[k].orEmpty(); a.copy(journal = a.journal + (k to (if (h in cur) cur - h else cur + h))) } }
                    .padding(horizontal = 14.dp, vertical = 8.dp)) { T(h, 13, FontWeight.Medium, if (sel) Color(0xFF1A1A1A) else Color.White) }
            }
        }
        // stärkster gelernter Einfluss in einem Satz
        effects.firstOrNull { (it.hrv ?: 0.0).let { v -> abs(v) >= 3 } || (it.form ?: 0.0).let { v -> abs(v) >= 3 } }?.let { e ->
            val txt = when {
                e.hrv != null && abs(e.hrv) >= 3 -> "Nach „${e.habit}“ ist deine HRV im Schnitt ${abs(e.hrv).roundToInt()} ms ${if (e.hrv < 0) "niedriger" else "höher"} (${e.n}×)."
                else -> "Nach „${e.habit}“ liegt deine Tagesform im Schnitt ${abs(e.form!!).roundToInt()} Punkte ${if (e.form < 0) "tiefer" else "höher"} (${e.n}×)."
            }
            T(txt, 13, color = Color.White.copy(alpha = 0.85f), modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp))
        }
    }
}

// ================= Einrichtungs-Check
data class CheckItem(val title: String, val ok: Boolean, val text: String, val action: String?, val run: (() -> Unit)?)

fun ignoringBattery(c: Context) = try { c.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(c.packageName) } catch (_: Exception) { true }
fun notifAllowed(c: Context) = android.os.Build.VERSION.SDK_INT < 33 || c.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) == android.content.pm.PackageManager.PERMISSION_GRANTED

fun checks(c: Context, vm: MainVm, d: AppData, nav: Nav): List<CheckItem> {
    val s = d.settings
    val watchSeen = d.watchBatteryAt > 0 && System.currentTimeMillis() - d.watchBatteryAt < 12 * 3600_000L
    return listOf(
        CheckItem("Health Connect", vm.granted.size >= 10, if (vm.granted.size >= 10) "${vm.granted.size} Datenarten freigegeben" else "Nicht alle Datenarten freigegeben – Schlaf, Puls oder Schritte fehlen sonst", "Freigeben") { nav.go("quellen") },
        CheckItem("Oura direkt", Oura.connected(s) && s.ouraError.isBlank(), when { !Oura.connected(s) -> "Nicht verbunden – Temperatur und Ouras Werte fehlen"; s.ouraError.isNotBlank() -> "Fehler: ${s.ouraError}"; else -> "Verbunden" }, "Öffnen") { nav.go("oura") },
        CheckItem("Benachrichtigungen", notifAllowed(c), if (notifAllowed(c)) "Erlaubt" else "Aus – Hinweise und Nachfragen kommen nicht an", "Erlauben") {
            c.startActivity(Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, c.packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) },
        CheckItem("Abgleich im Hintergrund", ignoringBattery(c), if (ignoringBattery(c)) "Akku-Optimierung aus – der Abgleich läuft zuverlässig" else "Android bremst den Abgleich im Hintergrund aus", "Ausnahme erlauben") {
            try { c.startActivity(Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${c.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            catch (_: Exception) { c.startActivity(Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } },
        CheckItem("Uhr", watchSeen, if (watchSeen) "Verbunden" + (d.watchBattery?.let { " · Akku $it %" } ?: "") else "Seit über 12 Std. nichts von der Uhr – Uhr-App öffnen", null, null),
    )
}

@Composable
fun SetupCheckScreen(vm: MainVm, d: AppData, nav: Nav) {
    val p = LocalPal.current; val c = LocalContext.current
    // nach Rückkehr aus den Systemeinstellungen neu prüfen
    var tick by remember { mutableStateOf(0) }
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val o = androidx.lifecycle.LifecycleEventObserver { _, e -> if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) tick++ }
        owner.lifecycle.addObserver(o); onDispose { owner.lifecycle.removeObserver(o) }
    }
    val items = remember(tick, d) { checks(c, vm, d, nav) }
    Page {
        BackRow("Zurück", nav.back)
        H1("Einrichtungs-Check")
        Lbl(if (items.all { it.ok }) "Alles eingerichtet." else "${items.count { !it.ok }} Punkte offen – tippe auf den Knopf daneben.")
        items.forEach { it2 ->
            CardBox(pad = 14.dp, border = if (it2.ok) p.accent else p.warn) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    T(if (it2.ok) "✓" else "!", 18, FontWeight.Bold, if (it2.ok) p.accentText else p.warn); Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) { T(it2.title, 15, FontWeight.SemiBold); Lbl(it2.text) }
                }
                if (!it2.ok && it2.action != null && it2.run != null) { Spacer(Modifier.height(8.dp)); OutlineButton(it2.action) { it2.run.invoke() } }
            }
        }
    }
}
