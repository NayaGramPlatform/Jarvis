package org.nayagram.mirahai.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.nayagram.mirahai.R
import org.nayagram.mirahai.data.AssistantPersona

/**
 * Renders the real Mirah AI logo for MIRAH, and distinct metallic emblem badges
 * for AZIR AI and MAYA AI until separate character logos are supplied.
 */
@Composable
fun PersonaAvatarBadge(
    persona: AssistantPersona,
    size: Dp = 44.dp,
    modifier: Modifier = Modifier
) {
    when (persona) {
        AssistantPersona.MIRAH -> {
            Box(
                modifier = modifier
                    .size(size)
                    .clip(CircleShape)
                    .border(1.2.dp, Color(0xFF22D3EE).copy(alpha = 0.85f), CircleShape)
            ) {
                Image(
                    painter = painterResource(R.drawable.mirah_logo),
                    contentDescription = "Mirah AI Logo",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
        AssistantPersona.AZIR -> {
            Box(
                modifier = modifier
                    .size(size)
                    .clip(CircleShape)
                    .background(
                        Brush.linearGradient(
                            listOf(Color(0xFF1D4ED8), Color(0xFF06B6D4))
                        )
                    )
                    .border(1.2.dp, Color(0xFF7DD3FC), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "AZ",
                    color = Color.White,
                    fontSize = (size.value * 0.34f).sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.6.sp
                )
            }
        }
        AssistantPersona.JARIF -> {
            Box(
                modifier = modifier
                    .size(size)
                    .clip(CircleShape)
                    .background(
                        Brush.linearGradient(
                            listOf(Color(0xFF059669), Color(0xFF0EA5E9))
                        )
                    )
                    .border(1.2.dp, Color(0xFF6EE7B7), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "MY",
                    color = Color.White,
                    fontSize = (size.value * 0.34f).sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.6.sp
                )
            }
        }
    }
}
