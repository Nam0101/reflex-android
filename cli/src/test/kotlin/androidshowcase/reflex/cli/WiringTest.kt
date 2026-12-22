package androidshowcase.reflex.cli

import java.io.File
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * The registrations the compiler cannot see, checked on the sources: a screen that is missing one fails here,
 * at build time, instead of crashing ("No view registered…") when someone opens it.
 */
class WiringTest {
  private val root = generateSequence(File("").absoluteFile) {
    it.parentFile
  }.first { File(it, "settings.gradle.kts").exists() }
  private val coreSources = (File(root, "feature").listFiles().orEmpty().toList() + File(root, "shell"))
    .flatMap { File(it, "src/main/kotlin").walkTopDown().filter { file -> file.extension == "kt" } }
    .map { it.readText() }
  private val viewModels = coreSources.flatMap { VIEW_MODEL.findAll(it).map { match -> match.groupValues[1] } }

  /** Where views are registered (`screenViews { view<…> { } }`): the app host and each feature's `-ui` module. */
  private val viewSources = (
    File(root, "feature").listFiles().orEmpty().filter { it.name.endsWith("-ui") } +
      File(root, "app")
    )
    .flatMap { File(it, "src/main/kotlin").walkTopDown().filter { file -> file.extension == "kt" } }
    .map { it.readText() }

  /** The declaration of `ReflexApp.overlays`, up to the blank line after it. */
  private val overlays = coreSources.firstOrNull { "val overlays" in it }
    ?.substringAfter("val overlays")?.substringBefore("\n\n").orEmpty()

  @Test
  fun `every screen ViewModel opens a route or is an overlay, and has a registered view`() {
    assertTrue(viewModels.isNotEmpty()) { "No @Introspected ViewModel found under $root: did the layout change?" }
    val problems = viewModels.flatMap { viewModel ->
      val opens = "get<$viewModel>()" in overlays ||
        coreSources.any {
          Regex("""factory<$viewModel>\(\)\.opens<\w+>\(\)""").containsMatchIn(it) ||
            Regex("""screen<\w+>\s*\{[^}]*\b$viewModel\(""").containsMatchIn(it)
        }
      val drawn = viewSources.any { "view<$viewModel>" in it }
      listOfNotNull(
        "$viewModel: opens no route (factory<$viewModel>().opens<Route>(), screen<Route> { }), is no overlay"
          .takeUnless { opens },
        "$viewModel: no view<$viewModel> { } in the screenViews of the app or a -ui module".takeUnless { drawn },
      )
    }
    assertEquals(emptyList<String>(), problems)
  }

  @Test
  fun `the host adds the views of every -ui module`() {
    val host = File(root, "app/src/main/kotlin").walkTopDown().first { it.name == "ReflexHost.kt" }.readText()
    val registries = viewSources.flatMap { VIEWS.findAll(it).map { match -> match.groupValues[1] } }
    assertTrue(registries.isNotEmpty()) { "No fun xxxViews(): ScreenViews found under $root: did the layout change?" }
    val missing = registries.filterNot { Regex("""\b$it\(""").containsMatchIn(host) }
      .map { "$it(): not added to views in ReflexHost.kt" }
    assertEquals(emptyList<String>(), missing)
  }

  @Test
  fun `every string has a Vietnamese twin`() {
    val problems = root.walkTopDown()
      .onEnter { it.name != "build" && !it.name.startsWith(".") }
      .filter { it.path.endsWith("src/main/res/values/strings.xml") }
      .flatMap { english ->
        val vietnamese = File(english.parentFile.parentFile, "values-vi/strings.xml")
        val names = stringNames(english)
        val twins = if (vietnamese.exists()) stringNames(vietnamese) else emptySet()
        (names - twins).map { "$vietnamese: missing '$it'" } + (twins - names).map { "$english: missing '$it'" }
      }
      .toList()
    assertEquals(emptyList<String>(), problems)
  }

  /** `app_name` is the brand, the same in every language. */
  private fun stringNames(file: File): Set<String> = STRING.findAll(file.readText())
    .filter { "translatable=\"false\"" !in it.value }
    .map { it.groupValues[1] }
    .filter { it != "app_name" }
    .toSet()

  private companion object {
    val VIEW_MODEL = Regex("""@Introspected(?:\([^)]*\))?\s+class (\w+)\(""")

    /** With or without parameters (`cameraViews(camera)`), whose types may have parentheses (`() -> Unit`). */
    val VIEWS = Regex("""fun (\w+)\([^()]*(?:\([^()]*\)[^()]*)*\): ScreenViews""")
    val STRING = Regex("""<(?:string|plurals|string-array) [^>]*name="([^"]+)"[^>]*>""")
  }
}
