package com.grabermusik.fitness.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.grabermusik.fitness.*
import java.util.UUID

/** Das „+“: überall dieselbe Auswahl zum Eintragen */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlusSheet(nav: Nav, close: () -> Unit) {
    val p = LocalPal.current
    ModalBottomSheet(close, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = p.bg) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 18.dp, end = 18.dp, bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            T("Was möchtest du eintragen?", 20, FontWeight.SemiBold, modifier = Modifier.padding(start = 4.dp, bottom = 4.dp))
            listOf(
                Triple(Glyph.SMILE, "Stimmung", "stimmungneu"), Triple(Glyph.PULSE, "Gewicht", "nachtragen:Messwert"), Triple(Glyph.RUN, "Training", "nachtragen:Training"),
                Triple(Glyph.FLAME, "Studio starten", "studio"), Triple(Glyph.MOON, "Tagschlaf", "napfrage"),
                Triple(Glyph.WAVES, "Beschwerden", "beschwerden"), Triple(Glyph.SPROUT, "Tagebuch", "tagebuch"),
                Triple(Glyph.HEART, "Blutdruck, Labor", "labor"), Triple(Glyph.CROWN, "Befund", "befund:neu"),
                Triple(Glyph.FLAG, "Neues Ziel", "zielneu"),
            ).chunked(if (LocalPane.current >= 600.dp) 3 else 2).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { (g, l, r) ->
                        Row(Modifier.weight(1f).clip(RoundedCornerShape(22.dp)).background(p.card).clickable { close(); nav.go(if (r == "befund:neu") "befund:neu-" + UUID.randomUUID().toString().take(8) else r) }
                            .padding(horizontal = 14.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(36.dp).clip(CircleShape).background(p.line), contentAlignment = Alignment.Center) { GlyphIcon(g, p.text, 18.dp) }
                            Spacer(Modifier.width(10.dp)); T(l, 15, FontWeight.Medium, maxLines = 2)
                        }
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

/** Suche; ohne Eingabe zeigt sie alle Seiten nach Bereichen */
@Composable
fun SearchScreen(d: AppData, nav: Nav) {
    val p = LocalPal.current; var q by rememberSaveable { mutableStateOf("") }; val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (q.isEmpty()) try { focus.requestFocus() } catch (_: Exception) { } }
    val hits = remember(q, d.machines, d.findings) { Search.find(d, q) }
    @Composable fun rows(l: List<Search.Entry>) = CardBox(pad = 12.dp) { l.forEachIndexed { i, e -> Row2(e.title, "›", i == l.size - 1, e.sub) { nav.go(e.route) } } }
    Page {
        BackRow("Zurück", nav.back)
        Field("Wonach suchst du?", q, { q = it }, Modifier.focusRequester(focus))
        if (q.isBlank()) (Search.PAGES + Search.VALUES).groupBy { it.group }.forEach { (g, l) -> CardBox(pad = 12.dp) {
            T(g, 16, FontWeight.SemiBold, modifier = Modifier.padding(start = 2.dp, bottom = 4.dp)); l.forEachIndexed { i, e -> Row2(e.title, "›", i == l.size - 1, e.sub) { nav.go(e.route) } } } }
        else if (hits.isEmpty()) T("Dazu habe ich nichts gefunden. Versuch es mit einem anderen Wort, zum Beispiel „Gewicht“ oder „Schlaf“.", 15, color = p.muted, lh = 1.4f)
        else rows(hits)
    }
}
