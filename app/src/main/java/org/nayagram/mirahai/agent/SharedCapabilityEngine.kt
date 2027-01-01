package org.nayagram.mirahai.agent

import org.nayagram.mirahai.data.AssistantPersona
import org.nayagram.mirahai.data.BrandTypography

/**
 * Centralized capability resolution layer ensuring MIRAH AI, MAYA AI, and AZIR AI
 * share the exact same tools, Android actions, models, memory, chat history,
 * attachment analysis, voice engine, error recovery, and permission pipeline.
 *
 * Only personality, communication style, artwork, and default voice differ.
 */
object SharedCapabilityEngine {

    data class CapabilityProfile(
        val persona: AssistantPersona,
        val displayName: String,
        val eligibleToolNames: Set<String>,
        val eligibleActionCount: Int,
        val supportsLiveVoice: Boolean = true,
        val supportsTextChat: Boolean = true,
        val supportsSharedHistory: Boolean = true,
        val supportsUserMemory: Boolean = true,
        val supportsAttachments: Boolean = true,
        val supportsExternalIntegrations: Boolean = true,
        val supportsErrorRecovery: Boolean = true,
        val supportsCapabilityDashboard: Boolean = true,
        val supportsPermissionAwareExecution: Boolean = true,
        val supportsActionCursor: Boolean = true,
        val supportsCameraVision: Boolean = true,
        val supportsScreenIntelligence: Boolean = true,
        val supportsUnifiedVoiceManager: Boolean = true,
        val supportsIntegratedBrowser: Boolean = true,
        val supportsUnifiedAgentEngine: Boolean = true,
        val supportsHandTracking: Boolean = true,
        val supportsAirMouse: Boolean = true
    )

    data class ParityReport(
        val allEqual: Boolean,
        val profiles: List<CapabilityProfile>,
        val differences: List<String>
    )

    private val SHARED_TOOL_SET: Set<String> =
        AndroidActionRegistry.allNames().toSortedSet()

    fun resolveFor(persona: AssistantPersona): CapabilityProfile = CapabilityProfile(
        persona = persona,
        displayName = BrandTypography.formatDisplayName(persona.displayName),
        eligibleToolNames = SHARED_TOOL_SET,
        eligibleActionCount = SHARED_TOOL_SET.size
    )

    fun allEligibleTools(): Set<String> = SHARED_TOOL_SET

    fun verifyParity(): ParityReport {
        val profiles = AssistantPersona.entries.map(::resolveFor)
        val baseline = profiles.firstOrNull()
            ?: return ParityReport(allEqual = true, profiles = emptyList(), differences = emptyList())
        val diffs = mutableListOf<String>()
        for (p in profiles.drop(1)) {
            if (p.eligibleToolNames != baseline.eligibleToolNames) {
                val missing = baseline.eligibleToolNames - p.eligibleToolNames
                val extra = p.eligibleToolNames - baseline.eligibleToolNames
                diffs.add("${p.displayName} tool mismatch: missing=$missing extra=$extra")
            }
            if (p.supportsLiveVoice != baseline.supportsLiveVoice ||
                p.supportsTextChat != baseline.supportsTextChat ||
                p.supportsSharedHistory != baseline.supportsSharedHistory ||
                p.supportsUserMemory != baseline.supportsUserMemory ||
                p.supportsAttachments != baseline.supportsAttachments ||
                p.supportsExternalIntegrations != baseline.supportsExternalIntegrations ||
                p.supportsErrorRecovery != baseline.supportsErrorRecovery ||
                p.supportsCapabilityDashboard != baseline.supportsCapabilityDashboard ||
                p.supportsPermissionAwareExecution != baseline.supportsPermissionAwareExecution ||
                p.supportsActionCursor != baseline.supportsActionCursor ||
                p.supportsCameraVision != baseline.supportsCameraVision ||
                p.supportsScreenIntelligence != baseline.supportsScreenIntelligence ||
                p.supportsUnifiedVoiceManager != baseline.supportsUnifiedVoiceManager ||
                p.supportsIntegratedBrowser != baseline.supportsIntegratedBrowser ||
                p.supportsUnifiedAgentEngine != baseline.supportsUnifiedAgentEngine ||
                p.supportsHandTracking != baseline.supportsHandTracking ||
                p.supportsAirMouse != baseline.supportsAirMouse
            ) {
                diffs.add("${p.displayName} capability flag mismatch vs ${baseline.displayName}")
            }
        }
        return ParityReport(
            allEqual = diffs.isEmpty(),
            profiles = profiles,
            differences = diffs
        )
    }
}
