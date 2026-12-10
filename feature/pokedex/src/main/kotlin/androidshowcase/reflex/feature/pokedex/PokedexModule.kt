package androidshowcase.reflex.feature.pokedex

import androidshowcase.reflex.navigation.opens
import org.koin.core.module.Module
import org.koin.dsl.module
import org.koin.plugin.module.dsl.factory

/** The pokedex screens. The shell loads this module and implements [PokedexNavigation]. */
fun pokedexModule(): Module = module {
  factory<PokedexViewModel>().opens<PokedexRoute>()
  factory<FavoritesViewModel>().opens<FavoritesRoute>()
  factory<PokemonDetailViewModel>().opens<PokemonDetailRoute>()
}
