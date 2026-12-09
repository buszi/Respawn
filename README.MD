# Respawn

[![Maven Central](https://img.shields.io/maven-central/v/io.github.buszi.respawn/respawn.svg)](https://central.sonatype.com/artifact/io.github.buszi.respawn/respawn)
[![License](https://img.shields.io/badge/License-Apache_2.0-blue.svg)](https://opensource.org/licenses/Apache-2.0)

Kotlin Multiplatform state preservation across process death.

Respawn bridges Android's `SavedStateHandle` with `kotlinx.serialization` to seamlessly persist and recover screen state across process boundaries. It eliminates the need for `@Parcelize` or manual bundle manipulation by providing a standard, reactive `MutableStateFlow` backed by pure Kotlin serialization.

---

## Why Respawn?

In modern Android and Kotlin Multiplatform apps, `ViewModel` effortlessly survives configuration changes like screen rotations. However, when the OS kills the application process in the background due to memory pressure, all in-memory ViewModel state is lost.

Traditionally, surviving process death meant:
- Storing individual primitive keys manually in `SavedStateHandle`.
- Using Android-specific `@Parcelize` annotations on data classes, breaking multiplatform purity.
- Writing tedious bundle mapping code.

**Respawn solves this by letting you define your screen state as a standard Kotlin `@Serializable` data class and wrapping it in a `MutableStateFlow`.** It handles synchronous state saving and restoration under the hood without extra boilerplate.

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
            implementation("io.github.buszi.respawn:respawn:1.1.0")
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

    // 1. Initialize your flow; automatically restored on process death
    private val mutableState = savedStateHandle.respawnMutableStateFlow(::ScreenState)
    val state = mutableState.asStateFlow()

    init {
        // 2. React to lifecycle events
        savedStateHandle.onInit {
            // Runs only on fresh application launches (e.g. initial network fetch)
        }.onRestore {
            // Runs only when recovering from process death (e.g. reload cached data or track analytics)
        }
    }

    fun increment() {
        // 3. Update flow normally; state will be preserved automatically
        mutableState.update { it.copy(counter = it.counter + 1) }
    }
}
```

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
}
```

---

## Performance & Memory: Using `@Transient`

`SavedStateHandle` is subject to operating system transaction limits (such as Android's 1MB transaction buffer). Serializing large collections or heavy data structures into the saved state bundle can degrade performance or trigger `TransactionTooLargeException`.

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

## Unit Testing

Because `SavedStateHandle` is multiplatform in Jetpack Lifecycle, testing ViewModels that use Respawn is straightforward and requires no mocking:

```kotlin
class MyViewModelTest {

    @Test
    fun testInitialState() {
        val viewModel = MyViewModel(SavedStateHandle())
        assertEquals(0, viewModel.state.value.counter)
    }

    @Test
    fun testStateMutation() {
        val viewModel = MyViewModel(SavedStateHandle())
        viewModel.increment()
        assertEquals(1, viewModel.state.value.counter)
    }
}
```

---

## Built-in Lint Checks

Respawn bundles custom Android Lint checks to prevent common pitfalls at compile time:

- **`RespawnCallOrder`**: Verifies that `onInit`, `onRestore`, and `isRestored` are not invoked before `respawnMutableStateFlow` is initialized, and warns if `respawnMutableStateFlow` is missing for the specified key.
- **`RespawnDuplicateKey`**: Detects when multiple `respawnMutableStateFlow` calls within the same class reuse the same key or multiple flows reuse the default key without specifying unique keys.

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

Generate the API documentation using Dokka:

```bash
./gradlew :respawn:dokkaGeneratePublicationHtml
```

Generated HTML docs will be exported to the `/docs` directory (configured for GitHub Pages).

---

## License

```
Copyright 2026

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
