package com.example.data.model

import java.text.Normalizer
import java.util.Locale

/**
 * What a section actually is, regardless of the exact wording used by USCCB
 * ("Primera lectura", "Segunda Lectura", "SALMO RESPONSORIAL", "Secuencia"...).
 * LECTURA = a reading whose heading has no ordinal ("Lectura", "Reading"); its position
 * in the page decides whether it is first/second (see [resolveReadingKinds]).
 */
enum class ReadingKind { PRIMERA, SALMO, SEGUNDA, ACLAMACION, EVANGELIO, SECUENCIA, LECTURA, OTRA }

/** Lowercase, no accents/diacritics, single spaces: "Aclamación" -> "aclamacion". */
fun String.normalizedText(): String =
    Normalizer.normalize(this, Normalizer.Form.NFD)
        .replace(Regex("\\p{M}+"), "")
        .lowercase(Locale.ROOT)
        .replace(Regex("\\s+"), " ")
        .trim()

private val ORDINAL_WORDS = listOf(
    "primera" to 1, "primero" to 1, "first" to 1, "1ra" to 1, "1era" to 1, "1st" to 1,
    "segunda" to 2, "segundo" to 2, "second" to 2, "2da" to 2, "2a" to 2, "2nd" to 2,
    "tercera" to 3, "tercer" to 3, "third" to 3, "3ra" to 3, "3a" to 3, "3rd" to 3,
    "cuarta" to 4, "cuarto" to 4, "fourth" to 4, "4ta" to 4, "4a" to 4, "4th" to 4,
    "quinta" to 5, "quinto" to 5, "fifth" to 5, "5ta" to 5, "5a" to 5, "5th" to 5,
    "sexta" to 6, "sexto" to 6, "sixth" to 6, "6ta" to 6, "6a" to 6,
    "septima" to 7, "septimo" to 7, "seventh" to 7, "7ma" to 7, "7a" to 7
)

private val ROMAN_ORDINAL = mapOf("i" to 1, "ii" to 2, "iii" to 3, "iv" to 4, "v" to 5, "vi" to 6, "vii" to 7)

/**
 * Ordinal number of a reading heading: "Segunda lectura" → 2, "Reading 3" → 3,
 * "Lectura II" → 2, "1ª lectura" → 1. Works in Spanish and English.
 */
fun readingOrdinal(type: String): Int? {
    val t = type.normalizedText()
    Regex("\\b(?:lectura|lecturas|reading)\\s*#?\\s*(\\d{1,2})\\b").find(t)
        ?.groupValues?.get(1)?.toIntOrNull()?.let { return it }
    Regex("\\b(?:lectura|lecturas|reading)\\s+([ivx]{1,4})\\b").find(t)
        ?.groupValues?.get(1)?.let { roman -> ROMAN_ORDINAL[roman]?.let { return it } }
    Regex("\\b(\\d{1,2})\\s*(?:ª|a|ra|da|ta|ma|era)?\\s*(?:lectura|reading)\\b").find(t)
        ?.groupValues?.get(1)?.toIntOrNull()?.let { return it }
    for ((word, n) in ORDINAL_WORDS) {
        if (Regex("\\b${Regex.escape(word)}\\b").containsMatchIn(t)) return n
    }
    return null
}

/**
 * Identifies the section from its heading text, so the UI doesn't depend on USCCB's CSS classes.
 * Accepts Spanish and English synonyms: "First Reading", "Responsorial Psalm", "Gospel Acclamation",
 * "Sequence"/"Secuencia"/"Sequencia", "Lectura II", etc.
 * Order matters: "Aclamación antes del Evangelio" / "Gospel Acclamation" contain gospel/evangelio.
 */
fun classifyReading(type: String): ReadingKind {
    val t = type.normalizedText()
    return when {
        t.contains("aclamaci") || t.contains("acclamation") ||
                t.contains("aleluya") || t.contains("alleluia") -> ReadingKind.ACLAMACION
        t.contains("evangelio") || t.contains("gospel") -> ReadingKind.EVANGELIO
        t.contains("salmo") || t.contains("psalm") -> ReadingKind.SALMO
        t.contains("secuencia") || t.contains("sequencia") ||
                t.contains("sequence") || t.contains("sequenza") -> ReadingKind.SECUENCIA
        readingOrdinal(t) == 1 -> ReadingKind.PRIMERA
        readingOrdinal(t) == 2 -> ReadingKind.SEGUNDA
        t.contains("lectura") || t.contains("reading") -> ReadingKind.LECTURA
        else -> ReadingKind.OTRA
    }
}

/**
 * Fallback when the heading says nothing useful: a psalm repeats "R." response lines, an
 * acclamation usually starts with "Aleluya". Content uses the app's markup (bold **, newlines).
 */
fun classifyByContent(content: String): ReadingKind {
    val lines = content.lines().map { it.trim() }.filter { it.isNotEmpty() }
    if (lines.isEmpty()) return ReadingKind.OTRA

    val responses = lines.count { it.startsWith("R.") || it.startsWith("R/") }
    val first = lines.first().normalizedText().removePrefix("r.").replace("*", "").trim()

    // Check the acclamation before counting "R." lines: it usually has 2 of them too ("R. Aleluya...")
    if ((first.startsWith("aleluya") || first.startsWith("alleluia")) && responses <= 2 && lines.size <= 6) {
        return ReadingKind.ACLAMACION
    }
    if (responses >= 2) return ReadingKind.SALMO

    return ReadingKind.OTRA
}

/** Heading first; if it is inconclusive (generic "Lectura" or unknown), look at the content. */
fun classifySection(section: ReadingSection): ReadingKind {
    val byName = classifyReading(section.type)
    if (byName != ReadingKind.OTRA && byName != ReadingKind.LECTURA) return byName
    val byContent = classifyByContent(section.content)
    if (byContent != ReadingKind.OTRA) return byContent
    return byName
}

private val CANONICAL_ORDER = listOf(
    ReadingKind.PRIMERA, ReadingKind.SALMO, ReadingKind.SEGUNDA,
    ReadingKind.ACLAMACION, ReadingKind.EVANGELIO
)

/**
 * Kinds for a whole page. Sections still classified as a generic "Lectura" (heading without an
 * ordinal) are resolved by their position inside the liturgical order: e.g. "Lectura" before the
 * psalm → PRIMERA; "Lectura" between psalm and acclamation → SEGUNDA.
 */
fun resolveReadingKinds(sections: List<ReadingSection>): List<ReadingKind> {
    val kinds = sections.map { classifySection(it) }.toMutableList()
    for (i in kinds.indices) {
        if (kinds[i] == ReadingKind.LECTURA) kinds[i] = inferKindByOrder(kinds, i)
    }
    return kinds
}

private fun inferKindByOrder(kinds: List<ReadingKind>, index: Int): ReadingKind {
    val previous = kinds.subList(0, index).lastOrNull { it in CANONICAL_ORDER }
    val next = kinds.subList(index + 1, kinds.size).firstOrNull { it in CANONICAL_ORDER }
    val low = if (previous == null) -1 else CANONICAL_ORDER.indexOf(previous)
    val high = if (next == null) CANONICAL_ORDER.size else CANONICAL_ORDER.indexOf(next)
    val candidates = (low + 1 until high).map { CANONICAL_ORDER[it] }
    return candidates.firstOrNull { it !in kinds } ?: candidates.lastOrNull() ?: ReadingKind.LECTURA
}

private val BENIGN_OTHER = listOf(
    "o bien", "bautiz", "misas", "epistola", "epistle", "homilia", "homily",
    "comentario", "monicion", "prefacio"
)

/**
 * Diagnostic notes for sections that stay unrecognised and are not the usual "other" headings
 * of the lectionary ("O bien:", "o", rúbricas, epístola...). Shown as a small notice in the UI.
 */
fun diagnoseSections(sections: List<ReadingSection>): List<String> {
    val kinds = resolveReadingKinds(sections)
    val notes = mutableListOf<String>()
    sections.forEachIndexed { i, section ->
        if (kinds[i] != ReadingKind.OTRA) return@forEachIndexed
        val t = section.type.normalizedText()
        val benign = t.isEmpty() || t == "o" || BENIGN_OTHER.any { t.contains(it) }
        if (!benign) notes.add("No se reconoció el tipo de la sección «${section.type}» (se muestra igual).")
    }
    return notes
}

/** "3" -> "III" (badge for Tercera..Séptima Lectura of the Easter Vigil). */
fun romanOrdinal(n: Int): String = when (n) {
    1 -> "I"; 2 -> "II"; 3 -> "III"; 4 -> "IV"; 5 -> "V"; 6 -> "VI"; 7 -> "VII"
    else -> n.toString()
}
