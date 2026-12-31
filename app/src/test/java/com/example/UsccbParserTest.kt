package com.example

import com.example.data.model.ReadingKind
import com.example.data.model.ReadingSection
import com.example.data.model.SolemnityCalendar
import com.example.data.model.classifyReading
import com.example.data.model.classifySection
import com.example.data.model.diagnoseSections
import com.example.data.model.readingOrdinal
import com.example.data.model.resolveReadingKinds
import com.example.data.model.romanOrdinal
import com.example.data.network.UsccbScraper
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Regression test for the USCCB layout that serves all readings inside a single
 * .b-verse .innerblock (repeated header.content-header + <p> pairs, no .content-body).
 */
class UsccbParserTest {

    private fun sectionsFromNewLayout(html: String): List<ReadingSection> {
        val doc = Jsoup.parse(html)
        val block = doc.selectFirst(".b-verse .innerblock") ?: error("No .b-verse block")
        val method = UsccbScraper::class.java
            .getDeclaredMethod("extractSectionsFromSingleBlock", Element::class.java)
        method.isAccessible = true
        @Suppress("UNCHECKED_CAST")
        return method.invoke(UsccbScraper, block) as List<ReadingSection>
    }

    private fun resource(name: String): String =
        javaClass.classLoader!!.getResourceAsStream(name)!!
            .bufferedReader(Charsets.UTF_8).use { it.readText() }

    @Test
    fun splitsSingleBlockIntoAllSections() {
        val html = resource("usccb_new_layout.html")

        val sections = sectionsFromNewLayout(html)

        assertEquals(5, sections.size)
        assertEquals(
            listOf(
                "Primera Lectura",
                "Salmo Responsorial",
                "Segunda Lectura",
                "Aclamación antes del Evangelio",
                "Evangelio"
            ),
            sections.map { it.type }
        )
        assertEquals("Números 6, 22-27", sections[0].address)

        val first = sections[0].content
        assertTrue(first.startsWith("En aquel tiempo, el Señor habló a Moisés y le dijo:\n"))
        assertTrue("Debe separar párrafos con línea en blanco", first.contains("\n\n"))
        assertTrue("Debe conservar saltos de línea del salmo", sections[1].content.contains("\n"))
        assertTrue(
            "Debe conservar negritas de la antifona",
            sections[1].content.contains("**Ten piedad de nosotros, Señor, y bendícenos**")
        )
        assertTrue("El evangelio debe tener varias líneas", sections[4].content.lines().size > 3)
    }

    @Test
    fun keepsBareTextReadingWithoutParagraphTags() {
        val sections = sectionsFromNewLayout(resource("usccb_bare_text.html"))

        assertEquals(4, sections.size)
        assertEquals("2 Reyes 24, 8-17", sections[0].address)
        assertTrue(sections[0].content.startsWith("Joaquín tenía dieciocho años"))
        assertTrue("Debe conservar los saltos <br>", sections[0].content.contains("\n"))
    }

    @Test
    fun classifiesSectionNamesRegardlessOfAccentsOrCase() {
        assertEquals(ReadingKind.PRIMERA, classifyReading("Primera lectura"))
        assertEquals(ReadingKind.PRIMERA, classifyReading("PRIMERA LECTURA"))
        assertEquals(ReadingKind.SALMO, classifyReading("Salmo Responsorial"))
        assertEquals(ReadingKind.SEGUNDA, classifyReading("Segunda Lectura"))
        assertEquals(ReadingKind.ACLAMACION, classifyReading("Aclamación antes del Evangelio"))
        assertEquals(ReadingKind.EVANGELIO, classifyReading("Evangelio"))
        assertEquals(ReadingKind.SECUENCIA, classifyReading("Sequencia"))
        assertEquals(ReadingKind.SECUENCIA, classifyReading("Secuencia"))
        assertEquals(ReadingKind.OTRA, classifyReading("O bien:"))
    }

    @Test
    fun classifiesEnglishAndNumberedHeadings() {
        assertEquals(ReadingKind.PRIMERA, classifyReading("First Reading"))
        assertEquals(ReadingKind.SEGUNDA, classifyReading("Second Reading"))
        assertEquals(ReadingKind.SALMO, classifyReading("Responsorial Psalm"))
        assertEquals(ReadingKind.ACLAMACION, classifyReading("Gospel Acclamation"))
        assertEquals(ReadingKind.EVANGELIO, classifyReading("Gospel"))
        assertEquals(ReadingKind.SECUENCIA, classifyReading("Sequence"))
        assertEquals(ReadingKind.PRIMERA, classifyReading("Lectura 1"))
        assertEquals(ReadingKind.SEGUNDA, classifyReading("Lectura II"))
        assertEquals(3, readingOrdinal("Tercera Lectura"))
        assertEquals(3, readingOrdinal("Reading 3"))
        assertEquals("III", romanOrdinal(3))
    }

    @Test
    fun classifiesByContentWhenHeadingIsUnhelpful() {
        val psalm = ReadingSection(
            "Lectura", "",
            "R. (1) **El Señor es mi pastor.**\nMe guía por senderos seguros.\nR. **El Señor es mi pastor.**"
        )
        assertEquals(ReadingKind.SALMO, classifySection(psalm))

        val acc = ReadingSection("Canto", "", "R. **Aleluya, aleluya.**\nVen, Señor Jesús.\nR. **Aleluya.**")
        assertEquals(ReadingKind.ACLAMACION, classifySection(acc))
    }

    @Test
    fun infersFirstOrSecondFromPositionForGenericLectura() {
        val sections = listOf(
            ReadingSection("Lectura", "", "texto uno"),
            ReadingSection("Salmo Responsorial", "Salmo 1", "R. uno\nR. dos"),
            ReadingSection("Lectura", "", "texto dos"),
            ReadingSection("Aclamación antes del Evangelio", "", "R. **Aleluya, aleluya.**\nVen"),
            ReadingSection("Evangelio", "", "texto")
        )
        assertEquals(
            listOf(
                ReadingKind.PRIMERA, ReadingKind.SALMO, ReadingKind.SEGUNDA,
                ReadingKind.ACLAMACION, ReadingKind.EVANGELIO
            ),
            resolveReadingKinds(sections)
        )
    }

    @Test
    fun reportsUnknownSectionTypesButNotKnownOthers() {
        val notes = diagnoseSections(
            listOf(
                ReadingSection("Primera lectura", "", "texto"),
                ReadingSection("Proclamación", "", "texto raro"),
                ReadingSection("O bien:", "", "otra lectura")
            )
        )
        assertEquals(1, notes.size)
        assertTrue(notes[0].contains("Proclamación"))
    }

    @Test
    fun computesEasterAndSolemnities() {
        fun sdf(c: java.util.Calendar) =
            java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(c.time)

        assertEquals("2026-04-05", sdf(SolemnityCalendar.easterSunday(2026)))
        assertEquals("2027-03-28", sdf(SolemnityCalendar.easterSunday(2027)))
        assertEquals("2028-04-16", sdf(SolemnityCalendar.easterSunday(2028)))

        val list = SolemnityCalendar.forYear(2026)
        val byKey = list.associateBy { it.key }
        assertEquals("2026-04-05", sdf(byKey.getValue("pascua").date))
        assertEquals("2026-05-14", sdf(byKey.getValue("ascension").date))
        assertEquals("Ascension", byKey.getValue("ascension").optionId)
        assertEquals("2026-06-07", sdf(byKey.getValue("corpus").date))
        assertEquals("2026-12-25", sdf(byKey.getValue("navidad").date))
        assertEquals("2026-02-03", sdf(byKey.getValue("suyapa").date))
        assertEquals(true, byKey.getValue("pascua").precept)
        assertEquals(false, byKey.getValue("suyapa").precept)
        assertEquals(list.map { it.date.timeInMillis }.sorted(), list.map { it.date.timeInMillis }) // ordenada por fecha
    }

    @Test
    fun fallbackByHeadingsWorksIfMarkupChanges() {
        val doc = Jsoup.parse(resource("usccb_new_layout.html"))
        val method = UsccbScraper::class.java
            .getDeclaredMethod("extractSectionsByHeadings", org.jsoup.nodes.Document::class.java)
        method.isAccessible = true
        @Suppress("UNCHECKED_CAST")
        val sections = method.invoke(UsccbScraper, doc) as List<ReadingSection>

        assertEquals(5, sections.size)
        assertEquals("Primera Lectura", sections[0].type)
        assertEquals("Números 6, 22-27", sections[0].address)
        assertTrue(sections[0].content.startsWith("En aquel tiempo"))
        assertEquals("Evangelio", sections[4].type)
    }
}
