package org.nayagram.mirahai.ui.components

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import org.nayagram.mirahai.data.BrandTypography
import org.nayagram.mirahai.ui.theme.LocalJarvisPalette

/**
 * Refined brand wordmark rendering "Mirah AI" (never harsh all-caps "MIRAH AI")
 * with balanced Royal Blue primary typography and restrained Cyan-to-Emerald "AI"
 * accent contrast tuned for both Light and Dark glass themes.
 */
@Composable
fun MirahBrandTitle(
    rawName: String,
    modifier: Modifier = Modifier,
    fontSize: TextUnit = 16.sp,
    fontWeight: FontWeight = FontWeight.Bold
) {
    val palette = LocalJarvisPalette.current
    val (primaryWord, suffixWord) = BrandTypography.splitBrandParts(rawName)
    val primaryColor = if (palette.isDark) Color(0xFF93C5FD) else Color(0xFF1D4ED8)
    val suffixBrush = Brush.linearGradient(
        colors = if (palette.isDark) {
            listOf(Color(0xFF22D3EE), Color(0xFF34D399))
        } else {
            listOf(Color(0xFF0891B2), Color(0xFF059669))
        }
    )

    val styled = buildAnnotatedString {
        withStyle(
            SpanStyle(
                color = primaryColor,
                fontWeight = fontWeight,
                letterSpacing = (-0.2).sp
            )
        ) {
            append(primaryWord)
        }
        if (suffixWord.isNotBlank()) {
            append(' ')
            withStyle(
                SpanStyle(
                    brush = suffixBrush,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.2.sp
                )
            ) {
                append(suffixWord)
            }
        }
    }

    Text(
        text = styled,
        fontSize = fontSize,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
    )
}
