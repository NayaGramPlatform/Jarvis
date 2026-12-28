package org.nayagram.mirahai.agent

/**
 * Honest capability inventory for external services.
 *
 * This catalog is intentionally descriptive: listing a provider here does not
 * create credentials, connect an account, or grant permission to perform work.
 * A capability may be advertised as connected only by a future provider adapter
 * after it has independently checked authorization and service availability.
 */
enum class IntegrationProvider {
    WHATSAPP_PERSONAL,
    WHATSAPP_BUSINESS,
    TELEGRAM,
    YOUTUBE,
    GITHUB,
}

enum class IntegrationConnectionState {
    /** A provider adapter has independently verified current authorization and availability. */
    CONNECTED,

    /** No authenticated provider adapter is currently wired into the app. */
    NOT_CONNECTED,

    /** A supported official provider may be configured after eligibility checks. */
    ELIGIBILITY_REQUIRED,

    /** This operation is not offered through the provider/account type. */
    NOT_SUPPORTED,
}

enum class IntegrationCapability {
    OPEN_INSTALLED_APP,
    ACCESS_VISIBLE_UI_WITH_USER_ENABLED_ACCESSIBILITY,
    SEND_BUSINESS_MESSAGE_WITH_OFFICIAL_API,
    READ_BUSINESS_MESSAGE_STATUS_WITH_PROVIDER_EVIDENCE,
    TELEGRAM_BOT_OPERATIONS_WITH_AUTHORIZED_BOT_TOKEN,
    YOUTUBE_ACCOUNT_OPERATIONS_WITH_OAUTH,
    GITHUB_REPOSITORY_OPERATIONS_WITH_SCOPED_AUTHORIZATION,
}

/** Immutable description of a provider; no secret or account data is stored. */
data class IntegrationDescriptor(
    val provider: IntegrationProvider,
    val displayName: String,
    val connectionState: IntegrationConnectionState,
    val capabilities: Set<IntegrationCapability>,
    val note: String,
)

/**
 * Single source of truth for what the app can honestly claim about external
 * integrations before real provider adapters are installed.
 */
object ExternalIntegrationCatalog {
    private val descriptors = listOf(
        IntegrationDescriptor(
            provider = IntegrationProvider.WHATSAPP_PERSONAL,
            displayName = "WhatsApp",
            connectionState = IntegrationConnectionState.NOT_CONNECTED,
            capabilities = setOf(
                IntegrationCapability.OPEN_INSTALLED_APP,
                IntegrationCapability.ACCESS_VISIBLE_UI_WITH_USER_ENABLED_ACCESSIBILITY,
            ),
            note = "Personal-account messaging is not connected through an official API. Opening the app does not send or read messages.",
        ),
        IntegrationDescriptor(
            provider = IntegrationProvider.WHATSAPP_BUSINESS,
            displayName = "WhatsApp Business Platform",
            connectionState = IntegrationConnectionState.ELIGIBILITY_REQUIRED,
            capabilities = setOf(
                IntegrationCapability.SEND_BUSINESS_MESSAGE_WITH_OFFICIAL_API,
                IntegrationCapability.READ_BUSINESS_MESSAGE_STATUS_WITH_PROVIDER_EVIDENCE,
            ),
            note = "Requires eligible business setup, official authorization, policy-compliant recipient consent, and a provider adapter. Not connected yet.",
        ),
        IntegrationDescriptor(
            provider = IntegrationProvider.TELEGRAM,
            displayName = "Telegram",
            connectionState = IntegrationConnectionState.NOT_CONNECTED,
            capabilities = setOf(
                IntegrationCapability.OPEN_INSTALLED_APP,
                IntegrationCapability.TELEGRAM_BOT_OPERATIONS_WITH_AUTHORIZED_BOT_TOKEN,
            ),
            note = "No authenticated Telegram provider adapter is wired into the Android agent.",
        ),
        IntegrationDescriptor(
            provider = IntegrationProvider.YOUTUBE,
            displayName = "YouTube",
            connectionState = IntegrationConnectionState.NOT_CONNECTED,
            capabilities = setOf(
                IntegrationCapability.OPEN_INSTALLED_APP,
                IntegrationCapability.YOUTUBE_ACCOUNT_OPERATIONS_WITH_OAUTH,
            ),
            note = "No YouTube OAuth or account-management adapter is wired into the Android agent.",
        ),
        IntegrationDescriptor(
            provider = IntegrationProvider.GITHUB,
            displayName = "GitHub",
            connectionState = IntegrationConnectionState.NOT_CONNECTED,
            capabilities = setOf(
                IntegrationCapability.GITHUB_REPOSITORY_OPERATIONS_WITH_SCOPED_AUTHORIZATION,
            ),
            note = "No GitHub repository-management adapter is wired into the Android agent.",
        ),
    )

    fun all(): List<IntegrationDescriptor> = descriptors.toList()

    fun get(provider: IntegrationProvider): IntegrationDescriptor? =
        descriptors.firstOrNull { it.provider == provider }

    fun isConnected(provider: IntegrationProvider): Boolean =
        get(provider)?.connectionState == IntegrationConnectionState.CONNECTED
}
