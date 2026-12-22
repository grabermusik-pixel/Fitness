package com.grabermusik.fitness

import android.graphics.Bitmap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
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

/** Gemini Nano über Androids AICore, wenn es schon da ist – sonst Gemma, das die App selbst lädt. Das Modell liegt auf dem Handy, Fragen, Daten und Fotos verlassen es nicht. */
object KiModel {
    private var c: GenerativeModel? = null
    private fun client(): GenerativeModel = c ?: Generation.getClient().also { c = it }

    suspend fun status(): Int = withContext(Dispatchers.Default) { try { client().checkStatus() } catch (e: CancellationException) { throw e } catch (_: Throwable) { FeatureStatus.UNAVAILABLE } }
    /** gesetzt, wenn Gemma statt Gemini Nano antwortet */
    @Volatile var gemma: android.content.Context? = null
    suspend fun warm() { try { client().warmup() } catch (e: CancellationException) { throw e } catch (_: Throwable) { } }

    private fun request(system: String, text: String, tokens: Int): GenerateContentRequest =
        generateContentRequest(SystemInstruction(system), TextPart(text)) { temperature = 0.2f; topK = 16; maxOutputTokens = tokens; candidateCount = 1 }

    fun stream(system: String, text: String, tokens: Int = 450): Flow<String> = gemma?.let { Gemma.stream(it, system, com.google.ai.edge.litertlm.Contents.of(text), tokens) } ?: client().generateContentStream(request(system, text, tokens)).map { it.candidates.firstOrNull()?.text.orEmpty() }

    suspend fun image(system: String, bmp: Bitmap, text: String): String = gemma?.let { Gemma.image(it, system, bmp, text) } ?:
        client().generateContent(generateContentRequest(SystemInstruction(system), ImagePart(bmp), TextPart(text)) { temperature = 0.1f; topK = 10; maxOutputTokens = 400; candidateCount = 1 }).candidates.firstOrNull()?.text.orEmpty()
}

/** Ein Gespräch mit dem Helfer; lebt so lange wie die App, damit eine Antwort beim Seitenwechsel nicht abbricht. */
class KiSession(private val vm: MainVm, private val scope: CoroutineScope) {
    enum class State { CHECK, READY, LOADABLE, LOADING }
    /** Es antwortet noch das kleinere Modell, das bessere fehlt oder lädt gerade */
    var upgrade by mutableStateOf(false); private set
    var loading by mutableStateOf(false); private set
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
    /** Worauf der Download wartet; null = er läuft */
    var wait by mutableStateOf<String?>(null); private set
    var checking by mutableStateOf(false); private set
    var engine by mutableStateOf(""); private set
    private var job: Job? = null
    private var watch: Job? = null
    private val app get() = vm.getApplication<android.app.Application>()

    private fun net() = app.getSystemService(android.net.ConnectivityManager::class.java).let { it.getNetworkCapabilities(it.activeNetwork) }
    fun offline() = net()?.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET) != true
    /** Mobilfunk oder WLAN mit begrenztem Datenvolumen */
    fun metered() = net()?.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_NOT_METERED) != true

    fun check() {
        if (state == State.READY && (KiModel.gemma == null || Gemma.ready(app))) return
        if (watch?.isActive == true) return
        watch = scope.launch {
            launch { Gemma.progress.collect { loadedMb = it.loaded / 1_000_000; totalMb = it.total / 1_000_000; checking = it.checking } }
            // Gemini Nano nur, wenn Android es schon bereitgestellt hat; sonst Gemma
            if (KiModel.status() == FeatureStatus.AVAILABLE) { KiModel.gemma = null; engine = "Gemini Nano"; state = State.READY; KiModel.warm(); return@launch }
            androidx.work.WorkManager.getInstance(app).getWorkInfosForUniqueWorkFlow(Gemma.WORK).collect { l ->
                val w = l.firstOrNull(); loading = w != null && !w.state.isFinished; val best = Gemma.best(app)
                if (loading) { note = null
                    wait = if (w!!.state == androidx.work.WorkInfo.State.RUNNING) null else when { offline() -> "Kein Internet. Es geht weiter, sobald du verbunden bist."; "wlan" in w.tags && metered() -> "Wartet auf ein WLAN."; w.runAttemptCount > 0 -> "Verbindung unterbrochen. Es geht gleich an derselben Stelle weiter."; else -> "Startet gleich …" }
                } else if (best != Gemma.E4B) note = w?.outputData?.getString("msg")
                upgrade = best == Gemma.E2B
                if (best != null) { KiModel.gemma = app; engine = best.label }
                state = if (best != null) State.READY else if (loading) State.LOADING else State.LOADABLE
                // gewünscht: das bessere Modell einmal von selbst im WLAN laden
                val pr = app.getSharedPreferences("ki", android.content.Context.MODE_PRIVATE)
                if (upgrade && !loading && !pr.getBoolean("auto", false)) { pr.edit().putBoolean("auto", true).apply(); Gemma.load(app, false) }
            }
        }
    }
    fun download(mobile: Boolean) { if (state != State.READY) state = State.LOADING; loading = true; wait = "Startet gleich …"; Gemma.load(app, mobile); check() }
    fun cancelLoad() { androidx.work.WorkManager.getInstance(app).cancelUniqueWork(Gemma.WORK) }
    fun hasGemma() = Gemma.ready(app)
    fun delete() { stop(); scope.launch { watch?.cancel(); watch = null; Gemma.delete(app); KiModel.gemma = null; upgrade = false; loading = false; state = State.CHECK; check() } }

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
            // klarer Eintrag: die App hat ihn selbst verstanden, dafür braucht es kein Modell
            if (quick != null || state != State.READY) byRule()
            else {
                var done = false
                if (Ki.isEntry(q)) try { text = "Einen Moment …"; val raw = StringBuilder(); KiModel.stream(Ki.ENTRY, q, 60).collect { raw.append(it) }
                    action = Ki.parseAction(raw.toString(), q, d); if (action != null) { text = "Soll ich das so übernehmen?"; done = true } } catch (e: CancellationException) { throw e } catch (_: Throwable) { }
                text = if (done) text else ""
                // passt die Frage mit allen Daten nicht hinein, noch einmal mit der Hälfte
                if (!done) for (max in listOf(6000, 3000)) {
                    try {
                        val facts = withContext(Dispatchers.Default) { Ki.facts(d, q, max) }; val p = Ki.prompt(facts, d.aiChat, q); val raw = StringBuilder()
                        KiModel.stream(Ki.SYSTEM, p).collect { raw.append(it); text = Ki.clean(raw.toString()) }
                        if (text.isBlank()) continue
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
