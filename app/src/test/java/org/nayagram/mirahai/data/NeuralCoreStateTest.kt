package org.nayagram.mirahai.data

import org.junit.Assert.assertEquals
import org.junit.Test
import org.nayagram.mirahai.live.LiveVoiceState

class NeuralCoreStateTest {

    @Test
    fun resolvesAllSevenStatesWithProperPriority() {
        assertEquals(7, NeuralCoreState.entries.size)
        assertEquals(NeuralCoreState.IDLE, NeuralCoreState.resolve(LiveVoiceState.DISCONNECTED, false, false))
        assertEquals(NeuralCoreState.THINKING, NeuralCoreState.resolve(LiveVoiceState.CONNECTING, false, false))
        assertEquals(NeuralCoreState.THINKING, NeuralCoreState.resolve(LiveVoiceState.THINKING, false, false))
        assertEquals(NeuralCoreState.LISTENING, NeuralCoreState.resolve(LiveVoiceState.LISTENING, false, false))
        assertEquals(NeuralCoreState.SPEAKING, NeuralCoreState.resolve(LiveVoiceState.SPEAKING, false, false))
        assertEquals(NeuralCoreState.EXECUTING, NeuralCoreState.resolve(LiveVoiceState.LISTENING, true, false))
        assertEquals(NeuralCoreState.ERROR, NeuralCoreState.resolve(LiveVoiceState.ERROR, true, false))
        assertEquals(NeuralCoreState.RECOVERING, NeuralCoreState.resolve(LiveVoiceState.ERROR, true, true))
    }
}
