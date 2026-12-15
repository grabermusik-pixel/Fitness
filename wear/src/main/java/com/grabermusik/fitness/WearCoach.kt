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
    private val tts = TextToSpeech(ctx.applicationContext) { st -> ready = st == TextToSpeech.SUCCESS }.also { it.language = Locale.GERMANY }
    fun say(text: String) { if (ready) tts.speak(text, TextToSpeech.QUEUE_ADD, null, text.hashCode().toString()) }
    fun stop() { try { tts.stop(); tts.shutdown() } catch (_: Exception) { } }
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
