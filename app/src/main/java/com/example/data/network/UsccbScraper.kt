package com.example.data.network

import com.example.data.model.ReadingSection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import java.io.IOException
import java.security.MessageDigest

object UsccbScraper {
    @Volatile
    private var cachedCookie: String? = null
    @Volatile
    private var cookieExpiry: Long = 0L

    private const val USER_AGENT = "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/125.0.0.0 Mobile Safari/537.36"

    suspend fun fetchReadings(dateCode: String): Triple<String, String, List<ReadingSection>> {
        return withContext(Dispatchers.IO) {
            val url = "https://bible.usccb.org/es/bible/lecturas/$dateCode.cfm"
            try {
                var doc = fetchDocumentWithChallengeBypass(url)
                
                // If it's a solemnity/feast day landing page without .b-verse (e.g. Christmas, Easter Vigil)
                val verseCheck = doc.select(".b-verse .innerblock")
                if (verseCheck.isEmpty()) {
                    val subLinks = doc.select("a[href]")
                    val dayLink = subLinks.firstOrNull { 
                        val href = it.attr("href")
                        href.contains("$dateCode-Day", ignoreCase = true) || href.contains("$dateCode-Mass", ignoreCase = true)
                    } ?: subLinks.firstOrNull {
                        // USCCB now serves option links without the .cfm suffix
                        // (e.g. "081526-Day", "051726-Sunday").
                        val href = it.attr("href")
                        href.contains("$dateCode-", ignoreCase = true)
                    }
                    
                    if (dayLink != null) {
                        val subUrl = dayLink.absUrl("href").ifBlank {
                            val href = dayLink.attr("href")
                            if (href.startsWith("http")) href else "https://bible.usccb.org$href"
                        }
                        doc = fetchDocumentWithChallengeBypass(subUrl)
                    }
                }

                var mainTitle = "Lecturas del Día"
                var lectionary = ""
                val sections = mutableListOf<ReadingSection>()

                // 1. Extract Title and Lectionary from the .b-lectionary container
                val lectionaryBlock = doc.selectFirst(".b-lectionary .innerblock")
                if (lectionaryBlock != null) {
                    mainTitle = lectionaryBlock.select("h2").firstOrNull()?.text()?.trim() ?: "Lecturas del Día"
                    lectionary = lectionaryBlock.select("p").firstOrNull {
                        it.text().contains("Lectionary", ignoreCase = true) || it.text().contains("Leccionario", ignoreCase = true)
                    }?.text()?.trim() ?: ""
                }

                // 2. Extract reading sections from .b-verse containers.
                // USCCB serves two layouts:
                //  - Legacy: one .b-verse .innerblock per reading, body inside .content-body
                //  - Current (since Dec 2026): ONE .b-verse .innerblock holding repeated
                //    <header class="content-header"> + <p> pairs, with no .content-body
                val verseBlocks = doc.select(".b-verse .innerblock")
                for (block in verseBlocks) {
                    val contentBodyElement = block.selectFirst(".content-body")
                    if (contentBodyElement != null) {
                        val h3Name = block.select("h3.name, .name").firstOrNull()?.text()?.trim()
                        if (!h3Name.isNullOrBlank()) {
                            val address = block.select(".address").firstOrNull()?.text()?.trim() ?: ""
                            sections.add(
                                ReadingSection(
                                    type = h3Name,
                                    address = address,
                                    content = formatContentElement(contentBodyElement)
                                )
                            )
                        }
                    } else {
                        sections.addAll(extractSectionsFromSingleBlock(block))
                    }
                }

                if (sections.isEmpty()) {
                    throw IOException("No se pudieron encontrar las secciones de lectura para la fecha solicitada.")
                }

                Triple(mainTitle, lectionary, sections)
            } catch (e: Exception) {
                e.printStackTrace()
                throw e
            }
        }
    }

    /**
     * Parses the current USCCB layout: a single .b-verse .innerblock holding several
     * <header class="content-header"> elements, each followed by its reading <p> blocks.
     */
    private fun extractSectionsFromSingleBlock(block: Element): List<ReadingSection> {
        val result = mutableListOf<ReadingSection>()
        var currentType: String? = null
        var currentAddress = ""
        var collector: Element? = null

        fun flush() {
            val type = currentType
            if (!type.isNullOrBlank()) {
                result.add(
                    ReadingSection(
                        type = type,
                        address = currentAddress,
                        content = collector?.let { formatContentElement(it) } ?: ""
                    )
                )
            }
        }

        for (node in block.childNodes()) {
            if (node is Element && node.hasClass("content-header")) {
                flush()
                currentType = node.select("h3.name, .name").firstOrNull()?.text()?.trim()
                currentAddress = node.select(".address").firstOrNull()?.text()?.trim() ?: ""
                collector = Element("div")
            } else {
                collector?.appendChild(node.clone())
            }
        }
        flush()
        return result
    }

    /**
     * Converts a reading's HTML into the app's lightweight markup:
     * **bold** for <strong>/<b>, newlines for <br>, blank lines between <p>.
     */
    private fun formatContentElement(element: Element): String {
        for (strong in element.select("strong, b")) {
            strong.prepend("**")
            strong.append("**")
        }
        for (br in element.select("br")) {
            br.after("___BR___")
        }
        for (p in element.select("p")) {
            p.prepend("___P___")
        }

        return element.text()
            .replace(Regex("\\s+"), " ")
            .replace("___BR___ ", "\n")
            .replace("___BR___", "\n")
            .replace("___P___ ", "\n\n")
            .replace("___P___", "\n\n")
            .replace("\n ", "\n")
            .replace(" \n", "\n")
            .trim()
    }

    private suspend fun fetchDocumentWithChallengeBypass(url: String): Document {
        for (attempt in 0 until 4) {
            val currentCookie = if (System.currentTimeMillis() < cookieExpiry) cachedCookie else null
            val conn = Jsoup.connect(url)
                .userAgent(USER_AGENT)
                .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,image/avif,image/webp,image/apng,*/*;q=0.8")
                .header("Accept-Language", "es-ES,es;q=0.9,en;q=0.8")
                .header("Sec-Ch-Ua", "\"Google Chrome\";v=\"125\", \"Chromium\";v=\"125\", \"Not.A/Brand\";v=\"24\"")
                .header("Sec-Ch-Ua-Mobile", "?1")
                .header("Sec-Ch-Ua-Platform", "\"Android\"")
                .header("Sec-Fetch-Dest", "document")
                .header("Sec-Fetch-Mode", "navigate")
                .header("Sec-Fetch-Site", "none")
                .header("Sec-Fetch-User", "?1")
                .header("Upgrade-Insecure-Requests", "1")
                .timeout(20000)
                .followRedirects(true)
                .ignoreHttpErrors(true)

            if (currentCookie != null) {
                conn.header("Cookie", currentCookie)
            }

            val response = conn.execute()
            val body = response.body()

            // If it's a real content page (not a Fastly bot challenge)
            if (response.statusCode() == 200 && !body.contains("X_Obolus_Proof") && !body.contains("Checking connection")) {
                if (currentCookie != null) {
                    cachedCookie = currentCookie
                }
                return response.parse()
            }

            // Challenge detected (either 403 status or 200 containing challenge script)
            if (body.contains("X_Obolus_Proof") || body.contains("Checking connection")) {
                val solvedProof = solveObolusChallenge(body)
                if (solvedProof != null) {
                    cachedCookie = "X_Obolus_Proof=$solvedProof"
                    cookieExpiry = System.currentTimeMillis() + (25 * 60 * 1000L) // 25 minutes
                    delay(200) // Brief delay matching browser PoW completion
                    continue
                }
            } else if (response.statusCode() == 404) {
                throw IOException("Página no encontrada (404) para esta fecha en USCCB.")
            } else if (response.statusCode() != 200) {
                throw IOException("Error del servidor USCCB: HTTP ${response.statusCode()}")
            }
        }
        throw IOException("No se pudo completar la verificación de seguridad con el servidor de la USCCB tras varios intentos.")
    }

    private fun solveObolusChallenge(html: String): String? {
        return try {
            val nonce = """nonce:\s*'([^']+)'""".toRegex().find(html)?.groupValues?.get(1) ?: return null
            val token = """challengeToken:\s*'([^']+)'""".toRegex().find(html)?.groupValues?.get(1) ?: return null
            val timestamp = """challengeTimestamp:\s*'([^']+)'""".toRegex().find(html)?.groupValues?.get(1) ?: return null

            val md = MessageDigest.getInstance("SHA-256")
            val prefix = "$nonce:mine:"
            var nonceVal = 0L

            // Mine until we have at least 16 leading zero bits (hash starts with 0000)
            while (true) {
                val input = (prefix + nonceVal).toByteArray(Charsets.UTF_8)
                val hash = md.digest(input)
                
                var leadingBits = 0
                for (b in hash) {
                    val ub = b.toInt() and 0xFF
                    if (ub == 0) {
                        leadingBits += 8
                    } else {
                        leadingBits += Integer.numberOfLeadingZeros(ub) - 24
                        break
                    }
                }
                if (leadingBits >= 16) {
                    break
                }
                nonceVal++
                if (nonceVal > 2_000_000L) {
                    break
                }
            }

            "$timestamp:$nonce:$token:500:$nonceVal"
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }
}
