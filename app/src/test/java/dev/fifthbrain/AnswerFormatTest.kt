package dev.fifthbrain

import dev.fifthbrain.AnswerBlock.Math
import dev.fifthbrain.AnswerBlock.Paragraph
import dev.fifthbrain.AnswerBlock.Step
import org.junit.Assert.assertEquals
import org.junit.Test

/** Answer blocks and TeX to text (audit A-10). */
class AnswerFormatTest {
    @Test
    fun plainTextStaysOneParagraph() {
        assertEquals(
            listOf(Paragraph("Force is mass times acceleration.")),
            answerBlocks("Force is mass times acceleration."),
        )
    }

    @Test
    fun stepLinesBecomeNumberedSteps() {
        val blocks =
            answerBlocks(
                "Use energy.\n\nStep 1: Write the formula.\nStep 2: Put in the values\nand simplify.\n3. Done."
            )
        assertEquals(
            listOf(
                Paragraph("Use energy."),
                Step(1, "Write the formula."),
                Step(2, "Put in the values\nand simplify."),
                Step(3, "Done."),
            ),
            blocks,
        )
    }

    @Test
    fun boldStepLabelsAndTheEvidenceReplyParse() {
        assertEquals(listOf(Step(1, "2 + 2 = 4.")), answerBlocks("Step 1: 2 + 2 = 4."))
        assertEquals(listOf(Step(2, "Add.")), answerBlocks("**Step 2:** Add."))
    }

    @Test
    fun aDecimalAtTheStartOfALineIsNotAStep() {
        assertEquals(
            listOf(Paragraph("1.5 m is the answer.")),
            answerBlocks("1.5 m is the answer."),
        )
    }

    @Test
    fun displayMathBecomesAMathBlockBetweenParagraphs() {
        val blocks = answerBlocks("So\n$$\\frac{1}{2}mv^2 = 9$$\nThat is the energy.")
        assertEquals(
            listOf(Paragraph("So"), Math("1/2mv² = 9"), Paragraph("That is the energy.")),
            blocks,
        )
        assertEquals(listOf(Math("x² + y²")), answerBlocks("\\[x^2 + y^2\\]"))
    }

    @Test
    fun anUnclosedDisplayMathStaysTextWhileStreaming() {
        val blocks = answerBlocks("Energy:\n$$\\frac{1}{2}mv")
        assertEquals(1, blocks.size)
        assertEquals(Paragraph("Energy:\n$$\\frac{1}{2}mv"), blocks.single())
    }

    @Test
    fun inlineMathIsConvertedInsideParagraphsAndSteps() {
        assertEquals(
            listOf(Paragraph("Here v = u + at and θ = 30°.")),
            answerBlocks("Here \$v = u + at\$ and \\(\\theta = 30^\\circ\\)."),
        )
        assertEquals(listOf(Step(1, "Use F = m · a.")), answerBlocks("1. Use \$F = m\\cdot a\$."))
    }

    @Test
    fun texConvertsFractionsRootsScriptsAndSymbols() {
        assertEquals("(a+b)/2", texToText("\\frac{a+b}{2}"))
        assertEquals("√(b²-4ac)", texToText("\\sqrt{b^2-4ac}"))
        assertEquals("x₁ + x₂", texToText("x_1 + x_2"))
        assertEquals("1/2 × 2 × 3² = 9", texToText("\\frac{1}{2} \\times 2 \\times 3^2 = 9"))
        assertEquals("πr²", texToText("\\pi r^2"))
        assertEquals("sin x", texToText("\\sin x"))
        assertEquals("e^(iπ)", texToText("e^{i\\pi}"))
        assertEquals("10⁻³", texToText("10^{-3}"))
        assertEquals("Δx ≥ h/4π", texToText("\\Delta x \\geq \\frac{h}{4\\pi}"))
        assertEquals("v⃗ = 3 m/s", texToText("\\vec{v} = 3 \\text{ m/s}"))
        assertEquals("( x )", texToText("\\left( x \\right)"))
        assertEquals("∫x dx", texToText("\\int x \\, dx"))
    }
}
