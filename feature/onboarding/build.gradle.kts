// Core side of the onboarding feature: ViewModels, routes, navigation port; KSP generates the introspection nodes. Pure JVM.
plugins {
  alias(libs.plugins.reflex.jvm.library)
  alias(libs.plugins.koin.compiler)
  alias(libs.plugins.kotlin.serialization)
  alias(libs.plugins.ksp)
}

dependencies {
  api(projects.core.domain)
  api(projects.core.viewmodel)
  api(projects.core.introspection)
  ksp(projects.core.introspectionProcessor)
}
