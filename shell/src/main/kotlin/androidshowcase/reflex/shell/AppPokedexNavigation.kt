package androidshowcase.reflex.shell

import androidshowcase.reflex.feature.pokedex.PokedexNavigation
import androidshowcase.reflex.feature.pokedex.PokemonDetailRoute

/** Where the app goes from the Pokédex and Favorites tabs. */
internal class AppPokedexNavigation(private val app: AppNavigation) : PokedexNavigation {
  override fun openPokemon(id: Int) = app.root.push(PokemonDetailRoute(id))
}
