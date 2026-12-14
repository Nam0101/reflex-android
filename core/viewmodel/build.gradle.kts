// The strict ViewModel contract (actions in, state out, one reducer) and navigation-as-state.
plugins {
  alias(libs.plugins.reflex.jvm.library)
  alias(libs.plugins.kotlin.serialization)
  // uiScope() for ViewModel tests: testImplementation(testFixtures(projects.core.viewmodel)).
  `java-test-fixtures`
}

dependencies {
  api(libs.kotlinx.coroutines.core)
  api(libs.kotlinx.serialization.core)
  api(libs.koin.core)
  // @InjectedParam: the route a screen is opened with.
  api(libs.koin.annotations)
  testFixturesApi(libs.kotlinx.coroutines.test)
}
