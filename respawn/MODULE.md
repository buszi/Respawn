# Module respawn

Kotlin Multiplatform state preservation across process death: a `MutableStateFlow` of any `@Serializable` type,
saved to and restored from a `SavedStateHandle`.

This is the API reference. For setup, a walkthrough, testing tips and the bundled lint checks, see the
[guide on GitHub](https://github.com/buszi/Respawn#readme).

## Entry points

- [respawnMutableStateFlow][io.buszi.respawn.respawnMutableStateFlow]: creates the state flow. It's restored after
  process death and saved automatically.
- [onInit][io.buszi.respawn.onInit] and [onRestore][io.buszi.respawn.onRestore]: run code only on a fresh start or only
  after a restore. Call them after creating the flow.
- [isRestored][io.buszi.respawn.isRestored]: whether the state for a key was restored.
- [Respawn.errorHandler][io.buszi.respawn.Respawn.errorHandler]: an app-wide [RespawnErrorHandler][io.buszi.respawn.RespawnErrorHandler]
  for serialization errors. Errors are printed by default.
- [RespawnDefaults][io.buszi.respawn.RespawnDefaults]: the default state key, useful in tests.

```kotlin
@Serializable
data class ScreenState(val counter: Int = 0)

class MyViewModel(savedStateHandle: SavedStateHandle) : ViewModel() {
    private val mutableState = savedStateHandle.respawnMutableStateFlow(::ScreenState)
    val state = mutableState.asStateFlow()

    init {
        savedStateHandle
            .onInit { /* fresh start */ }
            .onRestore { /* restored after process death */ }
    }
}
```

# Package io.buszi.respawn

Creating, observing and configuring state that survives process death.
