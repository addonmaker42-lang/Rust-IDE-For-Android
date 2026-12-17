package com.rustide.android.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontStyle
import com.rustide.android.core.TokenKind

@Immutable
class SyntaxPalette(
    val background: Color,
    val plain: Color,
    val gutter: Color,
    val cursor: Color,
    val flash: Color,
    colors: Map<TokenKind, Color>,
) {
    private val styles: Map<TokenKind, SpanStyle> = colors.mapValues { (kind, color) ->
        SpanStyle(
            color = color,
            fontStyle = if (kind == TokenKind.Comment || kind == TokenKind.DocComment) FontStyle.Italic else null,
        )
    }

    fun style(kind: TokenKind): SpanStyle = styles.getValue(kind)
}

private val DarkPalette = SyntaxPalette(
    background = Color(0xFF1B1E24),
    plain = Color(0xFFD7DAE0),
    gutter = Color(0xFF5C6370),
    cursor = Color(0xFFFF8A50),
    flash = Color(0x33E06C75),
    colors = mapOf(
        TokenKind.Keyword to Color(0xFFC678DD),
        TokenKind.Type to Color(0xFFE5C07B),
        TokenKind.Constant to Color(0xFFD19A66),
        TokenKind.Function to Color(0xFF61AFEF),
        TokenKind.Macro to Color(0xFF56B6C2),
        TokenKind.Str to Color(0xFF98C379),
        TokenKind.Char to Color(0xFF98C379),
        TokenKind.Lifetime to Color(0xFFE06C75),
        TokenKind.Number to Color(0xFFD19A66),
        TokenKind.Comment to Color(0xFF7F848E),
        TokenKind.DocComment to Color(0xFF8E9AAF),
        TokenKind.Attribute to Color(0xFFABB2BF),
    ),
)

private val LightPalette = SyntaxPalette(
    background = Color(0xFFFAFAFA),
    plain = Color(0xFF383A42),
    gutter = Color(0xFFA0A1A7),
    cursor = Color(0xFFB7410E),
    flash = Color(0x33E45649),
    colors = mapOf(
        TokenKind.Keyword to Color(0xFFA626A4),
        TokenKind.Type to Color(0xFFB07A00),
        TokenKind.Constant to Color(0xFF986801),
        TokenKind.Function to Color(0xFF4078F2),
        TokenKind.Macro to Color(0xFF0184BC),
        TokenKind.Str to Color(0xFF50A14F),
        TokenKind.Char to Color(0xFF50A14F),
        TokenKind.Lifetime to Color(0xFFE45649),
        TokenKind.Number to Color(0xFF986801),
        TokenKind.Comment to Color(0xFFA0A1A7),
        TokenKind.DocComment to Color(0xFF7C8793),
        TokenKind.Attribute to Color(0xFF696C77),
    ),
)

val LocalSyntaxPalette = staticCompositionLocalOf { DarkPalette }

private val DarkScheme = darkColorScheme(
    primary = Color(0xFFFF8A50),
    onPrimary = Color(0xFF3A1500),
    secondary = Color(0xFF61AFEF),
    background = Color(0xFF16181D),
    surface = Color(0xFF16181D),
)

private val LightScheme = lightColorScheme(
    primary = Color(0xFFB7410E),
    onPrimary = Color(0xFFFFFFFF),
    secondary = Color(0xFF4078F2),
    background = Color(0xFFFBF8F6),
    surface = Color(0xFFFBF8F6),
)

@Composable
fun RustIdeTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    CompositionLocalProvider(LocalSyntaxPalette provides if (dark) DarkPalette else LightPalette) {
        MaterialTheme(colorScheme = if (dark) DarkScheme else LightScheme, content = content)
    }
}
