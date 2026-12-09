package io.buszi.respawn

import kotlin.concurrent.Volatile

/**
 * Receives errors that occur while saving or restoring state with [respawnMutableStateFlow].
 *
 * Set an app-wide handler with [Respawn.errorHandler], typically during application startup,
 * to forward these errors to your logger or crash reporter.
 */
public fun interface RespawnErrorHandler {
    /**
     * Called when encoding or decoding the state stored under [key] fails.
     *
     * On a decode failure the flow falls back to its `init` value. On an encode failure
     * an empty state is saved, so the next restore falls back to `init` as well.
     *
     * @param key The key of the state that failed.
     * @param error The exception thrown by the serializer.
     */
    public fun onSerializationError(key: String, error: Throwable)
}

/**
 * Global configuration for the Respawn library.
 */
public object Respawn {
    /**
     * The default [RespawnErrorHandler], which prints the error with [println].
     *
     * Printed output ends up in Logcat on Android, stdout on JVM and the console on JS and Wasm.
     */
    public val PrintErrorHandler: RespawnErrorHandler = RespawnErrorHandler { key, error ->
        println("Respawn: serialization failed for key '$key': $error")
    }

    /**
     * The handler used by every [respawnMutableStateFlow] that does not pass its own
     * `onSerializationError`. Defaults to [PrintErrorHandler].
     *
     * Set it once during application startup, for example:
     * ```
     * Respawn.errorHandler = RespawnErrorHandler { key, error ->
     *     Log.w("Respawn", "Failed to save or restore '$key'", error)
     * }
     * ```
     */
    @Volatile
    public var errorHandler: RespawnErrorHandler = PrintErrorHandler
}
