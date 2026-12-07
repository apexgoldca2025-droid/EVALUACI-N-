package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

@Immutable
data class QuizSemanticColors(
    val correct: Color,
    val correctContainer: Color,
    val onCorrectContainer: Color,
    val wrong: Color,
    val wrongContainer: Color,
    val onWrongContainer: Color,
    val gold: Color,
    val goldContainer: Color
)

private val LightQuizSemanticColors = QuizSemanticColors(
    correct = AnswerCorrectGreen,
    correctContainer = AnswerCorrectContainer,
    onCorrectContainer = AnswerCorrectBorder,
    wrong = AnswerWrongRed,
    wrongContainer = AnswerWrongContainer,
    onWrongContainer = AnswerWrongBorder,
    gold = AmberTertiary,
    goldContainer = AmberContainer
)

private val DarkQuizSemanticColors = QuizSemanticColors(
    correct = Color(0xFF4ADE80),
    correctContainer = Color(0xFF14532D),
    onCorrectContainer = Color(0xFFDCFCE7),
    wrong = Color(0xFFF87171),
    wrongContainer = Color(0xFF7F1D1D),
    onWrongContainer = Color(0xFFFEE2E2),
    gold = Color(0xFFFBBF24),
    goldContainer = Color(0xFF78350F)
)

val LocalQuizColors = staticCompositionLocalOf { LightQuizSemanticColors }

private val DarkColorScheme = darkColorScheme(
    primary = DarkIndigoPrimary,
    onPrimary = IndigoPrimary,
    primaryContainer = DarkIndigoContainer,
    onPrimaryContainer = IndigoContainer,
    secondary = Color(0xFF5EEAD4),
    onSecondary = Color(0xFF042F2E),
    secondaryContainer = Color(0xFF115E59),
    onSecondaryContainer = TealContainer,
    tertiary = Color(0xFFFBBF24),
    background = DarkBackground,
    onBackground = DarkOnSurface,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    outline = Color(0xFF334155)
)

private val LightColorScheme = lightColorScheme(
    primary = IndigoPrimary,
    onPrimary = Color.White,
    primaryContainer = IndigoContainer,
    onPrimaryContainer = OnIndigoContainer,
    secondary = TealSecondary,
    onSecondary = Color.White,
    secondaryContainer = TealContainer,
    onSecondaryContainer = OnTealContainer,
    tertiary = AmberTertiary,
    onTertiary = Color.White,
    tertiaryContainer = AmberContainer,
    onTertiaryContainer = OnAmberContainer,
    background = SlateBackground,
    onBackground = SlateOnSurface,
    surface = PureWhiteSurface,
    onSurface = SlateOnSurface,
    surfaceVariant = SlateSurfaceVariant,
    onSurfaceVariant = SlateOnSurfaceVariant,
    outline = SlateOutline
)

@Composable
fun QuizAulaTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val semanticColors = if (darkTheme) DarkQuizSemanticColors else LightQuizSemanticColors

    CompositionLocalProvider(LocalQuizColors provides semanticColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content
        )
    }
}
