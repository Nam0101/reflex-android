package androidshowcase.reflex.shell

import androidshowcase.reflex.app.AppService
import androidshowcase.reflex.domain.usecase.ResolveLaunchStep
import androidshowcase.reflex.feature.onboarding.OnboardingNavigation
import androidshowcase.reflex.feature.pokedex.FavoritesRoute
import androidshowcase.reflex.feature.pokedex.PokedexNavigation
import androidshowcase.reflex.feature.pokedex.PokedexRoute
import androidshowcase.reflex.navigation.TabNavigator
import androidshowcase.reflex.navigation.createScreen
import androidshowcase.reflex.navigation.routeTypes
import androidshowcase.reflex.navigation.screen
import org.koin.core.module.Module
import org.koin.dsl.bind
import org.koin.dsl.module
import org.koin.plugin.module.dsl.factory

/**
 * What the shell itself provides: the features' navigation ports, the screens no feature owns and the app's own
 * services. [onTabChange] hears each switch of the tabs, as the root navigator's onChange hears each of its changes.
 */
internal fun shellModule(navigation: AppNavigation, onTabChange: () -> Unit): Module = module {
  single<OnboardingNavigation> { AppOnboardingNavigation(navigation) }
  single<PokedexNavigation> { AppPokedexNavigation(navigation) }
  screen<SplashRoute> { SplashViewModel(ResolveLaunchStep(get()), navigation::onLaunchStep, get()) }
  screen<HomeRoute> { route ->
    val koin = getKoin()
    val tabs = listOf(PokedexRoute, FavoritesRoute)
    // A snapshot from another version of the app may name a tab this one does not have.
    val initialIndex = route.tab.takeIf { it in tabs.indices } ?: 0
    TabNavigator(tabs, koin::createScreen, initialIndex, onChange = onTabChange)
  }
  single { ScreenNames(getKoin().routeTypes()) }
  factory<OfflineViewModel>()
  single { TabClickLog(navigation.root, get(), get()) } bind AppService::class
}
