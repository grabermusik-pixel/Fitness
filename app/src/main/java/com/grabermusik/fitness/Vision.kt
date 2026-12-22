package com.grabermusik.fitness

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.tasks.await
import org.json.JSONObject
import java.io.File

/** Geräte auf dem Foto erkennen – mit dem KI-Modell auf dem Handy. Das Foto verlässt das Gerät nicht. */
object Vision {
    data class Result(val kind: String?, val name: String, val groups: List<String>, val big: Boolean, val how: List<String>, val sure: Double, val note: String?)

    private fun turn(b: Bitmap, deg: Float, flip: Boolean = false): Bitmap = if (deg == 0f && !flip) b else
        Bitmap.createBitmap(b, 0, 0, b.width, b.height, Matrix().apply { if (flip) postScale(-1f, 1f); postRotate(deg) }, true)

    /** Lädt ein Foto verkleinert und aufrecht: Kameras speichern es oft quer und legen die Drehung nur als Vermerk (EXIF) ab. */
    fun load(f: File, min: Int): Bitmap? {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }; BitmapFactory.decodeFile(f.path, o)
        var s = 1; while (maxOf(o.outWidth, o.outHeight) / (s * 2) >= min) s *= 2
        val b = BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = s }) ?: return null
        val (deg, flip) = when (try { ExifInterface(f.path).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1) } catch (_: Exception) { 1 }) {
            2 -> 0f to true; 3 -> 180f to false; 4 -> 180f to true; 5 -> 270f to true; 6 -> 90f to false; 7 -> 90f to true; 8 -> 270f to false; else -> 0f to false }
        return turn(b, deg, flip)
    }

    /** Übernimmt ein Bild aus der Galerie: verkleinert, aufrecht und als JPEG – egal ob es als HEIC, PNG oder WebP vorliegt. */
    fun import(c: android.content.Context, uri: android.net.Uri, target: File, min: Int = 1600): Boolean {
        val tmp = File.createTempFile("bild", null, c.cacheDir)
        return try {
            c.contentResolver.openInputStream(uri)?.use { i -> tmp.outputStream().use { i.copyTo(it) } } ?: return false
            val b = load(tmp, min) ?: return false
            target.outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 92, it) }
        } catch (_: Exception) { false } finally { tmp.delete() }
    }

    /** Dreht ein Foto um 90 Grad weiter – beim Fotografieren nach unten rät die Kamera die Lage oft falsch. */
    fun rotate(f: File) { try { val e = ExifInterface(f.path)
        val next = when (e.getAttributeInt(ExifInterface.TAG_ORIENTATION, 1)) { 6 -> 3; 3 -> 8; 8 -> 1; else -> 6 }
        e.setAttribute(ExifInterface.TAG_ORIENTATION, next.toString()); e.saveAttributes() } catch (_: Exception) { } }

    /** Liest den ganzen Text eines aufrechten Bildes, zum Beispiel eines Arztberichts. */
    suspend fun read(photo: File): String { val b = load(photo, 1800) ?: return ""; val r = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        return try { r.process(InputImage.fromBitmap(b, 0)).await().text } finally { r.close() } }

    /** Liest das Schild am Gerät – ohne das große KI-Modell. Probiert mehrere Drehungen, weil Schilder auf Fotos oft schräg stehen. */
    suspend fun label(photo: File): String {
        val b = load(photo, 1600) ?: return ""; val reader = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS); val seen = StringBuilder()
        try { for (a in listOf(0f, 90f, 270f, 180f, 45f, 315f, 135f, 225f)) {
            val t = turn(b, a); val txt = try { reader.process(InputImage.fromBitmap(t, 0)).await().text } finally { if (t !== b) t.recycle() }
            if (Gym.byLabel(txt) != null) return txt
            seen.append(txt).append('\n') } } finally { reader.close() }
        return seen.toString()
    }

    /** Erst das Schild, dann – wenn geladen – das KI-Modell. null: nichts erkannt. */
    suspend fun recognize(photo: File, ai: Boolean): Result? {
        val text = try { label(photo) } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) { "" }
        Gym.byLabel(text)?.let { k -> return Result(k.key, k.name, k.groups, k.big, emptyList(), 0.95, "Am Schild gelesen.") }
        return if (ai) byModel(photo) else null
    }

    private suspend fun byModel(photo: File): Result {
        val kinds = Gym.KINDS.filter { it.type == "Gerät" || it.type == "Kabel" || it.type == Gym.STRETCH }.joinToString("\n") { "${it.key}: ${it.name}" }
        val prompt = """Welches Trainingsgerät aus einem Fitnessstudio ist auf dem Foto? Wähle, wenn passend, einen Schlüssel aus dieser Liste (links vom Doppelpunkt):
$kinds
Passt keiner, setze "kind" auf null.
Antworte nur mit JSON:
{"kind": Schlüssel oder null, "name": kurzer deutscher Gerätename, "groups": Muskelgruppen aus ${Gym.GROUPS.joinToString(", ") { "\"$it\"" }}, "multi_joint": true oder false, "how": 2 bis 4 kurze Schritte zur Ausführung auf Deutsch, "confidence": Zahl von 0 bis 1}"""
        return parse(KiModel.image("Du erkennst Trainingsgeräte und antwortest nur mit gültigem JSON.", load(photo, 768) ?: error("Foto nicht lesbar"), prompt))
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
