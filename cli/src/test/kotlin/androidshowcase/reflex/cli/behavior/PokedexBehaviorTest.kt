package androidshowcase.reflex.cli.behavior

import androidshowcase.reflex.domain.model.PokemonSummary
import androidshowcase.reflex.domain.repository.FavoritesRepository
import androidshowcase.reflex.shell.HostApi
import io.ktor.http.HttpStatusCode
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Test

class PokedexBehaviorTest : BehaviorTest() {
  @Test
  fun `browse, open a Pokemon, favorite it and manage it from the Favorites tab`() {
    onboard()
    app.precondition("Pokedex", """{"error":null,"nextOffset":20}""")
    app.act("loadMore", state = """{"isLoading":false,"endReached":true,"nextOffset":null}""")
    app.ignored("loadMore")

    app.act("open", """{"id":25}""", expect = "PokemonDetail", state = """{"isLoading":false,"isFavorite":false}""")
    app.precondition("PokemonDetail", """{"pokemon":{"name":"pikachu","types":["electric"],"heightDecimetres":4}}""")
    app.act("toggleFavorite", state = """{"isFavorite":true,"isSavingFavorite":false}""")
    app.act("goBack", expect = "Pokedex")

    app.act(
      "selectTab",
      """{"tab":"Favorites"}""",
      expect = "Favorites",
      state = """{"items":[{"id":25,"name":"pikachu"}]}""",
    )
    app.refused("selectTab", """{"tab":"Settings"}""")
    app.act("retry", state = """{"isLoading":false,"items":[{"id":25}]}""")
    app.act("open", """{"id":25}""", expect = "PokemonDetail", state = """{"isLoading":false,"isFavorite":true}""")
    app.act("toggleFavorite", state = """{"isFavorite":false}""")
    app.act("goBack", expect = "Favorites", state = """{"items":[]}""")

    app.act("selectTab", """{"tab":"Pokedex"}""", expect = "Pokedex", state = """{"endReached":true}""")
  }

  @Test
  @OptIn(HostApi::class)
  fun `the Favorites tab shows a favorite saved elsewhere at once`() {
    onboard()
    app.act("selectTab", """{"tab":"Favorites"}""", expect = "Favorites", state = """{"isLoading":false,"items":[]}""")
    val squirtle = PokemonSummary(7, "squirtle", spriteUrl = "", artworkUrl = "")
    runBlocking { session.app.service<FavoritesRepository>().add(squirtle) }
    app.precondition("Favorites", """{"items":[{"id":7,"name":"squirtle"}]}""")
  }

  @Test
  fun `favorites survive a relaunch and can be removed from the list`() {
    onboard()
    app.act("open", """{"id":1}""", expect = "PokemonDetail", state = """{"isLoading":false}""")
    app.act("toggleFavorite", state = """{"isFavorite":true}""")

    session.relaunch()
    app.precondition("Pokedex", """{"isLoading":false}""")
    app.act(
      "selectTab",
      """{"tab":"Favorites"}""",
      expect = "Favorites",
      state = """{"items":[{"name":"bulbasaur"}]}""",
    )
    app.act("remove", """{"id":1}""", state = """{"items":[]}""")
  }

  @Test
  fun `a failed page shows the error, scrolling does not hammer the server, retry recovers`() {
    session.fixtures.failOnce("pokemon@limit=20,offset=0", HttpStatusCode.InternalServerError)
    app.precondition("Language")
    app.act("select", """{"language":"English"}""")
    app.act("continue", expect = "Onboarding")
    app.act(
      "finish",
      expect = "Pokedex",
      state = """{"isLoading":false,"items":[],"error":{"type":"Server","statusCode":500}}""",
    )
    app.ignored("loadMore")
    app.act("retry", state = """{"isLoading":false,"error":null,"nextOffset":20}""")
  }

  @Test
  fun `a missing Pokemon shows not found, retry loads it`() {
    session.fixtures.failOnce("pokemon/25", HttpStatusCode.NotFound)
    onboard()
    app.act(
      "open",
      """{"id":25}""",
      expect = "PokemonDetail",
      state = """{"isLoading":false,"pokemon":null,"error":{"type":"NotFound"}}""",
    )
    app.ignored("toggleFavorite")
    app.act("retry", state = """{"isLoading":false,"error":null,"pokemon":{"id":25}}""")
  }

  @Test
  fun `a slow server shows the loading state until the Pokemon arrives`() {
    session.fixtures.delay("pokemon/25", 300.milliseconds)
    onboard()
    app.begin("open", """{"id":25}""", expect = "PokemonDetail", state = """{"isLoading":true,"pokemon":null}""")
    app.ignored("retry")
    app.precondition("PokemonDetail", """{"isLoading":false,"pokemon":{"name":"pikachu"}}""")
  }

  @Test
  fun `favorites are listed newest first, by the app's clock`() {
    onboard()
    app.act("open", """{"id":1}""", expect = "PokemonDetail", state = """{"isLoading":false}""")
    app.act("toggleFavorite", state = """{"isFavorite":true,"isSavingFavorite":false}""")
    app.act("goBack", expect = "Pokedex")

    session.clock.advanceDays(1)
    app.act("open", """{"id":25}""", expect = "PokemonDetail", state = """{"isLoading":false}""")
    app.act("toggleFavorite", state = """{"isFavorite":true,"isSavingFavorite":false}""")
    app.act("goBack", expect = "Pokedex")
    app.act("selectTab", """{"tab":"Favorites"}""", expect = "Favorites", state = """{"items":[{"id":25},{"id":1}]}""")
  }
}
