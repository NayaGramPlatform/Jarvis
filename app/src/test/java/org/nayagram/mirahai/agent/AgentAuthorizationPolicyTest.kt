package org.nayagram.mirahai.agent

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentAuthorizationPolicyTest {

    @Test
    fun onlyStrictlyReadOnlyLocalActionsCanSkipTrustedUiConfirmation() {
        assertFalse(
            AgentAuthorizationPolicy.requiresUserConfirmation(
                AgentActionRisk.READ_ONLY_LOCAL
            )
        )

        AgentActionRisk.values()
            .filter { it != AgentActionRisk.READ_ONLY_LOCAL }
            .forEach { risk ->
                assertTrue(
                    "Risk $risk must require trusted UI confirmation",
                    AgentAuthorizationPolicy.requiresUserConfirmation(risk)
                )
            }
    }

    @Test
    fun everyConsequentialRiskRequiresTrustedUiApprovalToExecute() {
        AgentActionRisk.values()
            .filter { it != AgentActionRisk.READ_ONLY_LOCAL }
            .forEach { risk ->
                assertFalse(
                    "Risk $risk must fail closed without trusted UI approval",
                    AgentAuthorizationPolicy.mayExecute(risk, trustedUiConfirmed = false)
                )
                assertTrue(
                    "Risk $risk may proceed after trusted UI approval",
                    AgentAuthorizationPolicy.mayExecute(risk, trustedUiConfirmed = true)
                )
            }
    }

    @Test
    fun readOnlyLocalActionDoesNotDependOnApprovalFlag() {
        assertTrue(
            AgentAuthorizationPolicy.mayExecute(
                AgentActionRisk.READ_ONLY_LOCAL,
                trustedUiConfirmed = false
            )
        )
    }
}
