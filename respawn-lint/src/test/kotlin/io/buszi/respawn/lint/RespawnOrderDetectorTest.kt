package io.buszi.respawn.lint

import com.android.tools.lint.checks.infrastructure.TestFile
import com.android.tools.lint.checks.infrastructure.TestFiles.kotlin
import com.android.tools.lint.checks.infrastructure.TestLintTask
import kotlin.test.Test

class RespawnOrderDetectorTest {

    private fun lint(): TestLintTask = TestLintTask.lint().allowMissingSdk()

    private val respawnStub: TestFile = kotlin(
        """
        package io.buszi.respawn

        import androidx.lifecycle.SavedStateHandle
        import kotlinx.coroutines.flow.MutableStateFlow

        fun <T : Any> SavedStateHandle.respawnMutableStateFlow(
            init: () -> T,
            key: String = "respawn_state"
        ): MutableStateFlow<T> = throw UnsupportedOperationException()

        fun SavedStateHandle.isRestored(key: String = "respawn_state"): Boolean = false
        val SavedStateHandle.isRestored: Boolean
            get() = false

        fun SavedStateHandle.onInit(
            key: String = "respawn_state",
            init: () -> Unit
        ): SavedStateHandle = this

        fun SavedStateHandle.onRestore(
            key: String = "respawn_state",
            restore: () -> Unit
        ): SavedStateHandle = this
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
    fun testCorrectOrderPasses() {
        lint().files(
            androidxStub,
            coroutinesStub,
            respawnStub,
            kotlin(
                """
                package sample

                import androidx.lifecycle.SavedStateHandle
                import androidx.lifecycle.ViewModel
                import io.buszi.respawn.respawnMutableStateFlow
                import io.buszi.respawn.onInit
                import io.buszi.respawn.onRestore

                class ValidViewModel(savedStateHandle: SavedStateHandle) : ViewModel() {
                    private val mutableState = savedStateHandle.respawnMutableStateFlow(init = { 0 })

                    init {
                        savedStateHandle.onInit {
                            println("Initialized")
                        }.onRestore {
                            println("Restored")
                        }
                    }
                }
                """
            ).indented()
        )
        .issues(RespawnOrderDetector.ISSUE_CALL_ORDER)
        .run()
        .expectClean()
    }

    @Test
    fun testOnInitBeforeRespawnFlowFails() {
        lint().files(
            androidxStub,
            coroutinesStub,
            respawnStub,
            kotlin(
                """
                package sample

                import androidx.lifecycle.SavedStateHandle
                import androidx.lifecycle.ViewModel
                import io.buszi.respawn.respawnMutableStateFlow
                import io.buszi.respawn.onInit

                class BadViewModel(savedStateHandle: SavedStateHandle) : ViewModel() {
                    init {
                        savedStateHandle.onInit {
                            println("Bug: called before respawnMutableStateFlow")
                        }
                    }

                    private val mutableState = savedStateHandle.respawnMutableStateFlow(init = { 0 })
                }
                """
            ).indented()
        )
        .issues(RespawnOrderDetector.ISSUE_CALL_ORDER)
        .run()
        .expectErrorCount(1)
        .expectMatches("onInit must be called after respawnMutableStateFlow is initialized for the default state")
    }

    @Test
    fun testOnRestoreBeforeRespawnFlowFails() {
        lint().files(
            androidxStub,
            coroutinesStub,
            respawnStub,
            kotlin(
                """
                package sample

                import androidx.lifecycle.SavedStateHandle
                import androidx.lifecycle.ViewModel
                import io.buszi.respawn.respawnMutableStateFlow
                import io.buszi.respawn.onRestore

                class BadViewModel(savedStateHandle: SavedStateHandle) : ViewModel() {
                    init {
                        savedStateHandle.onRestore {
                            println("Bug: called before respawnMutableStateFlow")
                        }
                    }

                    private val mutableState = savedStateHandle.respawnMutableStateFlow({ 0 })
                }
                """
            ).indented()
        )
        .issues(RespawnOrderDetector.ISSUE_CALL_ORDER)
        .run()
        .expectErrorCount(1)
        .expectMatches("onRestore must be called after respawnMutableStateFlow is initialized for the default state")
    }

    @Test
    fun testIsRestoredPropertyBeforeRespawnFlowFails() {
        lint().files(
            androidxStub,
            coroutinesStub,
            respawnStub,
            kotlin(
                """
                package sample

                import androidx.lifecycle.SavedStateHandle
                import androidx.lifecycle.ViewModel
                import io.buszi.respawn.respawnMutableStateFlow
                import io.buszi.respawn.isRestored

                class BadViewModel(savedStateHandle: SavedStateHandle) : ViewModel() {
                    val wasRestored = savedStateHandle.isRestored

                    private val mutableState = savedStateHandle.respawnMutableStateFlow({ 0 })
                }
                """
            ).indented()
        )
        .issues(RespawnOrderDetector.ISSUE_CALL_ORDER)
        .run()
        .expectErrorCount(1)
        .expectMatches("isRestored must be called after respawnMutableStateFlow is initialized for the default state")
    }

    @Test
    fun testOnInitWithoutRespawnFlowFails() {
        lint().files(
            androidxStub,
            coroutinesStub,
            respawnStub,
            kotlin(
                """
                package sample

                import androidx.lifecycle.SavedStateHandle
                import androidx.lifecycle.ViewModel
                import io.buszi.respawn.onInit

                class MissingFlowViewModel(savedStateHandle: SavedStateHandle) : ViewModel() {
                    init {
                        savedStateHandle.onInit {
                            println("No flow declared at all")
                        }
                    }
                }
                """
            ).indented()
        )
        .issues(RespawnOrderDetector.ISSUE_CALL_ORDER)
        .run()
        .expectErrorCount(1)
        .expectMatches("onInit was called for the default state, but respawnMutableStateFlow is never initialized in this class")
    }

    @Test
    fun testCustomKeyMismatchFails() {
        lint().files(
            androidxStub,
            coroutinesStub,
            respawnStub,
            kotlin(
                """
                package sample

                import androidx.lifecycle.SavedStateHandle
                import androidx.lifecycle.ViewModel
                import io.buszi.respawn.respawnMutableStateFlow
                import io.buszi.respawn.onInit

                class MismatchKeyViewModel(savedStateHandle: SavedStateHandle) : ViewModel() {
                    private val mutableState = savedStateHandle.respawnMutableStateFlow(
                        init = { 0 },
                        key = "key_alpha"
                    )

                    init {
                        savedStateHandle.onInit(key = "key_beta") {
                            println("Wrong key")
                        }
                    }
                }
                """
            ).indented()
        )
        .issues(RespawnOrderDetector.ISSUE_CALL_ORDER)
        .run()
        .expectErrorCount(1)
        .expectMatches("onInit was called for key 'key_beta', but respawnMutableStateFlow is never initialized in this class")
    }

    @Test
    fun testCustomKeyMatchingOrderPasses() {
        lint().files(
            androidxStub,
            coroutinesStub,
            respawnStub,
            kotlin(
                """
                package sample

                import androidx.lifecycle.SavedStateHandle
                import androidx.lifecycle.ViewModel
                import io.buszi.respawn.respawnMutableStateFlow
                import io.buszi.respawn.onInit
                import io.buszi.respawn.onRestore

                class CustomKeyViewModel(savedStateHandle: SavedStateHandle) : ViewModel() {
                    private val mutableState = savedStateHandle.respawnMutableStateFlow(
                        init = { 0 },
                        key = "dashboard_state"
                    )

                    init {
                        savedStateHandle.onInit(key = "dashboard_state") {
                            println("Initialized")
                        }.onRestore(key = "dashboard_state") {
                            println("Restored")
                        }
                    }
                }
                """
            ).indented()
        )
        .issues(RespawnOrderDetector.ISSUE_CALL_ORDER)
        .run()
        .expectClean()
    }

    @Test
    fun testChainedOnInitAndOnRestoreBeforeFlowFails() {
        lint().files(
            androidxStub,
            coroutinesStub,
            respawnStub,
            kotlin(
                """
                package sample

                import androidx.lifecycle.SavedStateHandle
                import androidx.lifecycle.ViewModel
                import io.buszi.respawn.respawnMutableStateFlow
                import io.buszi.respawn.onInit
                import io.buszi.respawn.onRestore

                class BadViewModel(savedStateHandle: SavedStateHandle) : ViewModel() {
                    init {
                        savedStateHandle.onInit {
                            println("Init")
                        }.onRestore {
                            println("Restore")
                        }
                    }

                    private val mutableState = savedStateHandle.respawnMutableStateFlow({ 0 })
                }
                """
            ).indented()
        )
        .issues(RespawnOrderDetector.ISSUE_CALL_ORDER)
        .run()
        .expectErrorCount(2)
        .expectMatches("onInit must be called after respawnMutableStateFlow is initialized for the default state")
        .expectMatches("onRestore must be called after respawnMutableStateFlow is initialized for the default state")
    }

    @Test
    fun testUnrelatedMethodsIgnored() {
        lint().files(
            kotlin(
                """
                package sample

                class OtherClass {
                    init {
                        onInit()
                    }

                    fun onInit() {
                        println("Unrelated method")
                    }
                }
                """
            ).indented()
        )
        .issues(RespawnOrderDetector.ISSUE_CALL_ORDER)
        .run()
        .expectClean()
    }

    @Test
    fun testIsRestoredFunctionWithCustomKeyBeforeFlowFails() {
        lint().files(
            androidxStub,
            coroutinesStub,
            respawnStub,
            kotlin(
                """
                package sample

                import androidx.lifecycle.SavedStateHandle
                import androidx.lifecycle.ViewModel
                import io.buszi.respawn.respawnMutableStateFlow
                import io.buszi.respawn.isRestored

                class BadViewModel(savedStateHandle: SavedStateHandle) : ViewModel() {
                    init {
                        val restored = savedStateHandle.isRestored("custom_key")
                    }

                    private val mutableState = savedStateHandle.respawnMutableStateFlow(
                        init = { 0 },
                        key = "custom_key"
                    )
                }
                """
            ).indented()
        )
        .issues(RespawnOrderDetector.ISSUE_CALL_ORDER)
        .run()
        .expectErrorCount(1)
        .expectMatches("isRestored must be called after respawnMutableStateFlow is initialized for key 'custom_key'")
    }

    @Test
    fun testFunctionCallInsideMethodPassesWhenFlowDeclared() {
        lint().files(
            androidxStub,
            coroutinesStub,
            respawnStub,
            kotlin(
                """
                package sample

                import androidx.lifecycle.SavedStateHandle
                import androidx.lifecycle.ViewModel
                import io.buszi.respawn.respawnMutableStateFlow
                import io.buszi.respawn.isRestored

                class MethodViewModel(savedStateHandle: SavedStateHandle) : ViewModel() {
                    fun checkStatus(savedStateHandle: SavedStateHandle): Boolean {
                        return savedStateHandle.isRestored
                    }

                    private val mutableState = savedStateHandle.respawnMutableStateFlow({ 0 })
                }
                """
            ).indented()
        )
        .issues(RespawnOrderDetector.ISSUE_CALL_ORDER)
        .run()
        .expectClean()
    }
}
