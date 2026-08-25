package sample.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.Button
import androidx.compose.material.Text
import androidx.compose.material.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.lifecycle.createSavedStateHandle

/**
 * The main entry point for the cross-platform sample application UI.
 * Demonstrates observing a [SampleViewModel] that preserves its state with Respawn.
 */
@Composable
fun App() {
    val factory = viewModelFactory {
        initializer {
            SampleViewModel(createSavedStateHandle())
        }
    }
    
    val viewModel: SampleViewModel = viewModel(factory = factory)
    val state by viewModel.state.collectAsStateWithLifecycle()

    Box(
        modifier = Modifier.fillMaxSize().background(Color.White),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Status: ${state.stateText}", color = Color.Gray)
            Text("Counter: ${state.counter}", color = Color.Black)
            Button(onClick = { viewModel.increment() }) {
                Text("Increment")
            }
            TextField(
                value = state.text,
                onValueChange = { viewModel.updateText(it) },
                label = { Text("Input Text") }
            )
        }
    }
}
