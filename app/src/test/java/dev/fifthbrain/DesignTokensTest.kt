package dev.fifthbrain

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.*
import dev.fifthbrain.theme.*
import org.junit.Assert.assertEquals
import org.junit.Test

class DesignTokensTest {
    @Test
    fun semanticSchemesAndReadingScale() {
        assertEquals(Color(0xFF0F1115), DarkColors.scheme.background)
        assertEquals(Color(0xFFFAF8F3), LightColors.scheme.background)
        assertEquals(Color(0xFF2F5BD3), LightColors.scheme.primary)
        assertEquals(Color(0xFF1D222A), DarkColors.scheme.surfaceContainer)
        assertEquals(17.sp, StudyType.reading.fontSize)
        assertEquals(29.sp, StudyType.reading.lineHeight)
        assertEquals(16.dp, Spacing.s4)
    }
}
