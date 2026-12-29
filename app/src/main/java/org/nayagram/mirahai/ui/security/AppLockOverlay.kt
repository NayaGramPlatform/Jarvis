package org.nayagram.mirahai.ui.security

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.nayagram.mirahai.R

@Composable
fun AppLockOverlay(
    title: String = "Mirah AI Protected",
    subtitle: String = "Verify your identity to continue",
    hasPin: Boolean,
    biometricAvailable: Boolean,
    onVerifyPin: (String) -> Boolean,
    onRequestBiometric: () -> Unit,
    onUnlocked: () -> Unit,
    onCancel: (() -> Unit)? = null
) {
    var entered by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(biometricAvailable) {
        if (biometricAvailable) onRequestBiometric()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF040D1C), Color(0xFF06152B), Color(0xFF020712))))
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Image(
                painter = painterResource(R.drawable.mirah_logo),
                contentDescription = "Mirah AI",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(74.dp)
                    .clip(CircleShape)
                    .border(2.dp, Color(0xFF22D3EE), CircleShape)
            )
            Text(title, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Text(subtitle, color = Color(0xFF94A3B8), fontSize = 13.sp)

            if (hasPin) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(vertical = 8.dp)) {
                    repeat(6) { idx ->
                        val filled = idx < entered.length
                        Box(
                            modifier = Modifier
                                .size(14.dp)
                                .clip(CircleShape)
                                .background(if (filled) Color(0xFF22D3EE) else Color(0xFF1E293B))
                                .border(1.dp, Color(0xFF38BDF8).copy(alpha = 0.5f), CircleShape)
                        )
                    }
                }
                if (errorMsg != null) {
                    Text(errorMsg.orEmpty(), color = Color(0xFFFCA5A5), fontSize = 13.sp, fontWeight = FontWeight.Medium)
                }
                val rows = listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf("C", "0", "OK"))
                rows.forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        row.forEach { key ->
                            Box(
                                modifier = Modifier
                                    .size(width = 76.dp, height = 56.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(if (key == "OK") Color(0xFF0284C7) else Color(0xFF0D2548))
                                    .border(1.dp, Color(0xFF22D3EE).copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                                    .clickable {
                                        errorMsg = null
                                        when (key) {
                                            "C" -> entered = entered.dropLast(1)
                                            "OK" -> {
                                                if (onVerifyPin(entered)) {
                                                    entered = ""
                                                    onUnlocked()
                                                } else {
                                                    entered = ""
                                                    errorMsg = "Incorrect PIN. Try again."
                                                }
                                            }
                                            else -> if (entered.length < 6) entered += key
                                        }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(key, color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(4.dp))
            if (biometricAvailable) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.8f)
                        .heightIn(min = 50.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Brush.horizontalGradient(listOf(Color(0xFF059669), Color(0xFF10B981))))
                        .clickable { onRequestBiometric() },
                    contentAlignment = Alignment.Center
                ) {
                    Text("Use Biometrics", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }
            }
            if (onCancel != null) {
                Box(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clickable { onCancel() }
                        .padding(horizontal = 18.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Cancel", color = Color(0xFF94A3B8), fontSize = 14.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
    }
}
