package io.buszi.respawn

import androidx.lifecycle.SavedStateHandle
import androidx.savedstate.savedState
import androidx.savedstate.serialization.encodeToSavedState
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.nullable
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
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

    @Test
    fun testExplicitSerializerAndNullableState() {
        val handle = SavedStateHandle()
        val flow = handle.respawnMutableStateFlow(
            serializer = TestState.serializer().nullable,
            init = { null }
        )

        assertFalse(handle.isRestored())
        assertNull(flow.value)

        flow.value = TestState(count = 99)
        val savedState = encodeToSavedState(TestState.serializer().nullable, flow.value)

        val restoredHandle = SavedStateHandle(
            mapOf(RespawnDefaults.DEFAULT_KEY to savedState)
        )
        val restoredFlow = restoredHandle.respawnMutableStateFlow(
            serializer = TestState.serializer().nullable,
            init = { null }
        )

        assertTrue(restoredHandle.isRestored())
        assertEquals(TestState(count = 99), restoredFlow.value)
    }

    @Test
    fun testReifiedNullableState() {
        val handle = SavedStateHandle()
        val flow = handle.respawnMutableStateFlow<TestState?>(init = { null })

        assertFalse(handle.isRestored)
        assertNull(flow.value)

        flow.value = TestState(count = 100)
        val savedState = encodeToSavedState(TestState.serializer().nullable, flow.value)

        val restoredHandle = SavedStateHandle(
            mapOf(RespawnDefaults.DEFAULT_KEY to savedState)
        )
        val restoredFlow = restoredHandle.respawnMutableStateFlow<TestState?>(init = { null })

        assertTrue(restoredHandle.isRestored)
        assertEquals(TestState(count = 100), restoredFlow.value)
    }

    @Test
    fun testOnInitAndOnRestoreCallbacks() {
        val freshHandle = SavedStateHandle()
        var initCalled = false
        var restoreCalled = false

        freshHandle.respawnMutableStateFlow(init = { TestState(count = 1) })
        freshHandle
            .onInit { initCalled = true }
            .onRestore { restoreCalled = true }

        assertTrue(initCalled, "onInit should be called on fresh launch")
        assertFalse(restoreCalled, "onRestore should not be called on fresh launch")

        val savedState = encodeToSavedState(TestState.serializer(), TestState(count = 1))
        val restoredHandle = SavedStateHandle(
            mapOf(RespawnDefaults.DEFAULT_KEY to savedState)
        )

        var restoredInitCalled = false
        var restoredRestoreCalled = false

        restoredHandle.respawnMutableStateFlow(init = { TestState(count = 1) })
        restoredHandle
            .onInit { restoredInitCalled = true }
            .onRestore { restoredRestoreCalled = true }

        assertFalse(restoredInitCalled, "onInit should not be called on restored launch")
        assertTrue(restoredRestoreCalled, "onRestore should be called on restored launch")
    }

    @Test
    fun testCustomKey() {
        val customKey = "custom_feature_key"
        val handle = SavedStateHandle()
        val flow = handle.respawnMutableStateFlow(init = { TestState(count = 5) }, key = customKey)

        assertFalse(handle.isRestored(customKey))
        assertEquals(5, flow.value.count)

        val savedState = encodeToSavedState(TestState.serializer(), TestState(count = 50))
        val restoredHandle = SavedStateHandle(mapOf(customKey to savedState))
        val restoredFlow = restoredHandle.respawnMutableStateFlow(init = { TestState(count = 5) }, key = customKey)

        assertTrue(restoredHandle.isRestored(customKey))
        assertEquals(50, restoredFlow.value.count)
    }

    @Test
    fun testMultipleCustomKeysInSameHandle() {
        val handle = SavedStateHandle()
        val flowA = handle.respawnMutableStateFlow(init = { TestState(count = 10) }, key = "key_a")
        val flowB = handle.respawnMutableStateFlow(init = { TestState(count = 20) }, key = "key_b")

        assertFalse(handle.isRestored("key_a"))
        assertFalse(handle.isRestored("key_b"))
        assertEquals(10, flowA.value.count)
        assertEquals(20, flowB.value.count)

        val savedA = encodeToSavedState(TestState.serializer(), TestState(count = 100))
        val restoredHandle = SavedStateHandle(
            mapOf("key_a" to savedA)
        )
        val restoredFlowA = restoredHandle.respawnMutableStateFlow(init = { TestState(count = 10) }, key = "key_a")
        val restoredFlowB = restoredHandle.respawnMutableStateFlow(init = { TestState(count = 20) }, key = "key_b")

        assertTrue(restoredHandle.isRestored("key_a"))
        assertFalse(restoredHandle.isRestored("key_b"))
        assertEquals(100, restoredFlowA.value.count)
        assertEquals(20, restoredFlowB.value.count)
    }

    @Test
    fun testStateModificationAndSavedStateProvider() {
        val handle = SavedStateHandle()
        val flow = handle.respawnMutableStateFlow(init = { TestState(count = 1) })

        val provider = handle.savedStateProvider()
        val initialState = provider.saveState()

        val restoredHandle1 = SavedStateHandle.createHandle(initialState, null)
        val restoredFlow1 = restoredHandle1.respawnMutableStateFlow(init = { TestState(count = 0) })
        assertEquals(1, restoredFlow1.value.count)

        flow.value = TestState(count = 999)
        val updatedState = provider.saveState()

        val restoredHandle2 = SavedStateHandle.createHandle(updatedState, null)
        val restoredFlow2 = restoredHandle2.respawnMutableStateFlow(init = { TestState(count = 0) })
        assertEquals(999, restoredFlow2.value.count)
    }

    @Test
    fun testDecodeFailureFallsBackToInit() {
        val corruptedSavedState = savedState {
            putInt("invalid_field", 123)
        }
        val handle = SavedStateHandle(
            mapOf(RespawnDefaults.DEFAULT_KEY to corruptedSavedState)
        )

        val flow = handle.respawnMutableStateFlow(init = { TestState(count = 7) })

        assertFalse(handle.isRestored, "isRestored should be false on decode failure")
        assertEquals(7, flow.value.count, "State should fall back to init() value on decode failure")
    }

    @Test
    fun testSerializationErrorCallbackOnDecode() {
        var errorReported: Throwable? = null
        val corruptedSavedState = savedState {
            putInt("invalid_field", 123)
        }
        val handle = SavedStateHandle(
            mapOf(RespawnDefaults.DEFAULT_KEY to corruptedSavedState)
        )

        val flow = handle.respawnMutableStateFlow(
            init = { TestState(count = 7) },
            onSerializationError = { errorReported = it }
        )

        assertFalse(handle.isRestored)
        assertEquals(7, flow.value.count)
        assertTrue(errorReported != null, "onSerializationError should be triggered on decode failure")
    }

    @Test
    fun testRestoredNullIsKeptWhenInitIsNonNull() {
        val handle = SavedStateHandle()
        val flow = handle.respawnMutableStateFlow<TestState?>(init = { TestState(count = 1) })
        flow.value = null

        val restoredHandle = SavedStateHandle.createHandle(handle.savedStateProvider().saveState(), null)
        val restoredFlow = restoredHandle.respawnMutableStateFlow<TestState?>(init = { TestState(count = 1) })

        assertNull(restoredFlow.value, "A saved null should be restored as null, not replaced by init()")
        assertTrue(restoredHandle.isRestored, "A successfully decoded null should count as restored")
    }

    @Test
    fun testRestoredNullRunsOnRestoreNotOnInit() {
        val handle = SavedStateHandle()
        handle.respawnMutableStateFlow<TestState?>(init = { null })

        val restoredHandle = SavedStateHandle.createHandle(handle.savedStateProvider().saveState(), null)
        restoredHandle.respawnMutableStateFlow<TestState?>(init = { null })

        var initCalled = false
        var restoreCalled = false
        restoredHandle
            .onInit { initCalled = true }
            .onRestore { restoreCalled = true }

        assertFalse(initCalled, "onInit should not run when a null state was restored")
        assertTrue(restoreCalled, "onRestore should run when a null state was restored")
    }
}
