package com.grabermusik.fitness

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract

/** Tägliche Sicherung aller Daten in einen frei gewählten Ordner (z. B. einen, den die NAS abgleicht). Behält die letzten 7 Tage. */
object Backup {
    private const val PREFIX = "Fitness-Sicherung-"

    fun run(ctx: Context, force: Boolean = false): String? {
        val store = Store.get(ctx); val d = store.value
        if (d.settings.backupUri.isBlank()) return null
        if (!force && d.settings.lastBackup == today()) return null
        return try {
            val tree = Uri.parse(d.settings.backupUri)
            val cr = ctx.contentResolver
            val parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
            val kids = mutableListOf<Pair<String, String>>()  // Name → Dokument-ID
            cr.query(DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree)),
                arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME, DocumentsContract.Document.COLUMN_DOCUMENT_ID), null, null, null)?.use { c ->
                while (c.moveToNext()) { val n = c.getString(0) ?: continue; if (n.startsWith(PREFIX)) kids += n to c.getString(1) }
            }
            val name = "$PREFIX${today()}.json"
            val old = kids.sortedByDescending { it.first }
            (old.filter { it.first.startsWith("$PREFIX${today()}") } + old.filter { !it.first.startsWith("$PREFIX${today()}") }.drop(6)).forEach { (_, id) ->
                try { DocumentsContract.deleteDocument(cr, DocumentsContract.buildDocumentUriUsingTree(tree, id)) } catch (_: Exception) { }
            }
            val doc = DocumentsContract.createDocument(cr, parent, "application/json", name) ?: return "Sicherung: Datei konnte nicht angelegt werden"
            cr.openOutputStream(doc)?.use { it.write(store.exportJson().toByteArray()) }
            store.update { it.copy(settings = it.settings.copy(lastBackup = today())) }
            null
        } catch (e: Exception) { "Sicherung fehlgeschlagen: ${e.message}" }
    }
}
