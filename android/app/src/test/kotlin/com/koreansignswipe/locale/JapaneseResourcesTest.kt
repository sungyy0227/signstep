package com.koreansignswipe.locale

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element

/** LOC-12 groundwork: every English UI string has a Japanese entry with the same arguments, and the locale list matches. */
class JapaneseResourcesTest {
    private val res = File(requireNotNull(System.getProperty("androidProjectRoot")), "app/src/main/res")

    /** name → every `%n$x` argument used by the string (all plural items together). */
    private fun read(file: String): Map<String, Set<String>> {
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File(res, file))
        val entries = mutableMapOf<String, Set<String>>()
        for (tag in listOf("string", "plurals")) {
            val nodes = doc.getElementsByTagName(tag)
            for (i in 0 until nodes.length) {
                val node = nodes.item(i) as Element
                if (node.getAttribute("translatable") == "false") continue
                entries[node.getAttribute("name")] = ARGUMENT.findAll(node.textContent).map { it.value }.toSet()
            }
        }
        return entries
    }

    @Test fun everyStringHasAJapaneseDraftWithTheSameArguments() {
        val english = read("values/strings.xml")
        val japanese = read("values-ja/strings.xml")
        assertTrue(english.size > 200)
        assertEquals("missing in Japanese", emptySet<String>(), english.keys - japanese.keys)
        assertEquals("only in Japanese", emptySet<String>(), japanese.keys - english.keys)
        english.forEach { (name, arguments) -> assertEquals("arguments of $name", arguments, japanese.getValue(name)) }
    }

    @Test fun localeConfigListsTheSupportedLanguages() {
        val config = File(res, "xml/locales_config.xml").readText()
        val listed = Regex("""android:name="([a-zA-Z-]+)"""").findAll(config).map { it.groupValues[1] }.toList()
        assertEquals(com.koreansignswipe.platform.locale.LanguageSelectionPolicy.SUPPORTED, listed)
    }

    @Test fun bothLanguagesFormatZeroOneTwoTenAndLongNames() {
        for (language in listOf("values", "values-ja", "values-b+zh+Hans", "values-b+zh+Hant")) {
            val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File(res, "$language/strings.xml"))
            for (tag in listOf("string", "item")) {
                val nodes = doc.getElementsByTagName(tag)
                for (i in 0 until nodes.length) {
                    val template = nodes.item(i).textContent
                    val arguments = Regex("""%(\d+)\$([ds])""").findAll(template).toList()
                    for (count in listOf(0, 1, 2, 10)) {
                        val args = Array<Any>(arguments.maxOfOrNull { it.groupValues[1].toInt() } ?: 0) { "長い地域名・韓屋のある通り・ソウル" }
                        arguments.forEach { if (it.groupValues[2] == "d") args[it.groupValues[1].toInt() - 1] = count }
                        val formatted = String.format(java.util.Locale.forLanguageTag(when (language) { "values-ja" -> "ja"; "values-b+zh+Hans" -> "zh-CN"; "values-b+zh+Hant" -> "zh-TW"; else -> "en" }), template, *args)
                        assertTrue(formatted.isNotBlank())
                    }
                }
            }
        }
    }

    @Test fun argumentTypeSwapIsDetectedButPositionReorderingIsAllowed() {
        fun signature(text: String) = ARGUMENT.findAll(text).map { it.value }.toSet()
        assertEquals(signature("%1\$s %2\$d"), signature("%2\$d年%1\$s"))
        org.junit.Assert.assertNotEquals(signature("%1\$s %2\$d"), signature("%1\$d %2\$s"))
    }

    private companion object {
        val ARGUMENT = Regex("""%\d\$[ds]""")
    }
}
