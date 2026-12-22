package com.grabermusik.fitness

import android.content.Context
import android.speech.tts.TextToSpeech
import kotlinx.serialization.Serializable
import java.util.Locale
import kotlin.math.roundToInt

@Serializable data class Step(val kind: String, val label: String, val meters: Double? = null, val seconds: Int? = null, val paceMin: Double? = null, val paceMax: Double? = null)
@Serializable data class RunSession(val id: String, val title: String, val text: String, val steps: List<Step>)

fun fmtPace(p: Double) = "%d:%02d".format(p.toInt(), ((p % 1) * 60).roundToInt().coerceAtMost(59))

/** Sprachansagen über Kopfhörer oder den Lautsprecher der Uhr. */
class Voice(ctx: Context) {
    private var ready = false
    private var tts: TextToSpeech? = null
    init { tts = TextToSpeech(ctx.applicationContext) { st -> ready = st == TextToSpeech.SUCCESS; if (ready) tts?.let { Speech.setup(ctx, it) } } }
    fun say(text: String) { if (ready) tts?.speak(text, TextToSpeech.QUEUE_ADD, null, text.hashCode().toString()) }
    fun stop() { try { tts?.stop(); tts?.shutdown() } catch (_: Exception) { } }
    companion object {
        fun pace(p: Double) = "${p.toInt()} ${((p % 1) * 60).roundToInt().coerceAtMost(59)}"
        fun time(sec: Long): String { val h = sec / 3600; val m = (sec % 3600) / 60; return (if (h > 0) "$h Stunde${if (h > 1) "n" else ""} " else "") + "$m Minuten" }
    }
}

/** Verfolgt eine strukturierte Einheit Schritt für Schritt. */
class Guide(val s: RunSession) {
    var idx = 0; var stepStartDist = 0.0; var stepStartMs = 0L
    val step get() = s.steps.getOrNull(idx)
    fun remaining(dist: Double, ms: Long): Pair<Double?, Long?> {
        val st = step ?: return null to null
        return st.meters?.let { it - (dist - stepStartDist) } to st.seconds?.let { it - (ms - stepStartMs) / 1000 }
    }
    fun done(dist: Double, ms: Long): Boolean { val (m, t) = remaining(dist, ms); return (m != null && m <= 0) || (t != null && t <= 0) }
    fun next(dist: Double, ms: Long) { idx++; stepStartDist = dist; stepStartMs = ms }
    fun announce(): String {
        val st = step ?: return "Einheit geschafft. Stark!"
        val amount = st.meters?.let { if (it >= 1000) "${String.format(Locale.GERMANY, "%.1f", it / 1000)} Kilometer" else "${it.roundToInt()} Meter" }
            ?: st.seconds?.let { if (it >= 60) "${it / 60} Minuten" else "$it Sekunden" } ?: ""
        val pace = if (st.paceMin != null && st.paceMax != null) ", Tempo ${Voice.pace(st.paceMin)} bis ${Voice.pace(st.paceMax)}" else ""
        return "${st.label}. $amount$pace."
    }
}

/** Stimme des Coachs: nimmt die natürlichste deutsche Stimme, die die Uhr hat, und merkt sich deine Wahl. */
object Speech {
    private fun prefs(c: android.content.Context) = c.getSharedPreferences("stimme", android.content.Context.MODE_PRIVATE)
    private fun online(c: android.content.Context): Boolean = try {
        val cm = c.getSystemService(android.net.ConnectivityManager::class.java)
        cm.getNetworkCapabilities(cm.activeNetwork)?.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
    } catch (_: Exception) { false }
    /** Deutsche Stimmen, die beste zuerst. Online-Stimmen klingen am natürlichsten, brauchen aber Internet. */
    fun voices(c: android.content.Context, tts: TextToSpeech): List<android.speech.tts.Voice> = try {
        val net = online(c)
        tts.voices.orEmpty().filter { it.locale.language == "de" && it.features?.contains("notInstalled") != true }
            .sortedWith(compareByDescending<android.speech.tts.Voice> { if (it.locale.country == "DE") 1 else 0 }
                .thenByDescending { if (it.isNetworkConnectionRequired && net) 1 else 0 }
                .thenByDescending { if (it.isNetworkConnectionRequired && !net) 0 else 1 }
                .thenByDescending { it.quality }.thenBy { it.name })
    } catch (_: Exception) { emptyList() }
    fun label(i: Int, v: android.speech.tts.Voice) = "Stimme ${i + 1}" + (if (v.isNetworkConnectionRequired) " · online" else "") + (if (v.quality >= android.speech.tts.Voice.QUALITY_VERY_HIGH) " · HD" else "")
    fun setup(c: android.content.Context, tts: TextToSpeech) {
        try {
            tts.language = Locale.GERMANY
            val p = prefs(c); val vs = voices(c, tts)
            (vs.firstOrNull { it.name == p.getString("name", null) } ?: vs.firstOrNull())?.let { tts.voice = it }
            tts.setSpeechRate(p.getFloat("rate", 0.96f)); tts.setPitch(p.getFloat("pitch", 1.0f))
        } catch (_: Exception) { }
    }
    fun chosen(c: android.content.Context) = prefs(c).getString("name", null)
    fun rate(c: android.content.Context) = prefs(c).getFloat("rate", 0.96f)
    fun pitch(c: android.content.Context) = prefs(c).getFloat("pitch", 1.0f)
    fun save(c: android.content.Context, name: String? = chosen(c), rate: Float = rate(c), pitch: Float = pitch(c)) = prefs(c).edit().putString("name", name).putFloat("rate", rate).putFloat("pitch", pitch).apply()
    fun greeting(): String = java.time.LocalTime.now().hour.let { if (it < 11) "Guten Morgen." else if (it < 18) "Hallo." else "Guten Abend." }
}
