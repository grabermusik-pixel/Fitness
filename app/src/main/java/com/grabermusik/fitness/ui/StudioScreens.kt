package com.grabermusik.fitness.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.grabermusik.fitness.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import kotlin.math.roundToInt

private fun photoFile(ctx: android.content.Context, name: String) = File(File(ctx.filesDir, "geraete").apply { mkdirs() }, name)

/** Foto klein laden (Geräte-Fotos sind groß, die Liste soll flüssig bleiben). */
@Composable fun MachinePhoto(name: String?, size: Dp, modifier: Modifier = Modifier, version: Int = 0) {
    val ctx = LocalContext.current; val p = LocalPal.current
    var bmp by remember(name, version) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(name, version) {
        bmp = if (name == null) null else withContext(Dispatchers.IO) {
            val f = photoFile(ctx, name); if (!f.exists()) return@withContext null
            val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }; BitmapFactory.decodeFile(f.path, o)
            var s = 1; while (o.outWidth / (s * 2) >= 600) s *= 2
            BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = s })
        }
    }
    Box(modifier.size(size).clip(RoundedCornerShape(18.dp)).background(p.line), contentAlignment = Alignment.Center) {
        bmp?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) } ?: T("📷", (size.value / 3).toInt())
    }
}

/** Studio: was möchtest du trainieren? Und deine Geräte. */
@Composable
fun StudioScreen(vm: MainVm, d: AppData, nav: Nav) {
    val p = LocalPal.current
    var groups by remember { mutableStateOf(setOf<String>()) }
    var goal by remember { mutableStateOf("Muskelaufbau") }
    var time by remember { mutableStateOf(45) }
    Page {
        BackRow("Fitness", nav.back)
        Headline("Im Studio", 34)
        CardBox(pad = 18.dp) {
            T("Was möchtest du heute trainieren?", 17, FontWeight.SemiBold)
            Spacer(Modifier.height(10.dp))
            Pills(Gym.GROUPS + "Ganzkörper", { if (it == "Ganzkörper") groups.isEmpty() else it in groups }) { g ->
                groups = if (g == "Ganzkörper") emptySet() else if (g in groups) groups - g else groups + g }
            Spacer(Modifier.height(14.dp)); Lbl("Ziel")
            Spacer(Modifier.height(6.dp)); Pills(Gym.GOALS, { it == goal }) { goal = it }
            Lbl(when (goal) { "Kraft" -> "Schwer, wenige Wiederholungen (4–8), lange Pausen"; "Kraftausdauer" -> "Leichter, viele Wiederholungen (15–20), kurze Pausen"; else -> "Mittelschwer, 8–12 Wiederholungen" })
            Spacer(Modifier.height(14.dp)); Lbl("Zeit")
            Spacer(Modifier.height(6.dp)); Pills(Gym.TIMES.map { "$it Min." }, { it == "$time Min." }) { time = it.removeSuffix(" Min.").toInt() }
            Spacer(Modifier.height(16.dp))
            BigButton("Plan erstellen") {
                vm.update { it.copy(gymPlan = Gym.plan(it, groups.toList(), goal, time)) }; nav.go("studioplan")
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            T("Meine Geräte", 20, FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Box(Modifier.clip(RoundedCornerShape(16.dp)).background(p.accent).clickable { nav.go("geraet:neu") }.padding(horizontal = 14.dp, vertical = 8.dp)) {
                T("+ Gerät fotografieren", 13, FontWeight.SemiBold, p.onAccent) }
        }
        if (d.machines.isEmpty()) Lbl("Fotografiere die Geräte in deinem Studio und wähle aus, was es für ein Gerät ist. Danach plant die App mit genau diesen Geräten, zeigt das Foto im Training und merkt sich deine Gewichte.")
        d.machines.forEach { m ->
            val k = Gym.kind(m.kind); val l = Gym.last(d, "m:" + m.id)
            CardBox(pad = 12.dp, onClick = { nav.go("geraet:" + m.id) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MachinePhoto(m.photo, 64.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        T(m.name, 15, FontWeight.SemiBold)
                        Lbl(k?.groups?.joinToString(" · ") ?: "")
                        l?.let { Lbl("Zuletzt ${it.sets.maxOf { s -> s.kg }.de(1)} kg · ${it.sets.size} Sätze") }
                    }
                }
            }
        }
    }
}

/** Gerät anlegen oder ändern: Foto, Art, Name, Einstellungen. */
@Composable
fun MachineScreen(vm: MainVm, d: AppData, nav: Nav, id: String) {
    val p = LocalPal.current; val ctx = LocalContext.current
    val old = d.machines.firstOrNull { it.id == id }
    val mid = remember { old?.id ?: UUID.randomUUID().toString().take(8) }
    var kind by remember { mutableStateOf(old?.kind) }
    var name by remember { mutableStateOf(old?.name ?: "") }
    var setting by remember { mutableStateOf(old?.setting ?: "") }
    var photo by remember { mutableStateOf(old?.photo) }
    var ver by remember { mutableStateOf(0) }
    val target = remember { photoFile(ctx, "$mid.jpg") }
    val cam = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok -> if (ok) { photo = "$mid.jpg"; ver++ } }
    fun shoot() { val uri: Uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", target); try { cam.launch(uri) } catch (_: Exception) { vm.toast = "Kamera nicht verfügbar" } }
    LaunchedEffect(Unit) { if (old == null) shoot() }
    Page {
        BackRow("Studio", nav.back)
        Headline(if (old == null) "Neues Gerät" else old.name, 30)
        Box(Modifier.fillMaxWidth().clickable { shoot() }) { MachinePhoto(photo, 220.dp, Modifier.fillMaxWidth(), ver) }
        Lbl(if (photo == null) "Tippe auf das Feld, um das Gerät zu fotografieren." else "Tippe auf das Foto, um es neu aufzunehmen.")
        CardBox(pad = 16.dp) {
            T("Was für ein Gerät ist das?", 16, FontWeight.SemiBold)
            Lbl("Die App erkennt Geräte nicht selbst auf dem Foto – wähle die passende Art, dann stimmen Muskelgruppen und Anleitung.")
            Spacer(Modifier.height(10.dp))
            Pills(Gym.KINDS.filter { it.type == "Gerät" || it.type == "Kabel" }.map { it.name }, { n -> Gym.KINDS.firstOrNull { it.key == kind }?.name == n }) { n ->
                val k = Gym.KINDS.first { it.name == n }; if (name.isBlank() || Gym.KINDS.any { it.name == name }) name = k.name; kind = k.key }
        }
        Field("Name (z. B. „Beinpresse hinten links“)", name, { name = it })
        Field("Deine Einstellung (Sitz 4, Polster 2 …)", setting, { setting = it })
        BigButton(if (old == null) "Gerät speichern" else "Änderungen speichern", enabled = kind != null && name.isNotBlank()) {
            val m = Machine(mid, kind!!, name.trim(), photo, setting.trim())
            vm.update { a -> a.copy(machines = a.machines.filter { it.id != mid } + m) }; nav.back()
        }
        if (old != null) OutlineButton("Gerät löschen") {
            photoFile(ctx, "$mid.jpg").delete(); vm.update { a -> a.copy(machines = a.machines.filter { it.id != mid }) }; nav.back()
        }
    }
}

/** Training im Studio: eine Übung nach der anderen, mit Foto, Anleitung, Gewicht und Satz-Häkchen. */
@Composable
fun StudioSession(vm: MainVm, d: AppData, nav: Nav) {
    val p = LocalPal.current
    val plan = d.gymPlan ?: run { LaunchedEffect(Unit) { nav.back() }; return }
    var open by remember { mutableStateOf(plan.items.indexOfFirst { it.done.size < it.sets }.coerceAtLeast(0)) }
    var rest by remember { mutableStateOf(0) }
    var ask by remember { mutableStateOf(false) }
    LaunchedEffect(rest > 0) { while (rest > 0) { delay(1000); rest-- } }
    fun setItem(i: Int, f: (GymItem) -> GymItem) = vm.update { a -> a.gymPlan?.let { gp -> a.copy(gymPlan = gp.copy(items = gp.items.mapIndexed { j, x -> if (j == i) f(x) else x })) } ?: a }
    Page {
        BackRow("Studio", nav.back)
        Headline("${plan.goal} · ${if (plan.groups.size == Gym.GROUPS.size) "Ganzkörper" else plan.groups.joinToString(", ")}", 26)
        val total = plan.items.sumOf { it.sets }; val done = plan.items.sumOf { minOf(it.done.size, it.sets) }
        Bar(done / total.coerceAtLeast(1).toFloat(), height = 8.dp)
        Lbl("$done von $total Sätzen")
        plan.note?.let { CardBox(pad = 14.dp) { T(it, 14) } }
        if (rest > 0) CardBox(pad = 14.dp, border = p.accent) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                T("Pause", 15, FontWeight.SemiBold, modifier = Modifier.weight(1f)); T("${rest / 60}:${"%02d".format(rest % 60)}", 22, FontWeight.SemiBold)
                Spacer(Modifier.width(12.dp)); Box(Modifier.clip(RoundedCornerShape(12.dp)).background(p.line).clickable { rest = 0 }.padding(horizontal = 10.dp, vertical = 6.dp)) { T("Weiter", 12) }
            }
        }
        plan.items.forEachIndexed { i, it -> ExerciseCard(d, it, i == open, { open = if (open == i) -1 else i }, { set ->
            setItem(i) { x -> x.copy(done = x.done + set) }
            val finished = it.done.size + 1 >= it.sets
            if (finished) { open = plan.items.indices.firstOrNull { j -> j > i && plan.items[j].done.size < plan.items[j].sets } ?: -1 } else rest = it.restSec
        }, { setItem(i) { x -> x.copy(done = x.done.dropLast(1)) } }) }
        Spacer(Modifier.height(4.dp))
        if (!ask) BigButton("Training beenden") { if (plan.items.any { it.done.isNotEmpty() }) ask = true else { vm.update { it.copy(gymPlan = null) }; nav.back() } }
        else CardBox(pad = 16.dp, border = p.accent) {
            T("Wie anstrengend war es?", 16, FontWeight.SemiBold)
            Lbl("Beim Krafttraining unterschätzt der Puls die Belastung – deine Einschätzung gleicht das aus.")
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Leicht" to "leicht", "Mittel" to "mittel", "Hart" to "hart").forEach { (l, v) ->
                    Box(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(p.line).clickable {
                        vm.update { Scores.recomputeRecent(Gym.finish(it, v), 1) }; vm.toast = "Training gespeichert"; nav.back() }.padding(vertical = 12.dp), contentAlignment = Alignment.Center) { T(l, 14, FontWeight.SemiBold) } }
            }
        }
        if (!ask) OutlineButton("Plan verwerfen") { vm.update { it.copy(gymPlan = null) }; nav.back() }
    }
}

@Composable
private fun ExerciseCard(d: AppData, it: GymItem, expanded: Boolean, toggle: () -> Unit, add: (GymSet) -> Unit, undo: () -> Unit) {
    val p = LocalPal.current
    val k = Gym.kind(it.kind); val m = d.machines.firstOrNull { x -> "m:" + x.id == it.key }
    val complete = it.done.size >= it.sets
    var kg by remember(it.key, it.done.size) { mutableStateOf((it.done.lastOrNull()?.kg ?: it.kg)?.let { v -> if (v % 1.0 == 0.0) v.roundToInt().toString() else v.de(1) } ?: "") }
    var reps by remember(it.key, it.done.size) { mutableStateOf(it.repHigh.toString()) }
    CardBox(pad = 14.dp, border = if (expanded) p.accent else null, onClick = toggle) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (m != null) { MachinePhoto(m.photo, 52.dp); Spacer(Modifier.width(12.dp)) }
            Column(Modifier.weight(1f)) {
                T(it.title, 16, FontWeight.SemiBold, if (complete) p.muted else p.text)
                Lbl("${it.sets} × ${it.repLow}–${it.repHigh}" + (it.kg?.let { v -> " · ${v.de(1)} kg" } ?: "") + (m?.setting?.takeIf { s -> s.isNotBlank() }?.let { s -> " · $s" } ?: ""))
            }
            Row { repeat(it.sets) { j -> Box(Modifier.padding(start = 4.dp).size(10.dp).clip(CircleShape).background(if (j < it.done.size) Good else p.line)) } }
        }
        if (expanded) {
            Spacer(Modifier.height(10.dp))
            if (m != null) { MachinePhoto(m.photo, 200.dp, Modifier.fillMaxWidth()); Spacer(Modifier.height(10.dp)) }
            k?.let { kk ->
                Lbl("Einstellen"); kk.setup.forEach { s -> T("• $s", 14) }
                Spacer(Modifier.height(6.dp)); Lbl("So geht's"); kk.how.forEachIndexed { n, s -> T("${n + 1}. $s", 14) }
                Spacer(Modifier.height(6.dp)); Lbl("Vermeide"); kk.avoid.forEach { s -> T("• $s", 14, color = Low) }
                Lbl("Langsam und kontrolliert: etwa 2 Sekunden hin, 2–3 Sekunden zurück. Bei Schmerzen abbrechen.")
            }
            Gym.last(d, it.key)?.let { l -> Spacer(Modifier.height(6.dp)); Lbl("Letztes Mal (${l.date}): " + l.sets.joinToString(" · ") { s -> "${s.kg.de(1)} kg × ${s.reps}" }) }
            if (!complete) {
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (k?.type != "Körpergewicht") Field("kg", kg, { v -> kg = v }, Modifier.weight(1f), KeyboardType.Decimal)
                    Field("Wdh.", reps, { v -> reps = v }, Modifier.weight(1f), KeyboardType.Number)
                }
                Spacer(Modifier.height(8.dp))
                BigButton("Satz ${it.done.size + 1} erledigt") {
                    add(GymSet(kg.replace(',', '.').toDoubleOrNull() ?: 0.0, reps.toIntOrNull() ?: it.repHigh))
                }
            }
            if (it.done.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Lbl(it.done.joinToString(" · ") { s -> "${s.kg.de(1)} × ${s.reps}" }, modifier = Modifier.weight(1f))
                    Box(Modifier.clip(RoundedCornerShape(12.dp)).background(p.line).clickable { undo() }.padding(horizontal = 10.dp, vertical = 6.dp)) { T("Rückgängig", 12) }
                }
            }
        }
    }
}
