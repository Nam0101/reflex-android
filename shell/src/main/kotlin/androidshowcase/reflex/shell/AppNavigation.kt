package androidshowcase.reflex.shell

import androidshowcase.reflex.domain.model.LaunchStep
import androidshowcase.reflex.feature.onboarding.LanguageRoute
import androidshowcase.reflex.feature.onboarding.OnboardingRoute
import androidshowcase.reflex.navigation.Route
import androidshowcase.reflex.navigation.StackNavigator
import androidshowcase.reflex.navigation.TabNavigator
import java.util.concurrent.atomic.AtomicReference
import kotlinx.serialization.Serializable

/**
 * The tabs, opened on [tab]: a relaunch restores the user's tab by creating Home on it, so the first tab is never
 * shown (nor logged) on the way.
 */
@Serializable
data class HomeRoute(val tab: Int = 0) : Route

/** What is shown over Home, and the tab to select (null keeps the current one). */
internal class HomeStack(val routes: List<Route>, val tab: Int? = null)

/**
 * The navigation rules every feature shares: the launch, Home and its tabs, and the rule that deep links and
 * restored screens open over Home. Each feature's navigation port has its own class over this one
 * ([AppOnboardingNavigation], [AppPokedexNavigation]), so no feature knows what comes next and this class does not
 * grow with every feature.
 */
internal class AppNavigation(val root: StackNavigator) {
  private val pendingHomeStack = AtomicReference<HomeStack?>(null)

  private val home: TabNavigator? get() = root.screens.value.firstOrNull()?.model as? TabNavigator

  fun onLaunchStep(step: LaunchStep) = when (step) {
    LaunchStep.ChooseLanguage -> root.replaceAll(LanguageRoute)
    LaunchStep.Onboarding -> root.replaceAll(OnboardingRoute)
    LaunchStep.Home -> goHome()
  }

  /** Home stays alive with its state; before Home is reachable the stack waits for it. */
  fun showOverHome(stack: HomeStack) {
    if (home != null) {
      root.replaceAboveRoot(*stack.routes.toTypedArray())
      selectTab(stack.tab)
    } else {
      pendingHomeStack.set(stack)
    }
  }

  /** The screens over Home and the selected tab; null before Home. */
  fun homeStack(): HomeStack? {
    val screens = root.screens.value
    val home = screens.firstOrNull()?.model as? TabNavigator ?: return null
    return HomeStack(screens.drop(1).map { it.route }, home.selectedIndex.value)
  }

  /** Home as the only screen, with what waited for it on top. */
  fun goHome() {
    val stack = pendingHomeStack.getAndSet(null)
    root.replaceAll(HomeRoute(stack?.tab ?: 0), *stack?.routes.orEmpty().toTypedArray())
  }

  private fun selectTab(index: Int?) {
    val home = home ?: return
    if (index != null && index in home.tabs.indices) home.select(index)
  }
}
