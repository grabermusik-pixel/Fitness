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

private val TABS = listOf(
    Triple("health", "Gesundheit", Icons.Filled.Favorite),
    Triple("fitness", "Fitness", Icons.Filled.PlayArrow),
    Triple("ziele", "Ziele", Icons.Filled.Star),
)

@Composable
fun FitnessApp(vm: MainVm, act: Actions) {
    val data by vm.store.data.collectAsState()
    val dark = when (data.settings.mode) { 1 -> false; 2 -> true; else -> isSystemInDarkTheme() }
    val acc by animateColorAsState(Color(com.grabermusik.fitness.accentFor(data)), tween(1200), label = "akzent")
    val pal = palette(dark, acc.toArgb().toLong() and 0xFFFFFFFFL)
    CompositionLocalProvider(LocalPal provides pal) {
        val scheme = if (dark) darkColorScheme(primary = pal.accent, onPrimary = pal.onAccent, background = pal.bg, surface = pal.card, onSurface = pal.text, onBackground = pal.text, surfaceVariant = pal.line)
        else lightColorScheme(primary = pal.accent, onPrimary = pal.onAccent, background = pal.bg, surface = pal.card, onSurface = pal.text, onBackground = pal.text, surfaceVariant = pal.line)
        MaterialTheme(colorScheme = scheme) {
            Box(Modifier.fillMaxSize().background(pal.bg)) {
                if (!data.settings.onboarded) Onboarding(vm, data, act) else Shell(vm, data, act)
                val t = vm.toast
                AnimatedVisibility(t != null, Modifier.align(Alignment.BottomCenter).padding(bottom = 96.dp, start = 20.dp, end = 20.dp), enter = slideInVertically { it } + fadeIn(), exit = fadeOut()) {
                    Box(Modifier.clip(RoundedCornerShape(16.dp)).background(pal.text).padding(horizontal = 16.dp, vertical = 12.dp)) { T(t ?: "", 14, color = pal.bg) }
                }
                LaunchedEffect(t) { if (t != null) { delay(3500); vm.toast = null } }
            }
        }
    }
}

@Composable
fun Shell(vm: MainVm, d: AppData, act: Actions) {
    val p = LocalPal.current
    var tab by rememberSaveable { mutableStateOf("health") }
    val stack = remember { mutableStateListOf<String>() }
    LaunchedEffect(vm.route) { vm.route?.let { stack.clear(); stack.add(it); vm.route = null } }
    val nav = remember { Nav(go = { stack.add(it) }, back = { if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex) }, tab = { tab = it; stack.clear() }) }
    BackHandler(enabled = stack.isNotEmpty()) { nav.back() }
    val route = stack.lastOrNull() ?: tab
    val wide = LocalConfiguration.current.screenWidthDp >= 600
    val content: @Composable (Modifier) -> Unit = { m ->
        CompositionLocalProvider(LocalOpen provides { k: String -> vm.detail = k }) {
            AnimatedContent(route, m, transitionSpec = { (fadeIn(tween(240)) + slideInVertically(tween(320)) { it / 14 }) togetherWith fadeOut(tween(140)) }, label = "nav") { r ->
                Box(Modifier.fillMaxSize()) { Route(r, vm, d, act, nav) }
            }
        }
    }
    vm.detail?.let { k -> DetailSheet(k, d, nav) { vm.detail = null } }
    if (vm.coachOpen) CoachSheet(vm, d, nav, act)
    // Der Coach schwebt auf den drei Hauptseiten und überall, wo er hilft – nicht in Einstellungen oder Eingaben
    val bubble = stack.isEmpty() || route.substringBefore(':') in setOf("form", "schlaf", "belastung", "stress", "koerper", "herz", "bioalter", "rhythmus", "monitor", "tagesziele", "analyse", "verlauf", "plan")
    if (wide) {
        Row(Modifier.fillMaxSize().systemBarsPadding()) {
            Column(Modifier.width(88.dp).fillMaxHeight().background(p.nav).padding(vertical = 20.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                TABS.forEach { (k, l, i) -> TabItem(l, i, tab == k && stack.isEmpty() || tab == k, Modifier.width(80.dp)) { nav.tab(k); tab = k } }
                Spacer(Modifier.weight(1f))
                TabItem("Mehr", Icons.Filled.Settings, route == "einstellungen", Modifier.width(80.dp)) { nav.go("einstellungen") }
            }
            Box(Modifier.weight(1f)) { content(Modifier.fillMaxSize()); if (bubble) CoachBubble(vm, d, Modifier.align(Alignment.BottomEnd).padding(20.dp)) }
        }
    } else {
        Column(Modifier.fillMaxSize().systemBarsPadding()) {
            Box(Modifier.weight(1f)) { content(Modifier.fillMaxSize()); if (bubble) CoachBubble(vm, d, Modifier.align(Alignment.BottomEnd).padding(16.dp)) }
            Row(Modifier.fillMaxWidth().background(p.nav).padding(horizontal = 4.dp, vertical = 6.dp)) {
                TABS.forEach { (k, l, i) -> TabItem(l, i, tab == k, Modifier.weight(1f)) { nav.tab(k) } }
            }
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
        "health" -> HealthTab(vm, d, nav)
        "fitness" -> FitnessTab(vm, d, nav)
        "ziele" -> GoalsTab(vm, d, nav)
        "analyse" -> AnalyseTab(d, nav)
        "quellen" -> SourcesTab(vm, d, act, nav)
        "form" -> FormScreen(d, nav)
        "tagesziele" -> DailyGoals(vm, d, nav)
        "koerper" -> BodyScreen(d, nav)
        "monitor" -> MonitorScreen(vm, d, nav)
        "training" -> TrainingStart(vm, d, act, nav)
        "workout" -> WorkoutDetail(vm, d, arg, nav)
        "verlauf" -> HistoryScreen(d, nav)
        "nachtragen" -> AddEntry(vm, d, arg.ifBlank { "Training" }, nav)
        "zielneu" -> NewGoal(vm, d, nav)
        "plan" -> PlanScreen(vm, d, nav)
        "erfolge" -> Achievements(d, nav)
        "sportarten" -> SportsScreen(vm, d, nav)
        "einstellungen" -> SettingsScreen(vm, d, nav)
        "darstellung" -> DisplayScreen(vm, d, nav)
        "hinweise" -> NotifScreen(vm, d, act, nav)
        "export" -> ExportScreen(d, act, nav, vm)
        "oura" -> OuraScreen(vm, d, act, nav)
        "belastung" -> StrainScreen(d, nav)
        "stress" -> StressScreen(d, nav)
        "atem" -> BreathScreen(arg, nav)
        "tagebuch" -> JournalScreen(vm, d, nav)
        "bioalter" -> BioAgeScreen(d, nav)
        "labor" -> LabsScreen(vm, d, nav)
        "coach" -> CoachScreen(vm, d, nav)
        "woche" -> WeekScreen(d, nav)
        "rhythmus" -> RhythmScreen(d, nav)
        "schlaf" -> SleepScreen(d, nav, vm)
        "laufcoach" -> RunCoachScreen(vm, d, nav)
        "herz" -> HeartScreen(d, nav)
        "beschwerden" -> SymptomsScreen(vm, d, nav)
        "jetlag" -> JetlagScreen(vm, d, nav)
        "abzeichen" -> BadgesScreen(d, nav)
        "frag" -> AskScreen(d, nav, act)
        "anpassen" -> CustomizeScreen(vm, d, nav)
        else -> HealthTab(vm, d, nav)
    }
}

@Composable
fun CircleBtn(icon: ImageVector, filled: Boolean, desc: String, onClick: () -> Unit) {
    val p = LocalPal.current
    Box(Modifier.size(48.dp).clip(RoundedCornerShape(24.dp)).background(if (filled) p.accent else Color.Transparent)
        .then(if (filled) Modifier else Modifier.border(1.dp, p.line2, RoundedCornerShape(24.dp))).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, desc, tint = if (filled) p.onAccent else p.text, modifier = Modifier.size(22.dp))
    }
}
