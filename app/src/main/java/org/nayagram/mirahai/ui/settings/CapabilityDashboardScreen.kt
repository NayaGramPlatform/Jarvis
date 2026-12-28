package org.nayagram.mirahai.ui.settings

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import org.nayagram.mirahai.agent.ExternalIntegrationCatalog
import org.nayagram.mirahai.agent.ExternalIntegrationManager
import org.nayagram.mirahai.service.JarvisAccessibilityService
import org.nayagram.mirahai.ui.theme.JarvisTypography
import org.nayagram.mirahai.ui.theme.LocalJarvisPalette

/** Reports locally observable readiness, not guaranteed third-party task success. */
@Composable
fun CapabilityDashboardScreen(hasApiKey: Boolean, firebaseLiveEnabled: Boolean, onBack: () -> Unit) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    var refreshKey by remember { mutableIntStateOf(0) }
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refreshKey++
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    val mic = remember(context, refreshKey) { granted(context, Manifest.permission.RECORD_AUDIO) }
    val notifications = remember(context, refreshKey) {
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || granted(context, Manifest.permission.POST_NOTIFICATIONS)
    }
    val contacts = remember(context, refreshKey) { granted(context, Manifest.permission.READ_CONTACTS) }
    val calls = remember(context, refreshKey) { granted(context, Manifest.permission.CALL_PHONE) }
    val accessibility = remember(context, refreshKey) { JarvisAccessibilityService.isEnabled(context) }
    val palette = LocalJarvisPalette.current

    Column(Modifier.fillMaxSize().background(palette.background).safeDrawingPadding()
        .verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 12.dp)) {
        SettingsTopBar(title = "capability dashboard", backLabel = "back", onBack = onBack)
        Spacer(Modifier.height(12.dp))
        Column(Modifier.fillMaxWidth().background(palette.surface, RoundedCornerShape(20.dp))
            .border(1.dp, palette.divider, RoundedCornerShape(20.dp)).padding(18.dp)) {
            Text("MIRAH READINESS", style = JarvisTypography.statusMono.copy(fontSize = 9.sp), color = palette.cyan)
            Spacer(Modifier.height(8.dp))
            Text("Know what is available.", style = JarvisTypography.titleLight.copy(fontSize = 21.sp), color = palette.primary)
            Spacer(Modifier.height(6.dp))
            Text("These statuses are checked on this device. They do not guarantee that another app or online service will accept an action.",
                style = JarvisTypography.bodyLight.copy(fontSize = 12.sp), color = palette.secondary)
        }
        Spacer(Modifier.height(20.dp))
        Text("DEVICE ACCESS", style = JarvisTypography.statusMono.copy(fontSize = 9.sp), color = palette.cyan)
        Spacer(Modifier.height(6.dp))
        CapabilityRow("microphone", state(mic), "Required for live voice and wake-word listening.")
        CapabilityRow("notifications", if (Build.VERSION.SDK_INT < 33) "not required" else state(notifications), "Android 13+ runtime notification permission.")
        CapabilityRow("accessibility service", state(accessibility), "Enables supported screen inspection and interaction after you enable it in Android Settings.")
        CapabilityRow("contacts", state(contacts), "Permission state only; a contact-search integration is not currently connected.")
        CapabilityRow("phone calls", state(calls), "Permission alone does not enable calling; the call tool remains unavailable pending trusted confirmation.")
        Spacer(Modifier.height(20.dp))
        Text("AI CONNECTION", style = JarvisTypography.statusMono.copy(fontSize = 9.sp), color = palette.cyan)
        Spacer(Modifier.height(6.dp))
        CapabilityRow("AI credential", if (hasApiKey || firebaseLiveEnabled) "configured" else "not configured",
            "Local configuration only; provider authentication and network access are not tested here.")
        CapabilityRow("Firebase Live", if (firebaseLiveEnabled) "selected" else "not selected",
            "Selection does not guarantee Firebase, App Check, network, or live-session health.")
        Spacer(Modifier.height(20.dp))
        Text("EXTERNAL SERVICES", style = JarvisTypography.statusMono.copy(fontSize = 9.sp), color = palette.cyan)
        Spacer(Modifier.height(6.dp))
        ExternalIntegrationCatalog.all().forEach { descriptor ->
            CapabilityRow(
                title = descriptor.displayName,
                value = ExternalIntegrationManager.statusLabel(descriptor.connectionState).lowercase(),
                detail = descriptor.note
            )
        }
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth().clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
            runCatching { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }.padding(vertical = 18.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("open Android accessibility settings", style = JarvisTypography.bodyLight, color = palette.primary)
            Text("open", style = JarvisTypography.statusMono, color = palette.accent)
        }
        HairlineDivider()
        Text("Never share passwords, PINs, OTPs, or recovery codes in chat. Sensitive account and payment flows remain out of scope.",
            style = JarvisTypography.bodyLight.copy(fontSize = 11.sp), color = palette.secondary,
            modifier = Modifier.padding(vertical = 16.dp))
    }
}

@Composable
private fun CapabilityRow(title: String, value: String, detail: String) {
    val palette = LocalJarvisPalette.current
    Column(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = JarvisTypography.bodyLight, color = palette.primary)
            Text(value, style = JarvisTypography.statusMono.copy(fontSize = 10.sp), color = palette.accent)
        }
        Spacer(Modifier.height(4.dp))
        Text(detail, style = JarvisTypography.bodyLight.copy(fontSize = 11.sp), color = palette.secondary)
        Spacer(Modifier.height(8.dp))
        HairlineDivider()
    }
}
private fun granted(context: Context, permission: String) =
    ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
private fun state(enabled: Boolean) = if (enabled) "enabled" else "not enabled"
