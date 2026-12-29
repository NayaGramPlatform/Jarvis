package org.nayagram.mirahai.tools

/**
 * Capability-specific Android permission & sandbox diagnosis.
 * Never returns a vague "permission denied" message: always names the exact
 * missing capability, plain-language reason, and legitimate recovery step.
 */
data class PermissionDiagnosis(
    val permissionKey: String,
    val title: String,
    val reason: String,
    val requiresManualSettings: Boolean,
    val settingsHint: String
)

object PermissionDiagnostics {
    fun forPermission(permission: String, requestedAction: String): PermissionDiagnosis =
        when (permission.substringAfterLast('.')) {
            "RECORD_AUDIO" -> PermissionDiagnosis(
                permissionKey = "RECORD_AUDIO",
                title = "Microphone Access",
                reason = "Needed to hear your voice for '$requestedAction'.",
                requiresManualSettings = false,
                settingsHint = "Allow Microphone when prompted, or enable it in App Settings → Permissions."
            )
            "READ_CONTACTS" -> PermissionDiagnosis(
                permissionKey = "READ_CONTACTS",
                title = "Contacts Access",
                reason = "Needed to find the exact recipient for '$requestedAction' without guessing.",
                requiresManualSettings = false,
                settingsHint = "Allow Contacts when prompted, or provide the exact phone number."
            )
            "CALL_PHONE" -> PermissionDiagnosis(
                permissionKey = "CALL_PHONE",
                title = "Phone Call Permission",
                reason = "Needed to start the call directly. Without it, Mirah opens the Dialer for you to tap Call.",
                requiresManualSettings = false,
                settingsHint = "Allow Phone permission or tap Call inside the opened Dialer."
            )
            "POST_NOTIFICATIONS" -> PermissionDiagnosis(
                permissionKey = "POST_NOTIFICATIONS",
                title = "Notifications Permission",
                reason = "Needed on Android 13+ to show background wake-word and live session controls.",
                requiresManualSettings = false,
                settingsHint = "Enable Notifications in App Settings → Notifications."
            )
            "BIND_ACCESSIBILITY_SERVICE" -> PermissionDiagnosis(
                permissionKey = "BIND_ACCESSIBILITY_SERVICE",
                title = "Accessibility Service",
                reason = "Needed for '$requestedAction' to inspect labels or interact with the visible screen.",
                requiresManualSettings = true,
                settingsHint = "Open Android Settings → Accessibility → Mirah AI and enable it manually."
            )
            "SEND_SMS" -> PermissionDiagnosis(
                permissionKey = "SEND_SMS",
                title = "Direct SMS Sending (Play Policy Restricted)",
                reason = "Mirah AI does not request restricted background SMS permissions to comply with Google Play policy.",
                requiresManualSettings = true,
                settingsHint = "Mirah prepares the exact SMS draft in your Messages app so you can review and tap Send."
            )
            else -> PermissionDiagnosis(
                permissionKey = permission,
                title = permission.substringAfterLast('.'),
                reason = "Required for '$requestedAction'.",
                requiresManualSettings = true,
                settingsHint = "Check Android App Settings → Permissions for this capability."
            )
        }

    fun formatHint(permission: String, requestedAction: String): String {
        val d = forPermission(permission, requestedAction)
        return "${d.title} is missing. ${d.reason} ${d.settingsHint}"
    }
}
