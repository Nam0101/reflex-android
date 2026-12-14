import androidshowcase.reflex.buildlogic.lib
import androidshowcase.reflex.buildlogic.libs
import com.android.build.api.dsl.ApplicationExtension
import com.android.build.api.dsl.LibraryExtension
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import io.github.takahirom.roborazzi.RoborazziExtension
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.tasks.testing.Test
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.dependencies
import org.gradle.kotlin.dsl.findByType
import org.gradle.kotlin.dsl.getByType
import org.gradle.kotlin.dsl.withType
import org.jetbrains.kotlin.compose.compiler.gradle.ComposeCompilerGradlePluginExtension

/**
 * Compose for an Android module: compiler plugin, stability config and the BOM-aligned UI basics. In library modules
 * every @Preview is also a screenshot test: see [configureScreenshotTests].
 */
class ComposeConventionPlugin : Plugin<Project> {
  override fun apply(target: Project) = with(target) {
    pluginManager.apply("org.jetbrains.kotlin.plugin.compose")

    // AGP 9.5 renders @Preview through a Gradle task that needs compiled resources in unit tests; Robolectric reads
    // them too (strings, drawables, fonts) when it renders a preview.
    extensions.findByType<ApplicationExtension>()?.apply {
      buildFeatures.compose = true
      testOptions.unitTests.isIncludeAndroidResources = true
    }
    extensions.findByType<LibraryExtension>()?.apply {
      buildFeatures.compose = true
      testOptions.unitTests.isIncludeAndroidResources = true
      configureScreenshotTests()
    }

    extensions.configure<ComposeCompilerGradlePluginExtension> {
      stabilityConfigurationFiles.add(
        isolated.rootProject.projectDirectory.file("config/compose/compose_compiler_config.conf"),
      )
      // ./gradlew assembleRelease -PenableComposeCompilerReports → build/compose_compiler per module.
      if (providers.gradleProperty("enableComposeCompilerReports").isPresent) {
        metricsDestination.set(layout.buildDirectory.dir("compose_compiler"))
        reportsDestination.set(layout.buildDirectory.dir("compose_compiler"))
      }
    }

    dependencies {
      val bom = platform(libs.lib("androidx-compose-bom"))
      add("implementation", bom)
      add("implementation", libs.lib("androidx-compose-ui"))
      add("implementation", libs.lib("androidx-compose-foundation"))
      add("implementation", libs.lib("androidx-compose-material3"))
      add("implementation", libs.lib("androidx-compose-ui-tooling-preview"))
      add("debugImplementation", libs.lib("androidx-compose-ui-tooling"))
    }
  }

  /**
   * Every @Preview of the module, private ones too, is a Robolectric screenshot test that Roborazzi generates, on the
   * baseline phone (`@ScreenPreview` in :core:designsystem declares the same device).
   * - `recordRoborazziDebug` writes the references to `src/test/screenshots/` (committed);
   * - `verifyRoborazziDebug` compares against them and fails on a difference, or on a preview without a reference.
   *   The compare and diff images go to `build/outputs/roborazzi/`, the HTML report to `build/reports/roborazzi/`.
   */
  @OptIn(ExperimentalRoborazziApi::class)
  private fun Project.configureScreenshotTests() {
    pluginManager.apply("io.github.takahirom.roborazzi")
    val namespace = provider { extensions.getByType<LibraryExtension>().namespace }
    extensions.configure<RoborazziExtension> {
      outputDir.set(layout.projectDirectory.dir("src/test/screenshots"))
      compare {
        outputDir.set(layout.buildDirectory.dir("outputs/roborazzi"))
      }
      generateComposePreviewRobolectricTests {
        enable.set(true)
        packages.add(namespace)
        includePrivatePreviews.set(true)
        // Values are Kotlin source for the generated @Config. SDK 36: the newest Robolectric 4.18 runs.
        robolectricConfig.set(mapOf("sdk" to "[36]", "qualifiers" to "\"$BASELINE_QUALIFIERS\""))
      }
    }
    tasks.withType<Test>().configureEach {
      // A module without previews still gets the generated (empty) test class.
      failOnNoDiscoveredTests.set(false)
      // Draws shadows, gradients and clips as a device does (Roborazzi's advice for image fidelity).
      systemProperty("robolectric.pixelCopyRenderMode", "hardware")
    }
    dependencies {
      add("testImplementation", platform(libs.lib("androidx-compose-bom")))
      add("testImplementation", libs.lib("roborazzi"))
      add("testImplementation", libs.lib("roborazzi-compose"))
      add("testImplementation", libs.lib("roborazzi-compose-preview-scanner-support"))
      add("testImplementation", libs.lib("composable-preview-scanner"))
      add("testImplementation", libs.lib("robolectric"))
      add("testImplementation", libs.lib("junit4"))
      add("testImplementation", libs.lib("androidx-compose-ui-test-junit4"))
      add("debugImplementation", libs.lib("androidx-compose-ui-test-manifest"))
    }
  }

  private companion object {
    /** The baseline phone (1080x2400 px at 420 dpi) in Robolectric resource qualifiers. */
    const val BASELINE_QUALIFIERS = "w411dp-h914dp-420dpi"
  }
}
