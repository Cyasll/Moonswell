package com.antigravity.companion

import com.antigravity.companion.ui.components.CalloutType
import com.antigravity.companion.ui.components.MarkdownBlock
import com.antigravity.companion.ui.components.MarkdownParser
import com.antigravity.companion.ui.components.TableColumnAlign
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownParserTest {

    @Test
    fun parsesCalloutStickersAcrossAllFiveGfmTypes() {
        val md = """
            > [!TIP]
            > 记得开启通知权限以体验后台审批按钮。

            > [!IMPORTANT] 关键配置
            > 所有内置工具均通过 Moonswell Core MCP 统一登记。

            > [!WARNING]
            > 预算超限将自动熔断。
        """.trimIndent()

        val blocks = MarkdownParser.parse(md)
        assertEquals(3, blocks.size)

        val tip = blocks[0] as MarkdownBlock.Callout
        assertEquals(CalloutType.TIP, tip.type)
        assertTrue(tip.body.contains("后台审批按钮"))

        val imp = blocks[1] as MarkdownBlock.Callout
        assertEquals(CalloutType.IMPORTANT, imp.type)
        assertTrue(imp.body.contains("关键配置"))
        assertTrue(imp.body.contains("Moonswell Core MCP"))

        val warn = blocks[2] as MarkdownBlock.Callout
        assertEquals(CalloutType.WARNING, warn.type)
    }

    @Test
    fun parsesHeadingsTablesChecklistsCodeBlocksAndRules() {
        val md = """
            # Moonswell 特性

            | 模块 | 状态 |
            | --- | --- |
            | Markdown | 已支持 |
            | 后台运行 | 已支持 |

            - [x] 原生渲染
            - [ ] 语音输入

            ---

            ```kotlin
            fun greet() = "Moonswell"
            ```
        """.trimIndent()

        val blocks = MarkdownParser.parse(md)
        assertTrue(blocks[0] is MarkdownBlock.Heading)
        val table = blocks[1] as MarkdownBlock.Table
        assertEquals(listOf("模块", "状态"), table.headers)
        assertEquals(2, table.rows.size)

        val list = blocks[2] as MarkdownBlock.ListBlock
        assertEquals(2, list.items.size)
        assertEquals(true, list.items[0].checked)
        assertEquals(false, list.items[1].checked)

        assertTrue(blocks[3] is MarkdownBlock.HorizontalRule)
        val code = blocks[4] as MarkdownBlock.CodeBlock
        assertEquals("kotlin", code.language)
        assertTrue(code.code.contains("fun greet()"))
    }

    @Test
    fun handlesInProgressStreamingUnclosedCodeFenceGracefully() {
        val partial = "正在生成代码：\n\n```python\ndef hello():\n    print(123)"
        val blocks = MarkdownParser.parse(partial)
        assertEquals(2, blocks.size)
        val code = blocks[1] as MarkdownBlock.CodeBlock
        assertEquals("python", code.language)
        assertTrue(code.code.contains("print(123)"))
    }

    @Test
    fun parsesGfmTableAlignmentsEscapedPipesAndHtmlLineBreaks() {
        val md = """
            | Provider | Model | Pricing |
            | :--- | :---: | ---: |
            | OpenAI | gpt-5<br>xhigh | ${'$'}1.25 \| ${'$'}10.00 |
            | Google | gemini-3<br/>pro | ${'$'}2.00 |
        """.trimIndent()

        val blocks = MarkdownParser.parse(md)
        assertEquals(1, blocks.size)
        val table = blocks.first() as MarkdownBlock.Table
        assertEquals(listOf("Provider", "Model", "Pricing"), table.headers)
        assertEquals(
            listOf(TableColumnAlign.START, TableColumnAlign.CENTER, TableColumnAlign.END),
            table.alignments,
        )
        assertEquals(2, table.rows.size)
        assertEquals("gpt-5\nxhigh", table.rows[0][1])
        assertEquals("${'$'}1.25 | ${'$'}10.00", table.rows[0][2])
        assertEquals("gemini-3\npro", table.rows[1][1])
    }
}
