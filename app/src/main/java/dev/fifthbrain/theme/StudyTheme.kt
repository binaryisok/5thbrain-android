package dev.fifthbrain.theme

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier

/**
 * Whether the enclosing [StudyTheme] is dark. Screens read this for choices the ColorScheme does
 * not carry (borders instead of shadows, extended tokens) rather than comparing colours.
 */
val LocalStudyDark = staticCompositionLocalOf { true }

@Composable
fun StudyTheme(dark: Boolean = true, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalStudyDark provides dark) {
        MaterialTheme(
            colorScheme = if (dark) DarkColors.scheme else LightColors.scheme,
            typography = StudyType.typography,
            shapes = Shape.shapes,
        ) {
            Surface(
                Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.background,
                contentColor = MaterialTheme.colorScheme.onBackground,
                content = content,
            )
        }
    }
}
