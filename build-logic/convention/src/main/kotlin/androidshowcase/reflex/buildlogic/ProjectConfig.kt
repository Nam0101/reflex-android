package androidshowcase.reflex.buildlogic

import org.gradle.api.Project
import org.gradle.api.artifacts.VersionCatalog
import org.gradle.api.artifacts.VersionCatalogsExtension
import org.gradle.kotlin.dsl.getByType

object ProjectConfig {
  const val MIN_SDK = 26
  const val TARGET_SDK = 37
  const val COMPILE_SDK = 37

  /** Compose 1.13 (BOM 2026.11 and later) needs android-37.1 or later: its AAR metadata refuses 37.0. */
  const val COMPILE_SDK_MINOR = 2
  const val TEST_RUNNER = "androidx.test.runner.AndroidJUnitRunner"
}

internal val Project.libs: VersionCatalog
  get() = extensions.getByType<VersionCatalogsExtension>().named("libs")

internal fun VersionCatalog.lib(alias: String) = findLibrary(alias).get()
