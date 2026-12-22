package androidshowcase.reflex.shell

import androidshowcase.reflex.app.AppService
import androidshowcase.reflex.domain.platform.Analytics
import androidshowcase.reflex.domain.platform.Analytics.Companion.SCREEN_VIEW
import androidshowcase.reflex.navigation.Route
import androidshowcase.reflex.navigation.RouteType
import androidshowcase.reflex.navigation.Screen
import androidshowcase.reflex.navigation.StackNavigator
import androidshowcase.reflex.navigation.TabNavigator
import kotlin.reflect.KClass
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map

/** The names screens go by in analytics: each route type's [RouteType.screenName], which R8 leaves alone. */
internal class ScreenNames(routeTypes: List<RouteType<*>>) {
  private val names: Map<KClass<out Route>, String> = routeTypes.associate { it.type to it.screenName }

  operator fun get(route: Route): String = names.getValue(route::class)
}

/**
 * Logs `screen_view` each time the screen on top of [root] changes, looking through the tabs: the screen's name and the
 * one before it. The navigators call [topChanged] after each change and before the new screen starts, so what a screen
 * logs as it opens comes after its `screen_view`. The same screen again (the tabs put back after a relaunch) is not
 * logged twice.
 */
internal class ScreenViewLog(
  private val root: StackNavigator,
  private val analytics: Analytics,
  private val names: ScreenNames,
) {
  private var previous: String? = null

  @Synchronized
  fun topChanged() {
    val name = root.screens.value.lastOrNull()?.topRoute()?.let(names::get) ?: return
    if (name == previous) return
    analytics.log(SCREEN_VIEW, listOfNotNull(SCREEN_NAME to name, previous?.let { PREVIOUS_SCREEN to it }).toMap())
    previous = name
  }

  private fun Screen.topRoute(): Route = when (val model = model) {
    is StackNavigator -> model.screens.value.last().topRoute()
    is TabNavigator -> model.selected.topRoute()
    else -> route
  }

  companion object {
    const val SCREEN_NAME = "screen_name"
    const val PREVIOUS_SCREEN = "previous_screen"
  }
}

/** Logs `tab_click` for each tab the user picks on the tabs at the root, never for one the app selects itself. */
internal class TabClickLog(
  private val root: StackNavigator,
  private val analytics: Analytics,
  private val names: ScreenNames,
) : AppService {
  @OptIn(ExperimentalCoroutinesApi::class)
  override suspend fun run() = root.screens
    .map { screens -> screens.firstOrNull()?.model as? TabNavigator }
    .distinctUntilChanged()
    .flatMapLatest { tabs -> tabs?.picks?.map { pick -> tabs to pick } ?: emptyFlow() }
    .collect { (tabs, pick) ->
      val from = names[tabs.tabs[pick.from].route]
      val to = names[tabs.tabs[pick.to].route]
      analytics.log(TAB_CLICK, mapOf(FROM to from, TO to to))
    }

  companion object {
    const val TAB_CLICK = "tab_click"
    const val FROM = "from"
    const val TO = "to"
  }
}
