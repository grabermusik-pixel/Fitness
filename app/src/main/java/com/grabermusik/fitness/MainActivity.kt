package com.grabermusik.fitness

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.grabermusik.fitness.ui.Actions
import com.grabermusik.fitness.ui.FitnessApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId

class MainVm(app: Application) : AndroidViewModel(app) {
    val store = Store.get(app)
    val health = HealthRepo(app)
    var syncing by mutableStateOf(false)
    var toast by mutableStateOf<String?>(null)
    var granted by mutableStateOf<Set<String>>(emptySet())
    var route by mutableStateOf<String?>(null)
    var detail by mutableStateOf<String?>(null)

    /** Solange die App offen ist: alle 2 Minuten heute neu laden und alles neu berechnen. */
    private var liveStarted = false
    fun live() {
        if (liveStarted) return; liveStarted = true
        viewModelScope.launch {
            while (true) {
                kotlinx.coroutines.delay(120_000)
                if (!syncing && foreground) try { Engine.syncToday(getApplication()) } catch (_: Exception) { }
            }
        }
    }
    var foreground = false

    fun sync() {
        if (syncing) return
        viewModelScope.launch {
            syncing = true
            granted = health.granted()
            try { Engine.syncAll(getApplication()) } catch (e: Exception) { toast = e.message }
            syncing = false
        }
    }

    fun update(f: (AppData) -> AppData) {
        store.update { Scores.recomputeAll(f(it)) }
        WearSync.push(getApplication())
    }

    fun ouraCode(code: String) {
        viewModelScope.launch {
            try { Oura.exchange(store, code); toast = "Oura ist verbunden"; sync() } catch (e: Exception) { toast = e.message }
        }
    }

    fun importOura(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            toast = try {
                val r = OuraImport.import(getApplication(), uri, store)
                WearSync.push(getApplication())
                if (r.days == 0) "Keine Oura-Daten gefunden. Wähle die ZIP-Datei aus dem Oura-Export." else "Oura: ${r.days} Tage übernommen"
            } catch (e: Exception) { "Import fehlgeschlagen: ${e.message}" }
        }
    }

    fun export(uri: Uri, fmt: String) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                getApplication<Application>().contentResolver.openOutputStream(uri)?.use { it.write(makeExport(store.value, fmt).toByteArray()) }
                toast = "Export gespeichert"
            } catch (e: Exception) { toast = "Export fehlgeschlagen: ${e.message}" }
        }
    }
}

fun makeExport(d: AppData, fmt: String): String = when (fmt) {
    "JSON" -> J.encodeToString(AppData.serializer(), d)
    "Trainings" -> buildString {
        appendLine("datum;sportart;dauer_min;distanz_km;kcal;puls_avg;puls_max;quelle;anstrengung")
        d.workouts.forEach { w ->
            val dt = Instant.ofEpochMilli(w.start).atZone(ZoneId.systemDefault()).toLocalDateTime()
            appendLine(listOf(dt, w.sport, w.durationMin, w.distanceKm ?: "", w.kcal?.toInt() ?: "", w.avgHr?.toInt() ?: "", w.maxHr?.toInt() ?: "", w.source, w.rpe ?: "").joinToString(";"))
        }
    }
    else -> buildString {
        val e = Eff(d.settings, d)
        appendLine("datum;schritte;distanz_km;aktive_kcal;kcal_gesamt;etagen;aktive_min;schlaf_min;tief_min;rem_min;ruhepuls;hrv;atmung;temperatur;gewicht;koerperfett;tagesform;schlafwert;energie;oura_readiness;oura_schlaf")
        d.days.keys.sorted().forEach { k ->
            val x = d.days[k]!!
            appendLine(listOf(k, x.steps ?: "", x.distanceM?.div(1000) ?: "", x.activeKcal?.toInt() ?: "", x.totalKcal?.toInt() ?: "", x.floors ?: "", x.activeMin ?: "",
                e.sleep(x)?.toInt() ?: "", e.deep(x)?.toInt() ?: "", e.rem(x)?.toInt() ?: "", e.rhr(x) ?: "", e.hrv(x) ?: "", e.resp(x) ?: "", x.tempDev ?: "",
                e.weight(x) ?: "", e.bodyFat(x) ?: "", x.form ?: "", x.sleepScore ?: "", x.energy ?: "", x.ouraReadiness ?: "", x.ouraSleep ?: "").joinToString(";"))
        }
    }
}

class MainActivity : ComponentActivity() {
    private val vm: MainVm by viewModels()
    private val hcLauncher = registerForActivityResult(PermissionController.createRequestPermissionResultContract()) { vm.sync() }
    private val permLauncher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { }
    private var exportFmt = "CSV"
    private val ouraLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) vm.importOura(uri) }
    private val exportLauncher = registerForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { uri -> if (uri != null) vm.export(uri, exportFmt) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handle(intent)
        Engine.schedule(this)
        vm.live()
        val actions = Actions(
            requestHealth = {
                if (vm.health.available) hcLauncher.launch(HealthRepo.PERMISSIONS)
                else openUrl("https://play.google.com/store/apps/details?id=com.google.android.apps.healthdata")
            },
            requestPerms = { permLauncher.launch(it.toTypedArray()) },
            export = { fmt, name -> exportFmt = fmt; exportLauncher.launch(name) },
            openUrl = { openUrl(it) },
            importOura = { ouraLauncher.launch(arrayOf("application/zip", "application/x-zip-compressed", "text/*", "application/json", "application/octet-stream")) },
        )
        setContent { FitnessApp(vm, actions) }
    }

    private fun openUrl(u: String) {
        try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u))) } catch (_: Exception) { vm.toast = "Kein Browser gefunden" }
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); handle(intent) }

    private fun handle(i: Intent?) {
        val d = i?.data
        if (d != null && d.scheme == "com.grabermusik.fitness" && d.host == "oura") {
            val code = d.getQueryParameter("code")
            if (code != null) vm.ouraCode(code) else vm.toast = "Oura: " + (d.getQueryParameter("error") ?: "Anmeldung abgebrochen")
            vm.route = "oura"
        }
        i?.getStringExtra("route")?.let { vm.route = it }
    }

    override fun onResume() { super.onResume(); vm.foreground = true; vm.sync() }
    override fun onPause() { super.onPause(); vm.foreground = false }
}
