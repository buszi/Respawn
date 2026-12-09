@file:OptIn(ExperimentalWasmDsl::class, ExperimentalAbiValidation::class)

import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl
import org.jetbrains.kotlin.gradle.dsl.abi.ExperimentalAbiValidation
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
    alias(libs.plugins.maven.publish)
    alias(libs.plugins.kotlinx.serialization)
    alias(libs.plugins.dokka)
}

kotlin {
    explicitApi()

    abiValidation()

    android {
        namespace = "io.buszi.respawn"
        compileSdk = 37
        minSdk = 23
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

        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.kotlinx.coroutines.test)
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
    }
}
