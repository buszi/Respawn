package sample.app

import androidx.compose.runtime.Stable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import io.buszi.respawn.onInit
import io.buszi.respawn.onRestore
import io.buszi.respawn.respawnMutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.Serializable

/**
 * A sample [ViewModel] demonstrating the usage of the Respawn library for Kotlin Multiplatform.
 * 
 * It automatically saves its [ViewState] across process death using [respawnMutableStateFlow].
 */
class SampleViewModel(
    savedStateHandle: SavedStateHandle
) : ViewModel() {

    // Note: Initialization of the flow must happen BEFORE using onInit/onRestore callbacks.
    private val mutableState = savedStateHandle.respawnMutableStateFlow(::ViewState)
    
    /**
     * The observable UI state.
     */
    val state = mutableState.asStateFlow()

    init {
        savedStateHandle.onInit {
            // This runs only on fresh application launches.
            mutableState.update {
                it.copy(stateText = "Initialized")
            }
        }.onRestore {
            // This runs only when recovering from process death.
            mutableState.update {
                it.copy(stateText = "Restored")
            }
        }
    }

    /**
     * Increments the counter, triggering a state update that will be persisted.
     */
    fun increment() {
        mutableState.update {
            it.copy(counter = it.counter + 1)
        }
    }

    /**
     * Updates the text input, triggering a state update that will be persisted.
     */
    fun updateText(newText: String) {
        mutableState.update {
            it.copy(text = newText)
        }
    }

    /**
     * Represents the screen state. 
     * Must be [@Serializable] for the Respawn library to save and restore it.
     */
    @Stable
    @Serializable
    data class ViewState(
        val counter: Int = 0,
        val text: String = "Hello",
        val stateText: String = "",
    )
}
