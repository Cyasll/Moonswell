package com.antigravity.companion

import com.antigravity.companion.ui.components.LatexMathParser
import com.antigravity.companion.ui.components.MarkdownBlock
import com.antigravity.companion.ui.components.MarkdownParser
import com.antigravity.companion.ui.components.MathNode
import com.antigravity.companion.ui.components.buildInlineMarkdown
import com.antigravity.companion.ui.theme.ProviderThemes
import com.antigravity.companion.data.ThemePreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MathParserTest {

    @Test
    fun parsesFourierTransformAndSummationFractionsIntoStructuredAst() {
        val fourier = LatexMathParser.parse("""f(x) = \int_{-\infty}^{\infty} \hat{f}(\xi)\,e^{2\pi i \xi x}\,d\xi""")
        assertTrue(fourier is MathNode.Row)
        val children = (fourier as MathNode.Row).children
        val integral = children.filterIsInstance<MathNode.BigOp>().firstOrNull()
        assertNotNull("Expected BigOp integral node", integral)
        assertEquals("∫", integral!!.symbol)
        assertNotNull("Integral lower limit should parse", integral.lower)
        assertNotNull("Integral upper limit should parse", integral.upper)

        val accent = children.filterIsInstance<MathNode.Accent>().firstOrNull()
        assertNotNull("Expected Accent node for \\hat{f}", accent)
        assertEquals("^", accent!!.mark)

        val sumExpr = LatexMathParser.parse("""\sum_{i=1}^{n} i = \frac{n(n+1)}{2}""") as MathNode.Row
        val sigma = sumExpr.children.filterIsInstance<MathNode.BigOp>().firstOrNull()
        assertNotNull(sigma)
        assertEquals("∑", sigma!!.symbol)
        val frac = sumExpr.children.filterIsInstance<MathNode.Fraction>().firstOrNull()
        assertNotNull("Expected Fraction node", frac)
    }

    @Test
    fun parsesSqrtMatrixAndBlackboardBold() {
        val sqrtAst = LatexMathParser.parse("""\sqrt[3]{x + \alpha}""") as MathNode.Sqrt
        assertNotNull(sqrtAst.index)

        val matAst = LatexMathParser.parse("""\begin{pmatrix} a & b \\ c & d \end{pmatrix}""") as MathNode.Matrix
        assertEquals("(", matAst.leftDelim)
        assertEquals(")", matAst.rightDelim)
        assertEquals(2, matAst.rows.size)
        assertEquals(2, matAst.rows[0].size)

        val realSet = LatexMathParser.parse("""\mathbb{R}""") as MathNode.Symbol
        assertEquals("ℝ", realSet.text)
    }

    @Test
    fun markdownParserExtractsDisplayMathBlocksAndGalleryMediaCards() {
        val md = """
            行内公式如 ${'$'}E = mc^2${'$'}，下面是块级公式：

            ${'$'}${'$'}
            f(x) = \int_{-\infty}^{\infty} \hat{f}(\xi)\,e^{2\pi i \xi x}\,d\xi
            ${'$'}${'$'}

            找到以下去年 8 月海边旅游媒体：
            - [三亚海滩日落](moonswell-media://image/1024)
            - [海边散步视频](moonflow-media://video/2048)
        """.trimIndent()

        val blocks = MarkdownParser.parse(md)
        val mathBlock = blocks.filterIsInstance<MarkdownBlock.MathBlock>().firstOrNull()
        assertNotNull("Display math block must be parsed", mathBlock)
        assertTrue(mathBlock!!.latex.contains("\\int_{-\\infty}^{\\infty}"))

        val galleryBlock = blocks.filterIsInstance<MarkdownBlock.MediaGalleryBlock>().firstOrNull()
        assertNotNull("Gallery media preview block must be extracted", galleryBlock)
        assertEquals(2, galleryBlock!!.items.size)
        assertEquals("image", galleryBlock.items[0].mediaType)
        assertEquals(1024L, galleryBlock.items[0].mediaId)
        assertEquals("video", galleryBlock.items[1].mediaType)
        assertEquals(2048L, galleryBlock.items[1].mediaId)
    }

    @Test
    fun inlineMarkdownRendersMathWithoutCorruptingCurrencyPrices() {
        val scheme = ProviderThemes.colorSchemeFor(ThemePreset.GEMINI_PRISM, darkTheme = false, amoledBlack = false)!!
        val renderedMath = buildInlineMarkdown("质能方程 \$E = mc^2\$ 与求和 \$\\sum_{i=1}^{n} i\$。", scheme).text
        assertFalse("Raw dollar delimiters should be stripped for math", renderedMath.contains("\$"))
        assertTrue("Expected rendered sigma symbol", renderedMath.contains("∑"))
        assertTrue("Expected rendered formula content", renderedMath.contains("mc2"))

        val priceLine = "定价：输入 \$2.50/1M，输出 \$10.00/1M。"
        val renderedPrice = buildInlineMarkdown(priceLine, scheme).text
        assertEquals(priceLine, renderedPrice)
    }
}
