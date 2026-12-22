package com.grabermusik.fitness

import android.graphics.Bitmap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.google.mlkit.genai.common.DownloadStatus
import com.google.mlkit.genai.common.FeatureStatus
import com.google.mlkit.genai.prompt.GenerateContentRequest
import com.google.mlkit.genai.prompt.Generation
import com.google.mlkit.genai.prompt.GenerativeModel
import com.google.mlkit.genai.prompt.ImagePart
import com.google.mlkit.genai.prompt.SystemInstruction
import com.google.mlkit.genai.prompt.TextPart
import com.google.mlkit.genai.prompt.generateContentRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Gemini Nano über Androids AICore: Das Modell liegt auf dem Handy, Fragen, Daten und Fotos verlassen es nicht. */
object KiModel {
    private var c: GenerativeModel? = null
    private fun client(): GenerativeModel = c ?: Generation.getClient().also { c = it }

    suspend fun status(): Int = withContext(Dispatchers.Default) { try { client().checkStatus() } catch (e: CancellationException) { throw e } catch (_: Throwable) { FeatureStatus.UNAVAILABLE } }
    fun download(): Flow<DownloadStatus> = client().download()
    suspend fun warm() { try { client().warmup() } catch (e: CancellationException) { throw e } catch (_: Throwable) { } }

    private fun request(system: String, text: String, tokens: Int): GenerateContentRequest =
        generateContentRequest(SystemInstruction(system), TextPart(text)) { temperature = 0.2f; topK = 16; maxOutputTokens = tokens; candidateCount = 1 }

    fun stream(system: String, text: String, tokens: Int = 450): Flow<String> = client().generateContentStream(request(system, text, tokens)).map { it.candidates.firstOrNull()?.text.orEmpty() }

    suspend fun image(system: String, bmp: Bitmap, text: String): String =
        client().generateContent(generateContentRequest(SystemInstruction(system), ImagePart(bmp), TextPart(text)) { temperature = 0.1f; topK = 10; maxOutputTokens = 400; candidateCount = 1 }).candidates.firstOrNull()?.text.orEmpty()
}

/** Ein Gespräch mit dem Helfer; lebt so lange wie die App, damit eine Antwort beim Seitenwechsel nicht abbricht. */
class KiSession(private val vm: MainVm, private val scope: CoroutineScope) {
    enum class State { CHECK, READY, LOADABLE, LOADING, NONE }
    var state by mutableStateOf(State.CHECK); private set
    var loadedMb by mutableStateOf(0L); private set
    var totalMb by mutableStateOf(0L); private set
    var note by mutableStateOf<String?>(null); private set
    var question by mutableStateOf<String?>(null); private set
    var text by mutableStateOf(""); private set
    var busy by mutableStateOf(false); private set
    var rule by mutableStateOf(false); private set
    var action by mutableStateOf<Ki.Action?>(null); private set
    var strange by mutableStateOf<List<String>>(emptyList()); private set
    /** Warum der Download gerade nicht vorankommt; null = alles läuft */
    var wait by mutableStateOf<String?>(null); private set
    private var job: Job? = null
    private var dl: Job? = null

    private fun blocker(): String? {
        val app = vm.getApplication<android.app.Application>()
        val cm = app.getSystemService(android.net.ConnectivityManager::class.java)
        val cap = cm.getNetworkCapabilities(cm.activeNetwork)
        val free = try { android.os.StatFs(android.os.Environment.getDataDirectory().path).availableBytes / 1e9 } catch (_: Exception) { 99.0 }
        return when {
            cap == null || !cap.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET) -> "Kein Internet. Der Download startet, sobald du verbunden bist."
            !cap.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_NOT_METERED) -> "Du bist gerade über Mobilfunk oder ein WLAN mit begrenztem Datenvolumen verbunden. Android wartet mit so großen Downloads meist auf ein normales WLAN."
            free < 6 -> "Nur noch ${free.de(1)} GB Speicher frei. Mach mindestens 6 GB frei und versuche es noch einmal."
            else -> null }
    }

    fun check() { if (state == State.LOADING || state == State.READY) return
        dl = scope.launch { state = when (KiModel.status()) { FeatureStatus.AVAILABLE -> State.READY; FeatureStatus.DOWNLOADABLE -> State.LOADABLE; FeatureStatus.DOWNLOADING -> { follow(); return@launch }; else -> State.NONE }
            if (state == State.READY) KiModel.warm() } }

    fun download() { if (state != State.LOADING) dl = scope.launch { follow() } }
    /** Hängenden Download neu anstoßen */
    fun retry() { dl?.cancel(); loadedMb = 0; state = State.LOADABLE; dl = scope.launch { delay(500); follow() } }
    private suspend fun follow() = kotlinx.coroutines.coroutineScope {
        state = State.LOADING; note = null; wait = blocker()
        // Google meldet Fortschritt und Ende nicht immer: selbst nachsehen und sagen, worauf gewartet wird
        val watch = launch { var last = -1L; var still = 0
            while (true) { delay(5000)
                if (KiModel.status() == FeatureStatus.AVAILABLE) { wait = null; state = State.READY; break }
                if (loadedMb != last) { last = loadedMb; still = 0 } else still += 5
                wait = if (still < 10) null else blocker() ?: if (still >= 90) "Android hat den Download angenommen, aber noch nicht begonnen. Lass die App offen. Tut sich länger nichts, tippe auf „Neu versuchen“. Hilft das nicht: AICore öffnen, unter Speicher den Cache leeren und das Handy neu starten." else null } }
        val load = launch { collect() }
        // was zuerst fertig ist, beendet das andere
        while (state == State.LOADING && load.isActive) delay(300)
        watch.cancel(); if (state == State.READY) load.cancel() else load.join(); wait = null
    }
    private suspend fun collect() {
        try { KiModel.download().collect { s -> when (s) {
            is DownloadStatus.DownloadStarted -> totalMb = s.bytesToDownload / 1_000_000
            is DownloadStatus.DownloadProgress -> loadedMb = s.totalBytesDownloaded / 1_000_000
            is DownloadStatus.DownloadFailed -> { note = "Laden fehlgeschlagen: ${s.e.message}"; state = State.LOADABLE }
            is DownloadStatus.DownloadCompleted -> { } } }
            // manche Geräte melden das Ende nicht: selbst nachsehen
            // „fertig“ gilt erst, wenn das Modell wirklich bereit ist
            if (state == State.LOADING) { repeat(5) { if (KiModel.status() == FeatureStatus.AVAILABLE) { state = State.READY; return }; delay(2000) }; note = "Der Download wurde nicht abgeschlossen."; state = State.LOADABLE }
        } catch (e: CancellationException) { throw e } catch (e: Throwable) { note = e.message; state = State.LOADABLE }
    }

    fun stop() { job?.cancel(); busy = false }
    fun dismiss() { action = null }
    fun confirm(nav: (String) -> Unit) { val a = action ?: return; action = null
        if (a.type == "oeffnen") Ki.PAGES[a.a]?.let(nav) else { vm.update { Ki.apply(it, a) }; vm.toast = "Eingetragen" } }

    fun ask(q0: String, d: AppData) {
        val q = q0.trim(); if (q.isBlank()) return
        job?.cancel()
        question = q; text = ""; strange = emptyList(); note = null; rule = false; action = Ki.quick(q, d); busy = true
        action?.takeIf { it.type == "merken" }?.let { a -> action = null; vm.update { Ki.apply(it, a) }; text = "Gemerkt: ${a.a}"; busy = false; return }
        job = scope.launch {
            val quick = action
            suspend fun byRule() { rule = true; text = if (quick != null) "Soll ich das so übernehmen?" else withContext(Dispatchers.Default) { try { Ask.answer(q, d) } catch (_: Exception) { "Dazu finde ich nichts in deinen Daten." } } }
            if (state != State.READY) byRule()
            else {
                var done = false
                // passt die Frage mit allen Daten nicht hinein, noch einmal mit der Hälfte
                for (max in listOf(6000, 3000)) {
                    try {
                        val facts = withContext(Dispatchers.Default) { Ki.facts(d, q, max) }; val p = Ki.prompt(facts, d.aiChat, q); val raw = StringBuilder()
                        KiModel.stream(Ki.SYSTEM, p).collect { raw.append(it); text = Ki.clean(raw.toString()) }
                        if (quick == null) action = Ki.parseAction(raw.toString(), q, d)
                        if (text.isBlank()) { if (action != null) text = "Soll ich das so übernehmen?" else continue }
                        strange = Ki.strangeNumbers(text, p); done = true; break
                    } catch (e: CancellationException) { throw e } catch (e: Throwable) { note = "Die KI war gerade nicht verfügbar (${e.message?.take(80) ?: e.javaClass.simpleName}). Das ist die Antwort der festen Auswertung." }
                }
                if (done) note = null else byRule()
            }
            busy = false
            val msg = ChatMsg(q, text, System.currentTimeMillis(), rule)
            vm.store.update { it.copy(aiChat = (it.aiChat + msg).takeLast(30)) }
        }
    }
}
