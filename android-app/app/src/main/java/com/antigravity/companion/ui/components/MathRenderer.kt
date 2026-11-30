package com.antigravity.companion.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Pure Kotlin + Jetpack Compose 2D LaTeX math AST parser and renderer.
 * Supports display blocks (`$$...$$`, `\[...\]`) with true 2D stacked fractions,
 * limits on `\sum`/`\int`/`\prod`/`\lim`, drawn `\sqrt` radicals, accents (`\hat`/`\vec`/`\bar`),
 * matrices (`pmatrix`/`bmatrix`/`vmatrix`/`cases`), Greek letters, and inline math (`$...$`, `\(...\)`).
 */
sealed interface MathNode {
    data class Row(val children: List<MathNode>) : MathNode
    data class Symbol(val text: String, val italic: Boolean = false, val bold: Boolean = false) : MathNode
    data class Operator(val text: String) : MathNode
    data class Fraction(val numerator: MathNode, val denominator: MathNode) : MathNode
    data class Script(val base: MathNode, val sup: MathNode? = null, val sub: MathNode? = null) : MathNode
    data class BigOp(val symbol: String, val lower: MathNode? = null, val upper: MathNode? = null, val isWord: Boolean = false) : MathNode
    data class Sqrt(val radicand: MathNode, val index: MathNode? = null) : MathNode
    data class Accent(val base: MathNode, val mark: String) : MathNode
    data class Delimited(val left: String, val body: MathNode, val right: String) : MathNode
    data class Matrix(val rows: List<List<MathNode>>, val leftDelim: String, val rightDelim: String) : MathNode
    data class Space(val widthDp: Float) : MathNode
}

object LatexMathParser {

    private val GREEK_AND_SYMBOLS: Map<String, String> = mapOf(
        // Lowercase Greek
        "alpha" to "α", "beta" to "β", "gamma" to "γ", "delta" to "δ",
        "epsilon" to "ϵ", "varepsilon" to "ε", "zeta" to "ζ", "eta" to "η",
        "theta" to "θ", "vartheta" to "ϑ", "iota" to "ι", "kappa" to "κ",
        "lambda" to "λ", "mu" to "μ", "nu" to "ν", "xi" to "ξ",
        "pi" to "π", "varpi" to "ϖ", "rho" to "ρ", "varrho" to "ϱ",
        "sigma" to "σ", "varsigma" to "ς", "tau" to "τ", "upsilon" to "υ",
        "phi" to "ϕ", "varphi" to "φ", "chi" to "χ", "psi" to "ψ", "omega" to "ω",
        // Uppercase Greek
        "Gamma" to "Γ", "Delta" to "Δ", "Theta" to "Θ", "Lambda" to "Λ",
        "Xi" to "Ξ", "Pi" to "Π", "Sigma" to "Σ", "Upsilon" to "Υ",
        "Phi" to "Φ", "Psi" to "Ψ", "Omega" to "Ω",
        // Calculus / Sets / Logic / Relations / Arrows
        "infty" to "∞", "partial" to "∂", "nabla" to "∇", "hbar" to "ℏ", "ell" to "ℓ",
        "Re" to "ℜ", "Im" to "ℑ", "aleph" to "ℵ", "emptyset" to "∅", "varnothing" to "∅",
        "pm" to "±", "mp" to "∓", "times" to "×", "div" to "÷", "cdot" to "·", "ast" to "∗",
        "star" to "⋆", "circ" to "∘", "bullet" to "•", "oplus" to "⊕", "otimes" to "⊗",
        "leq" to "≤", "le" to "≤", "geq" to "≥", "ge" to "≥", "neq" to "≠", "ne" to "≠",
        "approx" to "≈", "equiv" to "≡", "sim" to "∼", "simeq" to "≃", "cong" to "≅",
        "propto" to "∝", "ll" to "≪", "gg" to "≫", "perp" to "⊥", "parallel" to "∥",
        "in" to "∈", "notin" to "∉", "ni" to "∋", "subset" to "⊂", "supset" to "⊃",
        "subseteq" to "⊆", "supseteq" to "⊇", "cup" to "∪", "cap" to "∩", "setminus" to "∖",
        "forall" to "∀", "exists" to "∃", "nexists" to "∄", "neg" to "¬", "lnot" to "¬",
        "land" to "∧", "wedge" to "∧", "lor" to "∨", "vee" to "∨",
        "to" to "→", "rightarrow" to "→", "leftarrow" to "←", "gets" to "←",
        "leftrightarrow" to "↔", "Rightarrow" to "⇒", "implies" to "⟹",
        "Leftarrow" to "⇐", "Leftrightarrow" to "⇔", "iff" to "⟺",
        "mapsto" to "↦", "uparrow" to "↑", "downarrow" to "↓",
        "ldots" to "…", "cdots" to "⋯", "dots" to "…", "vdots" to "⋮", "ddots" to "⋱",
        "angle" to "∠", "triangle" to "△", "degree" to "°", "prime" to "′",
        "langle" to "⟨", "rangle" to "⟩", "lceil" to "⌈", "rceil" to "⌉", "lfloor" to "⌊", "rfloor" to "⌋",
        "{" to "{", "}" to "}", "%" to "%", "_" to "_", "&" to "&", "#" to "#", "$" to "$", "|" to "‖",
    )

    private val BIG_OPS: Map<String, Pair<String, Boolean>> = mapOf(
        "sum" to ("∑" to false),
        "prod" to ("∏" to false),
        "coprod" to ("∐" to false),
        "int" to ("∫" to false),
        "iint" to ("∬" to false),
        "iiint" to ("∭" to false),
        "oint" to ("∮" to false),
        "bigcup" to ("⋃" to false),
        "bigcap" to ("⋂" to false),
        "bigoplus" to ("⨁" to false),
        "bigotimes" to ("⨂" to false),
        "lim" to ("lim" to true),
        "limsup" to ("lim sup" to true),
        "liminf" to ("lim inf" to true),
        "sup" to ("sup" to true),
        "inf" to ("inf" to true),
        "max" to ("max" to true),
        "min" to ("min" to true),
        "argmax" to ("arg max" to true),
        "argmin" to ("arg min" to true),
    )

    private val STANDARD_FUNCS: Set<String> = setOf(
        "sin", "cos", "tan", "cot", "sec", "csc", "arcsin", "arccos", "arctan",
        "sinh", "cosh", "tanh", "log", "ln", "lg", "exp", "det", "dim", "ker",
        "deg", "gcd", "hom", "Pr", "mod", "bmod", "pmod", "Var", "Cov",
    )

    private val ACCENTS: Map<String, String> = mapOf(
        "hat" to "^",
        "widehat" to "^",
        "tilde" to "~",
        "widetilde" to "~",
        "bar" to "¯",
        "overline" to "¯",
        "vec" to "→",
        "dot" to "˙",
        "ddot" to "¨",
    )

    private val BLACKBOARD_MAP: Map<Char, String> = mapOf(
        'R' to "ℝ", 'N' to "ℕ", 'Z' to "ℤ", 'Q' to "ℚ", 'C' to "ℂ",
        'P' to "ℙ", 'E' to "𝔼", 'F' to "𝔽", 'H' to "ℍ", 'I' to "𝕀",
    )

    private val BINARY_OPS: Set<Char> = setOf('=', '+', '-', '<', '>', '±', '×', '÷')

    fun parse(raw: String): MathNode {
        val cleaned = raw.trim()
        if (cleaned.isEmpty()) return MathNode.Row(emptyList())
        val parser = Parser(cleaned)
        return parser.parseSequence(stopTokens = emptySet())
    }

    private class Parser(private val src: String) {
        var pos: Int = 0

        fun parseSequence(stopTokens: Set<String>): MathNode {
            val items = mutableListOf<MathNode>()
            while (pos < src.length) {
                skipSpaces()
                if (pos >= src.length) break
                val ch = src[pos]
                if (ch == '}' && "}" in stopTokens) break
                if (ch == ']' && "]" in stopTokens) break
                if (ch == '&' && "&" in stopTokens) break
                if (src.startsWith("\\\\", pos) && "\\\\" in stopTokens) break
                if (src.startsWith("\\right", pos) && "\\right" in stopTokens) break
                if (src.startsWith("\\end{", pos) && "\\end" in stopTokens) break

                val atom = parseAtom() ?: break
                val attached = parseSubSupIfAny(atom)
                items.add(attached)
            }
            return if (items.size == 1) items[0] else MathNode.Row(items)
        }

        private fun parseAtom(): MathNode? {
            skipSpaces()
            if (pos >= src.length) return null
            val ch = src[pos]

            if (ch == '{') {
                pos++
                val inner = parseSequence(setOf("}"))
                if (pos < src.length && src[pos] == '}') pos++
                return inner
            }

            if (ch == '\\') {
                return parseCommand()
            }

            pos++
            return when {
                ch in BINARY_OPS -> MathNode.Operator(if (ch == '-') "−" else ch.toString())
                ch == ',' || ch == ';' || ch == ':' -> MathNode.Symbol("$ch ", italic = false)
                ch.isLetter() -> MathNode.Symbol(ch.toString(), italic = true)
                else -> MathNode.Symbol(ch.toString(), italic = false)
            }
        }

        private fun parseSubSupIfAny(base: MathNode): MathNode {
            var sub: MathNode? = null
            var sup: MathNode? = null
            while (true) {
                skipSpaces()
                if (pos >= src.length) break
                when (src[pos]) {
                    '_' -> {
                        pos++
                        sub = parseRequiredArg()
                    }
                    '^' -> {
                        pos++
                        sup = parseRequiredArg()
                    }
                    else -> break
                }
            }
            if (sub == null && sup == null) return base
            return if (base is MathNode.BigOp && base.lower == null && base.upper == null) {
                base.copy(lower = sub, upper = sup)
            } else {
                MathNode.Script(base = base, sup = sup, sub = sub)
            }
        }

        private fun parseCommand(): MathNode {
            pos++ // skip '\'
            if (pos >= src.length) return MathNode.Symbol("\\")

            val next = src[pos]
            // Single non-letter control symbols: \, \; \: \! \  \\ \{ \}
            if (!next.isLetter()) {
                pos++
                return when (next) {
                    ',' -> MathNode.Space(3f)
                    ';', ':' -> MathNode.Space(5f)
                    '!' -> MathNode.Space(0f)
                    ' ' -> MathNode.Space(4f)
                    '\\' -> MathNode.Symbol("\n")
                    else -> MathNode.Symbol(GREEK_AND_SYMBOLS[next.toString()] ?: next.toString())
                }
            }

            val start = pos
            while (pos < src.length && src[pos].isLetter()) pos++
            val cmd = src.substring(start, pos)

            return when (cmd) {
                "frac", "dfrac", "tfrac", "cfrac" -> {
                    val num = parseRequiredArg()
                    val den = parseRequiredArg()
                    MathNode.Fraction(num, den)
                }
                "binom", "dbinom" -> {
                    val top = parseRequiredArg()
                    val bot = parseRequiredArg()
                    MathNode.Delimited("(", MathNode.Matrix(listOf(listOf(top), listOf(bot)), "", ""), ")")
                }
                "sqrt" -> {
                    skipSpaces()
                    val idx = if (pos < src.length && src[pos] == '[') {
                        pos++
                        val n = parseSequence(setOf("]"))
                        if (pos < src.length && src[pos] == ']') pos++
                        n
                    } else null
                    val body = parseRequiredArg()
                    MathNode.Sqrt(body, idx)
                }
                "left" -> {
                    val leftDelim = readDelimiter()
                    val body = parseSequence(setOf("\\right"))
                    val rightDelim = if (src.startsWith("\\right", pos)) {
                        pos += 6
                        readDelimiter()
                    } else ""
                    MathNode.Delimited(leftDelim, body, rightDelim)
                }
                "begin" -> parseEnvironment()
                "text", "textrm", "mathrm", "operatorname", "mbox" -> {
                    val rawTxt = readRawGroupText()
                    MathNode.Symbol(rawTxt, italic = false)
                }
                "mathbf", "boldsymbol", "bm" -> {
                    val rawTxt = readRawGroupText()
                    MathNode.Symbol(rawTxt, italic = false, bold = true)
                }
                "mathbb" -> {
                    val rawTxt = readRawGroupText()
                    val mapped = rawTxt.map { BLACKBOARD_MAP[it] ?: it.toString() }.joinToString("")
                    MathNode.Symbol(mapped, italic = false, bold = false)
                }
                "mathcal", "mathit" -> {
                    val rawTxt = readRawGroupText()
                    MathNode.Symbol(rawTxt, italic = true)
                }
                "quad" -> MathNode.Space(12f)
                "qquad" -> MathNode.Space(22f)
                "limits", "nolimits", "displaystyle", "textstyle", "scriptstyle",
                "big", "Big", "bigg", "Bigg", "bigl", "bigr", "Bigl", "Bigr",
                -> MathNode.Space(0f)
                in ACCENTS -> {
                    val target = parseRequiredArg()
                    MathNode.Accent(target, ACCENTS.getValue(cmd))
                }
                in BIG_OPS -> {
                    val (sym, isWord) = BIG_OPS.getValue(cmd)
                    MathNode.BigOp(symbol = sym, isWord = isWord)
                }
                in STANDARD_FUNCS -> MathNode.Symbol("$cmd ", italic = false)
                in GREEK_AND_SYMBOLS -> {
                    val sym = GREEK_AND_SYMBOLS.getValue(cmd)
                    val isOp = sym in setOf("=", "≤", "≥", "≠", "≈", "≡", "∈", "∉", "⊂", "⊆", "∪", "∩", "→", "←", "⇒", "⇔", "⟹", "⟺", "±", "×", "÷", "·")
                    if (isOp) MathNode.Operator(sym) else MathNode.Symbol(sym, italic = false)
                }
                else -> MathNode.Symbol(cmd, italic = false)
            }
        }

        private fun parseEnvironment(): MathNode {
            val envName = readRawGroupText().trim()
            val (lDelim, rDelim) = when (envName) {
                "pmatrix" -> "(" to ")"
                "bmatrix" -> "[" to "]"
                "Bmatrix" -> "{" to "}"
                "vmatrix" -> "|" to "|"
                "Vmatrix" -> "‖" to "‖"
                "cases" -> "{" to ""
                else -> "" to ""
            }
            val rows = mutableListOf<List<MathNode>>()
            var currentRow = mutableListOf<MathNode>()
            while (pos < src.length) {
                skipSpaces()
                if (src.startsWith("\\end{", pos)) {
                    pos += 4 // leave '{'
                    readRawGroupText()
                    break
                }
                val cell = parseSequence(setOf("&", "\\\\", "\\end"))
                currentRow.add(cell)
                skipSpaces()
                when {
                    pos < src.length && src[pos] == '&' -> pos++
                    src.startsWith("\\\\", pos) -> {
                        pos += 2
                        rows.add(currentRow)
                        currentRow = mutableListOf()
                    }
                    src.startsWith("\\end{", pos) -> {
                        pos += 4
                        readRawGroupText()
                        break
                    }
                    else -> break
                }
            }
            if (currentRow.isNotEmpty()) rows.add(currentRow)
            return MathNode.Matrix(rows = rows, leftDelim = lDelim, rightDelim = rDelim)
        }

        private fun parseRequiredArg(): MathNode {
            skipSpaces()
            if (pos >= src.length) return MathNode.Row(emptyList())
            if (src[pos] == '{') {
                pos++
                val inner = parseSequence(setOf("}"))
                if (pos < src.length && src[pos] == '}') pos++
                return inner
            }
            return parseAtom() ?: MathNode.Row(emptyList())
        }

        private fun readRawGroupText(): String {
            skipSpaces()
            if (pos >= src.length) return ""
            if (src[pos] != '{') {
                val c = src[pos]
                pos++
                return c.toString()
            }
            pos++
            val sb = StringBuilder()
            var depth = 1
            while (pos < src.length && depth > 0) {
                val c = src[pos++]
                when (c) {
                    '{' -> {
                        depth++
                        sb.append(c)
                    }
                    '}' -> {
                        depth--
                        if (depth > 0) sb.append(c)
                    }
                    else -> sb.append(c)
                }
            }
            return sb.toString()
        }

        private fun readDelimiter(): String {
            skipSpaces()
            if (pos >= src.length) return ""
            if (src[pos] == '.') {
                pos++
                return ""
            }
            if (src[pos] == '\\') {
                pos++
                val start = pos
                if (pos < src.length && !src[pos].isLetter()) {
                    val c = src[pos++]
                    return GREEK_AND_SYMBOLS[c.toString()] ?: c.toString()
                }
                while (pos < src.length && src[pos].isLetter()) pos++
                val cmd = src.substring(start, pos)
                return GREEK_AND_SYMBOLS[cmd] ?: cmd
            }
            return src[pos++].toString()
        }

        private fun skipSpaces() {
            while (pos < src.length && src[pos].isWhitespace()) pos++
        }
    }
}

/**
 * Formats an inline LaTeX expression (from `$...$` or `\(...\)`) into an [AnnotatedString.Builder]
 * using serif math typography, italic Latin variables, and true Compose superscript/subscript baseline shifts.
 */
fun AnnotatedString.Builder.appendInlineLatex(rawLatex: String, scheme: ColorScheme) {
    val ast = LatexMathParser.parse(rawLatex)
    appendMathNodeInline(ast, scheme, baseColor = scheme.onSurface)
}

private fun AnnotatedString.Builder.appendMathNodeInline(
    node: MathNode,
    scheme: ColorScheme,
    baseColor: Color,
    isScript: Boolean = false,
) {
    val scriptScale = if (isScript) 0.78f else 1f
    when (node) {
        is MathNode.Row -> node.children.forEach { appendMathNodeInline(it, scheme, baseColor, isScript) }
        is MathNode.Symbol -> {
            withStyle(
                SpanStyle(
                    fontFamily = FontFamily.Serif,
                    fontStyle = if (node.italic) FontStyle.Italic else FontStyle.Normal,
                    fontWeight = if (node.bold) FontWeight.Bold else FontWeight.Normal,
                    color = baseColor,
                ),
            ) {
                append(node.text)
            }
        }
        is MathNode.Operator -> {
            withStyle(SpanStyle(fontFamily = FontFamily.Serif, color = baseColor)) {
                append(" ${node.text} ")
            }
        }
        is MathNode.Space -> {
            if (node.widthDp > 0f) append(" ")
        }
        is MathNode.Fraction -> {
            val needParensNum = node.numerator is MathNode.Row && node.numerator.children.size > 1
            val needParensDen = node.denominator is MathNode.Row && node.denominator.children.size > 1
            if (needParensNum) append("(")
            appendMathNodeInline(node.numerator, scheme, baseColor, isScript)
            if (needParensNum) append(")")
            withStyle(SpanStyle(fontFamily = FontFamily.Serif, color = scheme.onSurfaceVariant)) {
                append("⁄")
            }
            if (needParensDen) append("(")
            appendMathNodeInline(node.denominator, scheme, baseColor, isScript)
            if (needParensDen) append(")")
        }
        is MathNode.Script -> {
            appendMathNodeInline(node.base, scheme, baseColor, isScript)
            node.sub?.let { sub ->
                withStyle(
                    SpanStyle(
                        fontSize = (11.5f * scriptScale).sp,
                        baselineShift = BaselineShift.Subscript,
                        fontFamily = FontFamily.Serif,
                        color = baseColor,
                    ),
                ) {
                    appendMathNodeInline(sub, scheme, baseColor, isScript = true)
                }
            }
            node.sup?.let { sup ->
                withStyle(
                    SpanStyle(
                        fontSize = (11.5f * scriptScale).sp,
                        baselineShift = BaselineShift.Superscript,
                        fontFamily = FontFamily.Serif,
                        color = baseColor,
                    ),
                ) {
                    appendMathNodeInline(sup, scheme, baseColor, isScript = true)
                }
            }
        }
        is MathNode.BigOp -> {
            withStyle(SpanStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Medium, color = baseColor)) {
                append(node.symbol)
            }
            node.lower?.let { low ->
                withStyle(
                    SpanStyle(
                        fontSize = 11.sp,
                        baselineShift = BaselineShift.Subscript,
                        fontFamily = FontFamily.Serif,
                    ),
                ) {
                    appendMathNodeInline(low, scheme, baseColor, isScript = true)
                }
            }
            node.upper?.let { up ->
                withStyle(
                    SpanStyle(
                        fontSize = 11.sp,
                        baselineShift = BaselineShift.Superscript,
                        fontFamily = FontFamily.Serif,
                    ),
                ) {
                    appendMathNodeInline(up, scheme, baseColor, isScript = true)
                }
            }
            append(" ")
        }
        is MathNode.Sqrt -> {
            node.index?.let { idx ->
                withStyle(SpanStyle(fontSize = 10.sp, baselineShift = BaselineShift.Superscript)) {
                    appendMathNodeInline(idx, scheme, baseColor, isScript = true)
                }
            }
            withStyle(SpanStyle(fontFamily = FontFamily.Serif, color = baseColor)) { append("√(") }
            appendMathNodeInline(node.radicand, scheme, baseColor, isScript)
            withStyle(SpanStyle(fontFamily = FontFamily.Serif, color = baseColor)) { append(")") }
        }
        is MathNode.Accent -> {
            appendMathNodeInline(node.base, scheme, baseColor, isScript)
            val combining = when (node.mark) {
                "^" -> "\u0302"
                "~" -> "\u0303"
                "¯" -> "\u0304"
                "→" -> "\u20D7"
                "˙" -> "\u0307"
                "¨" -> "\u0308"
                else -> ""
            }
            if (combining.isNotEmpty()) append(combining)
        }
        is MathNode.Delimited -> {
            withStyle(SpanStyle(fontFamily = FontFamily.Serif, color = baseColor)) { append(node.left) }
            appendMathNodeInline(node.body, scheme, baseColor, isScript)
            withStyle(SpanStyle(fontFamily = FontFamily.Serif, color = baseColor)) { append(node.right) }
        }
        is MathNode.Matrix -> {
            append(node.leftDelim)
            node.rows.forEachIndexed { rIdx, r ->
                if (rIdx > 0) append("; ")
                r.forEachIndexed { cIdx, c ->
                    if (cIdx > 0) append(", ")
                    appendMathNodeInline(c, scheme, baseColor, isScript)
                }
            }
            append(node.rightDelim)
        }
    }
}

/**
 * Full 2D Compose display-math block renderer (`$$ ... $$` / `\[ ... \]`).
 * Renders true stacked fractions, big-operator limits, radicals, accents, and matrices natively.
 */
@Composable
fun DisplayMathFormulaCard(
    latex: String,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val ast = remember(latex) { LatexMathParser.parse(latex) }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = scheme.surfaceContainerLow,
        contentColor = scheme.onSurface,
        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.35f)),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 14.dp),
            contentAlignment = Alignment.Center,
        ) {
            MathNodeComposable(
                node = ast,
                fontSize = 18.sp,
                color = scheme.onSurface,
            )
        }
    }
}

@Composable
private fun MathNodeComposable(
    node: MathNode,
    fontSize: TextUnit,
    color: Color,
) {
    val scriptSize = (fontSize.value * 0.68f).coerceAtLeast(10f).sp

    when (node) {
        is MathNode.Row -> {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(0.5.dp),
            ) {
                node.children.forEach { child ->
                    MathNodeComposable(node = child, fontSize = fontSize, color = color)
                }
            }
        }

        is MathNode.Symbol -> {
            Text(
                text = node.text,
                fontSize = fontSize,
                fontFamily = FontFamily.Serif,
                fontStyle = if (node.italic) FontStyle.Italic else FontStyle.Normal,
                fontWeight = if (node.bold) FontWeight.Bold else FontWeight.Normal,
                color = color,
                softWrap = false,
            )
        }

        is MathNode.Operator -> {
            Text(
                text = node.text,
                fontSize = fontSize,
                fontFamily = FontFamily.Serif,
                color = color,
                softWrap = false,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }

        is MathNode.Space -> {
            if (node.widthDp > 0f) Spacer(Modifier.width(node.widthDp.dp))
        }

        is MathNode.Fraction -> {
            val innerSize = (fontSize.value * 0.86f).coerceAtLeast(12f).sp
            Column(
                modifier = Modifier
                    .width(IntrinsicSize.Max)
                    .padding(horizontal = 3.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)) {
                    MathNodeComposable(node = node.numerator, fontSize = innerSize, color = color)
                }
                HorizontalDivider(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 1.dp),
                    thickness = 1.15.dp,
                    color = color.copy(alpha = 0.88f),
                )
                Box(modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)) {
                    MathNodeComposable(node = node.denominator, fontSize = innerSize, color = color)
                }
            }
        }

        is MathNode.Script -> {
            Row(verticalAlignment = Alignment.CenterVertically) {
                MathNodeComposable(node = node.base, fontSize = fontSize, color = color)
                Column(
                    verticalArrangement = Arrangement.SpaceBetween,
                    horizontalAlignment = Alignment.Start,
                    modifier = Modifier.padding(start = 1.dp),
                ) {
                    if (node.sup != null) {
                        Box(modifier = Modifier.padding(bottom = if (node.sub != null) 2.dp else 8.dp)) {
                            MathNodeComposable(node = node.sup, fontSize = scriptSize, color = color)
                        }
                    }
                    if (node.sub != null) {
                        Box(modifier = Modifier.padding(top = if (node.sup != null) 1.dp else 8.dp)) {
                            MathNodeComposable(node = node.sub, fontSize = scriptSize, color = color)
                        }
                    }
                }
            }
        }

        is MathNode.BigOp -> {
            val opSize = if (node.isWord) fontSize else (fontSize.value * 1.52f).sp
            val limitSize = (fontSize.value * 0.66f).coerceAtLeast(10f).sp
            Column(
                modifier = Modifier.padding(horizontal = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (node.upper != null) {
                    MathNodeComposable(node = node.upper, fontSize = limitSize, color = color)
                }
                Text(
                    text = node.symbol,
                    fontSize = opSize,
                    lineHeight = (opSize.value * 1.05f).sp,
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.Normal,
                    color = color,
                    softWrap = false,
                )
                if (node.lower != null) {
                    MathNodeComposable(node = node.lower, fontSize = limitSize, color = color)
                }
            }
        }

        is MathNode.Sqrt -> {
            Row(
                verticalAlignment = Alignment.Bottom,
                modifier = Modifier.padding(horizontal = 2.dp),
            ) {
                if (node.index != null) {
                    Box(modifier = Modifier.padding(bottom = 10.dp, end = 1.dp)) {
                        MathNodeComposable(node = node.index, fontSize = (fontSize.value * 0.58f).sp, color = color)
                    }
                }
                Canvas(
                    modifier = Modifier
                        .width(11.dp)
                        .height((fontSize.value * 1.25f).dp),
                ) {
                    val path = Path().apply {
                        moveTo(0f, size.height * 0.58f)
                        lineTo(size.width * 0.34f, size.height * 0.55f)
                        lineTo(size.width * 0.58f, size.height * 0.96f)
                        lineTo(size.width, 1.5f)
                    }
                    drawPath(
                        path = path,
                        color = color,
                        style = Stroke(width = 1.35.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                    )
                }
                Column(modifier = Modifier.width(IntrinsicSize.Max)) {
                    HorizontalDivider(
                        modifier = Modifier.fillMaxWidth(),
                        thickness = 1.25.dp,
                        color = color,
                    )
                    Box(modifier = Modifier.padding(horizontal = 3.dp, vertical = 1.dp)) {
                        MathNodeComposable(node = node.radicand, fontSize = fontSize, color = color)
                    }
                }
            }
        }

        is MathNode.Accent -> {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(horizontal = 0.5.dp),
            ) {
                Text(
                    text = node.mark,
                    fontSize = (fontSize.value * 0.64f).sp,
                    lineHeight = (fontSize.value * 0.55f).sp,
                    fontFamily = FontFamily.Serif,
                    color = color,
                    softWrap = false,
                )
                MathNodeComposable(node = node.base, fontSize = fontSize, color = color)
            }
        }

        is MathNode.Delimited -> {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (node.left.isNotEmpty()) {
                    Text(
                        text = node.left,
                        fontSize = (fontSize.value * 1.22f).sp,
                        fontFamily = FontFamily.Serif,
                        color = color,
                    )
                }
                Box(modifier = Modifier.padding(horizontal = 1.dp)) {
                    MathNodeComposable(node = node.body, fontSize = fontSize, color = color)
                }
                if (node.right.isNotEmpty()) {
                    Text(
                        text = node.right,
                        fontSize = (fontSize.value * 1.22f).sp,
                        fontFamily = FontFamily.Serif,
                        color = color,
                    )
                }
            }
        }

        is MathNode.Matrix -> {
            val scaleDelim = (fontSize.value * (1.15f + (node.rows.size - 1).coerceAtLeast(0) * 0.45f)).coerceAtMost(42f).sp
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (node.leftDelim.isNotEmpty()) {
                    Text(
                        text = node.leftDelim,
                        fontSize = scaleDelim,
                        fontFamily = FontFamily.Serif,
                        color = color,
                        modifier = Modifier.padding(end = 2.dp),
                    )
                }
                Column(
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    node.rows.forEach { row ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            row.forEach { cell ->
                                MathNodeComposable(node = cell, fontSize = (fontSize.value * 0.9f).sp, color = color)
                            }
                        }
                    }
                }
                if (node.rightDelim.isNotEmpty()) {
                    Text(
                        text = node.rightDelim,
                        fontSize = scaleDelim,
                        fontFamily = FontFamily.Serif,
                        color = color,
                        modifier = Modifier.padding(start = 2.dp),
                    )
                }
            }
        }
    }
}
