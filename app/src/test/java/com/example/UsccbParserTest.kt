package com.example

import com.example.data.model.ReadingSection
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
}
