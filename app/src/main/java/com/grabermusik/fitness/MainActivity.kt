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
    /** Datum, für das der Dialog „Hast du geschlafen?“ offen ist */
    var napAsk by mutableStateOf<String?>(null)
    var detail by mutableStateOf<String?>(null)
    var coachOpen by mutableStateOf(false)
    var plusOpen by mutableStateOf(false)
    /** offener Stimmungseintrag; leer = neuer Eintrag */
    var mood by mutableStateOf<String?>(null)
    /** Meldung und Weg zurück nach dem Löschen */
    var undo by mutableStateOf<Pair<String, () -> Unit>?>(null)
    /** Löscht sofort, lässt sich aber ein paar Sekunden lang rückgängig machen. */
    fun remove(text: String, back: (AppData) -> AppData, change: (AppData) -> AppData) { update(change); undo = text to { update(back) }; toast = text }
    val ki by lazy { KiSession(this, viewModelScope) }

    /** Solange die App offen ist: alle 2 Minuten heute neu laden und alles neu berechnen. */
    private var liveStarted = false
    fun live() {
        if (liveStarted) return; liveStarted = true
        viewModelScope.launch(Dispatchers.IO) { try { Findings.clean(getApplication(), store.value) } catch (_: Exception) { } }
        viewModelScope.launch {
            while (true) {
                kotlinx.coroutines.delay(120_000)
                if (!syncing && foreground) try { Engine.syncToday(getApplication()) } catch (_: Exception) { }
            }
        }
    }
    var foreground = false

    fun ouraCode(code: String) {
        viewModelScope.launch {
            try { Oura.exchange(store, code); toast = "Oura ist verbunden"; sync() } catch (e: Exception) { toast = e.message }
        }
    }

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
        // Alles neu rechnen nur, wenn sich Einstellungen oder Messwerte ändern – sonst reichen die letzten Tage
        // Sicherung: die Anzeige „Tag läuft weiter“ darf nie gespeichert werden
        store.update { old -> val n0 = f(old); val n = if (n0.days.values.any { it.carry }) n0.copy(days = n0.days.mapValues { (k, v) -> if (v.carry) old.days[k] ?: Day(k) else v }) else n0; if (n.settings != old.settings || n.measures != old.measures || n.days.size != old.days.size) Scores.recomputeAll(n) else Scores.recomputeRecent(n, 3) }
        WearSync.push(getApplication())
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

    fun backupFolder(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val app = getApplication<Application>()
            try { app.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION) } catch (_: Exception) { }
            store.update { it.copy(settings = it.settings.copy(backupUri = uri.toString())) }
            toast = Backup.run(app, force = true) ?: "Sicherung angelegt – ab jetzt täglich"
        }
    }
    fun backupNow() { viewModelScope.launch(Dispatchers.IO) { toast = Backup.run(getApplication(), force = true) ?: "Sicherung angelegt" } }
    fun restore(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            toast = try {
                val text = getApplication<Application>().contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) } ?: ""
                if (store.restore(text)) { WearSync.push(getApplication()); "Sicherung wiederhergestellt" } else "Das ist keine gültige Sicherung"
            } catch (e: Exception) { "Wiederherstellen fehlgeschlagen: ${e.message}" }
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
    private val folderLauncher = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri -> if (uri != null) vm.backupFolder(uri) }
    private val restoreLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) vm.restore(uri) }
    private var speechCb: ((String) -> Unit)? = null
    private val speechLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        r.data?.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let { speechCb?.invoke(it) }
    }
    private val exportLauncher = registerForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { uri -> if (uri != null) vm.export(uri, exportFmt) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // beim Auf- und Zuklappen startet die Ansicht neu – dann nicht noch einmal zur Zielseite springen
        if (savedInstanceState == null) handle(intent)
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
            pickBackupFolder = { folderLauncher.launch(null) },
            restore = { restoreLauncher.launch(arrayOf("application/json", "application/octet-stream", "text/*")) },
            speak = { cb ->
                speechCb = cb
                try { speechLauncher.launch(android.content.Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                    .putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    .putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE, "de-DE").putExtra(android.speech.RecognizerIntent.EXTRA_PROMPT, "Frag deine Daten"))
                } catch (e: Exception) { vm.toast = "Spracheingabe ist auf diesem Gerät nicht verfügbar" }
            },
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
        i?.getStringExtra("route")?.let { vm.route = it }
        // Rückkehr aus der Oura-Anmeldung
        if (d != null && d.scheme == "com.grabermusik.fitness" && d.host == "oura") {
            val code = d.getQueryParameter("code")
            if (code != null) vm.ouraCode(code) else vm.toast = "Oura: " + (d.getQueryParameter("error") ?: "Anmeldung abgebrochen")
            vm.route = "oura"
        }
    }

    override fun onResume() { super.onResume(); vm.foreground = true; vm.sync() }
    override fun onPause() { super.onPause(); vm.foreground = false }
}
