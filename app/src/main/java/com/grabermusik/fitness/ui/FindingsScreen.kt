package com.grabermusik.fitness.ui

import android.graphics.Bitmap
import android.widget.MediaController
import android.widget.VideoView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.grabermusik.fitness.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

/** Einstieg zu den Befunden */
@Composable
fun FindingsLink(d: AppData, nav: Nav) { val p = LocalPal.current; val n = d.findings.count { it.active }
    CardBox(pad = 16.dp, onClick = { nav.go("befunde") }) { Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { T("Befunde", 16, FontWeight.SemiBold); Lbl(if (n == 0) "MRT-Bilder, Videos und Arztberichte ablegen und verstehen" else if (n == 1) "1 aktueller Befund" else "$n aktuelle Befunde") }; T("›", 20, color = p.muted) } } }

/** Alle Befunde */
@Composable
fun FindingsScreen(d: AppData, nav: Nav) {
    val p = LocalPal.current
    Page {
        BackRow("Zurück", nav.back)
        Headline("Befunde", 32)
        Lbl("MRT-, Röntgen- und andere Bilder, Videos und Arztberichte an einem Ort. Alles bleibt auf deinem Handy.")
        BigButton("Befund hinzufügen") { nav.go("befund:neu-" + UUID.randomUUID().toString().take(8)) }
        d.findings.sortedByDescending { it.date }.forEach { f ->
            CardBox(pad = 14.dp, onClick = { nav.go("befund:" + f.id) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    f.files.firstOrNull()?.let { FindingThumb(it, Modifier.size(64.dp)); Spacer(Modifier.width(14.dp)) }
                    Column(Modifier.weight(1f)) {
                        T(f.title.ifBlank { f.area.ifBlank { "Befund" } }, 16, FontWeight.SemiBold)
                        Lbl(listOf(f.area, fmtDate(f.date), if (f.files.size == 1) "1 Datei" else "${f.files.size} Dateien").filter { it.isNotBlank() }.joinToString(" · "))
                        if (f.active && f.spare.isNotEmpty()) Lbl("Schonen: ${f.spare.joinToString(", ")}", p.warn)
                    }
                    T("›", 20, color = p.muted)
                } }
        }
    }
}

@Composable
private fun FindingThumb(name: String, modifier: Modifier) {
    val ctx = LocalContext.current; val p = LocalPal.current
    val bmp by produceState<Bitmap?>(null, name) { value = withContext(Dispatchers.IO) { try { val f = Findings.file(ctx, name)
        if (Findings.isVideo(name)) android.media.MediaMetadataRetriever().let { r -> try { r.setDataSource(f.path); r.getFrameAtTime(500_000) } finally { r.release() } } else Vision.load(f, 300) } catch (_: Exception) { null } } }
    Box(modifier.clip(RoundedCornerShape(16.dp)).background(p.line), contentAlignment = Alignment.Center) {
        bmp?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        if (Findings.isVideo(name)) Box(Modifier.size(32.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.6f)), contentAlignment = Alignment.Center) { T("▶", 13, color = Color.White) }
    }
}

/** Bild zum Vergrößern mit zwei Fingern oder Video zum Abspielen */
@Composable
private fun FindingViewer(name: String, close: () -> Unit) {
    val ctx = LocalContext.current; val f = remember(name) { Findings.file(ctx, name) }
    Dialog(close, DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
            if (Findings.isVideo(name)) AndroidView({ c -> VideoView(c).apply { val mc = MediaController(c); mc.setAnchorView(this); setMediaController(mc); setVideoPath(f.path); start() } }, Modifier.fillMaxWidth(), onRelease = { it.stopPlayback() })
            else { val bmp by produceState<Bitmap?>(null, name) { value = withContext(Dispatchers.IO) { try { Vision.load(f, 2000) } catch (_: Exception) { null } } }
                var z by remember { mutableStateOf(1f) }; var o by remember { mutableStateOf(Offset.Zero) }
                bmp?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize().pointerInput(name) { detectTransformGestures { _, pan, zoom, _ -> z = (z * zoom).coerceIn(1f, 8f); o = if (z == 1f) Offset.Zero else o + pan } }
                    .graphicsLayer { scaleX = z; scaleY = z; translationX = o.x; translationY = o.y }, contentScale = ContentScale.Fit) } }
            Box(Modifier.align(Alignment.TopEnd).padding(18.dp).size(44.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.2f)).clickable(onClick = close), contentAlignment = Alignment.Center) { T("✕", 16, color = Color.White) }
        }
    }
}

@Composable
fun FindingScreen(vm: MainVm, d: AppData, nav: Nav, id: String) {
    val p = LocalPal.current; val ctx = LocalContext.current; val scope = rememberCoroutineScope(); val ki = vm.ki
    val isNew = id.startsWith("neu-"); val key = id.removePrefix("neu-")
    val f = d.findings.firstOrNull { it.id == key } ?: Finding(key, today())
    // jede Änderung wird gleich gespeichert – so geht nichts verloren, wenn die App beim Auswählen im Hintergrund war
    fun save(g: (Finding) -> Finding) = vm.update { a -> val cur = a.findings.firstOrNull { it.id == key } ?: Finding(key, today()); a.copy(findings = a.findings.filter { it.id != key } + g(cur)) }
    var view by remember { mutableStateOf<String?>(null) }; var busy by remember { mutableStateOf<String?>(null) }; var del by remember { mutableStateOf(false) }
    var title by remember { mutableStateOf(f.title) }; var report by remember { mutableStateOf(f.report) }; var advice by remember { mutableStateOf(f.advice) }
    var live by remember { mutableStateOf("") }; var job by remember { mutableStateOf<Job?>(null) }
    LaunchedEffect(Unit) { ki.check() }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris -> if (uris.isNotEmpty()) scope.launch {
        for ((i, u) in uris.withIndex()) { busy = "Übernehme ${i + 1} von ${uris.size} …"
            try { val names = withContext(Dispatchers.IO) { Findings.import(ctx, u) }; save { it.copy(files = it.files + names) } } catch (e: Exception) { vm.toast = e.message } }
        // Bericht gleich mitlesen: Text, Titel und Körperstelle füllen sich von selbst
        if (report.isBlank()) { busy = "Lese den Bericht …"; val fs = vm.store.value.findings.firstOrNull { it.id == key }?.files.orEmpty()
            val t = try { withContext(Dispatchers.Default) { Findings.read(ctx, fs) } } catch (_: Exception) { "" }
            if (t.isNotBlank()) { report = t; val (ti, ar) = Care.guess(t); if (title.isBlank()) title = ti; save { it.copy(report = t, title = title, area = it.area.ifBlank { ar }) } } }
        busy = null } }
    fun read() { scope.launch { busy = "Lese den Text …"; val t = try { withContext(Dispatchers.Default) { Findings.read(ctx, f.files) } } catch (_: Exception) { "" }
        busy = null; if (t.isBlank()) vm.toast = "Kein lesbarer Bericht auf den Bildern" else { report = (report + "\n\n" + t).trim(); save { it.copy(report = report) } } } }
    fun explain() { job = scope.launch { live = ""; busy = "Erkläre den Bericht …"
        try { val raw = StringBuilder(); KiModel.stream(Findings.SYSTEM, "BERICHT\n" + report.take(6000), 700).collect { raw.append(it); live = Ki.clean(raw.toString()) }
            val done = live; if (done.isNotBlank()) save { it.copy(explained = done, pasted = false) } } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Throwable) { vm.toast = e.message ?: "Die KI konnte nicht antworten" } finally { busy = null } } }
    view?.let { FindingViewer(it) { view = null } }
    Page {
        BackRow("Befunde", nav.back)
        Headline(if (isNew && f.title.isBlank()) "Neuer Befund" else f.title.ifBlank { "Befund" }, 30)
        CardBox(pad = 16.dp) {
            T("Bilder, Videos, Bericht", 17, FontWeight.SemiBold)
            Lbl("Fotos, MRT-Bilder, Videos oder PDF. Antippen zum Vergrößern."); Spacer(Modifier.height(10.dp))
            f.files.chunked(3).forEach { row -> Row(Modifier.padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { n -> Box(Modifier.weight(1f).aspectRatio(1f)) { FindingThumb(n, Modifier.fillMaxSize().clickable { view = n })
                    Box(Modifier.align(Alignment.TopEnd).padding(6.dp).size(28.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.6f)).clickable { val i = f.files.indexOf(n); vm.remove("Datei entfernt", { a -> a.copy(findings = a.findings.map { x -> if (x.id == key && n !in x.files) x.copy(files = x.files.toMutableList().also { l -> l.add(i.coerceIn(0, l.size), n) }) else x }) }) { a -> a.copy(findings = a.findings.map { x -> if (x.id == key) x.copy(files = x.files - n) else x }) } }, contentAlignment = Alignment.Center) { T("✕", 11, color = Color.White) } } }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) } } }
            busy?.let { T(it, 14, color = p.muted); Spacer(Modifier.height(6.dp)) }
            OutlineButton("Dateien auswählen") { if (busy == null) try { pick.launch(arrayOf("image/*", "video/*", "application/pdf")) } catch (_: Exception) { vm.toast = "Dateiauswahl nicht verfügbar" } }
        }
        CardBox(pad = 16.dp) {
            Field("Titel (z. B. MRT Lendenwirbelsäule)", title, { title = it; save { x -> x.copy(title = it) } }); Spacer(Modifier.height(10.dp))
            Pills(Findings.AREAS, { it == f.area }) { a -> save { it.copy(area = if (it.area == a) "" else a) } }
        }
        Findings.alarm(f.area)?.let { CardBox(pad = 16.dp, border = p.warn) { T("Wann du nicht warten solltest", 16, FontWeight.SemiBold, p.warn); T(it, 14, lh = 1.4f) } }
        val rules = Care.rules(f)
        rules.forEach { r -> CardBox(pad = 16.dp) {
            Lbl("In deinem Bericht erkannt"); T(r.name + (Care.grade(f.report)?.let { " · Grad $it" } ?: ""), 20, FontWeight.SemiBold); Spacer(Modifier.height(4.dp)); T(r.short, 14, lh = 1.4f)
            Care.notes(f).forEach { Spacer(Modifier.height(8.dp)); T(it, 14, FontWeight.SemiBold, p.warn, lh = 1.4f) }
            listOf("Eher geeignet" to r.good, "Vorerst meiden" to r.careful, "Im Alltag" to r.daily, "Fragen an deinen Arzt" to r.ask).forEach { (h, l) -> Spacer(Modifier.height(12.dp)); T(h, 15, FontWeight.SemiBold); l.forEach { T("• $it", 14, lh = 1.4f) } }
            Spacer(Modifier.height(12.dp)); Pills(listOf("Im Training beachten", "Nicht beachten"), { (it == "Im Training beachten") == f.care }) { s -> save { it.copy(care = s == "Im Training beachten") } }
            Spacer(Modifier.height(8.dp)); BigButton("Übungen im Studio planen") { nav.go("studio") }
            Spacer(Modifier.height(8.dp)); Lbl("Allgemeine Empfehlungen, keine Behandlung. Was dein Arzt oder deine Physiotherapie sagt, geht vor. Quellen: ${r.sources.joinToString("; ")}.")
        } }
        Care.terms(f.report).takeIf { it.isNotEmpty() }?.let { l -> CardBox(pad = 16.dp) { T("Fachwörter in deinem Bericht", 17, FontWeight.SemiBold); l.forEach { (a, b) -> Spacer(Modifier.height(8.dp)); T(a, 14, FontWeight.SemiBold); T(b, 14, lh = 1.4f) } } }
        CardBox(pad = 16.dp) {
            T("Bericht verstehen", 17, FontWeight.SemiBold)
            Lbl("Die KI erklärt den Arztbericht in einfachen Worten. Bilder deutet sie nicht: Dabei kann sie etwas übersehen oder erfinden, das gehört in ärztliche Hände.")
            Spacer(Modifier.height(10.dp))
            Field("Text des Berichts", report, { report = it; save { x -> x.copy(report = it) } }, singleLine = false)
            Spacer(Modifier.height(10.dp))
            if (f.files.any { !Findings.isVideo(it) }) { OutlineButton("Text aus Bildern und PDF lesen") { if (busy == null) read() }; Spacer(Modifier.height(8.dp)) }
            if (ki.state == KiSession.State.READY) BigButton(if (job?.isActive == true) "Stopp" else "Einfach erklären", enabled = report.length > 40 && (busy == null || job?.isActive == true)) { if (job?.isActive == true) job?.cancel() else explain() }
            else KiDownload(vm)
            Spacer(Modifier.height(8.dp))
            // Der genauere Weg: Bericht anonymisiert kopieren, woanders erklären lassen, Antwort hier einfügen
            val clip = ctx.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlineButton("Für Claude kopieren", Modifier.weight(1f)) { if (report.length > 40) { clip.setPrimaryClip(android.content.ClipData.newPlainText("Befund", Findings.question(f.copy(report = report)))); vm.toast = "Kopiert. Prüfe vor dem Senden, dass dein Name nicht mehr drinsteht." } else vm.toast = "Erst den Text des Berichts eintragen" }
                OutlineButton("Auswertung einfügen", Modifier.weight(1f)) { val t = clip.primaryClip?.getItemAt(0)?.coerceToText(ctx)?.toString()?.trim().orEmpty(); if (t.length < 20) vm.toast = "Kopiere zuerst die Auswertung" else { live = ""; save { it.copy(explained = Ki.clean(t).take(8000), pasted = true) } } }
            }
            (live.ifBlank { f.explained }).takeIf { it.isNotBlank() }?.let { Spacer(Modifier.height(12.dp)); T(it, 15, lh = 1.45f); Spacer(Modifier.height(8.dp)); Lbl((if (f.pasted && live.isBlank()) "Von dir eingefügte Auswertung. " else "Von der KI auf deinem Handy erklärt. ") + "Kann Fehler enthalten, es gilt, was dein Arzt sagt. Der Helfer nutzt sie bei deinen Fragen.") }
        }
        CardBox(pad = 16.dp) {
            T("Was dein Arzt gesagt hat", 17, FontWeight.SemiBold); Lbl("Das beachten Trainingsplan und Helfer."); Spacer(Modifier.height(10.dp))
            Field("Vorgaben, z. B. nicht schwer heben", advice, { advice = it; save { x -> x.copy(advice = it) } }, singleLine = false); Spacer(Modifier.height(10.dp))
            Lbl("Im Studio nicht trainieren:"); Spacer(Modifier.height(6.dp))
            Pills(Gym.GROUPS, { it in f.spare }) { g -> save { it.copy(spare = if (g in it.spare) it.spare - g else it.spare + g) } }
            Spacer(Modifier.height(10.dp)); Pills(listOf("Gilt gerade", "Erledigt"), { (it == "Gilt gerade") == f.active }) { s -> save { it.copy(active = s == "Gilt gerade") } }
        }
        if (d.findings.any { it.id == key }) OutlineButton(if (del) "Wirklich mit allen Dateien löschen?" else "Befund löschen") { if (!del) del = true else { f.files.forEach { Findings.file(ctx, it).delete() }; vm.update { a -> a.copy(findings = a.findings.filter { it.id != key }) }; nav.back() } }
        Spacer(Modifier.height(20.dp))
    }
}
