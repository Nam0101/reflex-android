import androidshowcase.reflex.buildlogic.ProjectConfig
import androidshowcase.reflex.buildlogic.configureJUnit
import androidshowcase.reflex.buildlogic.configureKotlinJvm
import androidshowcase.reflex.buildlogic.libs
import org.gradle.api.JavaVersion
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.plugins.JavaPluginExtension
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.dependencies

/**
 * Plain Kotlin/JVM module. Core code lives here: android.* is not on the classpath, so a Core module
 * cannot reference the platform by construction, and it runs headless on the JVM (CLI, behavior tests).
 */
class JvmLibraryConventionPlugin : Plugin<Project> {
  override fun apply(target: Project) = with(target) {
    pluginManager.apply("org.jetbrains.kotlin.jvm")
    extensions.configure<JavaPluginExtension> {
      sourceCompatibility = JavaVersion.VERSION_21
      targetCompatibility = JavaVersion.VERSION_21
    }
    configureKotlinJvm()
    configureJUnit()
    configureAndroidApiCheck()
  }

  /**
   * These modules compile against the whole JDK but run on Android from [ProjectConfig.MIN_SDK], where a newer Java API
   * (`LocalDate.ofInstant`: Android 14) is a NoSuchMethodError. `animalsnifferMain` fails on a call that API level
   * does not have; a module that never runs on Android disables the task.
   */
  private fun Project.configureAndroidApiCheck() {
    pluginManager.apply("ru.vyarus.animalsniffer")
    val version = libs.findVersion("gummyBears").get()
    dependencies {
      add("signature", "com.toasttab.android:gummy-bears-api-${ProjectConfig.MIN_SDK}:$version@signature")
    }
  }
}
