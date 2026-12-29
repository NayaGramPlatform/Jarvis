package org.nayagram.mirahai.ui.settings

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import org.nayagram.mirahai.agent.ExternalIntegrationCatalog
import org.nayagram.mirahai.agent.ExternalIntegrationManager
import org.nayagram.mirahai.agent.IntegrationActionType
import org.nayagram.mirahai.agent.IntegrationCapabilityItem
import org.nayagram.mirahai.agent.IntegrationConnectionState
import org.nayagram.mirahai.agent.IntegrationProvider
import org.nayagram.mirahai.agent.IntegrationProviderViewState
import org.nayagram.mirahai.service.JarvisAccessibilityService
import org.nayagram.mirahai.ui.theme.JarvisTypography
import org.nayagram.mirahai.ui.theme.LocalJarvisPalette

private enum class IntegrationFilter(val label: String) {
    ALL("all"),
    CONNECTED("connected"),
    NOT_CONNECTED("not connected"),
    ELIGIBILITY("eligibility"),
    NOT_SUPPORTED("not supported"),
}

/**
 * Dedicated Unified External Integration Manager screen.
 *
 * Uses [ExternalIntegrationCatalog] via [ExternalIntegrationManager] as the
 * single source of truth. Never shows CONNECTED without a real verified adapter
 * and never exposes secrets, bot tokens, or fake connection controls.
 */
@Composable
fun IntegrationManagerScreen(
    onBack: () -> Unit,
) {
    val palette = LocalJarvisPalette.current
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var isRefreshing by remember { mutableStateOf(false) }
    var installedPackages by remember { mutableStateOf(findInstalledIntegrationPackages(context)) }
    var accessibilityEnabled by remember { mutableStateOf(JarvisAccessibilityService.isEnabled(context)) }
    var activeFilter by remember { mutableStateOf(IntegrationFilter.ALL) }
    var expandedProviders by remember { mutableStateOf(setOf<IntegrationProvider>()) }
    var actionFeedback by remember { mutableStateOf<String?>(null) }

    fun refreshLocalState() {
        isRefreshing = true
        installedPackages = findInstalledIntegrationPackages(context)
        accessibilityEnabled = JarvisAccessibilityService.isEnabled(context)
        isRefreshing = false
    }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshLocalState()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val descriptors = remember { ExternalIntegrationCatalog.all() }
    val summary = remember(descriptors) { ExternalIntegrationManager.statusSummary(descriptors) }
    val allItems = remember(descriptors, installedPackages, accessibilityEnabled) {
        ExternalIntegrationManager.buildItems(
            installedPackages = installedPackages,
            accessibilityEnabled = accessibilityEnabled,
            descriptors = descriptors,
        )
    }

    val visibleItems = remember(allItems, activeFilter) {
        when (activeFilter) {
            IntegrationFilter.ALL -> allItems
            IntegrationFilter.CONNECTED -> allItems.filter {
                it.descriptor.connectionState == IntegrationConnectionState.CONNECTED
            }
            IntegrationFilter.NOT_CONNECTED -> allItems.filter {
                it.descriptor.connectionState == IntegrationConnectionState.NOT_CONNECTED
            }
            IntegrationFilter.ELIGIBILITY -> allItems.filter {
                it.descriptor.connectionState == IntegrationConnectionState.ELIGIBILITY_REQUIRED
            }
            IntegrationFilter.NOT_SUPPORTED -> allItems.filter {
                it.descriptor.connectionState == IntegrationConnectionState.NOT_SUPPORTED
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 12.dp),
    ) {
        SettingsTopBar(title = "integrations", backLabel = "back", onBack = onBack)
        Spacer(modifier = Modifier.height(10.dp))

        // Summary hero card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.surface, RoundedCornerShape(22.dp))
                .border(1.dp, palette.divider, RoundedCornerShape(22.dp))
                .padding(18.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "EXTERNAL INTEGRATIONS",
                    style = JarvisTypography.statusMono.copy(fontSize = 11.sp),
                    color = palette.cyan,
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .border(1.dp, palette.divider, RoundedCornerShape(10.dp))
                        .clickable(role = Role.Button) {
                            actionFeedback = null
                            refreshLocalState()
                        }
                        .heightIn(min = 36.dp)
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                        .semantics { contentDescription = "Refresh local integration availability" },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (isRefreshing) "checking..." else "refresh",
                        style = JarvisTypography.statusMono.copy(fontSize = 11.sp),
                        color = palette.accent,
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Honest service connections.",
                style = JarvisTypography.titleLight.copy(fontSize = 21.sp),
                color = palette.primary,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "No external account adapter is connected yet. Local app launch checks run on this device and never prove remote access or message delivery.",
                style = JarvisTypography.bodyLight.copy(fontSize = 12.sp, lineHeight = 18.sp),
                color = palette.secondary,
            )
            Spacer(modifier = Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SummaryStatBox(
                    label = "connected",
                    value = summary.connectedCount.toString(),
                    highlight = summary.connectedCount > 0,
                    modifier = Modifier.weight(1f),
                )
                SummaryStatBox(
                    label = "not connected",
                    value = summary.notConnectedCount.toString(),
                    highlight = false,
                    modifier = Modifier.weight(1f),
                )
                SummaryStatBox(
                    label = "eligibility",
                    value = summary.eligibilityRequiredCount.toString(),
                    highlight = false,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        if (actionFeedback != null) {
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.surface, RoundedCornerShape(14.dp))
                    .border(1.dp, palette.cyan.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = actionFeedback.orEmpty(),
                    style = JarvisTypography.bodyLight.copy(fontSize = 12.sp, lineHeight = 17.sp),
                    color = palette.primary,
                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                )
                Text(
                    text = "dismiss",
                    style = JarvisTypography.statusMono.copy(fontSize = 11.sp),
                    color = palette.cyan,
                    modifier = Modifier
                        .clickable(role = Role.Button) { actionFeedback = null }
                        .padding(4.dp),
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Filter bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            IntegrationFilter.values().forEach { filter ->
                val isSelected = activeFilter == filter
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (isSelected) palette.accent.copy(alpha = 0.16f) else palette.surface)
                        .border(
                            width = 1.dp,
                            color = if (isSelected) palette.accent else palette.divider,
                            shape = RoundedCornerShape(14.dp),
                        )
                        .clickable(role = Role.Tab) { activeFilter = filter }
                        .heightIn(min = 40.dp)
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                        .semantics {
                            selected = isSelected
                            contentDescription = "Filter integrations by ${filter.label}"
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = filter.label,
                        style = JarvisTypography.statusMono.copy(fontSize = 11.sp),
                        color = if (isSelected) palette.primary else palette.secondary,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        when {
            isRefreshing -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 32.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(
                        color = palette.cyan,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(28.dp),
                    )
                }
            }
            visibleItems.isEmpty() -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(palette.surface, RoundedCornerShape(20.dp))
                        .border(1.dp, palette.divider, RoundedCornerShape(20.dp))
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = "no providers in this state",
                        style = JarvisTypography.statusMono.copy(fontSize = 11.sp),
                        color = palette.primary,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = when (activeFilter) {
                            IntegrationFilter.CONNECTED ->
                                "No external service has an active, verified provider adapter connected right now."
                            IntegrationFilter.NOT_SUPPORTED ->
                                "All listed providers are tracked as not connected or requiring official eligibility."
                            else ->
                                "Switch back to 'all' to view every tracked provider."
                        },
                        style = JarvisTypography.bodyLight.copy(fontSize = 12.sp, lineHeight = 18.sp),
                        color = palette.secondary,
                    )
                }
            }
            else -> {
                visibleItems.forEach { item ->
                    val provider = item.descriptor.provider
                    val expanded = provider in expandedProviders
                    ProviderCard(
                        item = item,
                        expanded = expanded,
                        onToggleRequirements = {
                            expandedProviders = if (expanded) {
                                expandedProviders - provider
                            } else {
                                expandedProviders + provider
                            }
                        },
                        onOpenApp = {
                            val opened = launchInstalledProviderApp(context, item.meta.launcherPackages)
                            actionFeedback = if (opened) {
                                ExternalIntegrationManager.openAppDisclaimer(item.descriptor.displayName)
                            } else {
                                "Could not open ${item.descriptor.displayName}. Verify the app is installed and enabled."
                            }
                        },
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                }
            }
        }

        Spacer(modifier = Modifier.height(4.dp))
        HairlineDivider()
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = "Security policy: Mirah never asks for passwords, PINs, OTPs, bot tokens, or personal access tokens in chat. Future external actions require least-privilege authorization, a full preview, and fresh one-time confirmation.",
            style = JarvisTypography.bodyLight.copy(fontSize = 11.sp, lineHeight = 16.sp),
            color = palette.secondary,
            modifier = Modifier.padding(bottom = 18.dp),
        )
    }
}

@Composable
private fun SummaryStatBox(
    label: String,
    value: String,
    highlight: Boolean,
    modifier: Modifier = Modifier,
) {
    val palette = LocalJarvisPalette.current
    Column(
        modifier = modifier
            .background(palette.background, RoundedCornerShape(14.dp))
            .border(
                width = 1.dp,
                color = if (highlight) palette.cyan else palette.divider,
                shape = RoundedCornerShape(14.dp),
            )
            .padding(horizontal = 10.dp, vertical = 10.dp),
    ) {
        Text(
            text = value,
            style = JarvisTypography.titleLight.copy(fontSize = 18.sp),
            color = if (highlight) palette.cyan else palette.primary,
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            style = JarvisTypography.statusMono.copy(fontSize = 11.sp, letterSpacing = 0.6.sp),
            color = palette.secondary,
        )
    }
}

@Composable
private fun ProviderCard(
    item: IntegrationProviderViewState,
    expanded: Boolean,
    onToggleRequirements: () -> Unit,
    onOpenApp: () -> Unit,
) {
    val palette = LocalJarvisPalette.current
    val descriptor = item.descriptor
    val meta = item.meta

    val stateAccent = when (descriptor.connectionState) {
        IntegrationConnectionState.CONNECTED -> palette.cyan
        IntegrationConnectionState.ELIGIBILITY_REQUIRED -> palette.accent
        IntegrationConnectionState.NOT_SUPPORTED -> palette.error
        IntegrationConnectionState.NOT_CONNECTED -> palette.secondary
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.surface, RoundedCornerShape(20.dp))
            .border(1.dp, palette.divider, RoundedCornerShape(20.dp))
            .padding(16.dp),
    ) {
        // Header row: icon badge + provider title + connection state badge
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .background(palette.background, RoundedCornerShape(12.dp))
                    .border(1.dp, palette.cyan.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                    .semantics { contentDescription = "${descriptor.displayName} icon" },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = meta.badgeCode,
                    style = JarvisTypography.statusMono.copy(
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.8.sp,
                    ),
                    color = palette.cyan,
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = descriptor.displayName,
                    style = JarvisTypography.titleLight.copy(fontSize = 17.sp),
                    color = palette.primary,
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = item.statusLabel,
                    style = JarvisTypography.statusMono.copy(fontSize = 11.sp, letterSpacing = 1.sp),
                    color = stateAccent,
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Catalog description (single source of truth)
        Text(
            text = descriptor.note,
            style = JarvisTypography.bodyLight.copy(fontSize = 13.sp, lineHeight = 19.sp),
            color = palette.primary,
        )

        Spacer(modifier = Modifier.height(12.dp))
        HairlineDivider()
        Spacer(modifier = Modifier.height(10.dp))

        // Authorization method
        Text(
            text = "AUTHORIZATION METHOD",
            style = JarvisTypography.statusMono.copy(fontSize = 11.sp),
            color = palette.cyan,
        )
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = meta.authorizationMethod,
            style = JarvisTypography.bodyLight.copy(fontSize = 12.sp, lineHeight = 17.sp),
            color = palette.secondary,
        )

        Spacer(modifier = Modifier.height(10.dp))

        // Capabilities derived directly from descriptor.capabilities
        Text(
            text = "CAPABILITIES",
            style = JarvisTypography.statusMono.copy(fontSize = 11.sp),
            color = palette.cyan,
        )
        Spacer(modifier = Modifier.height(6.dp))
        item.capabilities.forEach { cap ->
            CapabilityStatusLine(cap)
            Spacer(modifier = Modifier.height(6.dp))
        }

        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Supported now: ${meta.supportedNow}",
            style = JarvisTypography.bodyLight.copy(fontSize = 12.sp, lineHeight = 17.sp),
            color = palette.secondary,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "Unavailable now: ${meta.notSupportedNow}",
            style = JarvisTypography.bodyLight.copy(fontSize = 12.sp, lineHeight = 17.sp),
            color = palette.secondary,
        )

        if (expanded) {
            Spacer(modifier = Modifier.height(12.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.background, RoundedCornerShape(14.dp))
                    .border(1.dp, palette.divider, RoundedCornerShape(14.dp))
                    .padding(12.dp),
            ) {
                Text(
                    text = "REQUIREMENTS",
                    style = JarvisTypography.statusMono.copy(fontSize = 11.sp),
                    color = palette.cyan,
                )
                Spacer(modifier = Modifier.height(6.dp))
                meta.requirements.forEach { req ->
                    Text(
                        text = "• $req",
                        style = JarvisTypography.bodyLight.copy(fontSize = 12.sp, lineHeight = 17.sp),
                        color = palette.primary,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = meta.securityNotice,
                    style = JarvisTypography.bodyLight.copy(fontSize = 11.sp, lineHeight = 16.sp),
                    color = palette.accent,
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Action row (no fake Connect button!)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (item.primaryAction == IntegrationActionType.OPEN_APP) {
                ActionButton(
                    label = "open app",
                    emphasized = true,
                    contentDesc = "Open installed ${descriptor.displayName} app",
                    onClick = onOpenApp,
                    modifier = Modifier.weight(1f),
                )
                ActionButton(
                    label = if (expanded) "hide requirements" else "view requirements",
                    emphasized = false,
                    contentDesc = "Toggle requirements for ${descriptor.displayName}",
                    onClick = onToggleRequirements,
                    modifier = Modifier.weight(1f),
                )
            } else {
                ActionButton(
                    label = if (expanded) "hide requirements" else "view requirements",
                    emphasized = false,
                    contentDesc = "Toggle requirements for ${descriptor.displayName}",
                    onClick = onToggleRequirements,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        if (meta.launcherPackages.isNotEmpty() && !item.isAppInstalled) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Local app not installed on this device.",
                style = JarvisTypography.statusMono.copy(fontSize = 11.sp, letterSpacing = 0.6.sp),
                color = palette.secondary,
            )
        }
    }
}

@Composable
private fun CapabilityStatusLine(item: IntegrationCapabilityItem) {
    val palette = LocalJarvisPalette.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = "• ${item.label}",
            style = JarvisTypography.bodyLight.copy(fontSize = 12.sp, lineHeight = 17.sp),
            color = palette.primary,
            modifier = Modifier.weight(1f).padding(end = 8.dp),
        )
        Text(
            text = item.availabilityText,
            style = JarvisTypography.statusMono.copy(fontSize = 11.sp, letterSpacing = 0.4.sp),
            color = if (item.availableNow) palette.cyan else palette.secondary,
        )
    }
}

@Composable
private fun ActionButton(
    label: String,
    emphasized: Boolean,
    contentDesc: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalJarvisPalette.current
    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (emphasized) palette.accent else palette.background)
            .border(
                width = 1.dp,
                color = if (emphasized) palette.accent else palette.divider,
                shape = RoundedCornerShape(14.dp),
            )
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .semantics { contentDescription = contentDesc },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = JarvisTypography.statusMono.copy(fontSize = 11.sp, letterSpacing = 0.8.sp),
            color = if (emphasized) palette.onAccent else palette.primary,
        )
    }
}

private fun findInstalledIntegrationPackages(context: Context): Set<String> {
    val pm = context.packageManager
    val found = HashSet<String>()
    ExternalIntegrationManager.allLauncherPackages().forEach { pkg ->
        if (runCatching { pm.getLaunchIntentForPackage(pkg) }.getOrNull() != null) {
            found.add(pkg)
        }
    }
    return found
}

private fun launchInstalledProviderApp(
    context: Context,
    launcherPackages: List<String>,
): Boolean {
    val pm = context.packageManager
    for (pkg in launcherPackages) {
        val intent = runCatching { pm.getLaunchIntentForPackage(pkg) }.getOrNull() ?: continue
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val launched = runCatching { context.startActivity(intent) }.isSuccess
        if (launched) return true
    }
    return false
}
