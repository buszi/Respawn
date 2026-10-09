package io.buszi.respawn.lint

import com.android.tools.lint.checks.infrastructure.TestFile
import com.android.tools.lint.checks.infrastructure.TestFiles.kotlin
import com.android.tools.lint.checks.infrastructure.TestLintTask
import kotlin.test.Test

class RespawnDuplicateKeyDetectorTest {

    private fun lint(): TestLintTask = TestLintTask.lint().allowMissingSdk()

    private val serializationStub: TestFile = kotlin(
        """
        package kotlinx.serialization

        interface KSerializer<T>
        """
    ).indented()

    private val respawnStub: TestFile = kotlin(
        """
        package io.buszi.respawn

        import androidx.lifecycle.SavedStateHandle
        import kotlinx.coroutines.flow.MutableStateFlow
        import kotlinx.serialization.KSerializer

        fun <T> SavedStateHandle.respawnMutableStateFlow(
            serializer: KSerializer<T>,
            init: () -> T,
            key: String = "respawn_state"
        ): MutableStateFlow<T> = throw UnsupportedOperationException()

        fun <T : Any> SavedStateHandle.respawnMutableStateFlow(
            init: () -> T,
            key: String = "respawn_state"
        ): MutableStateFlow<T> = throw UnsupportedOperationException()
        """
    ).indented()

    private val androidxStub: TestFile = kotlin(
        """
        package androidx.lifecycle

        abstract class ViewModel
        class SavedStateHandle
        """
    ).indented()

    private val coroutinesStub: TestFile = kotlin(
        """
        package kotlinx.coroutines.flow

        interface StateFlow<out T>
        interface MutableStateFlow<T> : StateFlow<T>
        """
    ).indented()

    @Test
    fun testDistinctKeysPasses() {
        lint().files(
            androidxStub,
            coroutinesStub,
            serializationStub,
            respawnStub,
            kotlin(
                """
                package sample

                import androidx.lifecycle.SavedStateHandle
                import androidx.lifecycle.ViewModel
                import io.buszi.respawn.respawnMutableStateFlow

                class GoodViewModel(savedStateHandle: SavedStateHandle) : ViewModel() {
                    val flowA = savedStateHandle.respawnMutableStateFlow(init = { 0 }, key = "key_a")
                    val flowB = savedStateHandle.respawnMutableStateFlow(init = { "hello" }, key = "key_b")
                }
                """
            ).indented()
        )
        .issues(RespawnDuplicateKeyDetector.ISSUE_DUPLICATE_KEY)
        .run()
        .expectClean()
    }

    @Test
    fun testSingleDefaultKeyPasses() {
        lint().files(
            androidxStub,
            coroutinesStub,
            serializationStub,
            respawnStub,
            kotlin(
                """
                package sample

                import androidx.lifecycle.SavedStateHandle
                import androidx.lifecycle.ViewModel
                import io.buszi.respawn.respawnMutableStateFlow

                class SingleFlowViewModel(savedStateHandle: SavedStateHandle) : ViewModel() {
                    val flow = savedStateHandle.respawnMutableStateFlow(init = { 0 })
                }
                """
            ).indented()
        )
        .issues(RespawnDuplicateKeyDetector.ISSUE_DUPLICATE_KEY)
        .run()
        .expectClean()
    }

    @Test
    fun testDuplicateDefaultKeyFails() {
        lint().files(
            androidxStub,
            coroutinesStub,
            serializationStub,
            respawnStub,
            kotlin(
                """
                package sample

                import androidx.lifecycle.SavedStateHandle
                import androidx.lifecycle.ViewModel
                import io.buszi.respawn.respawnMutableStateFlow

                class BadViewModel(savedStateHandle: SavedStateHandle) : ViewModel() {
                    val flow1 = savedStateHandle.respawnMutableStateFlow(init = { 0 })
                    val flow2 = savedStateHandle.respawnMutableStateFlow(init = { "text" })
                }
                """
            ).indented()
        )
        .issues(RespawnDuplicateKeyDetector.ISSUE_DUPLICATE_KEY)
        .run()
        .expectErrorCount(1)
        .expectMatches("respawnMutableStateFlow called with the default state key, which is already used by another flow in this class")
    }

    @Test
    fun testDuplicateCustomKeyFails() {
        lint().files(
            androidxStub,
            coroutinesStub,
            serializationStub,
            respawnStub,
            kotlin(
                """
                package sample

                import androidx.lifecycle.SavedStateHandle
                import androidx.lifecycle.ViewModel
                import io.buszi.respawn.respawnMutableStateFlow

                class BadViewModel(savedStateHandle: SavedStateHandle) : ViewModel() {
                    val flow1 = savedStateHandle.respawnMutableStateFlow(init = { 0 }, key = "shared_key")
                    val flow2 = savedStateHandle.respawnMutableStateFlow(init = { 10 }, key = "shared_key")
                }
                """
            ).indented()
        )
        .issues(RespawnDuplicateKeyDetector.ISSUE_DUPLICATE_KEY)
        .run()
        .expectErrorCount(1)
        .expectMatches("respawnMutableStateFlow called with key 'shared_key', which is already used by another flow in this class")
    }

    @Test
    fun testTripleDuplicateKeyReportsAllDuplicates() {
        lint().files(
            androidxStub,
            coroutinesStub,
            serializationStub,
            respawnStub,
            kotlin(
                """
                package sample

                import androidx.lifecycle.SavedStateHandle
                import androidx.lifecycle.ViewModel
                import io.buszi.respawn.respawnMutableStateFlow

                class BadViewModel(savedStateHandle: SavedStateHandle) : ViewModel() {
                    val flow1 = savedStateHandle.respawnMutableStateFlow(init = { 0 }, key = "same_key")
                    val flow2 = savedStateHandle.respawnMutableStateFlow(init = { 1 }, key = "same_key")
                    val flow3 = savedStateHandle.respawnMutableStateFlow(init = { 2 }, key = "same_key")
                }
                """
            ).indented()
        )
        .issues(RespawnDuplicateKeyDetector.ISSUE_DUPLICATE_KEY)
        .run()
        .expectErrorCount(2)
        .expectMatches("respawnMutableStateFlow called with key 'same_key', which is already used by another flow in this class")
    }

    @Test
    fun testNestedClassesWithSameKeyPasses() {
        lint().files(
            androidxStub,
            coroutinesStub,
            serializationStub,
            respawnStub,
            kotlin(
                """
                package sample

                import androidx.lifecycle.SavedStateHandle
                import androidx.lifecycle.ViewModel
                import io.buszi.respawn.respawnMutableStateFlow

                class OuterViewModel(savedStateHandle: SavedStateHandle) : ViewModel() {
                    val outerFlow = savedStateHandle.respawnMutableStateFlow(init = { 0 })

                    class InnerViewModel(savedStateHandle: SavedStateHandle) : ViewModel() {
                        val innerFlow = savedStateHandle.respawnMutableStateFlow(init = { 0 })
                    }
                }
                """
            ).indented()
        )
        .issues(RespawnDuplicateKeyDetector.ISSUE_DUPLICATE_KEY)
        .run()
        .expectClean()
    }

    @Test
    fun testPositionalKeyAndSerializerDuplicateFails() {
        lint().files(
            androidxStub,
            coroutinesStub,
            serializationStub,
            respawnStub,
            kotlin(
                """
                package sample

                import androidx.lifecycle.SavedStateHandle
                import androidx.lifecycle.ViewModel
                import io.buszi.respawn.respawnMutableStateFlow
                import kotlinx.serialization.KSerializer

                class BadViewModel(savedStateHandle: SavedStateHandle, serializer: KSerializer<Int>) : ViewModel() {
                    val flow1 = savedStateHandle.respawnMutableStateFlow({ 0 }, "custom_pos_key")
                    val flow2 = savedStateHandle.respawnMutableStateFlow(serializer, { 10 }, "custom_pos_key")
                }
                """
            ).indented()
        )
        .issues(RespawnDuplicateKeyDetector.ISSUE_DUPLICATE_KEY)
        .run()
        .expectErrorCount(1)
        .expectMatches("respawnMutableStateFlow called with key 'custom_pos_key', which is already used by another flow in this class")
    }

    @Test
    fun testDefaultKeyAndCustomKeyInSameClassPasses() {
        lint().files(
            androidxStub,
            coroutinesStub,
            serializationStub,
            respawnStub,
            kotlin(
                """
                package sample

                import androidx.lifecycle.SavedStateHandle
                import androidx.lifecycle.ViewModel
                import io.buszi.respawn.respawnMutableStateFlow

                class MixedKeysViewModel(savedStateHandle: SavedStateHandle) : ViewModel() {
                    val defaultFlow = savedStateHandle.respawnMutableStateFlow(init = { 0 })
                    val customFlow = savedStateHandle.respawnMutableStateFlow(init = { "text" }, key = "custom_key")
                }
                """
            ).indented()
        )
        .issues(RespawnDuplicateKeyDetector.ISSUE_DUPLICATE_KEY)
        .run()
        .expectClean()
    }
}
