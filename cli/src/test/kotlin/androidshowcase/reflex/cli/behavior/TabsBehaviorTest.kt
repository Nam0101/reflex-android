package androidshowcase.reflex.cli.behavior

import org.junit.jupiter.api.Test

class TabsBehaviorTest : BehaviorTest() {
  @Test
  fun `back on the Favorites tab returns to the Pokedex tab, where back is the system's`() {
    onboard()
    app.refused("goBack")
    app.act("selectTab", """{"tab":"Favorites"}""", expect = "Favorites")
    app.act("goBack", expect = "Pokedex", state = """{"isLoading":false}""")
    app.refused("goBack")
  }

  @Test
  fun `back from a screen over the tabs closes that screen and keeps the tab`() {
    onboard()
    app.act("selectTab", """{"tab":"Favorites"}""", expect = "Favorites")
    app.act("openDeepLink", """{"uri":"reflex://pokemon/25"}""", expect = "PokemonDetail")
    app.act("goBack", expect = "Favorites")
  }
}
