package com.grabermusik.fitness

/**
 * Erkennt Diagnosen im Text des Arztberichts und leitet daraus vorsichtige, allgemeine Empfehlungen ab.
 * Feste, belegte Regeln statt KI. Der Bericht selbst steht nur in den Daten auf dem Handy, nie im Programm.
 */
object Care {
    data class Rule(val key: String, val name: String, val find: Regex, val short: String,
        val good: List<String>, val careful: List<String>, val daily: List<String>, val ask: List<String>,
        val skip: Set<String>,          // Übungen, die nicht im Plan stehen
        val gentle: Boolean,            // keine schweren Sätze mit wenigen Wiederholungen
        val sources: List<String>)

    /** Reihenfolge der Stabilitätsübungen im Plan */
    val STABLE = listOf("vierfuessler", "bruecke", "plank")

    private val RULES = listOf(Rule("wirbelgleiten", "Wirbelgleiten", Regex("(ventrolisthes|spondylolisthes|anterolisthes|wirbelgleiten|gleitwirbel)", RegexOption.IGNORE_CASE),
        "Ein Wirbel ist gegenüber dem darunter nach vorn verschoben. Meist wird zuerst ohne Operation behandelt. Am besten untersucht ist gezieltes Training der tiefen Bauch- und Rückenmuskeln.",
        good = listOf("Rumpf stabilisieren: Vierfüßlerstand, Brücke, Unterarmstütz", "Radfahren, auch auf dem Heimtrainer", "Zügiges Gehen", "Bewegung im Wasser", "Geräte mit Rückenlehne und mäßigem Gewicht"),
        careful = listOf("Ins Hohlkreuz überstrecken, z. B. am Rückenstrecker", "Sehr schweres Heben, Gewichte über Kopf", "Ruckartiges Drehen", "Starke Stöße und Sprünge"),
        daily = listOf("Schweres zu zweit oder mit Rollwagen bewegen: nah am Körper, aus den Beinen, ohne Drehen", "Nicht lange in einer Haltung bleiben, beim Sitzen und Stehen oft wechseln", "Was den Schmerz verstärkt oder ins Bein ausstrahlen lässt, weglassen"),
        ask = listOf("Ist die Stelle stabil, oder braucht es dafür Röntgenbilder in Beugung und Streckung?", "Wie viel darf ich heben, und welche Übungen am Gerät sind erlaubt?", "Bekomme ich Physiotherapie, und wann wird wieder kontrolliert?"),
        skip = setOf("rueckenstrecker", "schulterpresse", "ruecken_fit"), gentle = true,
        sources = listOf("Techniker Krankenkasse: Gleitwirbel", "Gesundheitsportal Österreich: Spondylolisthese", "O'Sullivan 1997, Spine (Studie zu Stabilitätstraining)", "Vanti 2021, Archives of Physiotherapy (Übersicht)")))

    private val TERMS = listOf(
        "Ventrolisthese, Spondylolisthese" to "Wirbelgleiten: Ein Wirbel ist gegenüber dem darunter nach vorn verschoben." to Regex("(ventro|spondylo|antero)listhes"),
        "Spondylolyse" to "Ein Spalt im Wirbelbogen. Dadurch hält das Gelenk den Wirbel schlechter an seinem Platz." to Regex("spondylolys|kontinuitätsunterbrechung"),
        "Spondylarthrose, Facettenhypertrophie" to "Verschleiß und Verdickung der kleinen Wirbelgelenke." to Regex("spondylarthros|facetten"),
        "Osteochondrose" to "Verschleiß von Bandscheibe und angrenzenden Wirbelflächen." to Regex("osteochondros"),
        "Ödematöse Signalveränderung" to "Wassereinlagerung im Knochen neben der Bandscheibe, ein Zeichen für Reizung." to Regex("ödem"),
        "Bandscheibenvorwölbung, Protrusion" to "Die Bandscheibe wölbt sich vor, ihr äußerer Ring ist noch geschlossen. Das ist kein Bandscheibenvorfall." to Regex("vorwölbung|protrusion"),
        "Bandscheibenvorfall, Prolaps" to "Der äußere Ring der Bandscheibe ist gerissen, Gewebe tritt aus." to Regex("bandscheibenvorfall|prolaps|\\bnpp\\b"),
        "Neuroforamen" to "Seitliche Öffnung zwischen zwei Wirbeln, durch die ein Nerv austritt." to Regex("neuroforam|foramin"),
        "Spondylosis deformans" to "Kleine Knochenkanten an den Wirbeln durch Verschleiß." to Regex("spondylosis|spondylose"),
        "Spinalkanalstenose" to "Der Kanal für Rückenmark und Nerven ist verengt." to Regex("spinalkanalstenos|spinalstenos"))
        .map { (a, r) -> Triple(a.first, a.second, r) }

    private fun flat(s: String) = s.replace(Regex("-\\s*\\n\\s*"), "").replace(Regex("\\s+"), " ")
    /** Verneinte Aussagen („kein Hinweis auf Wirbelgleiten“) zählen nicht. */
    private fun said(text: String, r: Regex): Boolean { val t = flat(text).lowercase()
        return r.findAll(t).any { m -> val before = t.substring(maxOf(0, m.range.first - 60), m.range.first).substringAfterLast('.').substringAfterLast(';')
            !Regex("\\b(kein|keine|keinen|keiner|ohne|nicht)\\b").containsMatchIn(before) } }

    fun rules(f: Finding): List<Rule> = (f.report + "\n" + f.title).let { t -> RULES.filter { said(t, it.find) } }
    fun active(d: AppData): List<Rule> = d.findings.filter { it.active && it.care }.flatMap { rules(it) }.distinctBy { it.key }
    fun terms(report: String) = TERMS.filter { said(report, it.third) }.map { it.first to it.second }
    /** Gleitgrad nach Meyerding, wenn er im Bericht steht */
    fun grade(report: String): Int? = Regex("spondyloly[^.]{0,60}?grad\\s*([1-4]|iv|i{1,3})|listhes[^.]{0,60}?grad\\s*([1-4]|iv|i{1,3})").find(flat(report).lowercase())?.let { m -> val g = m.groupValues.drop(1).first { it.isNotBlank() }
        mapOf("i" to 1, "ii" to 2, "iii" to 3, "iv" to 4)[g] ?: g.toInt() }
    fun narrow(report: String) = Regex("(eineng|stenos|verengt)[^.]{0,40}(neuroforam|foramin)|(neuroforam|foramin)[^.]{0,40}(eineng|stenos|verengt)").containsMatchIn(flat(report).lowercase()) && said(report, Regex("neuroforam|foramin"))

    /** Wichtigster Hinweis zum Bericht, in einem Satz je Punkt */
    fun notes(f: Finding): List<String> = if (rules(f).none { it.key == "wirbelgleiten" }) emptyList() else listOfNotNull(
        grade(f.report)?.takeIf { it >= 2 }?.let { "Im Bericht steht Grad $it. Kläre schweres Training und schweres Heben vorher ärztlich ab." },
        if (narrow(f.report)) "Die Nervenaustritte sind eingeengt. Neue Taubheit, Kribbeln oder Schwäche im Bein bald ärztlich abklären lassen, zunehmende Schwäche sofort." else null)

    /** Titel und Körperstelle aus dem Bericht */
    fun guess(report: String): Pair<String, String> { val t = flat(report).lowercase()
        val kind = when { Regex("kernspin|\\bmrt\\b|magnetresonanz").containsMatchIn(t) -> "MRT"; Regex("computertomo|\\bct\\b").containsMatchIn(t) -> "CT"; "röntgen" in t -> "Röntgen"; else -> "" }
        val (part, area) = when { Regex("\\blws\\b|lendenwirbel|\\blwk\\b").containsMatchIn(t) -> "Lendenwirbelsäule" to "Rücken"; Regex("\\bbws\\b|brustwirbel").containsMatchIn(t) -> "Brustwirbelsäule" to "Rücken"
            Regex("\\bhws\\b|halswirbel").containsMatchIn(t) -> "Halswirbelsäule" to "Nacken"; "knie" in t -> "Knie" to "Knie"; "schulter" in t -> "Schulter" to "Schulter"; "hüft" in t -> "Hüfte" to "Hüfte"; else -> "" to "" }
        return listOf(kind, part).filter { it.isNotBlank() }.joinToString(" ") to area }
}
