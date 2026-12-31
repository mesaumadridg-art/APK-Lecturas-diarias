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

/**
 * Identifies the section from its heading text, so the UI doesn't depend on USCCB's CSS classes.
 * Order matters: "Aclamación antes del Evangelio" contains "evangelio" and must be ACCLAMACION.
 */
fun classifyReading(type: String): ReadingKind {
    val t = type.normalizedText()
    return when {
        t.contains("aclamaci") || t.contains("aleluya") -> ReadingKind.ACLAMACION
        t.contains("evangelio") -> ReadingKind.EVANGELIO
        t.contains("salmo") -> ReadingKind.SALMO
        t.contains("secuencia") || t.contains("sequencia") -> ReadingKind.SECUENCIA
        t.contains("primera") -> ReadingKind.PRIMERA
        t.contains("segunda") -> ReadingKind.SEGUNDA
        else -> ReadingKind.OTRA
    }
}
