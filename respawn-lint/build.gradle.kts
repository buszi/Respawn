import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.dokka)
}

java {
    sourceCompatibility = JavaVersion.VERSION_21
    targetCompatibility = JavaVersion.VERSION_21
}

tasks.withType<JavaCompile>().configureEach {
    options.release.set(21)
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_21)
    }
}

dependencies {
    compileOnly(kotlin("stdlib"))
    compileOnly(libs.lint.api)
    compileOnly(libs.lint.checks)

    testImplementation(libs.lint.tests)
    testImplementation(libs.lint.api)
    testImplementation(libs.lint.checks)
    testImplementation(kotlin("test"))
}

tasks.jar {
    manifest {
        attributes(
            "Lint-Registry-v2" to "io.buszi.respawn.lint.RespawnIssueRegistry"
        )
    }
}

dokka {
    dokkaSourceSets.configureEach {
        includes.from(file("MODULE.md"))
    }
}
