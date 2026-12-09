package io.buszi.respawn

import androidx.lifecycle.SavedStateHandle
import androidx.savedstate.savedState
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

private object FailingEncodeSerializer : KSerializer<TestState> {
    override val descriptor: SerialDescriptor = TestState.serializer().descriptor
    override fun serialize(encoder: Encoder, value: TestState) = throw SerializationException("encode failed")
    override fun deserialize(decoder: Decoder): TestState = TestState.serializer().deserialize(decoder)
}

class RespawnErrorHandlerTest {
    private val reported = mutableListOf<Pair<String, Throwable>>()

    @BeforeTest
    fun setUp() {
        Respawn.errorHandler = RespawnErrorHandler { key, error -> reported += key to error }
    }

    @AfterTest
    fun tearDown() {
        Respawn.errorHandler = Respawn.PrintErrorHandler
    }

    private fun corruptedHandle(key: String) =
        SavedStateHandle(mapOf(key to savedState { putInt("invalid_field", 123) }))

    @Test
    fun decodeFailureIsReportedToGlobalHandlerWithKey() {
        val handle = corruptedHandle("my_key")

        val flow = handle.respawnMutableStateFlow(init = { TestState(count = 7) }, key = "my_key")

        assertEquals(7, flow.value.count)
        assertEquals(1, reported.size)
        assertEquals("my_key", reported.single().first)
    }

    @Test
    fun encodeFailureIsReportedToGlobalHandlerWithKey() {
        val handle = SavedStateHandle()
        handle.respawnMutableStateFlow(
            serializer = FailingEncodeSerializer,
            init = { TestState(count = 1) },
            key = "encode_key",
        )

        handle.savedStateProvider().saveState()

        assertEquals("encode_key", reported.single().first)
        assertIs<SerializationException>(reported.single().second)
    }

    @Test
    fun perCallHandlerReplacesGlobalHandler() {
        var local: Throwable? = null
        val handle = corruptedHandle(RespawnDefaults.DEFAULT_KEY)

        handle.respawnMutableStateFlow(
            init = { TestState(count = 7) },
            onSerializationError = { local = it },
        )

        assertTrue(local != null, "Per-call handler should be called")
        assertTrue(reported.isEmpty(), "Global handler should not be called when a per-call handler is given")
    }

    @Test
    fun handlerSetAfterFlowCreationIsUsedForSaving() {
        val handle = SavedStateHandle()
        handle.respawnMutableStateFlow(serializer = FailingEncodeSerializer, init = { TestState(count = 1) })

        val late = mutableListOf<String>()
        val lateHandler = RespawnErrorHandler { key, _ -> late += key }
        Respawn.errorHandler = lateHandler
        handle.savedStateProvider().saveState()

        assertSame(lateHandler, Respawn.errorHandler)
        assertEquals(listOf(RespawnDefaults.DEFAULT_KEY), late)
        assertTrue(reported.isEmpty())
    }

    @Test
    fun successfulRoundTripReportsNothing() {
        val handle = SavedStateHandle()
        handle.respawnMutableStateFlow(init = { TestState(count = 3) })
        val restored = SavedStateHandle.createHandle(handle.savedStateProvider().saveState(), null)
            .respawnMutableStateFlow(init = { TestState(count = 0) })

        assertEquals(3, restored.value.count)
        assertNull(reported.firstOrNull())
    }
}
