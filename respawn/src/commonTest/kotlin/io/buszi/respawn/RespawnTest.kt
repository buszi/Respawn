package io.buszi.respawn

import androidx.lifecycle.SavedStateHandle
import androidx.savedstate.serialization.encodeToSavedState
import kotlinx.serialization.Serializable
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@Serializable
data class TestState(val count: Int)

class RespawnTest {
    @Test
    fun testInitializationAndRestoration() {
        val handle = SavedStateHandle()
        val flow = handle.respawnMutableStateFlow(init = { TestState(count = 0) })
        
        assertFalse(handle.isRestored(), "Should not be restored on first launch")
        assertEquals(0, flow.value.count)
        
        flow.value = TestState(count = 42)
        
        // Simulating process death by manually encoding the state just like the provider does
        val savedState = encodeToSavedState(TestState.serializer(), flow.value)
        
        // Simulating restart
        val restoredHandle = SavedStateHandle(
            mapOf(
                RespawnDefaults.DEFAULT_KEY to savedState,
                RespawnDefaults.DEFAULT_KEY + RespawnDefaults.IS_RESTORED_APPENDIX to false // simulates SavedStateHandle's bundle
            )
        )
        
        val restoredFlow = restoredHandle.respawnMutableStateFlow(init = { TestState(count = 0) })
        
        assertTrue(restoredHandle.isRestored(), "Should be restored after successful decode")
        assertEquals(42, restoredFlow.value.count, "State should be restored to 42")
    }
}
