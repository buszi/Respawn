# Respawn

[![Maven Central](https://img.shields.io/maven-central/v/io.github.buszi.respawn/respawn.svg)](https://central.sonatype.com/artifact/io.github.buszi.respawn/respawn)
[![Docs](https://img.shields.io/badge/docs-API_reference-blue.svg)](https://buszi.github.io/Respawn/)
[![License](https://img.shields.io/badge/License-Apache_2.0-blue.svg)](https://opensource.org/licenses/Apache-2.0)

Kotlin Multiplatform state preservation across process death.

Respawn bridges `SavedStateHandle` with `kotlinx.serialization`: you keep your screen state in a regular `MutableStateFlow` of a `@Serializable` class, and Respawn saves it when the process is killed and restores it when the screen comes back. No `@Parcelize`, no manual bundle code.

---

## Why Respawn?

A `ViewModel` survives configuration changes like screen rotations. It does not survive the OS killing your app's process in the background to reclaim memory: when the user returns, the screen is recreated and all in-memory state is gone.

Traditionally, surviving process death meant:
- Storing individual primitive keys manually in `SavedStateHandle`.
- Using Android-specific `@Parcelize` annotations on data classes, which doesn't work in common code.
- Writing tedious bundle mapping code.

**With Respawn you define your screen state as a `@Serializable` data class and get a `MutableStateFlow` for it.** Saving and restoring happen automatically.

### Compared to built-in APIs

Jetpack Lifecycle offers two related APIs on `SavedStateHandle`. Respawn combines what each of them does and adds restore callbacks and lint checks:

| | `saved { }` delegate | `getMutableStateFlow()` | Respawn |
|---|---|---|---|
| Any `@Serializable` type | ✅ | ❌ only types a `SavedState` can hold | ✅ |
| Observable `StateFlow` | ❌ plain property | ✅ | ✅ |
| Know whether state was restored | manual | manual | ✅ `onInit` / `onRestore` / `isRestored` |
| Serialization errors reported, never crash | – | – | ✅ |
| Lint checks for misuse | ❌ | ❌ | ✅ |

If you only need a single primitive value, `getMutableStateFlow()` is enough. Respawn is for whole screen states.

---

## Supported Targets & Compatibility

Respawn is built for Kotlin Multiplatform and supports:
- **Android**: `minSdk = 21` (Android 5.0+)
- **iOS**: `iosArm64`, `iosSimulatorArm64`
- **JVM**: `JVM_11` bytecode (Java 11+)
- **JavaScript**: Browser (IR)
- **WasmJS**: Browser

Kotlin: **2.0+** on Android and JVM, **2.4+** on iOS, JS and Wasm (Kotlin/Native, JS and Wasm libraries can only be read by a compiler at least as new as the one that built them).

Respawn is built against the oldest dependency versions it supports (lifecycle 2.9.2, savedstate 1.4.0, kotlinx-coroutines 1.9.0, kotlinx-serialization 1.7.3), so it never forces upgrades on your project.

---

## Installation

Add the dependency to your `commonMain` source set in `build.gradle.kts`:

```kotlin
kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation("io.github.buszi.respawn:respawn:1.2.0")
        }
    }
}
```

Make sure the `kotlinx.serialization` plugin is applied to your project:

```kotlin
plugins {
    kotlin("plugin.serialization") version "..."
}
```

---

## Quick Start

Define your UI state as a `@Serializable` data class and initialize it inside your `ViewModel` using `respawnMutableStateFlow`:

```kotlin
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import io.buszi.respawn.onInit
import io.buszi.respawn.onRestore
import io.buszi.respawn.respawnMutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.Serializable

@Serializable
data class ScreenState(
    val counter: Int = 0,
    val textInput: String = ""
)

class MyViewModel(
    savedStateHandle: SavedStateHandle
) : ViewModel() {

    // 1. Create the flow; it's restored automatically after process death
    private val mutableState = savedStateHandle.respawnMutableStateFlow(::ScreenState)
    val state = mutableState.asStateFlow()

    init {
        // 2. React to how the screen was started (after creating the flow)
        savedStateHandle.onInit {
            // Runs only on a fresh start (e.g. initial network fetch)
        }.onRestore {
            // Runs only when recovering from process death (e.g. reload cached data or track analytics)
        }
    }

    fun increment() {
        // 3. Update the flow normally; the latest value is saved automatically
        mutableState.update { it.copy(counter = it.counter + 1) }
    }
}
```

### Rules

1. **Create the flow before calling `onInit`, `onRestore` or `isRestored`** for its key. Whether state was restored is only known once Respawn has tried to decode it; called earlier, they report a fresh start.
2. **Give every flow in a `ViewModel` its own key.** Two flows on the same key overwrite each other's saved state.
3. **Keep the saved state small.** It's stored in the OS's saved state, which has a hard size limit; see [How Big Can Saved State Be?](#how-big-can-saved-state-be) for real numbers.

The bundled [lint checks](#built-in-lint-checks) catch the first two in Android projects.

---

## Multiple State Flows

If a single `ViewModel` manages multiple independent UI components, dialogs, or sheets, you can pass custom keys:

```kotlin
class DashboardViewModel(savedStateHandle: SavedStateHandle) : ViewModel() {

    val mainState = savedStateHandle.respawnMutableStateFlow(
        init = { MainState() },
        key = "main_state"
    )

    val filterState = savedStateHandle.respawnMutableStateFlow(
        init = { FilterState() },
        key = "filter_state"
    )

    init {
        savedStateHandle.onInit(key = "main_state") { loadDashboard() }
    }
}
```

---

## Performance & Memory: Using `@Transient`

`SavedStateHandle` is subject to operating system limits (such as Android's 1MB transaction buffer). Serializing large collections or heavy data structures into the saved state can degrade performance or trigger `TransactionTooLargeException`.

For data that can be quickly re-fetched or loaded from a local database/cache (such as feed items, paginated lists, or search results), use the `@Transient` annotation from `kotlinx.serialization` to exclude them from state persistence:

```kotlin
@Serializable
data class FeedState(
    val selectedTab: String = "Home",                      // Persisted across process death
    @Transient val feedItems: List<FeedItem> = emptyList() // Omitted from serialization
)
```

Upon restoration, `selectedTab` is retained, and you can reload `feedItems` from your local database inside `onRestore`:

```kotlin
init {
    savedStateHandle.onInit {
        fetchFeedFromNetwork(state.value.selectedTab)
    }.onRestore {
        loadCachedFeedFromDatabase(state.value.selectedTab)
    }
}
```

---

## How Big Can Saved State Be?

When your app goes to the background, Android sends the activity's whole saved state to the system in a single binder transaction. If it's too big, the app crashes with `TransactionTooLargeException`.

These numbers were measured with Respawn 1.2.0 on an Android 16 (API 36) emulator, by saving more and more screens until the app crashed:

- **The app crashes at about 520 KB of total saved state**, not the 1 MB that's often quoted.
- **That budget is shared by everything the activity saves**: the state of every screen on the back stack (with multiple back stacks, every tab's stack, not just the visible one), Compose `rememberSaveable` values, navigation's own state, fragments, and other libraries.
- **Android recommends staying under 50 KB** in total.

### Real-world examples

An **order details screen**: header, status, description, a timeline of updates, attached files, line items and an error dialog. Most of it comes from a local database.

| What's saved | Size per screen | Screens before crash |
|---|---|---|
| Everything (300-char description, 5 updates, 3 files, 8 line items) | 12 KB | 43 |
| Everything, for a large order (2,000-char description, 30 updates, 15 files, 50 line items) | 60 KB | 8 |
| **Only UI state**: id, flags, error dialog; database data `@Transient` | **0.7 KB** | **668** |

An **event creation form** with about 40 fields: dates, a rich-text description, participants, attachments, toggles and validation errors.

| What's saved | Size per screen | Screens before crash |
|---|---|---|
| **The user's input**; dropdown options and loading flag `@Transient` (1,000-char description, 5 participants, 3 attachments) | **6.3 KB** | **80** |
| The same, plus 30 dropdown options | 16 KB | 32 |
| Worst-case input (10,000-char description, 50 participants, 10 attachments) | 29 KB | 17 |

Saving took 0.05–3 ms per screen on the emulator. It happens on the main thread, for all screens at once, so expect it to be several times slower on low-end phones.

What that state looks like in code:

```kotlin
@Serializable
data class EventFormState(
    val title: String = "",
    val descriptionHtml: String = "",
    val startDateTime: LocalDateTime? = null,
    val endDateTime: LocalDateTime? = null,
    val endDateTimeError: Message? = null,
    val selectedVenue: SelectedItem? = null,
    val participantIds: List<Long> = emptyList(),
    val attachments: List<Attachment> = emptyList(),
    val currentStep: FormStep = FormStep.BASICS,
    val showExitConfirmation: Boolean = false,
    @Transient val venueOptions: List<VenueOption> = emptyList(), // reloaded from the database
    @Transient val isLoading: Boolean = false,                    // never restore a spinner
)
```

### Guidelines

- **A few KB per screen is safe** with any realistic back stack. An empty state costs about 100 bytes, because default values aren't saved.
- **Don't save what you can reload.** Lists from a database or network, dropdown options and anything cached belong in `@Transient`. In the details screen above, that made the state 17 times smaller.
- **Cap unbounded user input.** Strings take 2 bytes per character, so a text field with about 250,000 characters crashes the app on its own. Watch for rich-text editors that store pasted images inline as base64.
- **Watch lists that grow with real data.** A list of selected IDs may hold 5 items in testing and 2,000 for a power user.
- **Never save loading flags.** A restored `isLoading = true` shows a spinner that never stops.

To check your own state, measure it in an Android test:

```kotlin
val parcel = Parcel.obtain()
try {
    parcel.writeBundle(encodeToSavedState(MyScreenState(/* realistic data */)))
    println("Saved state: ${parcel.dataSize()} bytes")
} finally {
    parcel.recycle()
}
```

---

## Handling Serialization Errors

Serialization can fail, for example when a field isn't serializable or when the shape of your state changed between app versions. When that happens Respawn never crashes: a failed restore falls back to `init`, and a failed save stores an empty state.

By default these errors are printed with `println`. To send them to your own logger or crash reporter, set a global handler once at app startup:

```kotlin
Respawn.errorHandler = RespawnErrorHandler { key, error ->
    Log.w("Respawn", "Failed to save or restore '$key'", error)
}
```

To handle errors for a single flow, pass `onSerializationError`. It replaces the global handler for that flow:

```kotlin
val state = savedStateHandle.respawnMutableStateFlow(
    init = ::ScreenState,
    onSerializationError = { error -> analytics.track("state_restore_failed", error) },
)
```

---

## Testing

### Unit tests

`SavedStateHandle` can be created directly in common tests, so no mocking is needed. To simulate a restore after process death, pass in previously saved state under the flow's key:

```kotlin
import androidx.lifecycle.SavedStateHandle
import androidx.savedstate.serialization.encodeToSavedState
import io.buszi.respawn.RespawnDefaults
import io.buszi.respawn.isRestored

class MyViewModelTest {

    @Test
    fun startsFresh() {
        val viewModel = MyViewModel(SavedStateHandle())
        assertEquals(0, viewModel.state.value.counter)
    }

    @Test
    fun restoresStateAfterProcessDeath() {
        val savedState = encodeToSavedState(ScreenState(counter = 5))
        val handle = SavedStateHandle(mapOf(RespawnDefaults.DEFAULT_KEY to savedState))

        val viewModel = MyViewModel(handle)

        assertEquals(5, viewModel.state.value.counter)
        assertTrue(handle.isRestored)
    }
}
```

### On an Android device

Rotating the screen or enabling "Don't keep activities" does **not** kill the process, so it doesn't test Respawn. To test real process death:

1. Open the screen and change some state.
2. Put the app in the background (press Home).
3. Kill the process: `adb shell am kill <your.package.name>` (or use **Terminate Application** in Android Studio's Logcat window).
4. Return to the app from the recent apps screen. The screen should come back with its state, and `onRestore` should run.

---

## Built-in Lint Checks

Respawn bundles Android Lint checks that catch common mistakes at build time. They're applied automatically in Android projects that depend on Respawn:

- **`RespawnCallOrder`**: Reports `onInit`, `onRestore` or `isRestored` calls made before `respawnMutableStateFlow` is created for that key, or for a key that has no flow at all.
- **`RespawnDuplicateKey`**: Reports multiple `respawnMutableStateFlow` calls in the same class that use the same key, including several flows that all use the default key.

See [the lint rules documentation](respawn-lint/MODULE.md) for examples of each.

---

## Platforms Other Than Android

Process death is mainly an Android concern. On other platforms Respawn restores state only if the framework hosting your `ViewModel` saves and restores its `SavedStateHandle`. When nothing is saved, the flow simply starts from `init` and `onInit` runs, the same as a fresh start, so the same code works everywhere.

---

## Running the Sample Application

The repository contains a sample Compose Multiplatform application demonstrating Respawn in action across all supported targets:

- **Desktop JVM:** `./gradlew :sample:desktopApp:run`
- **Android:** Open the project in Android Studio and run the `androidApp` target
- **iOS:** Open `sample/iosApp/iosApp.xcodeproj` in Xcode and run the app
- **JavaScript:** `./gradlew :sample:webApp:jsBrowserDevelopmentRun`
- **Wasm:** `./gradlew :sample:webApp:wasmJsBrowserDevelopmentRun`

---

## Documentation

The API reference is published at **[buszi.github.io/Respawn](https://buszi.github.io/Respawn/)**.

To build it locally, run `./gradlew :respawn:dokkaGeneratePublicationHtml`.

---

## Contributing

Bug reports, ideas and pull requests are welcome. See [CONTRIBUTING.md](CONTRIBUTING.md) for how to build, test and submit changes.

---

## License

```
Copyright 2026 Kacper Wojciechowski

Licensed under the Apache License, Version 2.0 (the "License");
you may not use this file except in compliance with the License.
You may obtain a copy of the License at

    http://www.apache.org/licenses/LICENSE-2.0

Unless required by applicable law or agreed to in writing, software
distributed under the License is distributed on an "AS IS" BASIS,
WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
See the License for the specific language governing permissions and
limitations under the License.
```
