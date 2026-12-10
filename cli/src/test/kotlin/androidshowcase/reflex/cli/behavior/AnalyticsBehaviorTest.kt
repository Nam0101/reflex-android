package androidshowcase.reflex.cli.behavior

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class AnalyticsBehaviorTest : BehaviorTest() {
  @Test
  fun `each screen that comes on top logs a screen view, and the tabs the user picks log a tab click`() {
    onboard()
    app.act("selectTab", """{"tab":"Favorites"}""", expect = "Favorites", state = """{"isLoading":false}""")
    app.act("openDeepLink", """{"uri":"reflex://pokemon/25"}""", expect = "PokemonDetail")
    app.act("goBack", expect = "Favorites")
    app.act("goBack", expect = "Pokedex")

    assertEquals(
      listOf(
        mapOf("screen_name" to "Splash"),
        mapOf("screen_name" to "Language", "previous_screen" to "Splash"),
        mapOf("screen_name" to "Onboarding", "previous_screen" to "Language"),
        mapOf("screen_name" to "Pokedex", "previous_screen" to "Onboarding"),
        mapOf("screen_name" to "Favorites", "previous_screen" to "Pokedex"),
        mapOf("screen_name" to "PokemonDetail", "previous_screen" to "Favorites"),
        mapOf("screen_name" to "Favorites", "previous_screen" to "PokemonDetail"),
        mapOf("screen_name" to "Pokedex", "previous_screen" to "Favorites"),
      ),
      session.analytics.named("screen_view"),
    )
    // Back to the first tab is not a pick: only the tab the user chose is.
    assertEquals(listOf(mapOf("from" to "Pokedex", "to" to "Favorites")), session.analytics.named("tab_click"))
  }

  @Test
  fun `a relaunch on the Favorites tab logs Favorites, not the Pokedex tab it never showed`() {
    onboard()
    app.act("selectTab", """{"tab":"Favorites"}""", expect = "Favorites", state = """{"isLoading":false}""")
    val saved = checkNotNull(session.onMain { saveNavigation() })

    session.relaunch()
    session.onMain { restoreNavigation(saved) }
    app.precondition("Favorites", """{"isLoading":false}""")

    assertEquals(
      listOf(mapOf("screen_name" to "Splash"), mapOf("screen_name" to "Favorites", "previous_screen" to "Splash")),
      session.analytics.named("screen_view").takeLast(2),
    )
  }
}
