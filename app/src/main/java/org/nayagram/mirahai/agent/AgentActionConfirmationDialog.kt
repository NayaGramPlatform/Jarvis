package org.nayagram.mirahai.agent

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import org.nayagram.mirahai.ui.theme.JarvisRadii
import org.nayagram.mirahai.ui.theme.LocalJarvisPalette

/**
 * Trusted, visible confirmation surface for a single pending agent action.
 * Shows the exact recipient/message or platform/comment preview when present
 * so the user verifies every character before approving.
 */
@Composable
fun AgentActionConfirmationDialog(
    pending: OneShotApprovalGate.PendingApproval?,
    onApprove: (approvalId: String) -> Unit,
    onCancel: (approvalId: String) -> Unit,
) {
    val request = pending ?: return
    val palette = LocalJarvisPalette.current
    AlertDialog(
        onDismissRequest = { onCancel(request.approvalId) },
        containerColor = palette.surface,
        titleContentColor = palette.primary,
        textContentColor = palette.secondary,
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = false,
        ),
        title = {
            Text(
                text = "Confirm action?",
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = palette.primary
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = request.displayDescription,
                    fontSize = 15.sp,
                    lineHeight = 22.sp,
                    fontWeight = FontWeight.Medium,
                    color = palette.primary
                )
                request.exactContentPreview?.takeIf { it.isNotBlank() }?.let { preview ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(JarvisRadii.sm))
                            .background(palette.surfaceElevated)
                            .border(1.dp, palette.accent.copy(alpha = 0.35f), RoundedCornerShape(JarvisRadii.sm))
                            .padding(12.dp)
                    ) {
                        Text(
                            text = preview,
                            fontSize = 14.sp,
                            lineHeight = 20.sp,
                            color = palette.primary
                        )
                    }
                }
                Text(
                    text = "This approval applies once to this exact action and expires automatically.",
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                    color = palette.muted
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onApprove(request.approvalId) }) {
                Text("Approve", color = palette.accent, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = { onCancel(request.approvalId) }) {
                Text("Cancel", color = palette.secondary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            }
        },
    )
}
