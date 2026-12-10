plugins {
  alias(libs.plugins.reflex.android.library)
  alias(libs.plugins.reflex.compose)
}

android {
  namespace = "androidshowcase.reflex.designsystem"
}

dependencies {
  api(projects.core.domain)
  api(projects.core.viewmodel)
  api(libs.androidx.compose.material.icons.core)
}
