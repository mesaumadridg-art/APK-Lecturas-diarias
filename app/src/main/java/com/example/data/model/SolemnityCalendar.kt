package com.example.data.model

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/**
 * A holy day / solemnity with its date already computed for one year.
 * [optionId] is set when USCCB offers several celebrations that day and this one is an option
 * (e.g. Ascension is a "-Ascension" option of 051426).
 */
data class Solemnity(
    val key: String,
    val name: String,
    val date: Calendar,
    val precept: Boolean = false,
    val optionId: String? = null
) {
    /** MMddyy, the date code used by USCCB and the Room cache. */
    val dateCode: String
        get() = SimpleDateFormat("MMddyy", Locale.US).format(date.time)
}

/**
 * Liturgical calendar used by the "Solemnidades" screen:
 * Honduras' holy days of obligation (Conferencia Episcopal de Honduras) plus the main solemnities.
 * Movable dates are derived from Easter (anonymous Gregorian computus, Meeus/Jones/Butcher).
 */
object SolemnityCalendar {

    fun forYear(year: Int): List<Solemnity> {
        val easter = easterSunday(year)

        fun after(days: Int): Calendar = (easter.clone() as Calendar).apply {
            add(Calendar.DAY_OF_MONTH, days)
        }

        fun fixed(month: Int, day: Int): Calendar = Calendar.getInstance().apply {
            clear()
            set(year, month, day, 12, 0, 0)
        }

        val list = listOf(
            // Movable (Easter-based) — USCCB dates: Ascension Thursday with the "Ascension"
            // option of 051426, Corpus Christi on Sunday (Easter + 63).
            Solemnity("ceniza", "Miércoles de Ceniza", after(-46)),
            Solemnity("ramos", "Domingo de Ramos", after(-7)),
            Solemnity("jueves_santo", "Jueves Santo", after(-3), precept = true),
            Solemnity("viernes_santo", "Viernes Santo", after(-2), precept = true),
            Solemnity("sabado_santo", "Sábado Santo", after(-1)),
            Solemnity("pascua", "Domingo de Pascua de la Resurrección", after(0), precept = true),
            Solemnity("ascension", "Ascensión del Señor", after(39), precept = true, optionId = "Ascension"),
            Solemnity("pentecostes", "Pentecostés", after(49)),
            Solemnity("trinidad", "Santísima Trinidad", after(56)),
            Solemnity("corpus", "Corpus Christi", after(63), precept = true),
            Solemnity("sagrado_corazon", "Sagrado Corazón de Jesús", after(68)),

            // Fixed dates
            Solemnity("madre_de_dios", "Santa María, Madre de Dios", fixed(Calendar.JANUARY, 1), precept = true),
            Solemnity("epifania", "Epifanía del Señor", fixed(Calendar.JANUARY, 6), precept = true),
            Solemnity("suyapa", "Nuestra Señora de Suyapa, Patrona de Honduras", fixed(Calendar.FEBRUARY, 3)),
            Solemnity("san_jose", "San José", fixed(Calendar.MARCH, 19), precept = true),
            Solemnity("pedro_pablo", "Santos Pedro y Pablo", fixed(Calendar.JUNE, 29), precept = true),
            Solemnity("asuncion", "Asunción de la Virgen María", fixed(Calendar.AUGUST, 15), precept = true),
            Solemnity("todos_santos", "Todos los Santos", fixed(Calendar.NOVEMBER, 1), precept = true),
            Solemnity("inmaculada", "Inmaculada Concepción", fixed(Calendar.DECEMBER, 8), precept = true),
            Solemnity("navidad", "Natividad del Señor", fixed(Calendar.DECEMBER, 25), precept = true)
        )
        return list.sortedBy { it.date.timeInMillis }
    }

    /** Anonymous Gregorian algorithm; returns Easter Sunday of [year] at noon. */
    fun easterSunday(year: Int): Calendar {
        val a = year % 19
        val b = year / 100
        val c = year % 100
        val d = b / 4
        val e = b % 4
        val f = (b + 8) / 25
        val g = (b - f + 1) / 3
        val h = (19 * a + b - d - g + 15) % 30
        val i = c / 4
        val k = c % 4
        val l = (32 + 2 * e + 2 * i - h - k) % 7
        val m = (a + 11 * h + 22 * l) / 451
        val month = (h + l - 7 * m + 114) / 31 // 3 = March, 4 = April
        val day = ((h + l - 7 * m + 114) % 31) + 1
        return Calendar.getInstance().apply {
            clear()
            set(year, month - 1, day, 12, 0, 0)
        }
    }
}
