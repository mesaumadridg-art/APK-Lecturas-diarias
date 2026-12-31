package com.example.data.model

import java.text.Normalizer
import java.util.Locale

/**
 * What a section actually is, regardless of the exact wording used by USCCB
 * ("Primera lectura", "Segunda Lectura", "SALMO RESPONSORIAL", "Secuencia"...).
 */
enum class ReadingKind { PRIMERA, SALMO, SEGUNDA, ACLAMACION, EVANGELIO, SECUENCIA, OTRA }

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
        else -> ReadingKind.OTRA
    }
}

/** "3" -> "III" (badge for Tercera..Séptima Lectura of the Easter Vigil). */
fun romanOrdinal(n: Int): String = when (n) {
    1 -> "I"; 2 -> "II"; 3 -> "III"; 4 -> "IV"; 5 -> "V"; 6 -> "VI"; 7 -> "VII"
    else -> n.toString()
}
