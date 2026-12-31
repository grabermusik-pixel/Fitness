package com.grabermusik.fitness.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.grabermusik.fitness.*
import kotlinx.coroutines.delay

data class Actions(
    val requestHealth: () -> Unit,
    val requestPerms: (List<String>) -> Unit,
    val export: (String, String) -> Unit,
    val openUrl: (String) -> Unit,
    val importOura: () -> Unit = {},
    val pickBackupFolder: () -> Unit = {},
    val restore: () -> Unit = {},
    val speak: ((String) -> Unit) -> Unit = {},
)

class Nav(val go: (String) -> Unit, val back: () -> Unit, val tab: (String) -> Unit)



@Composable
fun FitnessApp(vm: MainVm, act: Actions) {
    val stored by vm.store.data.collectAsState()
    // Nach Mitternacht läuft der Tag in der Anzeige weiter, bis du schläfst (spätestens 4 Uhr)
    val data = androidx.compose.runtime.remember(stored) { Situ.lateView(stored) }
    val dark = when (data.settings.mode) { 1 -> false; 2 -> true; else -> isSystemInDarkTheme() }
    val acc by animateColorAsState(Color(com.grabermusik.fitness.accentFor(data)), tween(1200), label = "akzent")
    val pal = palette(dark, acc.toArgb().toLong() and 0xFFFFFFFFL)
    CompositionLocalProvider(LocalPal provides pal) {
        val scheme = if (dark) darkColorScheme(primary = pal.accent, onPrimary = pal.onAccent, background = pal.bg, surface = pal.card, onSurface = pal.text, onBackground = pal.text, surfaceVariant = pal.line)
        else lightColorScheme(primary = pal.accent, onPrimary = pal.onAccent, background = pal.bg, surface = pal.card, onSurface = pal.text, onBackground = pal.text, surfaceVariant = pal.line)
        MaterialTheme(colorScheme = scheme) {
            Box(Modifier.fillMaxSize().background(pal.bg)) {
                if (!data.settings.onboarded) Onboarding(vm, data, act) else Shell(vm, data, act)
                val t = vm.toast; val undo = vm.undo?.takeIf { it.first == t }?.second
                AnimatedVisibility(t != null, Modifier.align(Alignment.BottomCenter).padding(bottom = 96.dp, start = 20.dp, end = 20.dp), enter = slideInVertically { it } + fadeIn(), exit = fadeOut()) {
                    Box(Modifier.clip(RoundedCornerShape(16.dp)).background(pal.text).padding(horizontal = 16.dp, vertical = 12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) { T(t ?: "", 14, color = pal.bg, modifier = Modifier.weight(1f, fill = false))
                            if (undo != null) T("Rückgängig", 14, FontWeight.Bold, pal.bg, Modifier.padding(start = 12.dp).clip(RoundedCornerShape(10.dp)).border(1.dp, pal.bg.copy(alpha = 0.5f), RoundedCornerShape(10.dp)).clickable { vm.undo = null; vm.toast = null; undo() }.padding(horizontal = 12.dp, vertical = 8.dp)) } }
                }
                LaunchedEffect(t, undo) { if (t != null) { delay(if (undo != null) 7000 else 3500); vm.toast = null; vm.undo = null } }
            }
        }
    }
}

@Composable
fun Shell(vm: MainVm, d: AppData, act: Actions) {
    val p = LocalPal.current
    var tab by rememberSaveable { mutableStateOf("heute") }
    // Offene Seiten überstehen auch das Auf- und Zuklappen; jede Seite merkt sich ihre Stelle
    val stack = rememberSaveable(saver = androidx.compose.runtime.saveable.listSaver({ it.toList() }, { mutableStateListOf<String>().apply { addAll(it) } })) { mutableStateListOf<String>() }
    val holder = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
    val tops = remember { mutableStateMapOf<String, Int>() }
    fun tabKey(k: String) = "tab-$k-${tops[k] ?: 0}"
    fun pop() { if (stack.isNotEmpty()) { val k = "${stack.size}-${stack.last()}"; stack.removeAt(stack.lastIndex); holder.removeState(k) } }
    fun popAll() { while (stack.isNotEmpty()) pop() }
    // „napfrage:Datum“ öffnet das Eingabefenster für den Tagschlaf statt einer Seite
    fun openRoute(r: String): Boolean { if (r.startsWith("napfrage")) { vm.napAsk = r.substringAfter(':', "").ifBlank { today() }; return true }
        if (r == "stimmungneu") { vm.mood = ""; return true }
        if (r == "neu") { vm.plusOpen = true; return true }
        if (r.startsWith("wert:")) { vm.detail = r.substringAfter(':'); return true }
        return false }
    LaunchedEffect(vm.route) { vm.route?.let { if (!openRoute(it)) { popAll(); if (OURA_TABS.any { t -> t.first == it }) tab = it else stack.add(it) }; vm.route = null } }
    vm.napAsk?.let { k -> NapConfirmDialog(vm, d, k) { vm.napAsk = null } }
    val nav = remember { Nav(go = { if (!openRoute(it)) stack.add(it) }, back = { pop() },
        // Tippen auf den schon offenen Reiter springt nach oben
        tab = { if (tab == it && stack.isEmpty()) { holder.removeState(tabKey(it)); tops[it] = (tops[it] ?: 0) + 1 }; tab = it; popAll() }) }
    BackHandler(enabled = stack.isNotEmpty()) { nav.back() }
    val route = stack.lastOrNull() ?: tab
    val wide = LocalConfiguration.current.screenWidthDp >= 600
    val content: @Composable (Modifier) -> Unit = { m ->
        val pane = LocalConfiguration.current.screenWidthDp.dp - (if (wide) 88.dp else 0.dp)
        CompositionLocalProvider(LocalOpen provides { k: String -> vm.detail = k }, LocalPane provides pane) {
            AnimatedContent((if (stack.isEmpty()) tabKey(tab) else "${stack.size}-$route") to route, m, contentKey = { it.first }, transitionSpec = { (fadeIn(tween(240)) + slideInVertically(tween(320)) { it / 14 }) togetherWith fadeOut(tween(140)) }, label = "nav") { (k, r) ->
                holder.SaveableStateProvider(k) { Box(Modifier.fillMaxSize()) { Route(r, vm, d, act, nav) } }
            }
        }
    }
    vm.detail?.let { k -> DetailSheet(k, d, nav) { vm.detail = null } }
    if (vm.mood != null) MoodSheet(vm, d)
    if (vm.plusOpen) PlusSheet(nav) { vm.plusOpen = false }
    if (vm.coachOpen) CoachSheet(vm, d, nav, act)
    // Der Coach schwebt auf den drei Hauptseiten und überall, wo er hilft – nicht in Einstellungen oder Eingaben
    val bubble = stack.isEmpty() || route.substringBefore(':') in setOf("form", "schlaf", "belastung", "stress", "koerper", "herz", "bioalter", "rhythmus", "monitor", "analyse", "verlauf", "aktivitaet", "plan")
    // Beim Weiterlesen nach unten weicht der Coach-Knopf aus, damit er keine Werte verdeckt; beim Hochblättern ist er wieder da
    var away by remember(route) { mutableStateOf(false) }
    val scroll = remember(route) { object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
        // nur wenn sich die Seite wirklich bewegt hat – auf kurzen Seiten bleibt der Knopf stehen
        override fun onPostScroll(consumed: androidx.compose.ui.geometry.Offset, available: androidx.compose.ui.geometry.Offset, source: androidx.compose.ui.input.nestedscroll.NestedScrollSource): androidx.compose.ui.geometry.Offset {
            if (consumed.y < -4f) away = true else if (consumed.y > 4f) away = false; return androidx.compose.ui.geometry.Offset.Zero } } }
    val coachBtn: @Composable (Modifier) -> Unit = { m -> androidx.compose.animation.AnimatedVisibility(!away, m, enter = fadeIn(tween(160)), exit = fadeOut(tween(160))) { CoachBubble(vm, d) } }
    if (wide) {
        Row(Modifier.fillMaxSize().systemBarsPadding()) {
            Column(Modifier.width(88.dp).fillMaxHeight().background(p.nav).padding(vertical = 20.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OURA_TABS.forEach { (k, l, g) -> val on = tab == k
                    Column(Modifier.width(80.dp).clip(RoundedCornerShape(16.dp)).clickable { nav.tab(k) }.padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        GlyphIcon(g, if (on) p.text else p.muted, 24.dp, filled = on && g != Glyph.SUN && g != Glyph.RUN); T(l, 11, if (on) FontWeight.SemiBold else FontWeight.Normal, if (on) p.text else p.muted, maxLines = 1) } }
                Spacer(Modifier.weight(1f))
                TabItem("Suche", Icons.Filled.Search, route == "suche", Modifier.width(80.dp)) { nav.go("suche") }
                TabItem("Mehr", Icons.Filled.Settings, route == "einstellungen", Modifier.width(80.dp)) { nav.go("einstellungen") }
            }
            Box(Modifier.weight(1f).nestedScroll(scroll)) { content(Modifier.fillMaxSize()); if (bubble) coachBtn(Modifier.align(Alignment.BottomEnd).padding(20.dp)) }
        }
    } else {
        Box(Modifier.fillMaxSize().systemBarsPadding().nestedScroll(scroll)) {
            content(Modifier.fillMaxSize().padding(bottom = 0.dp))
            if (stack.isEmpty()) FloatingTabs(tab, { nav.tab(it) }, { vm.coachOpen = true }, Modifier.align(Alignment.BottomCenter))
            else if (bubble) coachBtn(Modifier.align(Alignment.BottomEnd).padding(16.dp))
        }
    }
}

@Composable
private fun TabItem(label: String, icon: ImageVector, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val p = LocalPal.current
    val pill by animateColorAsState(if (on) p.line else Color.Transparent, label = "pill")
    val col by animateColorAsState(if (on) p.accentText else p.muted, label = "tabc")
    val w by animateDpAsState(if (on) 56.dp else 32.dp, spring(0.6f, 400f), label = "pw")
    Column(modifier.heightIn(min = 56.dp).clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Box(Modifier.width(w).height(30.dp).clip(RoundedCornerShape(15.dp)).background(pill), contentAlignment = Alignment.Center) { Icon(icon, null, tint = col, modifier = Modifier.size(22.dp)) }
        T(label, 11, FontWeight.SemiBold, col, maxLines = 1)
    }
}

@Composable
fun Route(r: String, vm: MainVm, d: AppData, act: Actions, nav: Nav) {
    val arg = r.substringAfter(':', "")
    when (r.substringBefore(':')) {
        "heute", "health" -> TodayTab(vm, d, nav)
        "vital" -> VitalsTab(vm, d, nav)
        "gesund" -> LongTermTab(vm, d, nav)
        "aktivitaet" -> ActivityHub(d, nav, "Heute")
        "fitness" -> FitnessTabNew(vm, d, nav)
        "ziele" -> GoalsTabNew(vm, d, nav)
        "analyse" -> AnalyseTab(d, nav)
        "quellen" -> SourcesTab(vm, d, act, nav)
        "form" -> FormScreen(d, nav)
        "tagesziele" -> DailyGoals(vm, d, nav)
        "koerper" -> BodyScreen(d, nav)
        "monitor" -> MonitorScreen(vm, d, nav)
        "training" -> TrainingStart(vm, d, act, nav)
        "studio" -> StudioScreen(vm, d, nav)
        "geraet" -> MachineScreen(vm, d, nav, arg)
        "studioplan" -> StudioSession(vm, d, nav)
        "studioverlauf" -> StudioHistory(d, nav)
        "uebung" -> ExerciseHistory(d, nav, arg)
        "workout" -> WorkoutDetail(vm, d, arg, nav)
        "verlauf" -> ActivityHub(d, nav, "Verlauf")
        "nachtragen" -> AddEntry(vm, d, arg.ifBlank { "Training" }, nav)
        "zielneu" -> NewGoal(vm, d, nav)
        "plan" -> PlanScreen(vm, d, nav)
        "erfolge" -> Achievements(d, nav)
        "sportarten" -> SportsScreen(vm, d, nav)
        "stimmung" -> MoodScreen(vm, d, nav)
        "suche" -> SearchScreen(d, nav)
        "einstellungen" -> SettingsScreen(vm, d, nav)
        "darstellung" -> DisplayScreen(vm, d, nav)
        "hinweise" -> NotifScreen(vm, d, act, nav)
        "export" -> ExportScreen(d, act, nav, vm)
        "oura" -> OuraScreen(vm, d, act, nav)
        "belastung" -> ActivityHub(d, nav, "Belastung")
        "stress" -> StressScreen(d, nav)
        "stressbew" -> StressCopingScreen(d, nav)
        "atem" -> BreathScreen(arg, nav)
        "tagebuch" -> JournalScreen(vm, d, nav)
        "bioalter" -> BioAgeScreen(d, nav)
        "labor" -> LabsScreen(vm, d, nav)
        "coach" -> CoachScreen(vm, d, nav)
        "ki" -> KiScreen(vm, d, nav, act)
        "woche" -> WeekScreen(d, nav)
        "rhythmus" -> RhythmScreen(d, nav)
        "schlaf" -> SleepScreen(d, nav, vm)
        "laufcoach" -> RunCoachScreen(vm, d, nav)
        "herz" -> HeartScreen(d, nav)
        "beschwerden" -> SymptomsScreen(vm, d, nav)
        "befunde" -> FindingsScreen(d, nav)
        "befund" -> FindingScreen(vm, d, nav, arg)
        "jetlag" -> JetlagScreen(vm, d, nav)
        "abzeichen" -> BadgesScreen(d, nav)
        "rekorde" -> Page { BackRow("Fitness", nav.back); Headline("Rekorde", 32); RecordsCard(d) }
        "anpassen" -> CustomizeScreen(vm, d, nav)
        "vitalanpassen" -> VitalsCustomize(vm, d, nav)
        "check" -> SetupCheckScreen(vm, d, nav)
        "brain" -> BrainScreen(vm, d, nav)
        else -> TodayTab(vm, d, nav)
    }
}

