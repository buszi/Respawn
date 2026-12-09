package io.buszi.respawn

import androidx.annotation.MainThread
import androidx.lifecycle.SavedStateHandle
import androidx.savedstate.SavedState
import androidx.savedstate.savedState
import androidx.savedstate.serialization.SavedStateConfiguration
import androidx.savedstate.serialization.decodeFromSavedState
import androidx.savedstate.serialization.encodeToSavedState
import io.buszi.respawn.RespawnDefaults.IS_RESTORED_APPENDIX
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.KSerializer
import kotlinx.serialization.serializer
import kotlin.contracts.ExperimentalContracts
import kotlin.contracts.InvocationKind
import kotlin.contracts.contract

/**
 * Creates a [MutableStateFlow] that is automatically saved and restored across process death,
 * using an explicit [KSerializer].
 * 
 * This function bridges [SavedStateHandle] with `kotlinx.serialization`. When the process is 
 * killed, the current value of the flow is synchronously encoded into a [SavedState] bundle 
 * and preserved. When the process is recreated, the flow is initialized with the decoded state.
 * 
 * **Important:** This function also sets an internal flag indicating whether the state was 
 * successfully restored. You can query this flag using [isRestored], [onInit], or [onRestore], 
 * but those methods must be called *after* this flow is instantiated.
 * 
 * @param serializer The serializer to use for encoding and decoding the state.
 * @param init A lambda that provides the initial value if no saved state is found, or if decoding fails.
 * @param key The key used to store the state in the [SavedStateHandle]. Defaults to [RespawnDefaults.DEFAULT_KEY].
 * @param configuration The configuration to use when encoding/decoding the state.
 * @param onSerializationError Called when encoding or decoding the state fails. When `null` (the default),
 * the error goes to [Respawn.errorHandler] instead.
 * @return A [MutableStateFlow] containing the initial or restored state.
 */
@OptIn(ExperimentalContracts::class)
@MainThread
public fun <T> SavedStateHandle.respawnMutableStateFlow(
    serializer: KSerializer<T>,
    init: () -> T,
    key: String = RespawnDefaults.DEFAULT_KEY,
    configuration: SavedStateConfiguration = SavedStateConfiguration.DEFAULT,
    onSerializationError: ((Throwable) -> Unit)? = null,
): MutableStateFlow<T> {
    contract {
        callsInPlace(init, InvocationKind.AT_MOST_ONCE)
    }

    // Resolved when the error happens, so a handler set after this call is still used.
    val reportError: (Throwable) -> Unit = onSerializationError
        ?: { error -> Respawn.errorHandler.onSerializationError(key, error) }

    // Decide on success rather than on a null value: for a nullable T, null is a valid restored state.
    val decoded: Result<T>? = (this[key] as? SavedState)?.let { savedState ->
        runCatching { decodeFromSavedState(serializer, savedState, configuration) }
            .onFailure(reportError)
    }
    val restored = decoded?.isSuccess == true
    this[key + IS_RESTORED_APPENDIX] = restored

    val delegate: MutableStateFlow<T> = MutableStateFlow(
        if (decoded != null && restored) decoded.getOrThrow() else init()
    )

    setSavedStateProvider(key) {
        runCatching { encodeToSavedState(serializer, delegate.value, configuration) }
            .onFailure(reportError)
            .getOrElse { savedState() }
    }

    return delegate
}

/**
 * Creates a [MutableStateFlow] that is automatically saved and restored across process death.
 * 
 * This function bridges [SavedStateHandle] with `kotlinx.serialization`. When the process is 
 * killed, the current value of the flow is synchronously encoded into a [SavedState] bundle 
 * and preserved. When the process is recreated, the flow is initialized with the decoded state.
 * 
 * **Important:** This function also sets an internal flag indicating whether the state was 
 * successfully restored. You can query this flag using [isRestored], [onInit], or [onRestore], 
 * but those methods must be called *after* this flow is instantiated.
 * 
 * @param init A lambda that provides the initial value if no saved state is found, or if decoding fails.
 * @param key The key used to store the state in the [SavedStateHandle]. Defaults to [RespawnDefaults.DEFAULT_KEY].
 * @param configuration The configuration to use when encoding/decoding the state.
 * @param onSerializationError Called when encoding or decoding the state fails. When `null` (the default),
 * the error goes to [Respawn.errorHandler] instead.
 * @return A [MutableStateFlow] containing the initial or restored state.
 */
@OptIn(ExperimentalContracts::class)
@MainThread
public inline fun <reified T> SavedStateHandle.respawnMutableStateFlow(
    noinline init: () -> T,
    key: String = RespawnDefaults.DEFAULT_KEY,
    configuration: SavedStateConfiguration = SavedStateConfiguration.DEFAULT,
    noinline onSerializationError: ((Throwable) -> Unit)? = null,
): MutableStateFlow<T> {
    contract {
        callsInPlace(init, InvocationKind.AT_MOST_ONCE)
    }

    return respawnMutableStateFlow(
        serializer = serializer<T>(),
        init = init,
        key = key,
        configuration = configuration,
        onSerializationError = onSerializationError,
    )
}
