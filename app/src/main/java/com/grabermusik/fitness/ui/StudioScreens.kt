package com.grabermusik.fitness.ui

import android.graphics.Bitmap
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
import kotlinx.coroutines.launch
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
            Vision.load(f, 800)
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
            Pills(listOf("Oberkörper", "Unterkörper", "Ganzkörper"), { if (it == "Ganzkörper") groups.isEmpty() else it in groups }) { g ->
                groups = if (g == "Ganzkörper") emptySet() else if (g in groups) groups - g else groups + g }
            Spacer(Modifier.height(8.dp)); Lbl("oder gezielt")
            Spacer(Modifier.height(6.dp))
            Pills(Gym.GROUPS, { it in groups }) { g -> groups = if (g in groups) groups - g else groups + g }
            Spacer(Modifier.height(14.dp)); Lbl("Ziel")
            Spacer(Modifier.height(6.dp)); Pills(Gym.GOALS, { it == goal }) { goal = it }
            if (goal != "Beweglichkeit" && Care.active(d).any { it.gentle }) Lbl("Wegen deines Befunds: Rumpf zuerst, dann ${if (goal == "Kraftausdauer") "15–20" else "10–15"} Wiederholungen mit mäßigem Gewicht")
            else Lbl(when (goal) { "Kraft" -> "Schwer, wenige Wiederholungen (4–8), lange Pausen"; "Beweglichkeit" -> "Nur Dehngeräte: je 2 × 30 Sekunden halten"; "Kraftausdauer" -> "Leichter, viele Wiederholungen (15–20), kurze Pausen"; else -> "Mittelschwer, 8–12 Wiederholungen" })
            Spacer(Modifier.height(14.dp)); Lbl("Zeit")
            Spacer(Modifier.height(6.dp)); Pills(Gym.TIMES.map { "$it Min." }, { it == "$time Min." }) { time = it.removeSuffix(" Min.").toInt() }
            Spacer(Modifier.height(16.dp))
            BigButton("Plan erstellen") {
                vm.update { it.copy(gymPlan = Gym.plan(it, groups.toList(), goal, time)) }; nav.go("studioplan")
            }
        }
        if (d.gymLog.isNotEmpty()) CardBox(pad = 16.dp, onClick = { nav.go("studioverlauf") }) {
            val tr = remember(d.gymLog) { GymStats.trend(d) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { T("Verlauf und Fortschritt", 16, FontWeight.SemiBold); Lbl(tr?.text ?: "Deine Gewichte je Gerät") }
                tr?.let { T((if (it.pct >= 0) "+" else "−") + kotlin.math.abs(it.pct).roundToInt() + " %", 20, FontWeight.SemiBold, if (it.pct > 1) Good else if (it.pct < -1) Low else p.muted) }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            T("Meine Geräte", 20, FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Box(Modifier.clip(RoundedCornerShape(16.dp)).background(p.accent).clickable { nav.go("geraet:neu") }.padding(horizontal = 14.dp, vertical = 8.dp)) {
                T("+ Gerät hinzufügen", 13, FontWeight.SemiBold, p.onAccent) }
        }
        if (d.machines.isEmpty()) Lbl("Fotografiere die Geräte in deinem Studio oder nimm Bilder aus deiner Galerie und wähle aus, was es für ein Gerät ist. Danach plant die App mit genau diesen Geräten, zeigt das Foto im Training und merkt sich deine Gewichte.")
        d.machines.forEach { m ->
            val k = Gym.kindOf(m); val l = Gym.last(d, "m:" + m.id)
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

/** Gerät anlegen oder ändern: Foto, Erkennung, Name, Muskelgruppen, Einstellungen. */
@Composable
fun MachineScreen(vm: MainVm, d: AppData, nav: Nav, id: String) {
    val p = LocalPal.current; val ctx = LocalContext.current
    val old = d.machines.firstOrNull { it.id == id }
    val mid = remember { old?.id ?: UUID.randomUUID().toString().take(8) }
    var kind by remember { mutableStateOf(old?.kind) }
    var name by remember { mutableStateOf(old?.name ?: "") }
    var setting by remember { mutableStateOf(old?.setting ?: "") }
    var photo by remember { mutableStateOf(old?.photo) }
    var groups by remember { mutableStateOf(old?.let { Gym.kindOf(it)?.groups } ?: emptyList()) }
    var big by remember { mutableStateOf(old?.big ?: false) }
    var how by remember { mutableStateOf(old?.how ?: emptyList()) }
    var ver by remember { mutableStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var info by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { vm.ki.check() }
    val ready = vm.ki.state == KiSession.State.READY
    val scope = rememberCoroutineScope()
    val target = remember { photoFile(ctx, "$mid.jpg") }
    fun recognize() {
        if (photo == null || busy) return
        busy = true; info = null
        scope.launch {
            try {
                val r = withContext(Dispatchers.Default) { Vision.recognize(target, ready) }
                if (r == null) { info = "Kein Name am Schild lesbar. Nimm ein Bild, auf dem das Schild größer zu sehen ist, oder wähle das Gerät unten aus."; busy = false; return@launch }
                kind = r.kind ?: "frei"; name = r.name; groups = r.groups; big = r.kind?.let { k -> Gym.kind(k)?.big } ?: r.big; how = r.how
                info = (if (r.sure < 0.6) "Nicht ganz sicher – bitte prüfen. " else "Erkannt. ") + (r.note ?: "")
            } catch (e: Exception) { info = e.message ?: "Erkennung fehlgeschlagen" }
            busy = false
        }
    }
    // sobald die KI geladen ist, ein noch unbekanntes Gerät von selbst erkennen
    LaunchedEffect(ready) { if (ready && photo != null && kind == null) recognize() }
    val cam = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok -> if (ok) { photo = "$mid.jpg"; ver++; recognize() } }
    fun shoot() { val uri: Uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", target); try { cam.launch(uri) } catch (_: Exception) { vm.toast = "Kamera nicht verfügbar" } }
    // Systemauswahl für Bilder: die App sieht nur das gewählte Bild und braucht keine Berechtigung
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> if (uri != null) scope.launch {
        if (withContext(Dispatchers.IO) { Vision.import(ctx, uri, target) }) { photo = "$mid.jpg"; ver++; recognize() } else vm.toast = "Das Bild lässt sich nicht öffnen" } }
    fun choose() { try { pick.launch(androidx.activity.result.PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) } catch (_: Exception) { vm.toast = "Bildauswahl nicht verfügbar" } }
    Page {
        BackRow("Studio", nav.back)
        Headline(if (old == null) "Neues Gerät" else old.name, 30)
        MachinePhoto(photo, if (photo == null) 120.dp else 220.dp, Modifier.fillMaxWidth(), ver)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (photo == null) BigButton("Fotografieren", Modifier.weight(1f), enabled = !busy) { shoot() } else OutlineButton("Neu fotografieren", Modifier.weight(1f)) { if (!busy) shoot() }
            OutlineButton("Bild auswählen", Modifier.weight(1f)) { if (!busy) choose() }
        }
        if (photo == null) Lbl("Am besten ist der Name auf dem Schild zu lesen.")
        if (photo != null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf<Pair<String, () -> Unit>>("Foto drehen" to { Vision.rotate(target); ver++ }, "Erneut erkennen" to { recognize() }).forEach { (t, f) ->
                    Box(Modifier.clip(RoundedCornerShape(12.dp)).background(p.line).clickable(enabled = !busy) { f() }.padding(horizontal = 12.dp, vertical = 8.dp)) { T(t, 13) } }
            }
            (if (busy) "Erkenne Gerät …" else info)?.let { T(it, 14, color = if (it.startsWith("Erkannt")) Good else p.text) }
        }
        if (vm.ki.state == KiSession.State.LOADABLE || vm.ki.state == KiSession.State.LOADING) CardBox(pad = 16.dp) {
            Lbl("Das Schild am Gerät liest die App schon jetzt. Für Geräte ohne lesbares Schild hilft das KI-Modell:"); Spacer(Modifier.height(6.dp))
            KiDownload(vm)
        }
        Field("Name", name, { name = it })
        CardBox(pad = 16.dp) {
            T("Trainiert", 16, FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            Pills(Gym.GROUPS, { it in groups }) { g -> groups = if (g in groups) groups - g else groups + g }
            Spacer(Modifier.height(12.dp))
            T("Art des Geräts", 14, FontWeight.SemiBold)
            Lbl(if (kind == "frei") "Nicht im Katalog – die Anleitung kommt aus der Erkennung." else "Bestimmt die Anleitung. Bei Bedarf ändern.")
            Spacer(Modifier.height(8.dp))
            fun pick(n: String) { val k = Gym.KINDS.first { it.name == n }; if (name.isBlank() || Gym.KINDS.any { it.name == name }) name = k.name; kind = k.key; groups = k.groups; big = k.big; how = emptyList() }
            Pills(Gym.KINDS.filter { it.type == "Gerät" || it.type == "Kabel" }.map { it.name } + "Anderes Gerät", { n -> if (n == "Anderes Gerät") kind == "frei" else Gym.kind(kind ?: "")?.name == n }) { n -> if (n == "Anderes Gerät") kind = "frei" else pick(n) }
            Spacer(Modifier.height(12.dp)); T("Dehngeräte", 14, FontWeight.SemiBold); Lbl("Zum Beispiel der Zirkel von extrafit: halten statt Gewicht bewegen."); Spacer(Modifier.height(8.dp))
            Pills(Gym.KINDS.filter { it.type == Gym.STRETCH }.map { it.name.removeSuffix(" (Dehngerät)") }, { n -> Gym.kind(kind ?: "")?.name == "$n (Dehngerät)" }) { n -> pick("$n (Dehngerät)") }
        }
        Field("Deine Einstellung (Sitz 4, Polster 2 …)", setting, { setting = it })
        BigButton(if (old == null) "Gerät speichern" else "Änderungen speichern", enabled = kind != null && name.isNotBlank() && groups.isNotEmpty() && !busy) {
            val m = Machine(mid, kind!!, name.trim(), photo, setting.trim(), groups, big, how)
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
        Headline("${plan.goal} · ${plan.groups.joinToString(", ")}", 26)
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
    val m = d.machines.firstOrNull { x -> "m:" + x.id == it.key }; val k = m?.let { Gym.kindOf(it) } ?: Gym.kind(it.kind)
    val complete = it.done.size >= it.sets
    var kg by remember(it.key, it.done.size) { mutableStateOf((it.done.lastOrNull()?.kg ?: it.kg)?.let { v -> if (v % 1.0 == 0.0) v.roundToInt().toString() else v.de(1) } ?: "") }
    var reps by remember(it.key, it.done.size) { mutableStateOf(it.repHigh.toString()) }
    CardBox(pad = 14.dp, border = if (expanded) p.accent else null, onClick = toggle) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (m != null) { MachinePhoto(m.photo, 52.dp); Spacer(Modifier.width(12.dp)) }
            Column(Modifier.weight(1f)) {
                T(it.title, 16, FontWeight.SemiBold, if (complete) p.muted else p.text)
                Lbl((if (it.hold) "${it.sets} × ${it.repLow} Sekunden halten" else "${it.sets} × ${it.repLow}–${it.repHigh}") + (it.kg?.let { v -> " · ${v.de(1)} kg" } ?: "") + (m?.setting?.takeIf { s -> s.isNotBlank() }?.let { s -> " · $s" } ?: ""))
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
                Lbl(if (it.hold) "Bei Schmerzen abbrechen." else "Langsam und kontrolliert: etwa 2 Sekunden hin, 2–3 Sekunden zurück. Bei Schmerzen abbrechen.")
            }
            Gym.last(d, it.key)?.let { l -> Spacer(Modifier.height(6.dp)); Lbl("Letztes Mal (${l.date}): " + l.sets.joinToString(" · ") { s -> "${s.kg.de(1)} kg × ${s.reps}" }) }
            if (!complete && it.hold) {
                Spacer(Modifier.height(10.dp))
                var left by remember { mutableStateOf(0) }
                LaunchedEffect(left > 0) { while (left > 0) { delay(1000); left--; if (left == 0) add(GymSet(0.0, it.repLow)) } }
                BigButton(if (left > 0) "Halten … $left" else "Durchgang ${it.done.size + 1} starten") { if (left == 0) left = it.repLow }
            } else if (!complete) {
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
                    Lbl(it.done.joinToString(" · ") { s -> if (it.hold) "${s.reps} s" else "${s.kg.de(1)} × ${s.reps}" }, modifier = Modifier.weight(1f))
                    Box(Modifier.clip(RoundedCornerShape(12.dp)).background(p.line).clickable { undo() }.padding(horizontal = 10.dp, vertical = 6.dp)) { T("Rückgängig", 12) }
                }
            }
        }
    }
}

/** Verlauf: alle Übungen mit Fortschritt. */
@Composable
fun StudioHistory(d: AppData, nav: Nav) {
    val p = LocalPal.current
    val tr = remember(d.gymLog) { GymStats.trend(d) }
    val keys = remember(d.gymLog) { GymStats.keys(d).sortedByDescending { k -> GymStats.sessions(d, k).lastOrNull()?.date } }
    Page {
        BackRow("Studio", nav.back)
        Headline("Fortschritt", 34)
        tr?.let { t ->
            CardBox(pad = 18.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) { T(t.text, 16, FontWeight.SemiBold); Lbl("gemessen am geschätzten Maximalgewicht je Übung") }
                    T((if (t.pct >= 0) "+" else "−") + kotlin.math.abs(t.pct).de(1) + " %", 24, FontWeight.SemiBold, if (t.pct > 1) Good else if (t.pct < -1) Low else p.muted)
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) { Lbl("↑ ${t.up} stärker", Good); Lbl("→ ${t.same} gleich"); Lbl("↓ ${t.down} schwächer", Low) }
            }
        } ?: Lbl("Ab der zweiten Einheit an einem Gerät siehst du hier, ob du stärker wirst.")
        keys.forEach { k ->
            val l = GymStats.sessions(d, k); val last = l.last(); val ch = GymStats.change(l)
            val m = d.machines.firstOrNull { "m:" + it.id == k }
            CardBox(pad = 12.dp, onClick = { nav.go("uebung:$k") }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (m != null) { MachinePhoto(m.photo, 52.dp); Spacer(Modifier.width(12.dp)) }
                    Column(Modifier.weight(1f)) {
                        T(GymStats.name(d, k), 15, FontWeight.SemiBold)
                        Lbl("${last.date.substring(8, 10)}.${last.date.substring(5, 7)}. · ${last.topKg.de(1)} kg · ${last.sets.size} Sätze · ${l.size}× trainiert")
                    }
                    ch?.let { c -> T(if (c > 1) "↑" else if (c < -1) "↓" else "→", 22, FontWeight.SemiBold, if (c > 1) Good else if (c < -1) Low else p.muted) }
                }
            }
        }
    }
}

/** Eine Übung im Verlauf: Kurve und jede Einheit mit mehr/weniger als davor. */
@Composable
fun ExerciseHistory(d: AppData, nav: Nav, key: String) {
    val p = LocalPal.current
    val l = remember(d.gymLog, key) { GymStats.sessions(d, key) }
    Page {
        BackRow("Fortschritt", nav.back)
        Headline(GymStats.name(d, key), 30)
        if (l.size >= 2) CardBox(pad = 14.dp) {
            Lbl("Geschätztes Maximalgewicht (1 Wiederholung)")
            TrendChart(l.map { it.best }, l.map { "${it.date.substring(8, 10)}.${it.date.substring(5, 7)}." }, p.accent, Modifier.fillMaxWidth(), 160.dp) { it.de(0) }
            val first = l.first().best; val now = l.last().best
            Lbl("Seit ${l.first().date.substring(8, 10)}.${l.first().date.substring(5, 7)}.: " + (if (now >= first) "+" else "−") + kotlin.math.abs((now / first - 1) * 100).de(1) + " %")
        }
        l.reversed().forEachIndexed { i, s ->
            val prev = l.getOrNull(l.size - 2 - i)
            CardBox(pad = 14.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        T("${s.date.substring(8, 10)}.${s.date.substring(5, 7)}.${s.date.substring(0, 4)}", 15, FontWeight.SemiBold)
                        Lbl(s.sets.joinToString(" · ") { x -> (if (x.kg > 0) "${x.kg.de(1)} kg × " else "") + "${x.reps}" })
                        Lbl("Volumen ${s.volume.de()} kg")
                    }
                    prev?.let { pv ->
                        val dk = s.topKg - pv.topKg; val db = s.best - pv.best
                        val (txt, col) = when { db > pv.best * 0.01 -> (if (dk > 0) "+${dk.de(1)} kg" else "mehr Wdh.") to Good
                            db < -pv.best * 0.01 -> (if (dk < 0) "−${(-dk).de(1)} kg" else "weniger Wdh.") to Low; else -> "gleich" to p.muted }
                        Box(Modifier.clip(RoundedCornerShape(10.dp)).background(col.copy(alpha = 0.16f)).padding(horizontal = 8.dp, vertical = 4.dp)) { T(txt, 12, FontWeight.SemiBold, col) }
                    }
                }
            }
        }
    }
}
