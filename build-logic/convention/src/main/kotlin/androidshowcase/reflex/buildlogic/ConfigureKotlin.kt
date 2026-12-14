package androidshowcase.reflex.buildlogic

import org.gradle.api.Project
import org.gradle.api.tasks.testing.Test
import org.gradle.kotlin.dsl.dependencies
import org.gradle.kotlin.dsl.withType
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.tasks.KotlinJvmCompile

internal fun Project.configureKotlinJvm() {
  tasks.withType<KotlinJvmCompile>().configureEach {
    // compileTestKotlin, compileDebugUnitTestKotlin, compileDebugAndroidTestKotlin.
    val isTest = name.contains("Test")
    compilerOptions {
      jvmTarget.set(JvmTarget.JVM_21)
      freeCompilerArgs.addAll(
        // Every result must be used or dropped on purpose (`val _ =`): a Result<T, AppError> nobody reads is a lost
        // error. Kotlin checks only the standard library's functions by default; `full` checks ours too. Tests call
        // for the side effect and assert afterwards, so the check is off there.
        "-Xreturn-value-checker=${if (isTest) "disable" else "full"}",
        // Reports `==` that is always false between unrelated data classes, data objects, value classes and enums.
        "-Xstrict-equality-for-structural-classes",
      )
    }
  }
}

/** JUnit 6 (Jupiter) for JVM unit tests. Gradle 9 needs the platform launcher on the test runtime. */
internal fun Project.configureJUnit() {
  dependencies {
    add("testImplementation", platform(libs.lib("junit-bom")))
    add("testImplementation", libs.lib("junit-jupiter"))
    add("testImplementation", libs.lib("kotlinx-coroutines-test"))
    add("testRuntimeOnly", libs.lib("junit-platform-launcher"))
  }
  tasks.withType<Test>().configureEach {
    useJUnitPlatform()
    maxParallelForks = (Runtime.getRuntime().availableProcessors() / 2).coerceAtLeast(1)
    // A hung test fails, named, instead of holding the build until CI kills it: `advanceUntilIdle()` over a stream
    // that never ends spins forever. In a separate thread, because that spin ignores the interrupt the default
    // same-thread mode sends. A test that needs longer says so with @Timeout.
    systemProperty("junit.jupiter.execution.timeout.default", "30 s")
    systemProperty("junit.jupiter.execution.timeout.thread.mode.default", "SEPARATE_THREAD")
  }
}
