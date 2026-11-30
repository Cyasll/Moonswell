package com.antigravity.companion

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
