package io.buszi.respawn

import androidx.annotation.MainThread
import androidx.lifecycle.SavedStateHandle
import io.buszi.respawn.RespawnDefaults.DEFAULT_KEY
import io.buszi.respawn.RespawnDefaults.IS_RESTORED_APPENDIX
import kotlin.contracts.ExperimentalContracts
import kotlin.contracts.InvocationKind
import kotlin.contracts.contract

/**
 * Checks if the state associated with the given [key] was successfully restored from process death.
 * 
 * **Note:** This function will only return a reliable value *after* [respawnMutableStateFlow] 
 * has been called for the given key, as decoding must be attempted to determine success.
 *
 * The flag is stored in this [SavedStateHandle] under `key + `[RespawnDefaults.IS_RESTORED_APPENDIX]
 * (e.g. `respawn_state_restored`), so it is persisted along with the state and appears in
 * [SavedStateHandle.keys]. Avoid using that key for your own values.
 *
 * @param key The state key to check.
 * @return `true` if the state was restored and successfully decoded, `false` otherwise.
 */
@MainThread
public fun SavedStateHandle.isRestored(key: String = DEFAULT_KEY): Boolean =
    get<Boolean>(key + IS_RESTORED_APPENDIX) ?: false

/**
 * Checks if the default state was successfully restored from process death.
 * Must be called after `respawnMutableStateFlow` has been initialized for the default key.
 */
public val SavedStateHandle.isRestored: Boolean
    @MainThread get() = isRestored()

/**
 * Executes the given [init] block if the state for [key] was NOT restored from process death.
 * 
 * This is useful for triggering initial data fetches or setup operations that should only 
 * happen on fresh launches. Ensure this is called *after* [respawnMutableStateFlow].
 * 
 * @param key The state key to check.
 * @param init The action to perform on fresh initialization.
 * @return The [SavedStateHandle] for chaining.
 */
@OptIn(ExperimentalContracts::class)
@MainThread
public inline fun SavedStateHandle.onInit(
    key: String = DEFAULT_KEY,
    init: () -> Unit,
): SavedStateHandle {
    contract {
        callsInPlace(init, InvocationKind.AT_MOST_ONCE)
    }

    if (!isRestored(key)) init()

    return this
}

/**
 * Executes the given [restore] block if the state for [key] WAS restored from process death.
 * 
 * This is useful for triggering analytics, logging, or state invalidation operations when 
 * the screen recovers from a killed process. Ensure this is called *after* [respawnMutableStateFlow].
 * 
 * @param key The state key to check.
 * @param restore The action to perform upon restoration.
 * @return The [SavedStateHandle] for chaining.
 */
@OptIn(ExperimentalContracts::class)
@MainThread
public inline fun SavedStateHandle.onRestore(
    key: String = DEFAULT_KEY,
    restore: () -> Unit,
): SavedStateHandle {
    contract {
        callsInPlace(restore, InvocationKind.AT_MOST_ONCE)
    }

    if (isRestored(key)) restore()

    return this
}
