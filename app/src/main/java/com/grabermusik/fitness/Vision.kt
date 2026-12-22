package com.grabermusik.fitness

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import org.json.JSONObject
import java.io.File

/** Geräte auf dem Foto erkennen – mit dem KI-Modell auf dem Handy. Das Foto verlässt das Gerät nicht. */
object Vision {
    data class Result(val kind: String?, val name: String, val groups: List<String>, val big: Boolean, val how: List<String>, val sure: Double, val note: String?)

    private fun load(f: File): Bitmap {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }; BitmapFactory.decodeFile(f.path, o)
        var s = 1; while (maxOf(o.outWidth, o.outHeight) / (s * 2) >= 768) s *= 2
        return BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = s }) ?: error("Foto nicht lesbar")
    }

    suspend fun recognize(photo: File): Result {
        val kinds = Gym.KINDS.filter { it.type == "Gerät" || it.type == "Kabel" }.joinToString("\n") { "${it.key}: ${it.name}" }
        val prompt = """Welches Trainingsgerät aus einem Fitnessstudio ist auf dem Foto? Wähle, wenn passend, einen Schlüssel aus dieser Liste (links vom Doppelpunkt):
$kinds
Passt keiner, setze "kind" auf null.
Antworte nur mit JSON:
{"kind": Schlüssel oder null, "name": kurzer deutscher Gerätename, "groups": Muskelgruppen aus ${Gym.GROUPS.joinToString(", ") { "\"$it\"" }}, "multi_joint": true oder false, "how": 2 bis 4 kurze Schritte zur Ausführung auf Deutsch, "confidence": Zahl von 0 bis 1}"""
        return parse(KiModel.image("Du erkennst Trainingsgeräte und antwortest nur mit gültigem JSON.", load(photo), prompt))
    }

    fun parse(out: String): Result {
        val a = out.indexOf('{'); val b = out.lastIndexOf('}'); if (a < 0 || b <= a) error("Nicht erkannt – bitte selbst auswählen.")
        val j = try { JSONObject(out.substring(a, b + 1)) } catch (_: Exception) { error("Nicht erkannt – bitte selbst auswählen.") }
        fun list(k: String) = j.optJSONArray(k)?.let { l -> (0 until l.length()).map { l.optString(it) } }.orEmpty().filter { it.isNotBlank() }
        val kind = if (j.isNull("kind")) null else j.optString("kind").let { k -> Gym.KINDS.firstOrNull { it.key == k || it.name.equals(k, true) }?.key }
        val groups = list("groups").filter { it in Gym.GROUPS }
        return Result(kind, j.optString("name").ifBlank { kind?.let { Gym.kind(it)?.name } ?: "Gerät" }, kind?.let { Gym.kind(it)?.groups } ?: groups, j.optBoolean("multi_joint", false), list("how").take(4), j.optDouble("confidence", 0.5).let { if (it.isNaN()) 0.5 else it }, null)
    }
}
