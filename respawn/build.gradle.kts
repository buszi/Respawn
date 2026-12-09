@file:OptIn(ExperimentalWasmDsl::class, ExperimentalAbiValidation::class)

import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl
import org.jetbrains.kotlin.gradle.dsl.abi.ExperimentalAbiValidation
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.dsl.KotlinVersion

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
    alias(libs.plugins.maven.publish)
    alias(libs.plugins.kotlinx.serialization)
    alias(libs.plugins.dokka)
}

kotlin {
    explicitApi()

    // Build with the current compiler but compile for an older Kotlin, so JVM and Android consumers can use
    // Kotlin 2.0+ and aren't forced onto a newer kotlin-stdlib. Klib targets (iOS, JS, Wasm) can't go below the
    // compiler version, see the JS and Wasm stdlib dependencies below.
    val minKotlin = libs.versions.respawn.kotlin.get()
    coreLibrariesVersion = minKotlin
    compilerOptions {
        languageVersion.set(KotlinVersion.fromVersion(minKotlin.substringBeforeLast('.')))
        apiVersion.set(KotlinVersion.fromVersion(minKotlin.substringBeforeLast('.')))
        // The old language version is deliberate, don't warn about it.
        freeCompilerArgs.add("-Xsuppress-version-warnings")
    }

    abiValidation()

    android {
        namespace = "io.buszi.respawn"
        compileSdk = 37
        minSdk = 21
        compilerOptions {
            jvmTarget = JvmTarget.JVM_11
        }
    }

    jvm {
        compilerOptions {
            jvmTarget = JvmTarget.JVM_11
        }
    }
    js { browser() }
    wasmJs { browser() }
    iosArm64()
    iosSimulatorArm64()

    sourceSets {
        commonMain.dependencies {
            api(libs.kotlinx.coroutines.core)
            api(libs.kotlinx.serialization.core)
            api(libs.androidx.viewmodel.savedstate)
            api(libs.androidx.savedstate)
        }

        // The JS and Wasm stdlib must match the compiler version, so coreLibrariesVersion can't apply there.
        jsMain.dependencies {
            implementation(kotlin("stdlib", libs.versions.kotlin.get()))
            implementation(kotlin("dom-api-compat", libs.versions.kotlin.get()))
        }
        wasmJsMain.dependencies {
            implementation(kotlin("stdlib", libs.versions.kotlin.get()))
        }

        commonTest.dependencies {
            // Test-only, never published: use the compiler's version, which JS and Wasm require.
            implementation(kotlin("test", libs.versions.kotlin.get()))
        }
    }
}

dependencies {
    lintPublish(project(":respawn-lint"))
}

mavenPublishing {
    publishToMavenCentral()
    coordinates("io.github.buszi.respawn", "respawn", "1.1.0")

    pom {
        name = "Respawn"
        description = "Kotlin Multiplatform ViewModel state restoration after process death"
        url = "https://github.com/buszi/Respawn"

        licenses {
            license {
                name = "The Apache Software License, Version 2.0"
                url = "https://www.apache.org/licenses/LICENSE-2.0.txt"
                distribution = "repo"
            }
        }

        developers {
            developer {
                id = "buszi"
                name = "Kacper Wojciechowski"
                email = "kacper.wojciechowski08090@gmail.com"
            }
        }

        scm {
            url = "https://github.com/buszi/Respawn.git"
        }
    }
    if (project.hasProperty("signing.keyId") || project.hasProperty("signingInMemoryKey")) signAllPublications()
}

dokka {
    dokkaPublications.html {
        outputDirectory.set(rootDir.resolve("docs"))
    }
    dokkaSourceSets.configureEach {
        includes.from(file("MODULE.md"))

        // Link each declaration to its source on GitHub. The docs workflow runs on a release tag, so links point
        // at that tag; local builds point at main.
        sourceLink {
            val ref = providers.environmentVariable("GITHUB_REF_NAME").orElse("main").get()
            localDirectory.set(file("src"))
            remoteUrl("https://github.com/buszi/Respawn/tree/$ref/respawn/src")
            remoteLineSuffix.set("#L")
        }

        // Make types from dependencies (MutableStateFlow, KSerializer, SavedStateHandle, ...) clickable.
        externalDocumentationLinks.register("kotlinx.coroutines") {
            url("https://kotlinlang.org/api/kotlinx.coroutines/")
        }
        externalDocumentationLinks.register("kotlinx.serialization") {
            url("https://kotlinlang.org/api/kotlinx.serialization/")
        }
        externalDocumentationLinks.register("androidx") {
            url("https://developer.android.com/reference/kotlin/")
            packageListUrl("https://developer.android.com/reference/kotlin/androidx/package-list")
        }
    }
}
