# Module respawn-lint

[![License](https://img.shields.io/badge/License-Apache_2.0-blue.svg)](https://opensource.org/licenses/Apache-2.0)

Android Lint checks for the Respawn state preservation library.

`respawn-lint` provides static analysis rules to prevent subtle bugs when using Respawn in Android and Kotlin Multiplatform projects.

## Overview

Respawn tracks whether a screen's state was restored from process death when `respawnMutableStateFlow` is instantiated. Calling lifecycle callbacks (`onInit`, `onRestore`) or restoration checks (`isRestored`) before `respawnMutableStateFlow` has been initialized will result in `isRestored` returning `false`, causing initialization blocks to erroneously execute even during process restoration.

`respawn-lint` detects these ordering issues at compile time and highlights them directly in the IDE or CI build.

## Rules

### `RespawnCallOrder`

- **Severity**: Error
- **Category**: Correctness
- **Description**: Verifies that `onInit`, `onRestore`, and `isRestored` are called after `respawnMutableStateFlow` is initialized for the corresponding state key.

#### Incorrect Usage

```kotlin
class BadViewModel(savedStateHandle: SavedStateHandle) : ViewModel() {
    init {
        // ❌ ERROR: onInit called before mutableState is initialized
        savedStateHandle.onInit {
            fetchInitialData()
        }
    }

    private val mutableState = savedStateHandle.respawnMutableStateFlow(::ScreenState)
}
```

#### Correct Usage

```kotlin
class GoodViewModel(savedStateHandle: SavedStateHandle) : ViewModel() {
    // ✅ OK: Flow initialized first
    private val mutableState = savedStateHandle.respawnMutableStateFlow(::ScreenState)
    val state = mutableState.asStateFlow()

    init {
        // ✅ OK: onInit called after flow initialization
        savedStateHandle.onInit {
            fetchInitialData()
        }.onRestore {
            restoreCachedData()
        }
    }
}
```

### `RespawnDuplicateKey`

- **Severity**: Error
- **Category**: Correctness
- **Description**: Detects when multiple `respawnMutableStateFlow` calls in the same class reuse the same key (or when multiple flows use the default key without specifying unique keys).

Each `respawnMutableStateFlow` registers a `SavedStateProvider` in `SavedStateHandle` to preserve state across process termination. Reusing a key causes state collisions and overwrites saved data.

#### Incorrect Usage

```kotlin
class BadViewModel(savedStateHandle: SavedStateHandle) : ViewModel() {
    // ❌ ERROR: Both flows use the default state key
    val userFlow = savedStateHandle.respawnMutableStateFlow(init = { User() })
    val settingsFlow = savedStateHandle.respawnMutableStateFlow(init = { Settings() })
}
```

#### Correct Usage

```kotlin
class GoodViewModel(savedStateHandle: SavedStateHandle) : ViewModel() {
    // ✅ OK: Distinct keys for each flow
    val userFlow = savedStateHandle.respawnMutableStateFlow(
        init = { User() },
        key = "user_state"
    )
    val settingsFlow = savedStateHandle.respawnMutableStateFlow(
        init = { Settings() },
        key = "settings_state"
    )
}
```

### Custom Keys

When managing multiple state flows with custom keys, the lint detector ensures each callback matches an existing flow with the identical key:

```kotlin
class DashboardViewModel(savedStateHandle: SavedStateHandle) : ViewModel() {
    val mainState = savedStateHandle.respawnMutableStateFlow(
        init = { MainState() },
        key = "main_state"
    )

    init {
        // ✅ OK: Matching key "main_state"
        savedStateHandle.onInit(key = "main_state") {
            loadMainDashboard()
        }
    }
}
```

## Integration

If you use the `io.github.buszi.respawn:respawn` dependency, `respawn-lint` is automatically bundled and packaged via `lintPublish` for Android consumers.

To run the checks manually in your project:

```bash
./gradlew lint
```
