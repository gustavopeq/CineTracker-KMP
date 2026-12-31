package common.util

import features.settings.domain.SettingsInteractor
import io.mockk.mockk
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Test
import org.w3c.dom.Element

/** Guards that every supported language has a complete and well-formed set of texts. */
class LocaleResourcesTest {

    private val resourcesDir = File("src/commonMain/composeResources")
    private val base = readTexts(File(resourcesDir, "values"))
    private val locales = resourcesDir.listFiles()
        .orEmpty()
        .filter { it.name.startsWith("values-") }
        .associate { it.name.removePrefix("values-") to readTexts(it) }

    @Test
    fun `every locale has exactly the same texts as the English file`() {
        locales.forEach { (locale, texts) ->
            assertEquals(base.keys.map { it.name }.toSet(), texts.keys.map { it.name }.toSet(), locale)
        }
    }

    @Test
    fun `every translation keeps the placeholders of the English text`() {
        val baseByName = base.entries.groupBy({ it.key.name }, { it.value })
        locales.forEach { (locale, texts) ->
            texts.forEach { (key, value) ->
                val expected = placeholders(baseByName.getValue(key.name).first())
                assertEquals(expected, placeholders(value), "$locale ${key.name}")
            }
        }
    }

    @Test
    fun `no translation is blank or has an escaped apostrophe`() {
        locales.forEach { (locale, texts) ->
            texts.forEach { (key, value) ->
                assertTrue(value.isNotBlank(), "$locale ${key.name}")
                assertFalse(value.contains("\\'"), "$locale ${key.name}")
            }
        }
    }

    @Test
    fun `plurals have every form the language needs`() {
        val formsByLanguage = mapOf(
            "es" to setOf("one", "many", "other"),
            "pt" to setOf("one", "many", "other"),
            "fr" to setOf("one", "many", "other"),
            "it" to setOf("one", "many", "other"),
            "de" to setOf("one", "other"),
            "ru" to setOf("one", "few", "many", "other"),
            "ja" to setOf("other"),
            "ko" to setOf("other"),
            "zh" to setOf("other")
        )
        locales.forEach { (locale, texts) ->
            val expected = formsByLanguage.getValue(locale.substringBefore("-"))
            texts.keys.filter { it.quantity != null }.groupBy { it.name }.forEach { (name, forms) ->
                assertEquals(expected, forms.mapNotNull { it.quantity }.toSet(), "$locale $name")
            }
        }
    }

    @Test
    fun `picker languages match the text files and the Android language list`() {
        val tags = SettingsInteractor(mockk(), mockk(), mockk()).getSupportedLanguages().map { it.tag }
        val textLanguages = locales.keys.map { it.substringBefore("-") }.toSet() + "en"
        val androidTags = parse(File("src/androidMain/res/xml/locales_config.xml"))
            .elements("locale")
            .map { it.getAttribute("android:name") }

        assertEquals(textLanguages, tags.map { it.substringBefore("-") }.toSet())
        assertEquals(tags.toSet(), androidTags.toSet())
    }

    private data class TextKey(val name: String, val quantity: String? = null)

    private fun placeholders(text: String): List<String> =
        Regex("%\\d+\\$[ds]").findAll(text).map { it.value }.sorted().toList()

    private fun readTexts(directory: File): Map<TextKey, String> {
        val root = parse(File(directory, "strings.xml"))
        val strings = root.elements("string")
            .filter { it.getAttribute("translatable") != "false" }
            .associate { TextKey(it.getAttribute("name")) to it.textContent }
        val plurals = root.elements("plurals").flatMap { plural ->
            plural.elements("item").map {
                TextKey(plural.getAttribute("name"), it.getAttribute("quantity")) to it.textContent
            }
        }
        return strings + plurals
    }

    private fun parse(file: File): Element =
        DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file).documentElement

    private fun Element.elements(tag: String): List<Element> =
        getElementsByTagName(tag).let { nodes -> (0 until nodes.length).map { nodes.item(it) as Element } }
}
