package com.moonswell.app

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element

class LocaleParityTest {
    private fun resDir(): File {
        val candidates = listOf("src/main/res", "app/src/main/res")
        return candidates.map { File(it) }.first { it.isDirectory }
    }

    private fun keys(dir: String, tag: String = "string"): Set<String> {
        val f = File(resDir(), "$dir/strings.xml")
        assertTrue("$f missing", f.isFile)
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(f)
        val nodes = doc.getElementsByTagName(tag)
        return (0 until nodes.length).map { nodes.item(it).attributes.getNamedItem("name").nodeValue }.toSet()
    }

    @Test
    fun englishPdfCountsUseSingularAndPluralBeforeAndAfterSending() {
        val document = DocumentBuilderFactory.newInstance().newDocumentBuilder()
            .parse(File(resDir(), "values/strings.xml"))
        val groups = document.getElementsByTagName("plurals")
        val expected = mapOf(
            "chat_pages_count" to listOf("24 KB · 1 page", "24 KB · 2 pages"),
            "chat_parsed_pages" to listOf("1 page parsed", "2 pages parsed"),
        )
        for ((name, labels) in expected) {
            val group = (0 until groups.length).map { groups.item(it) as Element }
                .single { it.getAttribute("name") == name }
            val items = group.getElementsByTagName("item")
            val forms = (0 until items.length).map { items.item(it) as Element }
                .associate { it.getAttribute("quantity") to it.textContent }
            for ((index, quantity) in listOf("one", "other").withIndex()) {
                val count = index + 1
                val args = if (name == "chat_pages_count") arrayOf<Any>("24 KB", count) else arrayOf<Any>(count)
                assertEquals(labels[index], String.format(java.util.Locale.ENGLISH, forms.getValue(quantity), *args))
            }
        }
    }

    @Test
    fun releaseTranslationsAndArgumentsAreComplete() {
        val formats = Regex("""%[0-9]+\x24[-+.0-9]*[dsf]""")
        fun read(dir: String): Map<String, List<String>> = buildMap {
            for (file in listOf("strings.xml", "v102.xml", "v103.xml")) {
                val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder()
                    .parse(File(resDir(), "$dir/$file"))
                val nodes = doc.getElementsByTagName("string")
                for (n in 0 until nodes.length) {
                    val tag = nodes.item(n) as Element
                    val value = tag.textContent
                    val key = tag.getAttribute("name")
                    assertTrue("Duplicate $dir/$key", key !in this)
                    if (file != "strings.xml") assertTrue("Empty $dir/$key", value.isNotBlank())
                    put(key, formats.findAll(value).map { it.value }.toList().sorted())
                }
            }
        }
        val base = read("values")
        for (dir in listOf("values-zh-rCN", "values-ja", "values-ko")) {
            val translated = read(dir)
            assertEquals("Missing in $dir", emptySet<String>(), base.keys - translated.keys)
            assertEquals("Extras in $dir", emptySet<String>(), translated.keys - base.keys)
            base.forEach { (key, format) -> assertEquals("$dir/$key", format, translated.getValue(key)) }
        }
    }

    @Test
    fun quantityFormsKeepTheSameArgumentsInAllLanguages() {
        val format = Regex("""%[0-9]+\x24[-+.0-9]*[dsf]""")
        fun forms(dir: String) = buildMap {
            for (file in listOf("strings.xml", "v102.xml", "v103.xml")) {
                val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder()
                    .parse(File(resDir(), "$dir/$file"))
                val groups = doc.getElementsByTagName("plurals")
                for (n in 0 until groups.length) {
                    val group = groups.item(n) as Element
                    val key = group.getAttribute("name")
                    val items = group.getElementsByTagName("item")
                    val variants = (0 until items.length).map { items.item(it) as Element }
                        .associate { it.getAttribute("quantity") to it.textContent }
                    assertTrue("$dir/$key missing other", "other" in variants)
                    if (dir == "values") assertTrue("$key missing singular", "one" in variants)
                    val args = variants.values.map { label ->
                        assertTrue("$dir/$key empty", label.isNotBlank())
                        format.findAll(label).map { it.value }.toList().sorted()
                    }.distinct().single()
                    assertTrue("Duplicate $dir/$key", key !in this)
                    put(key, args)
                }
            }
        }
        val english = forms("values")
        for (dir in listOf("values-zh-rCN", "values-ja", "values-ko")) {
            assertEquals("Quantity placeholders in $dir", english, forms(dir))
        }
    }

    @Test
    fun allLocalesShareIdenticalKeys() {
        val base = keys("values")
        assertTrue("expected >= 600 keys, was ${base.size}", base.size >= 600)
        for (dir in listOf("values-zh-rCN", "values-ja", "values-ko")) {
            assertEquals("plural resources in $dir", keys("values", "plurals"), keys(dir, "plurals"))
            val other = keys(dir)
            assertEquals("$dir missing keys: ${base - other}", emptySet<String>(), base - other)
            assertEquals("$dir extra keys: ${other - base}", emptySet<String>(), other - base)
        }
    }
}
