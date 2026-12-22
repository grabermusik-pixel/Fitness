package com.grabermusik.fitness

import kotlinx.serialization.Serializable
import kotlin.math.roundToInt

/** Ein Gerät aus deinem Studio: Foto, Art (aus dem Katalog) und deine Einstellungen (Sitzhöhe, Polster …). */
@Serializable data class Machine(val id: String, val kind: String, val name: String, val photo: String? = null, val setting: String = "",
    // aus der Erkennung, wenn das Gerät nicht im Katalog steht (kind = "frei")
    val groups: List<String> = emptyList(), val big: Boolean = false, val how: List<String> = emptyList())

/** Ein erledigter Satz. */
@Serializable data class GymSet(val kg: Double, val reps: Int)

/** Eine Übung im Studio-Protokoll. */
@Serializable data class GymEntry(val date: String, val key: String, val sets: List<GymSet>)

/** Laufender Plan im Studio – bleibt erhalten, auch wenn die App zwischendurch geschlossen wird. */
@Serializable data class GymItem(val key: String, val kind: String, val title: String, val sets: Int, val repLow: Int, val repHigh: Int, val restSec: Int,
                                 val hold: Boolean = false,   // Dehnen: Wiederholungen sind Sekunden, kein Gewicht
                                 val kg: Double? = null, val done: List<GymSet> = emptyList())
@Serializable data class GymPlan(val started: Long, val goal: String, val groups: List<String>, val items: List<GymItem>, val note: String? = null)

object Gym {
    /**
     * Übungsart im Katalog. big = Mehrgelenksübung (kommt zuerst). step = Gewichtsschritt am Gerät.
     * Die Anleitungen sind allgemeine Ausführungshinweise; wie das Gerät genau eingestellt wird, steht meist am Gerät selbst.
     */
    data class Kind(val key: String, val name: String, val groups: List<String>, val type: String, val big: Boolean, val step: Double,
                    val setup: List<String>, val how: List<String>, val avoid: List<String>)

    val GROUPS = listOf("Brust", "Rücken", "Schultern", "Arme", "Beine", "Po", "Bauch")
    /** Sammelbegriffe, wie man sie im Studio sagt */
    val AREAS = mapOf("Oberkörper" to listOf("Brust", "Rücken", "Schultern", "Arme"), "Unterkörper" to listOf("Beine", "Po"),
        "Ganzkörper" to GROUPS)
    fun expand(sel: Collection<String>) = sel.flatMap { AREAS[it] ?: listOf(it) }.distinct()
    val GOALS = listOf("Muskelaufbau", "Kraft", "Kraftausdauer", "Beweglichkeit")
    const val STRETCH = "Dehnen"
    const val STABLE = "Stabilität"
    /** Dehnstation: Position halten statt Gewicht bewegen. Die genaue Haltung zeigt die Abbildung am Gerät. */
    private fun stretch(key: String, name: String, groups: List<String>, feel: String) = Kind(key, name, groups, STRETCH, false, 0.0,
        listOf("Ohne Schuhe trainieren", "Haltung wie auf der Abbildung oder Anleitung am Gerät", "Polster zuerst in die leichteste Raste, Raste als Einstellung notieren"),
        listOf("Langsam in die Dehnung gehen, bis es $feel spürbar zieht", "30 Sekunden halten und ruhig weiteratmen", "Langsam lösen, bei einseitigen Übungen die Seite wechseln"),
        listOf("Wippen oder nachfedern", "In den Schmerz dehnen", "Luft anhalten"))
    val TIMES = listOf(30, 45, 60)

    val KINDS: List<Kind> = listOf(
        Kind("brustpresse", "Brustpresse", listOf("Brust", "Arme", "Schultern"), "Gerät", true, 5.0,
            listOf("Sitz so einstellen, dass die Griffe auf Brusthöhe sind", "Rücken fest an die Lehne, Füße flach auf den Boden"),
            listOf("Griffe gleichmäßig nach vorn drücken, bis die Arme fast gestreckt sind", "Langsam zurück, bis du eine leichte Dehnung in der Brust spürst"),
            listOf("Ellbogen ganz durchdrücken", "Schultern nach vorn rollen lassen")),
        Kind("butterfly", "Butterfly", listOf("Brust"), "Gerät", false, 5.0,
            listOf("Sitzhöhe so, dass die Oberarme waagerecht sind", "Ellbogen leicht gebeugt, Rücken an der Lehne"),
            listOf("Arme in einem Bogen vor der Brust zusammenführen", "Kurz halten, langsam öffnen bis Schulterhöhe"),
            listOf("Zu weit nach hinten öffnen", "Mit Schwung arbeiten")),
        Kind("latzug", "Latzug", listOf("Rücken", "Arme"), "Gerät", true, 5.0,
            listOf("Beinpolster so, dass die Oberschenkel fest anliegen", "Stange etwas breiter als schulterbreit greifen"),
            listOf("Brust leicht heraus, Stange zur oberen Brust ziehen", "Schulterblätter nach unten und zusammen, langsam zurück nach oben"),
            listOf("Stange in den Nacken ziehen", "Weit nach hinten lehnen und mit dem Körper ziehen")),
        Kind("rudern", "Rudern sitzend", listOf("Rücken", "Arme"), "Gerät", true, 5.0,
            listOf("Brustpolster so einstellen, dass du die Griffe mit gestreckten Armen erreichst", "Aufrecht sitzen, Füße fest"),
            listOf("Griffe zum Bauch ziehen, Ellbogen eng am Körper", "Schulterblätter zusammen, langsam nach vorn lassen"),
            listOf("Rundrücken", "Schultern zu den Ohren hochziehen")),
        Kind("rueckenstrecker", "Rückenstrecker", listOf("Rücken", "Po"), "Gerät", false, 5.0,
            listOf("Polster auf Höhe der Schulterblätter", "Füße fest, Hüfte an der Lehne"),
            listOf("Langsam nach hinten strecken bis zur geraden Linie", "Kontrolliert zurück"),
            listOf("Ins Hohlkreuz überstrecken", "Ruckartig arbeiten")),
        Kind("schulterpresse", "Schulterpresse", listOf("Schultern", "Arme"), "Gerät", true, 5.0,
            listOf("Sitz so, dass die Griffe etwa auf Schulterhöhe sind", "Rücken an der Lehne"),
            listOf("Griffe nach oben drücken, bis die Arme fast gestreckt sind", "Langsam bis Kinnhöhe zurück"),
            listOf("Hohlkreuz", "Ellbogen ganz durchdrücken")),
        Kind("seitheben", "Seitheben", listOf("Schultern"), "Gerät", false, 2.5,
            listOf("Polster an der Außenseite der Oberarme", "Schultergelenk auf Höhe des Drehpunkts"),
            listOf("Arme seitlich bis Schulterhöhe heben", "Langsam ablassen"),
            listOf("Über Schulterhöhe heben", "Mit dem Oberkörper Schwung holen")),
        Kind("bizeps", "Bizepscurl", listOf("Arme"), "Gerät", false, 2.5,
            listOf("Oberarme flach auf dem Polster", "Ellbogen auf Höhe des Drehpunkts"),
            listOf("Griffe zur Schulter beugen", "Langsam fast ganz strecken"),
            listOf("Hüfte oder Rücken mitbewegen", "Oben ablegen und ausruhen")),
        Kind("trizeps", "Trizepsdrücken", listOf("Arme"), "Kabel", false, 2.5,
            listOf("Seil oder Stange am oberen Kabelzug", "Ellbogen eng am Körper"),
            listOf("Unterarme nach unten strecken, bis die Arme gerade sind", "Langsam bis etwa 90 Grad zurück"),
            listOf("Ellbogen nach vorn wandern lassen", "Mit dem Oberkörper drücken")),
        Kind("beinpresse", "Beinpresse", listOf("Beine", "Po"), "Gerät", true, 10.0,
            listOf("Füße hüftbreit mittig auf der Platte", "Rücken und Becken fest an der Lehne"),
            listOf("Platte wegdrücken, bis die Beine fast gestreckt sind", "Langsam beugen, bis die Knie etwa 90 Grad haben"),
            listOf("Knie ganz durchdrücken", "Knie nach innen fallen lassen", "Becken von der Lehne abheben")),
        Kind("beinstrecker", "Beinstrecker", listOf("Beine"), "Gerät", false, 5.0,
            listOf("Knie auf Höhe des Drehpunkts", "Fußpolster knapp über den Knöcheln"),
            listOf("Beine nach vorn strecken", "Kurz halten, langsam zurück"),
            listOf("Schwung holen", "Gesäß vom Sitz heben")),
        Kind("beinbeuger", "Beinbeuger", listOf("Beine"), "Gerät", false, 5.0,
            listOf("Knie auf Höhe des Drehpunkts", "Polster knapp über der Ferse"),
            listOf("Fersen Richtung Gesäß ziehen", "Langsam zurück"),
            listOf("Hüfte heben", "Ruckartig arbeiten")),
        Kind("abduktor", "Abduktor (Beine auseinander)", listOf("Po"), "Gerät", false, 5.0,
            listOf("Polster an der Außenseite der Knie", "Aufrecht sitzen"),
            listOf("Beine nach außen drücken", "Langsam zurück, Gewicht nicht absetzen"),
            listOf("Mit dem Oberkörper wippen")),
        Kind("adduktor", "Adduktor (Beine zusammen)", listOf("Beine"), "Gerät", false, 5.0,
            listOf("Polster an der Innenseite der Knie", "Startweite so, dass es angenehm dehnt"),
            listOf("Beine zusammendrücken", "Langsam öffnen"),
            listOf("Zu weit öffnen")),
        Kind("waden", "Wadenheben", listOf("Beine"), "Gerät", false, 5.0,
            listOf("Fußballen auf der Kante, Fersen frei"),
            listOf("Auf die Zehenspitzen drücken, oben kurz halten", "Fersen langsam unter die Kante senken"),
            listOf("Federn ohne volle Bewegung")),
        Kind("hipthrust", "Hip Thrust / Glute-Maschine", listOf("Po", "Beine"), "Gerät", true, 5.0,
            listOf("Schulterblätter an der Bank bzw. Polster, Füße hüftbreit"),
            listOf("Hüfte nach oben drücken, bis Oberkörper und Oberschenkel eine Linie bilden", "Oben Po anspannen, langsam senken"),
            listOf("Ins Hohlkreuz drücken")),
        Kind("bauchmaschine", "Bauchmaschine", listOf("Bauch"), "Gerät", false, 5.0,
            listOf("Polster an der Brust bzw. Griffe neben dem Kopf"),
            listOf("Oberkörper einrollen, Bauch anspannen", "Langsam zurück, nicht ganz ablegen"),
            listOf("Mit den Armen ziehen")),
        Kind("kabelzug", "Kabelzug (frei)", listOf("Brust", "Rücken", "Schultern", "Arme"), "Kabel", false, 2.5,
            listOf("Höhe der Rolle passend zur Übung einstellen"),
            listOf("Kontrolliert ziehen bzw. drücken", "Langsam zurück"),
            listOf("Schwung holen")),
        stretch("po_fit", "Po-fit (Dehngerät)", listOf("Po"), "im Gesäß"),
        stretch("spagat_fit", "Spagat-fit (Dehngerät)", listOf("Beine"), "an der Innenseite oder Rückseite der Oberschenkel"),
        stretch("hueft_fit", "Hüft-fit (Dehngerät)", listOf("Beine", "Po"), "vorn an der Hüfte"),
        stretch("waden_fit", "Waden-fit (Dehngerät)", listOf("Beine"), "in der Wade"),
        stretch("bein_fit", "Bein-fit (Dehngerät)", listOf("Beine"), "im Oberschenkel"),
        stretch("brust_fit", "Brust-fit (Dehngerät)", listOf("Brust", "Schultern"), "in der Brust und vorn an der Schulter"),
        stretch("lat_fit", "Lat-fit (Dehngerät)", listOf("Rücken"), "seitlich am Rücken"),
        stretch("ruecken_fit", "Rücken-fit (Dehngerät)", listOf("Rücken"), "im Rücken"),
        stretch("nacken_fit", "Nacken-fit (Dehngerät)", listOf("Schultern"), "im Nacken"),
        // Ohne eigenes Gerät: freie Übungen als Ersatz
        Kind("liegestuetz", "Liegestütz", listOf("Brust", "Arme"), "Körpergewicht", true, 0.0,
            listOf("Hände etwas breiter als schulterbreit, Körper gerade"),
            listOf("Brust bis knapp über den Boden senken", "Kräftig hochdrücken"),
            listOf("Hüfte durchhängen lassen")),
        Kind("kniebeuge", "Kniebeuge", listOf("Beine", "Po"), "Körpergewicht", true, 0.0,
            listOf("Füße schulterbreit, Zehen leicht nach außen"),
            listOf("Hüfte nach hinten unten, bis die Oberschenkel etwa waagerecht sind", "Über die Fersen hochdrücken"),
            listOf("Knie nach innen fallen lassen", "Fersen abheben")),
        Kind("plank", "Unterarmstütz", listOf("Bauch"), "Körpergewicht", false, 0.0,
            listOf("Unterarme unter den Schultern, Körper gerade"),
            listOf("Bauch und Po anspannen, Position halten (Wiederholungen = Sekunden ÷ 5)"),
            listOf("Hüfte hoch oder durchhängen")),
        // Rumpfstabilität: kommt nur in den Plan, wenn ein Befund dafür spricht
        Kind("vierfuessler", "Vierfüßlerstand (Arm und Bein strecken)", listOf("Bauch", "Rücken"), STABLE, false, 0.0,
            listOf("Hände unter den Schultern, Knie unter der Hüfte", "Bauch anspannen, Rücken gerade"),
            listOf("Einen Arm und das gegenüberliegende Bein langsam ausstrecken", "2–3 Sekunden halten, dann Seite wechseln"),
            listOf("Ins Hohlkreuz sinken", "Becken zur Seite drehen")),
        Kind("bruecke", "Brücke", listOf("Po", "Bauch"), STABLE, false, 0.0,
            listOf("Rückenlage, Füße hüftbreit aufgestellt", "Bauch anspannen"),
            listOf("Becken heben, bis Oberkörper und Oberschenkel eine Linie bilden", "2–3 Sekunden halten, langsam senken"),
            listOf("Becken höher drücken als die gerade Linie", "Luft anhalten")),
        Kind("kurzhantel_rudern", "Kurzhantel-Rudern", listOf("Rücken", "Arme"), "Freie Gewichte", true, 2.0,
            listOf("Eine Hand und ein Knie auf der Bank, Rücken gerade"),
            listOf("Hantel zur Hüfte ziehen, Ellbogen eng", "Langsam ablassen"),
            listOf("Oberkörper aufdrehen")),
    )
    /** Beschriftungen, an denen man das Gerät erkennt (deutsch und englisch). */
    private val LABELS = mapOf("brustpresse" to listOf("Brustpresse", "Chest Press"), "butterfly" to listOf("Butterfly", "Pec Fly", "Pectoral Fly", "Pec Deck"), "latzug" to listOf("Latzug", "Lat Pulldown", "Lat Pull", "Lat Machine"),
        "rudern" to listOf("Rudermaschine sitzend", "Seated Row", "Low Row", "Rudern sitzend", "Ruderzug"), "rueckenstrecker" to listOf("Rückenstrecker", "Back Extension", "Lower Back"), "schulterpresse" to listOf("Schulterpresse", "Shoulder Press", "Overhead Press"),
        "seitheben" to listOf("Seitheben", "Lateral Raise"), "bizeps" to listOf("Bizepscurl", "Bizepsmaschine", "Biceps Curl", "Arm Curl"), "trizeps" to listOf("Trizepsdrücken", "Trizepsmaschine", "Triceps Press", "Triceps Extension", "Triceps Pushdown"),
        "beinpresse" to listOf("Beinpresse", "Leg Press"), "beinstrecker" to listOf("Beinstrecker", "Leg Extension"), "beinbeuger" to listOf("Beinbeuger", "Leg Curl"), "abduktor" to listOf("Abduktor", "Abductor", "Hip Abduction"),
        "adduktor" to listOf("Adduktor", "Adductor", "Hip Adduction"), "waden" to listOf("Wadenheben", "Wadenmaschine", "Calf Raise", "Calf Press"), "hipthrust" to listOf("Hip Thrust", "Glute Drive", "Glute Machine"),
        "bauchmaschine" to listOf("Bauchmaschine", "Abdominal Crunch", "Ab Crunch", "Abdominal"), "po_fit" to listOf("Po-fit"), "spagat_fit" to listOf("Spagat-fit"), "hueft_fit" to listOf("Hüft-fit", "Hueft-fit", "Huft-fit"),
        "waden_fit" to listOf("Waden-fit"), "bein_fit" to listOf("Bein-fit"), "brust_fit" to listOf("Brust-fit"), "lat_fit" to listOf("Lat-fit"), "ruecken_fit" to listOf("Rücken-fit", "Ruecken-fit"), "nacken_fit" to listOf("Nacken-fit"))
    private fun squash(s: String) = s.lowercase().filter { it.isLetter() }
    /** Findet das Gerät über den Text auf dem Schild. Der längste Treffer gewinnt, weil auf Schildern auch Muskelnamen stehen. */
    fun byLabel(text: String): Kind? {
        val lines = text.lines(); val all = lines.map { squash(it) } + lines.zipWithNext { a, b -> squash(a + b) }
        // kurze Namen wie „Po-fit“ nur als eigenes Wort, sonst steckt das irgendwo mitten im Text
        fun hit(l: String): Boolean { val q = squash(l); return if (q.length >= 8) all.any { q in it } else lines.any { x -> Regex("(^|[^\\p{L}])" + l.split('-', ' ').joinToString("[\\s\\-–.]*") { Regex.escape(it) } + "([^\\p{L}]|$)", RegexOption.IGNORE_CASE).containsMatchIn(x) } }
        return LABELS.flatMap { (k, v) -> v.filter { hit(it) }.map { k to squash(it).length } }.maxByOrNull { it.second }?.let { kind(it.first) }
    }
    fun kind(k: String) = KINDS.firstOrNull { it.key == k }
    /** Katalog-Eintrag für ein Gerät – bei erkannten Geräten außerhalb des Katalogs aus der Erkennung gebaut. */
    fun kindOf(m: Machine): Kind? = if (m.kind == "frei") Kind("frei", m.name, m.groups, "Gerät", m.big, 5.0,
        listOf("Sitz und Polster so einstellen, dass die Gelenke auf Höhe der Drehpunkte sind"), m.how.ifEmpty { listOf("Kontrolliert drücken bzw. ziehen", "Langsam zurück") },
        listOf("Schwung holen", "Gelenke ganz durchdrücken")) else kind(m.kind)?.let { k -> if (m.groups.isNotEmpty()) k.copy(groups = m.groups) else k }

    /** Sätze und Wiederholungen je Ziel (übliche Empfehlungen). */
    private fun scheme(goal: String, big: Boolean) = when (goal) {
        "Kraft" -> if (big) Triple(4, 4 to 6, 150) else Triple(3, 6 to 8, 120)
        "Kraftausdauer" -> Triple(2, 15 to 20, 45)
        else -> Triple(3, 8 to 12, 90)
    }

    /** Letzte Sätze an diesem Gerät bzw. bei dieser Übung. */
    fun last(d: AppData, key: String) = d.gymLog.lastOrNull { it.key == key && it.sets.isNotEmpty() }

    /**
     * Gewicht fürs nächste Mal: alle Sätze bis zum oberen Ende geschafft → eine Stufe mehr, sonst gleich.
     * Bei einer schwachen Tagesform oder Belastung im Health Radar bleibt es beim letzten Gewicht.
     */
    fun nextKg(d: AppData, key: String, step: Double, repLow: Int, repHigh: Int, easy: Boolean): Double? {
        val l = last(d, key) ?: return null
        val kg = l.sets.maxOf { it.kg }
        // Anderes Ziel als beim letzten Mal (z. B. Kraft mit 5 Wdh., heute 8–12): Gewicht auf die neue Wiederholungszahl umrechnen,
        // sonst wäre es viel zu schwer. Abgerundet auf die Stufe des Geräts.
        val top = l.sets.filter { it.kg >= kg }.maxOf { it.reps }
        if (step > 0 && kg > 0 && top < repLow) { val max = kg * (1 + top / 30.0)
            return (Math.floor(max / (1 + repHigh / 30.0) / step) * step).coerceIn(minOf(step, kg), kg) }
        val all = l.sets.filter { it.kg >= kg }.all { it.reps >= repHigh }
        return if (all && !easy && step > 0) kg + step else kg
    }

    /** Plan aus deinen Muskelgruppen, deinem Ziel und deiner Zeit – mit deinen eigenen Geräten zuerst. */
    fun plan(d: AppData, groups: List<String>, goal: String, minutes: Int): GymPlan {
        val form = d.day(today()).form; val radar = Scores.monitor(d, today()).level
        val bal = Balance.level(d)
        val easy = (form != null && form < 55) || radar >= 1 || bal > 0
        val slots = when { minutes <= 30 -> 4; minutes <= 45 -> 6; else -> 8 }
        // Was du laut Arzt schonen sollst, kommt in keinem Plan vor – auch nicht als Nebenmuskel einer anderen Übung
        val spare = Findings.spared(d); val gs = expand(groups).ifEmpty { GROUPS }.filter { it !in spare }
        val doctor = d.findings.filter { it.active && it.advice.isNotBlank() }.joinToString(" ") { it.advice.trim() }.take(300).takeIf { it.isNotBlank() }?.let { "Vorgabe vom Arzt: $it" }
        // Diagnose aus dem Bericht: ungünstige Übungen weglassen, dafür Rumpfstabilität an den Anfang
        val care = Care.active(d); val skip = care.flatMap { it.skip }.toSet(); val gentle = care.any { it.gentle }
        fun allowed(k: Kind) = k.groups.none { it in spare } && k.key !in skip
        val stable = if (care.isEmpty() || gs.isEmpty()) emptyList() else Care.STABLE.mapNotNull { kind(it) }.filter { allowed(it) }.take(if (minutes <= 30) 2 else 3)
            .map { k -> if (k.key == "plank") GymItem("k:plank", k.key, k.name, 2, 20, 30, 45, hold = true) else GymItem("k:" + k.key, k.key, k.name, 2, 8, 10, 45) }
        val careNote = care.takeIf { it.isNotEmpty() }?.let { "Wegen ${it.joinToString(" und ") { r -> r.name }}: Rumpf zuerst, keine schweren Sätze. Nicht ins Hohlkreuz gehen und bei Schmerz oder Ausstrahlung ins Bein aufhören." }
        val pain = care.isNotEmpty() && "Rückenschmerzen" in d.symptoms[today()].orEmpty()
        // Dehngeräte: eigene Einheit („Beweglichkeit“) oder als Abschluss nach dem Krafttraining – 2 × 30 Sekunden halten
        val stretches = d.machines.mapNotNull { m -> kindOf(m)?.takeIf { it.type == STRETCH && allowed(it) && it.groups.any { g -> g in gs } }?.let { k -> GymItem("m:" + m.id, k.key, m.name, 2, 30, 30, 15, hold = true) } }
        if (goal == "Beweglichkeit") return GymPlan(System.currentTimeMillis(), goal, groups.ifEmpty { listOf("Ganzkörper") }, stretches.take(when { minutes <= 30 -> 8; minutes <= 45 -> 10; else -> 12 }),
            if (stretches.isEmpty()) "Für diese Muskelgruppen hast du noch kein Dehngerät gespeichert. Fotografiere es zuerst." else listOfNotNull(doctor, careNote, "Vorher 5 Minuten locker aufwärmen. Es darf ziehen, aber nicht wehtun.").joinToString("\n"))
        // Kandidaten: eigene Geräte, dann freie Übungen; je Gruppe abwechselnd, große Übungen zuerst
        val count = (slots - (stable.size + 1) / 2).coerceAtLeast(2)
        data class C(val key: String, val kind: Kind, val title: String, val own: Boolean)
        val own = d.machines.mapNotNull { m -> kindOf(m)?.takeIf { it.type != STRETCH && allowed(it) }?.let { C("m:" + m.id, it, m.name, true) } }
        val free = KINDS.filter { it.type != "Gerät" && it.type != "Kabel" && it.type != STRETCH && it.type != STABLE && stable.none { s -> s.kind == it.key } && allowed(it) }.map { C("k:" + it.key, it, it.name, false) }
        val pool = (own + free)
        val picked = mutableListOf<C>()
        // erst je Gruppe die beste große Übung, dann auffüllen
        for (pass in 0..3) for (g in gs) {
            if (picked.size >= count) break
            val c = pool.filter { g in it.kind.groups && it !in picked && picked.none { p -> p.kind.key == it.kind.key && it.kind.key != "frei" } }
                .sortedWith(compareByDescending<C> { it.own }.thenByDescending { if (pass == 0) it.kind.big else !it.kind.big }.thenBy { it.kind.groups.indexOf(g) })
                .firstOrNull() ?: continue
            picked += c
        }
        val items = picked.sortedByDescending { it.kind.big }.map { c ->
            val (sets0, reps, rest) = if (gentle) Triple(if (goal == "Kraftausdauer") 2 else 3, if (goal == "Kraftausdauer") 15 to 20 else 10 to 15, 90) else scheme(goal, c.kind.big)
            val sets = if (easy) (sets0 - 1).coerceAtLeast(2) else sets0
            GymItem(c.key, c.kind.key, c.title, sets, reps.first, reps.second, rest, kg = nextKg(d, c.key, c.kind.step, reps.first, reps.second, easy))
        }
        val note = when {
            gs.isEmpty() -> "Alle gewählten Muskelgruppen sollst du laut Arzt schonen."
            radar >= 1 -> "Dein Health Radar zeigt Anzeichen von Belastung: je ein Satz weniger und kein höheres Gewicht."
            bal > 0 -> Balance.text(d)!! + ": je ein Satz weniger und kein höheres Gewicht."
            easy -> "Tagesform ${form}: heute je ein Satz weniger und kein höheres Gewicht."
            items.size < count && d.machines.isEmpty() -> "Fotografiere deine Geräte, dann plane ich mit ihnen statt mit freien Übungen."
            items.size < count -> "Für diese Muskelgruppen hast du noch wenige Geräte gespeichert."
            else -> null
        }
        return GymPlan(System.currentTimeMillis(), goal, groups.ifEmpty { listOf("Ganzkörper") }, stable + (if (pain) emptyList() else items) + stretches.take(if (minutes <= 30) 1 else 2), listOfNotNull(doctor, careNote, if (pain) "Du hast heute Rückenschmerzen eingetragen: nur Rumpfübungen, keine Geräte. Lockeres Gehen oder Radfahren passt, wenn es nicht wehtut." else null, spare.takeIf { it.isNotEmpty() && gs.isNotEmpty() }?.let { "Ausgelassen: ${it.joinToString(", ")}." }, note).joinToString("\n").ifBlank { null })
    }

    /** Training abschließen: Sätze ins Protokoll, Training in den Verlauf, Anstrengung als Einschätzung fürs Krafttraining. */
    fun finish(a: AppData, effort: String?): AppData {
        val p = a.gymPlan ?: return a
        val done = p.items.filter { it.done.isNotEmpty() }
        if (done.isEmpty()) return a.copy(gymPlan = null)
        val min = ((System.currentTimeMillis() - p.started) / 60000.0).coerceIn(5.0, 240.0)
        val id = "studio-" + p.started
        val lift = done.filter { !it.hold }   // Dehnen ist kein Krafttraining und gehört nicht in den Gewichtsverlauf
        val w = Workout(id, if (lift.isEmpty()) "Dehnen" else "Krafttraining", p.started, min, source = "Studio", sets = lift.sumOf { it.done.size }.takeIf { it > 0 },
            note = done.joinToString(", ") { it.title }, rpe = when (effort) { "leicht" -> 4; "mittel" -> 6; "hart" -> 8; else -> null })
        val log = a.gymLog + lift.map { GymEntry(today(), it.key, it.done) }
        val asked = if (effort != null && lift.isNotEmpty()) a.asked + ("kraft:$id" to effort) else a.asked
        return Situ.apply(a.copy(workouts = WorkoutMerge.dedupe(listOf(w) + a.workouts), gymLog = log.takeLast(800), gymPlan = null, asked = asked))
    }

    fun volume(sets: List<GymSet>) = sets.sumOf { it.kg * it.reps }.roundToInt()
}

/** Auswertung des Studio-Protokolls: Fortschritt je Übung und insgesamt. */
object GymStats {
    /** Geschätztes Maximalgewicht für 1 Wiederholung (Epley). Ohne Gewicht zählen die Wiederholungen. */
    fun e1rm(s: GymSet) = if (s.kg <= 0) s.reps.toDouble() else s.kg * (1 + s.reps / 30.0)
    data class Session(val date: String, val sets: List<GymSet>, val best: Double, val topKg: Double, val volume: Int)
    fun sessions(d: AppData, key: String) = d.gymLog.filter { it.key == key && it.sets.isNotEmpty() }.groupBy { it.date }
        .map { (dt, l) -> val s = l.flatMap { it.sets }; Session(dt, s, s.maxOf { e1rm(it) }, s.maxOf { it.kg }, Gym.volume(s)) }.sortedBy { it.date }
    fun name(d: AppData, key: String) = if (key.startsWith("m:")) d.machines.firstOrNull { "m:" + it.id == key }?.name ?: "Gerät (gelöscht)"
        else Gym.kind(key.removePrefix("k:"))?.name ?: key
    fun keys(d: AppData) = d.gymLog.map { it.key }.distinct()

    /** Veränderung zur letzten Einheit davor in Prozent (geschätztes Maximum) */
    fun change(l: List<Session>): Double? = if (l.size < 2) null else (l.last().best / l[l.size - 2].best - 1) * 100

    data class Trend(val pct: Double, val up: Int, val down: Int, val same: Int, val text: String)
    /** Letzte 4 Wochen: neueste Einheit gegen die erste Einheit im Zeitraum, gemittelt über alle Übungen mit mindestens 2 Einheiten. */
    fun trend(d: AppData): Trend? {
        val from = dateMinus(today(), 28)
        val ch = keys(d).mapNotNull { k -> val l = sessions(d, k).filter { it.date >= from }; if (l.size < 2) null else (l.last().best / l.first().best - 1) * 100 }
        if (ch.isEmpty()) return null
        val up = ch.count { it > 1 }; val down = ch.count { it < -1 }; val same = ch.size - up - down
        val avg = ch.average()
        val text = when { up > down -> "Seit 4 Wochen stärker bei $up von ${ch.size} Übungen"; down > up -> "Seit 4 Wochen schwächer bei $down von ${ch.size} Übungen"; else -> "Seit 4 Wochen etwa gleich stark" }
        return Trend(avg, up, down, same, text)
    }
}
