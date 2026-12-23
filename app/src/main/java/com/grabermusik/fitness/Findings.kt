package com.grabermusik.fitness

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import kotlinx.serialization.Serializable
import java.io.File
import java.util.UUID

/** Ein Befund: Bilder, Videos und Bericht zu einer Beschwerde. Alles bleibt auf dem Handy. */
@Serializable
data class Finding(val id: String, val date: String, val area: String = "", val title: String = "", val files: List<String> = emptyList(),
    val report: String = "",                       // Text des Arztberichts
    val advice: String = "",                       // was der Arzt gesagt hat, in deinen Worten
    val spare: List<String> = emptyList(),         // Muskelgruppen, die du laut Arzt schonen sollst
    val active: Boolean = true,                    // Vorgaben gelten noch
    val explained: String = "",                    // Erklärung des Berichts
    val care: Boolean = true,                      // Empfehlungen aus dem Bericht im Training anwenden
    val pasted: Boolean = false)                   // eingefügt (z. B. von Claude) statt von der KI auf dem Handy

object Findings {
    val AREAS = listOf("Rücken", "Nacken", "Schulter", "Arm und Hand", "Hüfte", "Knie", "Fuß", "Brustkorb", "Bauch", "Kopf", "Anderes")
    /** Erklärt nur den Bericht. Bilder deutet die App bewusst nicht: Ein kleines Modell übersieht dabei etwas oder erfindet etwas. */
    const val SYSTEM = """Du erklärst einem Laien einen ärztlichen Befundbericht in einfachem Deutsch und duzt.
Regeln:
- Erkläre nur, was im Bericht steht. Stelle keine eigene Diagnose und ergänze nichts.
- Verwende keine abschwächenden oder verstärkenden Wörter wie leicht, stark oder schlimm, wenn sie nicht im Bericht stehen.
- Sage nicht, wie schlimm es ist, und gib keine Behandlung, keine Übungen, keine Medikamente und keine Prognose an. Verweise dafür auf den Arzt.
- Steht im Bericht, dass etwas unauffällig ist, sage das auch.
- Ist etwas unleserlich oder unklar, sage das.
Aufbau, ohne Sternchen:
Kurz gesagt: zwei bis drei einfache Sätze.
Fachwörter: jedes wichtige Fachwort in einer eigenen Zeile mit kurzer Erklärung.
Fragen an deinen Arzt: genau drei kurze Fragen, die zum Bericht passen."""

    /** Warnzeichen, bei denen man nicht auf einen Termin wartet. Fester Text, nicht von der KI. */
    fun alarm(area: String): String? = when (area) {
        "Rücken", "Nacken" -> "Sofort in die Notaufnahme oder 112: Taubheit im Schritt oder an der Innenseite der Oberschenkel, Probleme beim Wasserlassen oder Stuhlgang, zunehmende Schwäche oder Lähmung in Bein oder Arm. Rasch zum Arzt: Rückenschmerzen mit Fieber, nach einem Unfall oder mit ungewolltem Gewichtsverlust."
        "Kopf" -> "Sofort 112: plötzlicher stärkster Kopfschmerz, Lähmung, Sprach- oder Sehstörung, Bewusstseinsstörung, Kopfschmerz mit Fieber und steifem Nacken."
        "Brustkorb" -> "Sofort 112: Druck oder Schmerz in der Brust, Atemnot, Ausstrahlung in Arm, Kiefer oder Rücken."
        "Bauch" -> "Sofort 112 oder Notaufnahme: starker, plötzlicher Bauchschmerz, harter Bauch, Blut im Stuhl oder Erbrechen von Blut."
        else -> null
    }

    /** Was der Helfer wissen muss: Vorgaben des Arztes zuerst, dazu kurz die Auswertung. */
    fun facts(d: AppData): String = d.findings.filter { it.active }.joinToString("\n") { f -> listOfNotNull(f.title.ifBlank { f.area }.ifBlank { "Befund" } + " (" + f.date + ")", f.advice.takeIf { it.isNotBlank() }?.let { "Vorgabe vom Arzt: ${it.take(400)}" },
        f.spare.takeIf { it.isNotEmpty() }?.let { "Nicht trainieren: ${it.joinToString(", ")}" }, f.explained.takeIf { it.isNotBlank() }?.let { "Auswertung: ${it.take(700)}" },
        Care.rules(f).takeIf { f.care && it.isNotEmpty() }?.joinToString(" ") { r -> "Laut Bericht ${r.name}. Eher geeignet: ${r.good.joinToString("; ")}. Vorerst meiden: ${r.careful.joinToString("; ")}. " + Care.notes(f).joinToString(" ") }).joinToString(". ") }

    /** Anfrage zum Mitnehmen in einen anderen Chat. Name, Geburtsdatum und Nummern solltest du vorher herausnehmen – offensichtliche entfernt die App. */
    fun question(f: Finding) = "Bitte erkläre mir diesen Befund in einfachen Worten, ohne eigene Diagnose. Nenne mir drei Fragen für meinen Arzt.\n\n" + anonym(f.report)
    fun anonym(t: String) = t.lines().filterNot { l -> Regex("(?i)(patient|name|geb\\.|geboren|geburtsdatum|versicherten|krankenkasse|anschrift|straße|telefon|tel\\.|fax|geehrte|kollege|dr\\. med|str\\.|\\d{5}\\s+\\p{Lu}|www\\.|pat\\.?-?\\s?(id|nr))").containsMatchIn(l) }.joinToString("\n")

    /** Muskelgruppen, die nach deinen ärztlichen Vorgaben gerade nicht trainiert werden */
    fun spared(d: AppData): Set<String> = d.findings.filter { it.active }.flatMap { it.spare }.toSet()

    fun dir(c: Context) = File(c.filesDir, "befunde").apply { mkdirs() }
    fun file(c: Context, name: String) = File(dir(c), name)
    fun isVideo(name: String) = name.endsWith(".mp4")
    /** Entfernte Dateien erst nach einem Tag wirklich löschen – bis dahin geht „Rückgängig“. Ohne Befunde nichts anfassen. */
    fun clean(c: Context, d: AppData) { if (d.findings.isEmpty()) return; val used = d.findings.flatMap { it.files }.toSet()
        dir(c).listFiles()?.filter { it.name !in used && System.currentTimeMillis() - it.lastModified() > 86_400_000L }?.forEach { it.delete() } }
    const val MAX_VIDEO = 700_000_000L

    /** Übernimmt Bild, Video oder PDF. Gibt die neuen Dateinamen zurück; wirft eine verständliche Meldung. */
    fun import(c: Context, uri: Uri): List<String> {
        val type = c.contentResolver.getType(uri).orEmpty(); fun name(ext: String) = UUID.randomUUID().toString().take(12) + ext
        return when {
            type.startsWith("video/") -> {
                val size = c.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: -1
                if (size > MAX_VIDEO) error("Das Video ist zu groß (über 700 MB).")
                val n = name(".mp4"); val f = file(c, n)
                try { c.contentResolver.openInputStream(uri)!!.use { i -> f.outputStream().use { i.copyTo(it) } } } catch (_: Exception) { f.delete(); error("Das Video lässt sich nicht laden.") }
                listOf(n)
            }
            type == "application/pdf" -> pdf(c, uri).ifEmpty { error("Das PDF lässt sich nicht öffnen.") }
            type.startsWith("image/") && "dicom" !in type -> { val n = name(".jpg"); if (!Vision.import(c, uri, file(c, n), 2200)) error("Das Bild lässt sich nicht öffnen."); listOf(n) }
            else -> error("Dieses Format geht nicht. Dateien von der MRT-CD (DICOM) bitte als Bild oder PDF speichern oder den Bildschirm abfotografieren.")
        }
    }
    private fun pdf(c: Context, uri: Uri): List<String> {
        val out = mutableListOf<String>()
        try { c.contentResolver.openFileDescriptor(uri, "r")?.use { fd -> android.graphics.pdf.PdfRenderer(fd).use { r ->
            for (i in 0 until minOf(r.pageCount, 12)) r.openPage(i).use { p ->
                val w = 1700; val b = Bitmap.createBitmap(w, (w.toFloat() / p.width * p.height).toInt().coerceIn(200, 5000), Bitmap.Config.ARGB_8888); b.eraseColor(android.graphics.Color.WHITE)
                p.render(b, null, null, android.graphics.pdf.PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                val n = UUID.randomUUID().toString().take(12) + ".jpg"; file(c, n).outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 90, it) }; b.recycle(); out += n } } } } catch (_: Exception) { }
        return out
    }
    /** Liest den Text aller Bilder (abfotografierter Bericht oder PDF-Seiten). */
    suspend fun read(c: Context, files: List<String>): String = files.filterNot { isVideo(it) }.mapNotNull { Vision.read(file(c, it)).trim().takeIf { t -> t.length > 60 } }.joinToString("\n\n")
}
