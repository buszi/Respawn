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

class SampleViewModel(
    savedStateHandle: SavedStateHandle
) : ViewModel() {

    private val mutableState = savedStateHandle.respawnMutableStateFlow(::ViewState)
    val state = mutableState.asStateFlow()

    init {
        savedStateHandle.onInit {
            mutableState.update {
                it.copy(stateText = "Initialized")
            }
        }.onRestore {
            mutableState.update {
                it.copy(stateText = "Restored")
            }
        }
    }

    fun increment() {
        mutableState.update {
            it.copy(counter = it.counter + 1)
        }
    }

    fun updateText(newText: String) {
        mutableState.update {
            it.copy(text = newText)
        }
    }

    @Stable
    @Serializable
    data class ViewState(
        val counter: Int = 0,
        val text: String = "Hello",
        val stateText: String = "",
    )
}
