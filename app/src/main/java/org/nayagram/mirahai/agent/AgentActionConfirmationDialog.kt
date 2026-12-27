package org.nayagram.mirahai.agent

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * Trusted, visible confirmation surface for a single pending agent action.
 *
 * The caller must obtain [pending] from OneShotApprovalGate.stage(). The
 * approval ID must be held only by the app and passed to the gate from the
 * button callback; it must never be included in model-visible tool arguments.
 */
@Composable
fun AgentActionConfirmationDialog(
    pending: OneShotApprovalGate.PendingApproval?,
    onApprove: (approvalId: String) -> Unit,
    onCancel: (approvalId: String) -> Unit,
) {
    val request = pending ?: return

    AlertDialog(
        onDismissRequest = { onCancel(request.approvalId) },
        title = {
            Text(
                text = "Allow Jarvis to perform this action?",
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = request.displayDescription,
                    style = MaterialTheme.typography.bodyLarge,
                )
                Text(
                    text = "This approval applies only to this exact action and expires automatically.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onApprove(request.approvalId) }) {
                Text("Approve")
            }
        },
        dismissButton = {
            TextButton(onClick = { onCancel(request.approvalId) }) {
                Text("Cancel")
            }
        },
    )
}
