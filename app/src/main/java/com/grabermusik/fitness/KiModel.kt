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
    private var job: Job? = null

    fun check() { if (state == State.LOADING || state == State.READY) return
        scope.launch { state = when (KiModel.status()) { FeatureStatus.AVAILABLE -> State.READY; FeatureStatus.DOWNLOADABLE -> State.LOADABLE; FeatureStatus.DOWNLOADING -> { follow(); return@launch }; else -> State.NONE }
            if (state == State.READY) KiModel.warm() } }

    fun download() { if (state != State.LOADING) scope.launch { follow() } }
    private suspend fun follow() {
        state = State.LOADING; note = null
        try { KiModel.download().collect { s -> when (s) {
            is DownloadStatus.DownloadStarted -> totalMb = s.bytesToDownload / 1_000_000
            is DownloadStatus.DownloadProgress -> loadedMb = s.totalBytesDownloaded / 1_000_000
            is DownloadStatus.DownloadFailed -> { note = "Laden fehlgeschlagen: ${s.e.message}"; state = State.LOADABLE }
            is DownloadStatus.DownloadCompleted -> state = State.READY } }
            // manche Geräte melden das Ende nicht: selbst nachsehen
            if (state == State.LOADING) { repeat(3) { if (KiModel.status() == FeatureStatus.AVAILABLE) { state = State.READY; return }; delay(2000) }; state = State.LOADABLE }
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
