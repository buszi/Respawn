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
import kotlinx.serialization.Serializable
import kotlinx.serialization.serializer
import kotlin.contracts.ExperimentalContracts
import kotlin.contracts.InvocationKind
import kotlin.contracts.contract

@OptIn(ExperimentalContracts::class)
@MainThread
inline fun <reified T : @Serializable Any> SavedStateHandle.respawnMutableStateFlow(
    init: () -> T,
    key: String = RespawnDefaults.DEFAULT_KEY,
    configuration: SavedStateConfiguration = SavedStateConfiguration.DEFAULT,
): MutableStateFlow<T> {
    contract {
        callsInPlace(init, InvocationKind.AT_MOST_ONCE)
    }

    val serializer = serializer<T>()
    val delegate = (this[key] as? SavedState)
        ?.let { savedState ->
            runCatching { decodeFromSavedState(serializer, savedState, configuration) }
                .getOrNull()
        }
        ?.let { restored ->
            this[key + IS_RESTORED_APPENDIX] = true
            MutableStateFlow(restored)
        }
        ?: run {
            this[key + IS_RESTORED_APPENDIX] = false
            MutableStateFlow(init())
        }

    setSavedStateProvider(key) {
        runCatching { encodeToSavedState(serializer, delegate.value, configuration) }
            .getOrElse { savedState() }
    }

    return delegate
}
