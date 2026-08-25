package io.buszi.respawn

/**
 * Default constants used by the Respawn library for saving and restoring state.
 */
object RespawnDefaults {
    /**
     * The default key used to store the serialized screen state in the [androidx.lifecycle.SavedStateHandle].
     */
    const val DEFAULT_KEY = "respawn_state"
    
    /**
     * The appendix appended to the state key to store the boolean flag indicating whether 
     * the state was successfully restored.
     */
    const val IS_RESTORED_APPENDIX = "_restored"
}
