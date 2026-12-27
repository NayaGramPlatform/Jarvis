package org.nayagram.mirahai.agent

/**
 * Authorization classification for Android-side agent operations.
 *
 * Model output is never proof of user consent. In particular, fields such as
 * "user_confirmed", "approved", or "yes" in a function-call payload must not
 * be forwarded into this policy.
 */
enum class AgentActionRisk {
    READ_ONLY_LOCAL,
    DEVICE_CHANGE,
    EXTERNAL_COMMUNICATION,
    DATA_DISCLOSURE,
    FINANCIAL_OR_ACCOUNT_ACTION,
}

/**
 * The only action class that may omit a user confirmation is a strictly
 * read-only operation over local, non-sensitive state.
 */
object AgentAuthorizationPolicy {
    fun requiresUserConfirmation(risk: AgentActionRisk): Boolean =
        risk != AgentActionRisk.READ_ONLY_LOCAL

    /**
     * Returns true only when a separate, trusted UI flow has confirmed this
     * exact action. The model-supplied arguments are deliberately absent.
     */
    fun mayExecute(risk: AgentActionRisk, trustedUiConfirmed: Boolean): Boolean =
        !requiresUserConfirmation(risk) || trustedUiConfirmed
}
