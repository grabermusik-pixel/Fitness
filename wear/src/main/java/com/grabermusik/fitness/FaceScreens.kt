package com.grabermusik.fitness

import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import com.grabermusik.fitness.faces.FaceConfig
import com.grabermusik.fitness.faces.Faces
import kotlinx.coroutines.launch

private fun hex(s: String) = Color(android.graphics.Color.parseColor(s))

/** Alle Zifferblätter dieser App: auswählen, anpassen, auf die Uhr legen. */
@Composable
fun FaceGallery(open: (String) -> Unit) {
    val p = LocalW.current; val ctx = LocalContext.current
    val cat = remember { Faces.catalog(ctx) }
    val active = remember { Faces.active(ctx) }
    val crownSt1 = androidx.wear.compose.foundation.lazy.rememberScalingLazyListState()  // Drehkrone scrollt
    ScalingLazyColumn(Modifier.fillMaxSize().crown(crownSt1), state = crownSt1, horizontalAlignment = Alignment.CenterHorizontally) {
        item { WText("Zifferblätter", 13, FontWeight.SemiBold, p.accentText) }
        if (!Faces.supported()) item { WText("Diese Uhr braucht Wear OS 6, um Zifferblätter aus der App zu übernehmen.", 12, color = p.muted, modifier = Modifier.fillMaxWidth(0.8f), maxLines = 5) }
        cat.faces.forEach { f -> item {
            val bmp = remember(f.id) { try { ctx.assets.open("faces/${f.id}.png").use { BitmapFactory.decodeStream(it) }.asImageBitmap() } catch (_: Exception) { null } }
            Column(Modifier.padding(vertical = 6.dp).clickable { open(f.id) }, horizontalAlignment = Alignment.CenterHorizontally) {
                if (bmp != null) Image(bmp, f.title, Modifier.size(132.dp).clip(CircleShape))
                WText(f.title + if (f.id == active) " ✓" else "", 14, FontWeight.SemiBold, if (f.id == active) p.accentText else p.text)
            }
        } }
    }
}

@Composable
fun FaceEditor(id: String) {
    val p = LocalW.current; val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val cat = remember { Faces.catalog(ctx) }
    val f = cat.faces.firstOrNull { it.id == id } ?: return
    var cfg by remember { mutableStateOf(Faces.config(ctx, id)) }
    var picking by remember { mutableStateOf<Int?>(null) }
    var status by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    fun set(c: FaceConfig) { cfg = c; Faces.save(ctx, id, c) }
    fun install() {
        busy = true; status = "Paket bauen"
        scope.launch {
            val r = Faces.install(ctx, f, cfg) { status = it }
            busy = false
            status = when (r) {
                is Faces.Result.Done -> (if (r.active) "Fertig – das Zifferblatt ist aktiv." else "Installiert. Wähle es jetzt aus: Zifferblatt lange drücken.") + (r.note?.let { " $it" } ?: "")
                is Faces.Result.Failed -> "Fehler bei „${r.step}“: ${r.detail}"
            }
        }
    }
    val perm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { install() }
    val bgIdx = if (cfg.bg >= 0) cfg.bg else f.bg
    val slot = picking?.let { n -> f.slots.firstOrNull { it.id == n } }
    val crownSt2 = androidx.wear.compose.foundation.lazy.rememberScalingLazyListState()  // Drehkrone scrollt
    ScalingLazyColumn(Modifier.fillMaxSize().crown(crownSt2), state = crownSt2, horizontalAlignment = Alignment.CenterHorizontally) {
        if (slot != null) {
            item { WText(slot.label, 13, FontWeight.SemiBold, p.accentText) }
            val cur = cfg.slots[slot.id.toString()] ?: slot.prov
            Faces.PROVIDERS.forEach { (cls, name) -> item {
                CapButton(name, if (cls == cur) p.accent else p.card, if (cls == cur) p.onAccent else p.text, Modifier.fillMaxWidth(0.86f).padding(vertical = 2.dp)) { set(cfg.copy(slots = cfg.slots + (slot.id.toString() to cls))); picking = null }
            } }
        } else {
            item { WText(f.title, 14, FontWeight.SemiBold, p.accentText) }
            item { WText("Farbe", 12, color = p.muted) }
            item { CapButton(cat.accents[cfg.accent % cat.accents.size], hex(cat.accentColors[cfg.accent % cat.accentColors.size]), Color.Black, Modifier.fillMaxWidth(0.8f)) { set(cfg.copy(accent = (cfg.accent + 1) % cat.accents.size)) } }
            item { WText("Hintergrund", 12, color = p.muted, modifier = Modifier.padding(top = 4.dp)) }
            item { CapButton(cat.backgrounds[bgIdx % cat.backgrounds.size], hex(cat.bgColors[bgIdx % cat.bgColors.size]).let { if (bgIdx == 1) Color(0xFF1A1A1A) else it }, Color.White, Modifier.fillMaxWidth(0.8f)) { set(cfg.copy(bg = (bgIdx + 1) % cat.backgrounds.size)) } }
            if (f.fonts) {
                item { WText("Schrift der Uhrzeit", 12, color = p.muted, modifier = Modifier.padding(top = 4.dp)) }
                item { CapButton(cat.fonts[cfg.font % cat.fonts.size].substringBefore(" –"), p.card, p.text, Modifier.fillMaxWidth(0.8f)) { set(cfg.copy(font = (cfg.font + 1) % cat.fonts.size)) } }
            }
            item { WText("Werte", 12, color = p.muted, modifier = Modifier.padding(top = 4.dp)) }
            f.slots.forEach { s -> item {
                Column(Modifier.fillMaxWidth(0.86f).padding(vertical = 2.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(18.dp)).clickable { picking = s.id }.padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    WText(s.label, 11, color = p.muted); WText(Faces.providerName(cfg.slots[s.id.toString()] ?: s.prov), 14, FontWeight.SemiBold)
                }
            } }
            item { CapButton(if (busy) "Bitte warten …" else "Auf die Uhr", p.accent, p.onAccent, Modifier.fillMaxWidth(0.8f).padding(top = 8.dp)) {
                if (!busy) { if (Faces.supported() && !Faces.canSetActive(ctx)) perm.launch(Faces.PERMISSION_SET_ACTIVE) else install() }
            } }
            status?.let { item { WText(it, 12, color = p.muted, modifier = Modifier.fillMaxWidth(0.84f).padding(top = 4.dp), maxLines = 12) } }
            item { WText("Farbe, Hintergrund und Schrift kannst du später auch direkt am Zifferblatt ändern.", 11, color = p.muted, modifier = Modifier.fillMaxWidth(0.8f).padding(top = 6.dp), maxLines = 4) }
        }
    }
}
