package org.commcare.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import org.w3c.dom.NodeList
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Checks that every translated string takes the same format arguments as its English original.
 */
class TranslationPlaceholderTest {
    private val resDir = File("res")

    @Test
    fun `every translation has the same placeholders as the English`() {
        assertTrue("No resources found in ${resDir.absolutePath}", resDir.isDirectory)
        val englishStrings = readStrings(File(resDir, "values"))
        val translationDirs = resDir.listFiles { dir -> dir.name.matches(LANGUAGE_DIR) }!!.sorted()
        assertTrue("No translations found in ${resDir.absolutePath}", translationDirs.isNotEmpty())

        val mismatches =
            translationDirs.flatMap { dir ->
                readStrings(dir).mapNotNull { (key, translation) ->
                    val english = englishStrings[key] ?: englishStrings[key.copy(item = "other")]
                    english
                        ?.takeIf { findPlaceholders(it) != findPlaceholders(translation) }
                        ?.let { "${dir.name} $key: expected ${findPlaceholders(it)} in \"$translation\"" }
                }
            }

        assertEquals("", mismatches.joinToString("\n"))
    }

    @Test
    fun `damaged placeholders are not read as valid ones`() {
        val expected = findPlaceholders("File %1\$s")
        listOf("File", "File %.", "File %1", "File % 1\$ሰ", "File %1ስ", "File %1\$d", "File %1\$s %").forEach {
            assertTrue(it, findPlaceholders(it) != expected)
        }
    }

    @Test
    fun `placeholders match whatever their order and numbering style`() {
        assertEquals(findPlaceholders("%1\$s of %2\$d"), findPlaceholders("%2\$d / %1\$s"))
        assertEquals(findPlaceholders("%s of %d"), findPlaceholders("%1\$s of %2\$d"))
        assertEquals(findPlaceholders("%d%%"), findPlaceholders("%% %d"))
    }

    private fun readStrings(valuesDir: File): Map<StringKey, String> =
        valuesDir
            .listFiles { file -> file.extension == "xml" }!!
            .flatMap { file ->
                val root =
                    DocumentBuilderFactory
                        .newInstance()
                        .newDocumentBuilder()
                        .parse(file)
                        .documentElement
                root.childNodes.elements().flatMap(::readResource)
            }.toMap()

    private fun readResource(resource: Element): List<Pair<StringKey, String>> {
        val name = resource.getAttribute("name")
        return when (resource.tagName) {
            "string" -> {
                listOf(StringKey(name) to resource.textContent)
            }

            "plurals", "string-array" -> {
                resource.childNodes.elements().mapIndexed { index, item ->
                    StringKey(name, item.getAttribute("quantity").ifEmpty { "$index" }) to item.textContent
                }
            }

            else -> {
                emptyList()
            }
        }
    }

    private fun NodeList.elements(): List<Element> = (0 until length).map(::item).filterIsInstance<Element>()

    private fun findPlaceholders(text: String): Set<String> {
        val unescaped = text.replace("%%", "")
        var nextPosition = 1
        val placeholders =
            PLACEHOLDER
                .findAll(unescaped)
                .map { match ->
                    val (position, conversion) = match.destructured
                    "%${position.ifEmpty { "${nextPosition++}" }}\$$conversion"
                }.toSet()
        val isFormatted = placeholders.isNotEmpty()
        val hasStrayPercent = PLACEHOLDER.replace(unescaped, "").contains('%')
        return if (isFormatted && hasStrayPercent) placeholders + "stray %" else placeholders
    }

    private data class StringKey(
        val name: String,
        val item: String? = null,
    ) {
        override fun toString() = if (item == null) name else "$name[$item]"
    }

    private companion object {
        val LANGUAGE_DIR = Regex("values-[a-z]{2,3}(-r[A-Z]{2})?")
        val PLACEHOLDER = Regex("""%(?:(\d+)\$)?[-#+0,(]*\d*(?:\.\d+)?([a-zA-Z])""")
    }
}
