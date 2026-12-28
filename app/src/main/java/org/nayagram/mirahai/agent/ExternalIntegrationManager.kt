package org.nayagram.mirahai.agent

/**
 * Actions the Integration Manager UI may offer for a provider.
 *
 * [CONNECT] is reserved strictly for providers backed by a real, implemented
 * authorization adapter. No adapter is wired yet, so [ExternalIntegrationManager]
 * never emits [CONNECT] or fabricates a connected state.
 */
enum class IntegrationActionType {
    OPEN_APP,
    VIEW_REQUIREMENTS,
    CONNECT,
}

/**
 * Human-readable state of a single capability declared in [ExternalIntegrationCatalog].
 */
data class IntegrationCapabilityItem(
    val capability: IntegrationCapability,
    val label: String,
    val availableNow: Boolean,
    val availabilityText: String,
)

/**
 * Provider-specific guidance and security notes complementing [IntegrationDescriptor].
 * Connection state, display name, capability set, and summary note always come from
 * [ExternalIntegrationCatalog] so there is a single source of truth.
 */
data class IntegrationProviderMeta(
    val badgeCode: String,
    val launcherPackages: List<String>,
    val authorizationMethod: String,
    val supportedNow: String,
    val notSupportedNow: String,
    val requirements: List<String>,
    val securityNotice: String,
)

/**
 * Immutable UI view state for one provider card in the Integration Manager screen.
 */
data class IntegrationProviderViewState(
    val descriptor: IntegrationDescriptor,
    val meta: IntegrationProviderMeta,
    val statusLabel: String,
    val isAppInstalled: Boolean,
    val capabilities: List<IntegrationCapabilityItem>,
    val primaryAction: IntegrationActionType?,
    val secondaryAction: IntegrationActionType?,
)

/**
 * Aggregate counts computed straight from [ExternalIntegrationCatalog].
 */
data class IntegrationStatusSummary(
    val total: Int,
    val connectedCount: Int,
    val notConnectedCount: Int,
    val eligibilityRequiredCount: Int,
    val notSupportedCount: Int,
)

/**
 * Pure, JVM-testable presentation mapper over [ExternalIntegrationCatalog].
 *
 * Separates UI formatting and capability-availability rules from Compose code
 * and guarantees no provider is falsely reported as connected.
 */
object ExternalIntegrationManager {

    private val providerMeta: Map<IntegrationProvider, IntegrationProviderMeta> = mapOf(
        IntegrationProvider.WHATSAPP_PERSONAL to IntegrationProviderMeta(
            badgeCode = "WA",
            launcherPackages = listOf("com.whatsapp"),
            authorizationMethod = "Local Android app launch + optional user-enabled Accessibility Service",
            supportedNow = "Safely opening WhatsApp when installed, and best-effort assistance only on visible screens you open with Accessibility enabled.",
            notSupportedNow = "No official general-purpose personal messaging API. Opening WhatsApp does not send or read messages.",
            requirements = listOf(
                "Install WhatsApp on this device to use Open app.",
                "Enable Mirah Accessibility Service only if you want visible-screen assistance.",
                "Personal WhatsApp accounts do not offer an official general-purpose messaging API.",
                "For automated business messaging, review WhatsApp Business Platform eligibility instead.",
            ),
            securityNotice = "Mirah never requests your WhatsApp password, PIN, OTP, recovery code, or session cookie.",
        ),
        IntegrationProvider.WHATSAPP_BUSINESS to IntegrationProviderMeta(
            badgeCode = "WB",
            launcherPackages = emptyList(),
            authorizationMethod = "Official WhatsApp Business Platform authorization (not configured)",
            supportedNow = "Viewing platform eligibility requirements and integration boundaries.",
            notSupportedNow = "Sending messages, reading delivery/read statuses, and connecting a business account are unavailable until an official provider adapter is built.",
            requirements = listOf(
                "Eligible business account and verified WhatsApp Business Platform setup.",
                "Official authorization handled outside chat through an approved provider flow.",
                "Policy-compliant recipient consent before sending business messages.",
                "Server-backed provider adapter with webhook/response verification and one-time confirmation previews.",
            ),
            securityNotice = "Do not share business tokens or account credentials in chat. Every future send will require explicit recipient and message confirmation.",
        ),
        IntegrationProvider.TELEGRAM to IntegrationProviderMeta(
            badgeCode = "TG",
            launcherPackages = listOf("org.telegram.messenger", "org.telegram.messenger.web"),
            authorizationMethod = "Authorized Telegram Bot API token via future provider adapter (not configured)",
            supportedNow = "Opening the installed Telegram app when available on this device.",
            notSupportedNow = "Reading chats, sending messages, and managing bots are unavailable. Opening Telegram is separate from authorized bot operations.",
            requirements = listOf(
                "Install Telegram on this device to use Open app.",
                "Bot operations require an authorized Telegram bot configured through a future secure adapter.",
                "Minimum required bot permissions and explicit one-time confirmation before sending messages.",
                "Provider-backed response verification for every sent message.",
            ),
            securityNotice = "Never paste or expose Telegram bot tokens in chat, UI fields, or logs.",
        ),
        IntegrationProvider.YOUTUBE to IntegrationProviderMeta(
            badgeCode = "YT",
            launcherPackages = listOf("com.google.android.youtube"),
            authorizationMethod = "Official Google OAuth 2.0 consent with scoped YouTube permissions (not configured)",
            supportedNow = "Opening the installed YouTube app when available on this device.",
            notSupportedNow = "Uploading videos, posting comments, reading private account data, and channel management are unavailable without a real OAuth adapter.",
            requirements = listOf(
                "Install YouTube on this device to use Open app.",
                "Account and channel operations require an official OAuth consent flow with least-privilege scopes.",
                "Explicit confirmation previews before publishing, editing, or deleting channel content.",
                "Provider API verification before reporting any upload or change as complete.",
            ),
            securityNotice = "Mirah never requests your Google password or stores OAuth client secrets inside the app.",
        ),
        IntegrationProvider.GITHUB to IntegrationProviderMeta(
            badgeCode = "GH",
            launcherPackages = emptyList(),
            authorizationMethod = "Scoped GitHub authorization with least-privilege repository permissions (not configured)",
            supportedNow = "Reviewing required permissions and integration status.",
            notSupportedNow = "Creating commits, opening issues or pull requests, and modifying repository settings are unavailable inside the Android agent.",
            requirements = listOf(
                "Official scoped authorization (such as a GitHub App or OAuth flow) limited to chosen repositories.",
                "Exact repository, branch, and diff preview before any write action.",
                "Fresh one-time confirmation for every commit, issue, PR, or settings change.",
                "Server/API response verification before claiming a repository action succeeded.",
            ),
            securityNotice = "Never paste GitHub personal access tokens, passwords, or private keys in chat or logs.",
        ),
    )

    fun metaFor(provider: IntegrationProvider): IntegrationProviderMeta =
        providerMeta.getValue(provider)

    fun statusLabel(state: IntegrationConnectionState): String = when (state) {
        IntegrationConnectionState.CONNECTED -> "CONNECTED"
        IntegrationConnectionState.NOT_CONNECTED -> "NOT CONNECTED"
        IntegrationConnectionState.ELIGIBILITY_REQUIRED -> "ELIGIBILITY REQUIRED"
        IntegrationConnectionState.NOT_SUPPORTED -> "NOT SUPPORTED"
    }

    fun capabilityLabel(capability: IntegrationCapability): String = when (capability) {
        IntegrationCapability.OPEN_INSTALLED_APP ->
            "Open installed app"
        IntegrationCapability.ACCESS_VISIBLE_UI_WITH_USER_ENABLED_ACCESSIBILITY ->
            "Visible-UI assistance (requires Accessibility)"
        IntegrationCapability.SEND_BUSINESS_MESSAGE_WITH_OFFICIAL_API ->
            "Send business messages (official API)"
        IntegrationCapability.READ_BUSINESS_MESSAGE_STATUS_WITH_PROVIDER_EVIDENCE ->
            "Read business delivery status (provider evidence)"
        IntegrationCapability.TELEGRAM_BOT_OPERATIONS_WITH_AUTHORIZED_BOT_TOKEN ->
            "Telegram bot operations (authorized bot token)"
        IntegrationCapability.YOUTUBE_ACCOUNT_OPERATIONS_WITH_OAUTH ->
            "YouTube account & channel operations (OAuth)"
        IntegrationCapability.GITHUB_REPOSITORY_OPERATIONS_WITH_SCOPED_AUTHORIZATION ->
            "GitHub repository operations (scoped auth)"
    }

    fun capabilityAvailableNow(
        capability: IntegrationCapability,
        appInstalled: Boolean,
        accessibilityEnabled: Boolean,
    ): Boolean = when (capability) {
        IntegrationCapability.OPEN_INSTALLED_APP -> appInstalled
        IntegrationCapability.ACCESS_VISIBLE_UI_WITH_USER_ENABLED_ACCESSIBILITY ->
            appInstalled && accessibilityEnabled
        IntegrationCapability.SEND_BUSINESS_MESSAGE_WITH_OFFICIAL_API,
        IntegrationCapability.READ_BUSINESS_MESSAGE_STATUS_WITH_PROVIDER_EVIDENCE,
        IntegrationCapability.TELEGRAM_BOT_OPERATIONS_WITH_AUTHORIZED_BOT_TOKEN,
        IntegrationCapability.YOUTUBE_ACCOUNT_OPERATIONS_WITH_OAUTH,
        IntegrationCapability.GITHUB_REPOSITORY_OPERATIONS_WITH_SCOPED_AUTHORIZATION -> false
    }

    fun availabilityText(
        capability: IntegrationCapability,
        appInstalled: Boolean,
        accessibilityEnabled: Boolean,
    ): String = when (capability) {
        IntegrationCapability.OPEN_INSTALLED_APP ->
            if (appInstalled) "available locally" else "app not installed"
        IntegrationCapability.ACCESS_VISIBLE_UI_WITH_USER_ENABLED_ACCESSIBILITY -> when {
            !appInstalled -> "app not installed"
            accessibilityEnabled -> "accessibility enabled"
            else -> "enable accessibility"
        }
        IntegrationCapability.SEND_BUSINESS_MESSAGE_WITH_OFFICIAL_API,
        IntegrationCapability.READ_BUSINESS_MESSAGE_STATUS_WITH_PROVIDER_EVIDENCE,
        IntegrationCapability.TELEGRAM_BOT_OPERATIONS_WITH_AUTHORIZED_BOT_TOKEN,
        IntegrationCapability.YOUTUBE_ACCOUNT_OPERATIONS_WITH_OAUTH,
        IntegrationCapability.GITHUB_REPOSITORY_OPERATIONS_WITH_SCOPED_AUTHORIZATION ->
            "adapter unavailable"
    }

    fun statusSummary(
        descriptors: List<IntegrationDescriptor> = ExternalIntegrationCatalog.all(),
    ): IntegrationStatusSummary = IntegrationStatusSummary(
        total = descriptors.size,
        connectedCount = descriptors.count { it.connectionState == IntegrationConnectionState.CONNECTED },
        notConnectedCount = descriptors.count { it.connectionState == IntegrationConnectionState.NOT_CONNECTED },
        eligibilityRequiredCount = descriptors.count { it.connectionState == IntegrationConnectionState.ELIGIBILITY_REQUIRED },
        notSupportedCount = descriptors.count { it.connectionState == IntegrationConnectionState.NOT_SUPPORTED },
    )

    fun buildItems(
        installedPackages: Set<String>,
        accessibilityEnabled: Boolean,
        descriptors: List<IntegrationDescriptor> = ExternalIntegrationCatalog.all(),
    ): List<IntegrationProviderViewState> {
        return descriptors.map { descriptor ->
            val meta = metaFor(descriptor.provider)
            val supportsLocalLaunch =
                descriptor.capabilities.contains(IntegrationCapability.OPEN_INSTALLED_APP) &&
                    meta.launcherPackages.isNotEmpty()
            val installed = supportsLocalLaunch && meta.launcherPackages.any { it in installedPackages }

            val capabilityItems = descriptor.capabilities.map { cap ->
                val available = capabilityAvailableNow(cap, installed, accessibilityEnabled)
                IntegrationCapabilityItem(
                    capability = cap,
                    label = capabilityLabel(cap),
                    availableNow = available,
                    availabilityText = availabilityText(cap, installed, accessibilityEnabled),
                )
            }

            // Never expose CONNECT until a real provider adapter is implemented and wired.
            val primaryAction = if (installed) {
                IntegrationActionType.OPEN_APP
            } else {
                IntegrationActionType.VIEW_REQUIREMENTS
            }
            val secondaryAction = if (installed) {
                IntegrationActionType.VIEW_REQUIREMENTS
            } else {
                null
            }

            IntegrationProviderViewState(
                descriptor = descriptor,
                meta = meta,
                statusLabel = statusLabel(descriptor.connectionState),
                isAppInstalled = installed,
                capabilities = capabilityItems,
                primaryAction = primaryAction,
                secondaryAction = secondaryAction,
            )
        }
    }

    fun openAppDisclaimer(providerName: String): String =
        "Opened $providerName. Launching the app does not verify, send, or read any external account messages."

    fun allLauncherPackages(): Set<String> =
        providerMeta.values.flatMapTo(LinkedHashSet()) { it.launcherPackages }
}
