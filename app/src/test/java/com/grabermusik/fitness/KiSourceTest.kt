package com.grabermusik.fitness

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.HttpURLConnection
import java.net.URL

/** Prüft am echten Server: Größe, Prüfsumme und Weiterladen ab einer Stelle. Lädt nur ein paar Bytes. */
class KiSourceTest {
    @Test fun adresseLiefertGroesseUndFortsetzen() {
        val s = KiSource.resolve()
        println("KISOURCE ${URL(s.url).host} ${s.size} ${s.sha}")
        assertTrue("Größe ${s.size}", s.size in 2_000_000_000L..3_500_000_000L); assertEquals(64, s.sha.length)
        val h = URL(s.url).openConnection() as HttpURLConnection; h.setRequestProperty("Range", "bytes=1000-1999")
        assertEquals("Fortsetzen wird unterstützt", 206, h.responseCode); assertEquals(1000, h.inputStream.readBytes().size)
        val e = URL(s.url).openConnection() as HttpURLConnection; e.setRequestProperty("Range", "bytes=${s.size - 10}-")
        assertEquals("Größe passt genau zum Dateiende", 206, e.responseCode); assertEquals(10, e.inputStream.readBytes().size)
    }
}
