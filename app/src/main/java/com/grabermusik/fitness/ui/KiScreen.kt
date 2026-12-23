package com.grabermusik.fitness.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.grabermusik.fitness.*

/** Laden des KI-Modells – im WLAN oder nach Rückfrage auch über Mobilfunk. */
@Composable
fun KiDownload(vm: MainVm) {
    val ki = vm.ki; val p = LocalPal.current
    var sure by remember { mutableStateOf(false) }
    if (!ki.loading) {
        T(if (ki.upgrade) "Besseres Modell laden" else "KI einmalig laden", 16, FontWeight.SemiBold); Lbl(if (ki.upgrade) "Gemma 4 E4B (3,5 GB) antwortet genauer. Bis es geladen ist, hilft dir das kleinere weiter; danach wird das kleinere gelöscht." else "Lädt Googles offenes Modell Gemma 4 E4B (3,5 GB). Danach läuft alles ohne Internet, deine Daten bleiben auf dem Handy.")
        ki.note?.let { T(it, 13, color = p.warn) }
        Spacer(Modifier.height(8.dp))
        if (!sure) BigButton("KI laden") { if (ki.metered() && !ki.offline()) sure = true else ki.download(false) }
        else {
            T("Du bist im Mobilfunk. Der Download verbraucht bis zu 3,5 GB von deinem Datenvolumen.", 14); Spacer(Modifier.height(8.dp))
            BigButton("Trotzdem jetzt laden") { sure = false; ki.download(true) }; Spacer(Modifier.height(6.dp))
            OutlineButton("Im WLAN laden") { sure = false; ki.download(false) }
        }
        return
    }
    Lbl(if (ki.checking) "Geladen – die Datei wird geprüft …" else (if (ki.upgrade) "Besseres Modell wird geladen · " else "KI wird geladen · ") + "${(ki.loadedMb / 1000.0).de(2)} von ${(ki.totalMb / 1000.0).de(2)} GB")
    Spacer(Modifier.height(6.dp)); Bar((ki.loadedMb / ki.totalMb.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f), height = 6.dp)
    ki.wait?.let { Spacer(Modifier.height(6.dp)); T(it, 14, color = p.warn) } ?: Lbl("Läuft im Hintergrund weiter, du kannst die App schließen.")
    Spacer(Modifier.height(8.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOfNotNull<Pair<String, () -> Unit>>(if (ki.wait == "Wartet auf ein WLAN.") "Jetzt über Mobilfunk laden (bis 3,5 GB)" to { ki.download(true) } else null, "Abbrechen" to { ki.cancelLoad() }).forEach { (t, f) ->
            Box(Modifier.clip(RoundedCornerShape(14.dp)).background(p.line).clickable { f() }.padding(horizontal = 12.dp, vertical = 9.dp)) { T(t, 13, FontWeight.SemiBold) } }
    }
}

/** Fragefeld mit Antwort – im Coach-Fenster und auf der Seite „Helfer“. */
@Composable
fun KiBox(vm: MainVm, d: AppData, act: Actions, go: (String) -> Unit) {
    val p = LocalPal.current; val ki = vm.ki
    var q by remember { mutableStateOf("") }
    LaunchedEffect(Unit) { ki.check() }
    fun send(s: String) { ki.ask(s, d); q = "" }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(p.card).padding(16.dp)) {
        when (ki.state) {
            KiSession.State.CHECK -> Lbl("Prüfe die KI auf deinem Handy …")
            KiSession.State.READY -> { Lbl("KI bereit (${ki.engine}) · läuft nur auf diesem Handy"); if (ki.upgrade) { Spacer(Modifier.height(10.dp)); KiDownload(vm) } }
            KiSession.State.LOADABLE, KiSession.State.LOADING -> KiDownload(vm)
        }
        Spacer(Modifier.height(10.dp))
        Field("Frag etwas oder trag etwas ein", q, { q = it })
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.weight(1f).clip(RoundedCornerShape(24.dp)).border(1.dp, p.line2, RoundedCornerShape(24.dp)).clickable { act.speak { said -> send(said) } }.padding(vertical = 13.dp), contentAlignment = Alignment.Center) { T("Sprechen", 15, FontWeight.SemiBold) }
            val on = q.isNotBlank() || ki.busy
            Box(Modifier.weight(1f).clip(RoundedCornerShape(24.dp)).background(if (on) p.text else p.line).clickable(enabled = on) { if (ki.busy) ki.stop() else send(q) }.padding(vertical = 13.dp), contentAlignment = Alignment.Center) { T(if (ki.busy) "Stopp" else "Fragen", 15, FontWeight.SemiBold, if (on) p.bg else p.muted) }
        }
        ki.question?.let { a ->
            Spacer(Modifier.height(14.dp)); T(a, 13, color = p.muted); Spacer(Modifier.height(4.dp))
            T(ki.text.ifBlank { if (ki.busy) "Denke nach …" else "" }, 16, lh = 1.45f)
            if (!ki.busy) {
                if (ki.strange.isNotEmpty()) { Spacer(Modifier.height(6.dp)); T("Achtung: ${ki.strange.joinToString(", ")} steht nicht in deinen Daten.", 13, color = p.warn) }
                ki.note?.let { Spacer(Modifier.height(6.dp)); Lbl(it) }
                ki.action?.let { x -> Spacer(Modifier.height(12.dp)); BigButton(x.label()) { ki.confirm(go) }; Spacer(Modifier.height(6.dp)); OutlineButton("Nein") { ki.dismiss() } }
            }
        }
    }
    if (ki.question == null) Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 10.dp, start = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("Warum ist meine Tagesform so?", "Was soll ich heute trainieren?", "Wie war meine Woche?", "Was beeinflusst meinen Schlaf?").forEach { s ->
            Box(Modifier.clip(RoundedCornerShape(20.dp)).background(p.card).clickable { send(s) }.padding(horizontal = 14.dp, vertical = 10.dp)) { T(s, 14) } }
    }
}

@Composable
fun KiScreen(vm: MainVm, d: AppData, nav: Nav, act: Actions) {
    val p = LocalPal.current; val ctx = LocalContext.current
    Page {
        BackRow("Zurück", nav.back)
        Headline("Helfer", 32)
        KiBox(vm, d, act) { nav.go(it) }
        CardBox(pad = 16.dp) {
            T("Was ich mir gemerkt habe", 16, FontWeight.SemiBold)
            if (d.aiNotes.isEmpty()) Lbl("Sag zum Beispiel „Merk dir, dass ich montags Ruhetag mache“. Das fließt ab dann in jede Antwort ein.")
            d.aiNotes.forEach { n -> Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) { T(n, 14, modifier = Modifier.weight(1f)); Spacer(Modifier.width(8.dp)); Lbl("Löschen", p.warn, modifier = Modifier.clickable { vm.remove("Notiz gelöscht", { it.copy(aiNotes = (it.aiNotes + n).distinct()) }) { it.copy(aiNotes = it.aiNotes - n) } }) } }
        }
        BalanceCard(d)
        val issues = rememberAsync(d) { SelfCheck.run(d) }
        CardBox(pad = 16.dp) {
            T("Selbstprüfung", 16, FontWeight.SemiBold)
            when { issues == null -> Lbl("Prüfe die letzten 60 Tage …")
                issues.isEmpty() -> Lbl("Keine widersprüchlichen Werte in den letzten 60 Tagen.")
                else -> { Lbl(if (issues.size == 1) "1 Wert passt nicht zusammen:" else "${issues.size} Werte passen nicht zusammen:"); issues.take(8).forEach { T("${fmtDate(it.date)}: ${it.text}", 14, modifier = Modifier.padding(top = 6.dp)) }
                    if (issues.size > 8) Lbl("und ${issues.size - 8} weitere im Bericht"); Spacer(Modifier.height(10.dp))
                    OutlineButton("Bericht kopieren") { (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("Selbstprüfung", SelfCheck.report(issues, try { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: "" } catch (_: Exception) { "" }))); vm.toast = "Bericht kopiert" } } }
        }
        if (vm.ki.state == KiSession.State.READY && vm.ki.hasGemma()) { var ask by remember { mutableStateOf(false) }
            if (!ask) OutlineButton("KI-Modell löschen") { ask = true } else OutlineButton("Wirklich löschen?") { ask = false; vm.ki.delete() } }
        if (d.aiChat.isNotEmpty()) CardBox(pad = 16.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) { T("Verlauf", 16, FontWeight.SemiBold, modifier = Modifier.weight(1f)); Lbl("Löschen", p.warn, modifier = Modifier.clickable { val old = d.aiChat; vm.remove("Verlauf gelöscht", { it.copy(aiChat = old + it.aiChat) }) { it.copy(aiChat = emptyList()) } }) }
            d.aiChat.reversed().take(12).forEach { m -> Spacer(Modifier.height(12.dp)); T(m.q, 13, color = p.muted); T(m.a, 14, lh = 1.4f) }
        }
    }
}
