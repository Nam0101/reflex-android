package androidshowcase.reflex.feature.pokedex.ui

import androidshowcase.reflex.designsystem.ScreenViews
import androidshowcase.reflex.designsystem.screenViews
import androidshowcase.reflex.feature.pokedex.FavoritesViewModel
import androidshowcase.reflex.feature.pokedex.PokedexViewModel
import androidshowcase.reflex.feature.pokedex.PokemonDetailViewModel

/** The views of the Pokédex screens and tabs, for the app host to add to its own. */
fun pokedexViews(): ScreenViews = screenViews {
  view<PokedexViewModel> { PokedexScreen(it) }
  view<FavoritesViewModel> { FavoritesScreen(it) }
  view<PokemonDetailViewModel> { PokemonDetailScreen(it, onBack) }
}
