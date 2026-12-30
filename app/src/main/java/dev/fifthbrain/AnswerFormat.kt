package dev.fifthbrain

// Splits a tutor answer into paragraphs, numbered steps and display math (audit A-10), and turns
// the TeX the tutor writes between dollar signs into readable Unicode. The app has no TeX layout
// engine, so fractions read as a/b and exponents as superscript characters where Unicode has them.

internal sealed interface AnswerBlock {
    data class Paragraph(val text: String) : AnswerBlock

    data class Step(val number: Int, val text: String) : AnswerBlock

    data class Math(val text: String) : AnswerBlock
}

private val displayMath = Regex("""\$\$(.+?)\$\$|\\\[(.+?)\\]""", RegexOption.DOT_MATCHES_ALL)
private val inlineMath = Regex("""\$([^$\n]+?)\$|\\\((.+?)\\\)""")
// "Step 2: …", "**Step 2:** …" or "2. …" at the start of a line.
private val stepLine =
    Regex(
        """^\s*(?:(?:\*\*)?Step\s+(\d{1,3})(?:\*\*)?\s*[:.)\-–](?:\*\*)?\s*|(\d{1,3})[.)]\s+)(.*)$"""
    )

/**
 * The blocks of [answer] in order. Text inside an unclosed `$$` stays in its paragraph, so a reply
 * that is still streaming reads as plain text until the closing delimiter arrives.
 */
internal fun answerBlocks(answer: String): List<AnswerBlock> {
    val blocks = mutableListOf<AnswerBlock>()
    var at = 0
    for (match in displayMath.findAll(answer)) {
        textBlocks(answer.substring(at, match.range.first), blocks)
        val tex = match.groupValues[1].ifEmpty { match.groupValues[2] }
        if (tex.isNotBlank()) blocks += AnswerBlock.Math(texToText(tex.trim()))
        at = match.range.last + 1
    }
    textBlocks(answer.substring(at), blocks)
    return blocks
}

private fun textBlocks(text: String, into: MutableList<AnswerBlock>) {
    val lines = mutableListOf<String>()
    var step: AnswerBlock.Step? = null
    fun flush() {
        step?.let { into += it.copy(text = inline(it.text.trim())) }
        if (lines.isNotEmpty()) into += AnswerBlock.Paragraph(inline(lines.joinToString("\n")))
        step = null
        lines.clear()
    }
    for (line in text.lines()) {
        val number = stepLine.find(line)
        when {
            line.isBlank() -> flush()
            number != null -> {
                flush()
                val n = number.groupValues[1].ifEmpty { number.groupValues[2] }.toInt()
                step = AnswerBlock.Step(n, number.groupValues[3])
            }
            step != null -> step = step!!.copy(text = step!!.text + "\n" + line.trim())
            else -> lines += line.trim()
        }
    }
    flush()
}

private fun inline(text: String) =
    inlineMath.replace(text) { texToText(it.groupValues[1].ifEmpty { it.groupValues[2] }) }

private val symbols =
    mapOf(
        "alpha" to "α",
        "beta" to "β",
        "gamma" to "γ",
        "delta" to "δ",
        "epsilon" to "ε",
        "varepsilon" to "ε",
        "zeta" to "ζ",
        "eta" to "η",
        "theta" to "θ",
        "iota" to "ι",
        "kappa" to "κ",
        "lambda" to "λ",
        "mu" to "μ",
        "nu" to "ν",
        "xi" to "ξ",
        "pi" to "π",
        "rho" to "ρ",
        "sigma" to "σ",
        "tau" to "τ",
        "phi" to "φ",
        "varphi" to "φ",
        "chi" to "χ",
        "psi" to "ψ",
        "omega" to "ω",
        "Gamma" to "Γ",
        "Delta" to "Δ",
        "Theta" to "Θ",
        "Lambda" to "Λ",
        "Pi" to "Π",
        "Sigma" to "Σ",
        "Phi" to "Φ",
        "Psi" to "Ψ",
        "Omega" to "Ω",
        "times" to "×",
        "cdot" to "·",
        "div" to "÷",
        "pm" to "±",
        "mp" to "∓",
        "le" to "≤",
        "leq" to "≤",
        "ge" to "≥",
        "geq" to "≥",
        "ne" to "≠",
        "neq" to "≠",
        "approx" to "≈",
        "equiv" to "≡",
        "propto" to "∝",
        "sim" to "∼",
        "infty" to "∞",
        "partial" to "∂",
        "nabla" to "∇",
        "int" to "∫",
        "oint" to "∮",
        "sum" to "∑",
        "prod" to "∏",
        "to" to "→",
        "rightarrow" to "→",
        "leftarrow" to "←",
        "Rightarrow" to "⇒",
        "implies" to "⇒",
        "Leftrightarrow" to "⇔",
        "iff" to "⇔",
        "leftrightarrow" to "↔",
        "rightleftharpoons" to "⇌",
        "circ" to "°",
        "degree" to "°",
        "angle" to "∠",
        "perp" to "⊥",
        "parallel" to "∥",
        "therefore" to "∴",
        "because" to "∵",
        "in" to "∈",
        "cdots" to "⋯",
        "ldots" to "…",
        "dots" to "…",
        "quad" to " ",
        "qquad" to "  ",
        "," to " ",
        ";" to " ",
        ":" to " ",
        "!" to "",
        " " to " ",
        "{" to "{",
        "}" to "}",
        "%" to "%",
        "\\" to "\n",
        "sin" to "sin",
        "cos" to "cos",
        "tan" to "tan",
        "log" to "log",
        "ln" to "ln",
        "lim" to "lim",
    )

/** Named functions keep the space before their argument: "\sin x" reads "sin x". */
private val words = setOf("sin", "cos", "tan", "log", "ln", "lim", "quad", "qquad")

private const val SUPER_FROM = "0123456789+-=()niax"
private const val SUPER_TO = "⁰¹²³⁴⁵⁶⁷⁸⁹⁺⁻⁼⁽⁾ⁿⁱᵃˣ"
private const val SUB_FROM = "0123456789+-=()aeoxnmt"
private const val SUB_TO = "₀₁₂₃₄₅₆₇₈₉₊₋₌₍₎ₐₑₒₓₙₘₜ"

/** Readable Unicode for a TeX fragment, such as `\frac{1}{2}mv^2` → `1/2 mv²`. */
internal fun texToText(tex: String): String =
    TexReader(tex).run { read(false) }.replace(Regex(" {2,}"), " ").trim()

/** Operators and relations that TeX spaces on both sides. */
private val spaced =
    setOf(
        "times",
        "cdot",
        "div",
        "pm",
        "mp",
        "le",
        "leq",
        "ge",
        "geq",
        "ne",
        "neq",
        "approx",
        "equiv",
        "propto",
        "sim",
        "to",
        "rightarrow",
        "leftarrow",
        "Rightarrow",
        "implies",
        "Leftrightarrow",
        "iff",
        "leftrightarrow",
        "rightleftharpoons",
        "in",
    )

private class TexReader(private val s: String) {
    private var i = 0

    /** Reads until the end, or until the closing brace of the current group when [group] is set. */
    fun read(group: Boolean): String {
        val out = StringBuilder()
        while (i < s.length) {
            val c = s[i]
            when {
                c == '}' && group -> {
                    i++
                    return out.toString()
                }
                c == '{' -> {
                    i++
                    out.append(read(true))
                }
                c == '\\' -> out.append(command())
                c == '^' || c == '_' -> {
                    i++
                    out.append(script(argument(), c == '^'))
                }
                else -> {
                    out.append(c)
                    i++
                }
            }
        }
        return out.toString()
    }

    /** The next argument: a braced group, a command or one character. */
    private fun argument(): String {
        while (i < s.length && s[i] == ' ') i++
        if (i >= s.length) return ""
        return when (s[i]) {
            '{' -> {
                i++
                read(true)
            }
            '\\' -> command()
            else -> s[i++].toString()
        }
    }

    private fun command(): String {
        i++ // the backslash
        val start = i
        if (i < s.length && s[i].isLetter()) while (i < s.length && s[i].isLetter()) i++
        else if (i < s.length) i++
        val name = s.substring(start, i)
        if (name in spaced) return " ${symbols.getValue(name)} "
        // TeX drops the space after a control word, so "\Delta x" reads "Δx".
        if (name.first().isLetter() && name in symbols && name !in words)
            if (i + 1 < s.length && s[i] == ' ' && s[i + 1].isLetterOrDigit()) i++
        return when (name) {
            "frac",
            "dfrac",
            "tfrac" -> {
                val top = argument()
                val bottom = argument()
                "${grouped(top)}/${grouped(bottom)}"
            }
            "sqrt" -> "√" + grouped(argument())
            "text",
            "mathrm",
            "mathbf",
            "mathit",
            "operatorname",
            "mathbb" -> argument()
            "vec" -> argument() + "\u20D7"
            "hat" -> argument() + "\u0302"
            "bar",
            "overline" -> argument() + "\u0305"
            "dot" -> argument() + "\u0307"
            "left",
            "right",
            "displaystyle",
            "limits" -> ""
            else -> symbols[name] ?: name
        }
    }

    private fun grouped(part: String) =
        if (part.length <= 1 || part.all { it.isLetterOrDigit() || it == '.' }) part else "($part)"

    private fun script(part: String, up: Boolean): String {
        val from = if (up) SUPER_FROM else SUB_FROM
        val to = if (up) SUPER_TO else SUB_TO
        if (up && part == "°") return part
        if (part.isNotEmpty() && part.all { it in from })
            return part.map { to[from.indexOf(it)] }.joinToString("")
        val mark = if (up) "^" else "_"
        return if (part.length == 1) "$mark$part" else "$mark($part)"
    }
}
