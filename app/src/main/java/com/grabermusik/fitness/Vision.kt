package com.grabermusik.fitness

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Geräte auf dem Foto erkennen – mit Google Gemini (eigener, kostenloser API-Schlüssel aus Google AI Studio).
 * Das Foto wird dafür verkleinert an Google geschickt; der Schlüssel bleibt nur auf diesem Handy.
 */
object Vision {
    data class Result(val kind: String?, val name: String, val groups: List<String>, val big: Boolean, val how: List<String>, val sure: Double, val note: String?)

    private val MODELS = listOf("gemini-3.5-flash", "gemini-flash-latest", "gemini-2.5-flash")

    private fun jpeg(f: File): String {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }; BitmapFactory.decodeFile(f.path, o)
        var s = 1; while (maxOf(o.outWidth, o.outHeight) / (s * 2) >= 1024) s *= 2
        val b = BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = s }) ?: error("Foto nicht lesbar")
        val out = ByteArrayOutputStream(); b.compress(Bitmap.CompressFormat.JPEG, 80, out)
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }

    /** Läuft im Hintergrund (Netz). Wirft eine verständliche Meldung bei Fehlern. */
    fun recognize(photo: File, key: String): Result {
        val kinds = Gym.KINDS.joinToString("\n") { "- ${it.key}: ${it.name} (${it.groups.joinToString()})" }
        val prompt = """Auf dem Foto ist ein Trainingsgerät in einem Fitnessstudio (oder ein Hantelplatz).
Bestimme, was für ein Gerät es ist. Wähle, wenn passend, einen Schlüssel aus dieser Liste:
$kinds
Passt keiner, setze "kind" auf null und beschreibe das Gerät trotzdem.
Antworte nur mit JSON:
{"kind": Schlüssel oder null, "name": deutscher Gerätename (kurz, mit Hersteller nur wenn klar lesbar),
 "groups": Muskelgruppen aus ${Gym.GROUPS.joinToString(", ") { "\"$it\"" }},
 "multi_joint": true wenn mehrere Gelenke arbeiten (z. B. Presse, Zug), sonst false,
 "how": 2–4 kurze Schritte zur Ausführung auf Deutsch,
 "confidence": 0 bis 1,
 "note": kurzer Hinweis auf Deutsch, falls unsicher (sonst null)}"""
        val body = JSONObject().put("contents", JSONArray().put(JSONObject().put("parts", JSONArray()
            .put(JSONObject().put("inline_data", JSONObject().put("mime_type", "image/jpeg").put("data", jpeg(photo))))
            .put(JSONObject().put("text", prompt)))))
            .put("generationConfig", JSONObject().put("responseMimeType", "application/json").put("temperature", 0.1))
        var last: String? = null
        for (m in MODELS) {
            val c = URL("https://generativelanguage.googleapis.com/v1beta/models/$m:generateContent").openConnection() as HttpURLConnection
            c.requestMethod = "POST"; c.doOutput = true; c.connectTimeout = 15000; c.readTimeout = 45000
            c.setRequestProperty("Content-Type", "application/json"); c.setRequestProperty("x-goog-api-key", key)
            c.outputStream.use { it.write(body.toString().toByteArray()) }
            val code = c.responseCode
            val txt = (if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.readText().orEmpty()
            if (code == 404) { last = "Modell $m nicht verfügbar"; continue }
            if (code == 400 && txt.contains("API key", true) || code == 401 || code == 403) error("Der Gemini-Schlüssel wird nicht angenommen – bitte prüfen.")
            if (code == 429) error("Zu viele Anfragen – in einer Minute noch einmal versuchen.")
            if (code !in 200..299) { last = "Fehler $code"; continue }
            val out = JSONObject(txt).getJSONArray("candidates").getJSONObject(0).getJSONObject("content").getJSONArray("parts").getJSONObject(0).getString("text")
            val j = JSONObject(out.substringAfter("```json").substringBefore("```").trim().ifEmpty { out })
            val kind = j.optString("kind").takeIf { k -> !j.isNull("kind") && Gym.kind(k) != null }
            val groups = (0 until (j.optJSONArray("groups")?.length() ?: 0)).map { j.getJSONArray("groups").getString(it) }.filter { it in Gym.GROUPS }
            val how = (0 until (j.optJSONArray("how")?.length() ?: 0)).map { j.getJSONArray("how").getString(it) }.take(4)
            return Result(kind, j.optString("name").ifBlank { kind?.let { Gym.kind(it)?.name } ?: "Gerät" },
                groups.ifEmpty { kind?.let { Gym.kind(it)?.groups } ?: emptyList() }, j.optBoolean("multi_joint", false), how,
                j.optDouble("confidence", 0.5), j.optString("note").takeIf { !j.isNull("note") && it.isNotBlank() })
        }
        error(last ?: "Erkennung fehlgeschlagen")
    }
}
