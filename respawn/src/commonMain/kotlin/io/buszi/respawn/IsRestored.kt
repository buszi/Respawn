package io.buszi.respawn

import androidx.annotation.MainThread
import androidx.lifecycle.SavedStateHandle
import io.buszi.respawn.RespawnDefaults.DEFAULT_KEY
import io.buszi.respawn.RespawnDefaults.IS_RESTORED_APPENDIX
import kotlin.contracts.ExperimentalContracts
import kotlin.contracts.InvocationKind
import kotlin.contracts.contract

@MainThread
fun SavedStateHandle.isRestored(key: String = DEFAULT_KEY): Boolean =
    get<Boolean>(key + IS_RESTORED_APPENDIX) ?: false

val SavedStateHandle.isRestored: Boolean
    @MainThread get() = isRestored()

@OptIn(ExperimentalContracts::class)
@MainThread
inline fun SavedStateHandle.onInit(
    key: String = DEFAULT_KEY,
    init: () -> Unit,
): SavedStateHandle {
    contract {
        callsInPlace(init, InvocationKind.AT_MOST_ONCE)
    }

    if (!isRestored(key)) init()

    return this
}

@OptIn(ExperimentalContracts::class)
@MainThread
inline fun SavedStateHandle.onRestore(
    key: String = DEFAULT_KEY,
    restore: () -> Unit,
): SavedStateHandle {
    contract {
        callsInPlace(restore, InvocationKind.AT_MOST_ONCE)
    }

    if (isRestored(key)) restore()

    return this
}
