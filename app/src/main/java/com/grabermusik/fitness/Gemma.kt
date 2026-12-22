package com.grabermusik.fitness

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.os.Build
import androidx.work.*
import com.google.ai.edge.litertlm.*
import com.google.ai.edge.litertlm.Engine as LlmEngine
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/**
 * Gemma 4: Googles offenes Modell, das die App selbst lädt – auch über Mobilfunk – und das danach ganz ohne Internet läuft.
 * Gebraucht wird es, wenn Android das eingebaute Gemini Nano (noch) nicht bereitstellt.
 */
object Gemma {
    // Feste Fassungen, geprüft mit der eingebauten Bibliothek: Google erneuert die Dateien, und neue Fassungen brauchen neue Bibliotheken
    class Model(val key: String, val label: String, val url: String, val size: Long, val sha: String)
    val E4B = Model("e4b", "Gemma 4 E4B", "https://huggingface.co/litert-community/gemma-4-E4B-it-litert-lm/resolve/b36a48015f01c40eb6f973fc4dd3b7e67d1f734e/gemma-4-E4B-it.litertlm", 3_486_040_064L, "5fe10535721076d52470ace26f54952b1648fbbaf5e56f707e5432a74dc5bd1d")
    /** Das kleinere Modell: wird nicht mehr geladen, aber weiter benutzt, bis das größere bewiesen hat, dass es läuft. */
    val E2B = Model("e2b", "Gemma 4 E2B", "", 2_481_831_936L, "")
    // nicht in Sicherungen: lässt sich jederzeit neu laden
    fun dir(c: Context) = File(c.noBackupFilesDir, "ki").apply { mkdirs() }
    fun file(c: Context, m: Model = E4B) = File(dir(c), "gemma-4-${m.key}.litertlm")
    fun part(c: Context) = File(dir(c), "gemma-4-e4b.part")
    fun has(c: Context, m: Model) = file(c, m).length() == m.size
    fun best(c: Context): Model? = listOf(E4B, E2B).firstOrNull { has(c, it) }
    fun ready(c: Context) = best(c) != null

    private val lock = Mutex()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var engine: LlmEngine? = null
    private var idle: Job? = null

    private var using: Model? = null

    /** Grafikchip zuerst (schneller, weniger Speicher). Stürzt er beim Start ab, merkt sich die App das und nimmt den Prozessor.
     *  Startet das große Modell gar nicht, antwortet das kleinere, solange es noch da ist. */
    private fun open(c: Context): LlmEngine {
        val want = best(c)
        engine?.let { if (using == want || using?.key == "e2b" && want?.let { w -> failed == w.key } == true) return it else release() }
        val pr = c.getSharedPreferences("ki", Context.MODE_PRIVATE)
        // Fehlversuche einer älteren App-Version zählen nicht: jede neue Version probiert den Grafikchip noch einmal
        val ver = try { c.packageManager.getPackageInfo(c.packageName, 0).lastUpdateTime } catch (_: Exception) { 0L }
        if (pr.getLong("for", 0) != ver) { pr.edit().clear().putBoolean("auto", pr.getBoolean("auto", false)).putLong("for", ver).commit(); File(c.cacheDir, "ki").deleteRecursively() }
        for (m in listOf(E4B, E2B).filter { has(c, it) }) {
            val bad = "gpu_bad_${m.key}"; val tr = "gpu_try_${m.key}"
            fun make(b: Backend) = LlmEngine(EngineConfig(file(c, m).path, b, visionBackend = b, maxNumTokens = 4096, maxNumImages = 1, cacheDir = File(c.cacheDir, "ki/${m.key}").apply { mkdirs() }.path)).also { x -> try { x.initialize() } catch (t: Throwable) { try { x.close() } catch (_: Throwable) { }; throw t } }
            fun attempt(b: Backend) = try { make(b) } catch (t: Throwable) { android.util.Log.e("KI", "${m.key} startet nicht (${b.name})", t); null }
            if (pr.getBoolean(tr, false)) pr.edit().putBoolean(bad, true).putBoolean(tr, false).commit()
            var e: LlmEngine? = null
            if (!pr.getBoolean(bad, false)) { pr.edit().putBoolean(tr, true).commit(); e = attempt(Backend.GPU()); if (e == null) pr.edit().putBoolean(bad, true).putBoolean(tr, false).commit() }
            if (e == null) e = attempt(Backend.CPU())
            if (e != null) { engine = e; using = m; return e }
            failed = m.key
        }
        throw IOException("Das KI-Modell startet nicht. Schließe andere Apps und versuche es noch einmal.")
    }
    private var failed: String? = null
    /** erster gelungener Lauf: Grafikchip ist in Ordnung, und das kleinere Modell wird nicht mehr gebraucht */
    private fun worked(c: Context) { val m = using ?: return
        c.getSharedPreferences("ki", Context.MODE_PRIVATE).edit().putBoolean("gpu_try_${m.key}", false).apply()
        if (m == E4B) { failed = null; if (file(c, E2B).exists()) { file(c, E2B).delete(); File(c.cacheDir, "ki/e2b").deleteRecursively() } } }

    fun stream(c: Context, system: String, contents: Contents, tokens: Int): Flow<String> = channelFlow {
        lock.withLock {
            idle?.cancel()
            val conv = open(c).createConversation(ConversationConfig(systemInstruction = Contents.of(system), samplerConfig = SamplerConfig(topK = 16, topP = 0.95, temperature = 0.2), maxOutputToken = tokens, thinkingConfig = ThinkingConfig(false)))
            val done = CompletableDeferred<Unit>()
            try {
                conv.sendMessageAsync(Message.user(contents), object : MessageCallback {
                    override fun onMessage(message: Message) { trySend(message.contents.contents.filterIsInstance<Content.Text>().joinToString("") { it.text }) }
                    override fun onDone() { done.complete(Unit) }
                    override fun onError(throwable: Throwable) { android.util.Log.e("KI", "Antwort fehlgeschlagen", throwable); done.completeExceptionally(IOException("Die KI konnte gerade nicht antworten.")) }
                })
                done.await()
                worked(c)
            } catch (e: CancellationException) {
                // erst anhalten und das Ende abwarten, dann schließen – sonst arbeitet das Modell auf freigegebenem Speicher weiter
                withContext(NonCancellable) { try { conv.cancelProcess() } catch (_: Throwable) { }; withTimeoutOrNull(10_000) { try { done.await() } catch (_: Throwable) { } } }
                throw e
            } finally {
                try { conv.close() } catch (_: Throwable) { }
                // nach drei Minuten Ruhe den Arbeitsspeicher freigeben
                idle = scope.launch { delay(180_000); lock.withLock { release() } }
            }
        }
    }.buffer(Channel.UNLIMITED).flowOn(Dispatchers.IO)

    suspend fun image(c: Context, system: String, bmp: Bitmap, text: String): String {
        val o = ByteArrayOutputStream(); bmp.compress(Bitmap.CompressFormat.JPEG, 90, o)
        return stream(c, system, Contents.of(Content.ImageBytes(o.toByteArray()), Content.Text(text)), 400).toList().joinToString("")
    }
    private fun release() { try { engine?.close() } catch (_: Throwable) { }; engine = null; using = null }
    suspend fun delete(c: Context) = withContext(Dispatchers.IO) { WorkManager.getInstance(c).cancelUniqueWork(WORK); lock.withLock { release(); dir(c).deleteRecursively(); File(c.cacheDir, "ki").deleteRecursively() }; c.getSharedPreferences("ki", Context.MODE_PRIVATE).edit().clear().putBoolean("auto", true).commit() }

    // ---------------- Laden
    const val WORK = "ki-modell"
    data class Progress(val loaded: Long = 0, val total: Long = E4B.size, val checking: Boolean = false)
    val progress = MutableStateFlow(Progress())
    fun load(c: Context, mobile: Boolean) {
        progress.value = Progress(part(c).length())
        val rq = OneTimeWorkRequestBuilder<KiLoadWorker>().setInputData(workDataOf("mobile" to mobile)).addTag(if (mobile) "mobil" else "wlan")
            // im Ausland nicht über Roaming – das könnte sehr teuer werden
            .setConstraints(Constraints.Builder().setRequiredNetworkType(if (mobile) NetworkType.NOT_ROAMING else NetworkType.UNMETERED).build())
            .setBackoffCriteria(BackoffPolicy.LINEAR, 10, TimeUnit.SECONDS).build()
        WorkManager.getInstance(c).enqueueUniqueWork(WORK, ExistingWorkPolicy.REPLACE, rq)
    }
}

/** Lädt das Modell im Hintergrund, auch bei geschlossener App. Bricht die Verbindung ab, geht es an derselben Stelle weiter. */
class KiLoadWorker(ctx: Context, p: WorkerParameters) : CoroutineWorker(ctx, p) {
    private fun info(pct: Int): ForegroundInfo {
        val c = applicationContext; val nm = c.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("ki", "KI-Download", NotificationManager.IMPORTANCE_LOW))
        val n = Notification.Builder(c, "ki").setSmallIcon(R.drawable.ic_fg).setContentTitle("KI-Modell wird geladen").setContentText("$pct %").setProgress(100, pct, false).setOngoing(true).setOnlyAlertOnce(true).build()
        return if (Build.VERSION.SDK_INT >= 29) ForegroundInfo(4950, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC) else ForegroundInfo(4950, n)
    }
    override suspend fun getForegroundInfo() = info(0)
    private suspend fun front(pct: Int) { try { setForeground(info(pct)) } catch (e: CancellationException) { throw e } catch (_: Exception) { } }
    private fun fail(m: String) = Result.failure(workDataOf("msg" to m))

    companion object { private val single = Mutex() }   // nie zwei Downloads in dieselbe Datei (z. B. beim Wechsel auf Mobilfunk)
    override suspend fun doWork(): Result = single.withLock { load() }
    private suspend fun load(): Result = withContext(Dispatchers.IO) {
        val c = applicationContext; if (Gemma.has(c, Gemma.E4B)) return@withContext Result.success()
        val part = Gemma.part(c)
        try {
            front((part.length() * 100 / Gemma.E4B.size).toInt())
            val src = KiSource.resolve()
            if (part.length() > src.size) part.delete()
            val need = src.size - part.length() + 1_500_000_000L
            if (part.parentFile!!.usableSpace < need) return@withContext fail("Zu wenig Speicher: Es fehlen ${((need - part.parentFile!!.usableSpace) / 1e9).de(1)} GB.")
            if (part.length() < src.size) {
                val h = URL(src.url).openConnection() as HttpURLConnection; h.connectTimeout = 20_000; h.readTimeout = 30_000
                var have = part.length(); if (have > 0) h.setRequestProperty("Range", "bytes=$have-")
                try {
                    val code = h.responseCode
                    if (code !in 200..299) throw IOException("Server antwortet mit $code")
                    val append = code == 206; if (!append) have = 0
                    var shown = 0L
                    FileOutputStream(part, append).use { out -> h.inputStream.use { inp -> val buf = ByteArray(1 shl 18)
                        while (true) { ensureActive(); if (isStopped) throw CancellationException("angehalten")
                            val n = inp.read(buf); if (n < 0) break; out.write(buf, 0, n); have += n
                            val now = System.currentTimeMillis(); if (now - shown > 1000) { shown = now; Gemma.progress.value = Gemma.Progress(have, src.size); front((have * 100 / src.size).toInt()) } } } }
                } finally { h.disconnect() }
                if (part.length() < src.size) throw IOException("Verbindung unterbrochen")
            }
            Gemma.progress.value = Gemma.Progress(src.size, src.size, true)
            val md = MessageDigest.getInstance("SHA-256"); part.inputStream().use { i -> val b = ByteArray(1 shl 20); while (true) { ensureActive(); val n = i.read(b); if (n < 0) break; md.update(b, 0, n) } }
            if (md.digest().joinToString("") { "%02x".format(it) } != src.sha) { part.delete(); return@withContext fail("Die Datei war beschädigt und wurde gelöscht. Bitte noch einmal laden.") }
            if (!part.renameTo(Gemma.file(c, Gemma.E4B))) return@withContext fail("Die Datei ließ sich nicht speichern.")
            Result.success()
        } catch (e: CancellationException) { throw e }
        catch (e: IOException) { if (runAttemptCount < 60) Result.retry() else fail("Laden abgebrochen: ${e.message}") }
    }
}

/** Findet die eigentliche Download-Adresse. */
object KiSource {
    class Source(val url: String, val size: Long, val sha: String)
    /** Folgt den Weiterleitungen und merkt sich dabei Größe und Prüfsumme, die der Server für die aktuelle Datei nennt. */
    fun resolve(): Source {
        var u = Gemma.E4B.url; var size = 0L; var sha = ""
        repeat(6) {
            val h = URL(u).openConnection() as HttpURLConnection
            try { h.requestMethod = "HEAD"; h.instanceFollowRedirects = false; h.connectTimeout = 20_000; h.readTimeout = 20_000
                val code = h.responseCode
                h.getHeaderField("X-Linked-Size")?.toLongOrNull()?.let { size = it }
                h.getHeaderField("X-Linked-Etag")?.trim('"')?.takeIf { it.length == 64 }?.let { sha = it }
                if (code in 300..399) { val next = URL(URL(u), h.getHeaderField("Location")).toString(); if (!next.startsWith("https://")) throw IOException("unsichere Weiterleitung"); u = next; if (URL(next).host != "huggingface.co") return done(u, size, sha) }
                else if (code in 200..299) return done(u, size, sha) else throw IOException("Server antwortet mit $code")
            } finally { h.disconnect() }
        }
        throw IOException("zu viele Weiterleitungen")
    }
    private fun done(u: String, size: Long, sha: String): Source {
        if ((size > 0 && size != Gemma.E4B.size) || (sha.isNotEmpty() && sha != Gemma.E4B.sha)) throw IOException("Der Server liefert eine andere Fassung")
        return Source(u, Gemma.E4B.size, Gemma.E4B.sha) }
}
