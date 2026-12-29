package org.nayagram.mirahai.ui.settings

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import org.nayagram.mirahai.agent.AgentActionRisk
import org.nayagram.mirahai.agent.AndroidActionRegistry
import org.nayagram.mirahai.agent.ExternalIntegrationCatalog
import org.nayagram.mirahai.agent.ExternalIntegrationManager
import org.nayagram.mirahai.service.JarvisAccessibilityService
import org.nayagram.mirahai.tools.PermissionDiagnostics
import org.nayagram.mirahai.ui.components.MirahGlassBackground
import org.nayagram.mirahai.ui.components.MirahGlassCard
import org.nayagram.mirahai.ui.components.MirahSecondaryButton
import org.nayagram.mirahai.ui.components.MirahSectionHeader
import org.nayagram.mirahai.ui.theme.JarvisRadii
import org.nayagram.mirahai.ui.theme.JarvisTypography
import org.nayagram.mirahai.ui.theme.LocalJarvisPalette

/**
 * Interactive Phase 6 Capability Dashboard showing real device permissions,
 * registered actions, connected vs unconnected integrations, and manual
 * Android Settings recovery actions.
 */
@Composable
fun CapabilityDashboardScreen(
    hasApiKey: Boolean,
    firebaseLiveEnabled: Boolean,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val palette = LocalJarvisPalette.current
    var refreshKey by remember { mutableIntStateOf(0) }
    var feedback by remember { mutableStateOf<String?>(null) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        refreshKey++
        feedback = if (granted) "Permission granted ✓" else "Permission denied — you can enable it anytime in App Settings."
    }

    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refreshKey++
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }

    val mic = remember(context, refreshKey) { isGranted(context, Manifest.permission.RECORD_AUDIO) }
    val notifications = remember(context, refreshKey) {
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || isGranted(context, Manifest.permission.POST_NOTIFICATIONS)
    }
    val contacts = remember(context, refreshKey) { isGranted(context, Manifest.permission.READ_CONTACTS) }
    val calls = remember(context, refreshKey) { isGranted(context, Manifest.permission.CALL_PHONE) }
    val accessibility = remember(context, refreshKey) { JarvisAccessibilityService.isEnabled(context) }

    val allActions = remember { AndroidActionRegistry.ACTIONS }
    val confirmActions = remember { allActions.filter { it.risk == AgentActionRisk.EXTERNAL_COMMUNICATION } }

    MirahGlassBackground(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            SettingsTopBar(title = "Capabilities", backLabel = "Done", onBack = onBack)

            // Summary Header Card
            MirahGlassCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(JarvisRadii.xl), contentPadding = 18.dp) {
                Text("Real Device Readiness", style = JarvisTypography.caption, color = palette.accent)
                Spacer(Modifier.height(4.dp))
                Text("${allActions.size} registered actions", style = JarvisTypography.titleLight.copy(fontSize = 22.sp), color = palette.primary)
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Every status below reflects actual Android permission and integration state on this device. Unsupported external actions are labeled honestly.",
                    style = JarvisTypography.bodyMuted,
                    color = palette.secondary
                )
            }

            feedback?.let { msg ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.surfaceElevated)
                        .border(1.dp, palette.accent.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Text(msg, fontSize = 13.sp, color = palette.primary, fontWeight = FontWeight.Medium)
                }
            }

            // Runtime Permissions
            MirahSectionHeader(title = "Required Permissions", subtitle = "Grant only what you need — revoke anytime.")
            MirahGlassCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(JarvisRadii.lg), contentPadding = 16.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    PermissionItem(
                        title = "Microphone",
                        granted = mic,
                        detail = PermissionDiagnostics.forPermission(Manifest.permission.RECORD_AUDIO, "voice commands").reason,
                        actionLabel = "Grant",
                        onAction = { permissionLauncher.launch(Manifest.permission.RECORD_AUDIO) }
                    )
                    HairlineDivider()
                    PermissionItem(
                        title = "Contacts",
                        granted = contacts,
                        detail = PermissionDiagnostics.forPermission(Manifest.permission.READ_CONTACTS, "contact lookup & messaging").reason,
                        actionLabel = "Grant",
                        onAction = { permissionLauncher.launch(Manifest.permission.READ_CONTACTS) }
                    )
                    HairlineDivider()
                    PermissionItem(
                        title = "Phone Calls",
                        granted = calls,
                        detail = PermissionDiagnostics.forPermission(Manifest.permission.CALL_PHONE, "calling contacts").reason,
                        actionLabel = "Grant",
                        onAction = { permissionLauncher.launch(Manifest.permission.CALL_PHONE) }
                    )
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        HairlineDivider()
                        PermissionItem(
                            title = "Notifications",
                            granted = notifications,
                            detail = PermissionDiagnostics.forPermission(Manifest.permission.POST_NOTIFICATIONS, "background service controls").reason,
                            actionLabel = "Grant",
                            onAction = { permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }
                        )
                    }
                    HairlineDivider()
                    PermissionItem(
                        title = "Accessibility Service",
                        granted = accessibility,
                        detail = PermissionDiagnostics.forPermission("BIND_ACCESSIBILITY_SERVICE", "screen inspection & interaction").reason,
                        actionLabel = "Open Settings",
                        onAction = {
                            runCatching {
                                context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                            }
                        }
                    )
                }
            }

            // Quick Android Settings Navigation
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MirahSecondaryButton(
                    text = "App Permissions",
                    modifier = Modifier.weight(1f),
                    onClick = {
                        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                            data = Uri.fromParts("package", context.packageName, null)
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        runCatching { context.startActivity(intent) }
                    }
                )
                MirahSecondaryButton(
                    text = "Accessibility",
                    modifier = Modifier.weight(1f),
                    onClick = {
                        runCatching {
                            context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        }
                    }
                )
            }

            // AI Connection
            MirahSectionHeader(title = "AI Provider Status")
            MirahGlassCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(JarvisRadii.lg), contentPadding = 16.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatusLine(
                        title = "AI Credential",
                        status = if (hasApiKey || firebaseLiveEnabled) "Configured" else "Missing",
                        ok = hasApiKey || firebaseLiveEnabled,
                        detail = "Local configuration check only; actual network connectivity is verified during sessions."
                    )
                    HairlineDivider()
                    StatusLine(
                        title = "Firebase Live (Beta)",
                        status = if (firebaseLiveEnabled) "Selected" else "Off",
                        ok = firebaseLiveEnabled,
                        detail = "Automatically falls back to your saved Gemini API key if unavailable."
                    )
                }
            }

            // Confirmation Policy
            MirahSectionHeader(
                title = "Always Require Confirmation",
                subtitle = "These actions always display the exact recipient, message, or comment before running."
            )
            MirahGlassCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(JarvisRadii.lg), contentPadding = 16.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    confirmActions.forEachIndexed { idx, action ->
                        if (idx > 0) HairlineDivider()
                        StatusLine(
                            title = action.name.replace('_', ' ').replaceFirstChar { it.uppercase() },
                            status = "Confirm Required",
                            ok = true,
                            detail = action.description
                        )
                    }
                }
            }

            // External Integrations
            MirahSectionHeader(title = "External Integrations", subtitle = "Honest connection status for third-party platforms.")
            MirahGlassCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(JarvisRadii.lg), contentPadding = 16.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    ExternalIntegrationCatalog.all().forEachIndexed { idx, descriptor ->
                        if (idx > 0) HairlineDivider()
                        val connected = ExternalIntegrationCatalog.isConnected(descriptor.provider)
                        StatusLine(
                            title = descriptor.displayName,
                            status = ExternalIntegrationManager.statusLabel(descriptor.connectionState),
                            ok = connected,
                            detail = descriptor.note
                        )
                    }
                }
            }

            Text(
                text = "Security & Play Policy: Mirah AI does not request restricted background SMS permissions (SEND_SMS) or claim unrestricted control over third-party apps. Messages remain drafts unless sent by you, and comments are copied for your review.",
                style = JarvisTypography.caption,
                color = palette.muted,
                modifier = Modifier.padding(bottom = 14.dp)
            )
        }
    }
}

@Composable
private fun PermissionItem(
    title: String,
    granted: Boolean,
    detail: String,
    actionLabel: String,
    onAction: () -> Unit
) {
    val palette = LocalJarvisPalette.current
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(title, style = JarvisTypography.bodyLight.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold), color = palette.primary)
            if (granted) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(JarvisRadii.pill))
                        .background(palette.emerald.copy(alpha = if (palette.isDark) 0.24f else 0.14f))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text("Enabled ✓", color = palette.emerald, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            } else {
                Box(
                    modifier = Modifier
                        .heightIn(min = 34.dp)
                        .clip(RoundedCornerShape(JarvisRadii.pill))
                        .background(palette.accent)
                        .clickable(role = Role.Button) { onAction() }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(actionLabel, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        Text(detail, style = JarvisTypography.caption, color = palette.secondary)
    }
}

@Composable
private fun StatusLine(title: String, status: String, ok: Boolean, detail: String) {
    val palette = LocalJarvisPalette.current
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = palette.primary, modifier = Modifier.weight(1f))
            Text(
                text = status,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (ok) palette.emerald else palette.muted
            )
        }
        Text(detail, style = JarvisTypography.caption, color = palette.secondary)
    }
}

private fun isGranted(context: Context, permission: String) =
    ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
