package androidshowcase.reflex.navigation

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Push navigation as state: [screens] is the back stack, top last. Pushing creates the screen's model
 * through the [ScreenFactory]; popping closes it. Views render [screens] and only ever call [send];
 * ViewModels navigate through ports the shell implements with [push] / [replaceAll]. [onChange] runs after each
 * change is published and before the screens it added start, so it sees a new screen before anything that screen does
 * (an analytics `screen_view` before the screen's own events).
 */
class StackNavigator(private val factory: ScreenFactory, private val onChange: () -> Unit = {}) : ScreenModel {
  sealed interface Action {
    data object GoBack : Action
  }

  private val lock = Any()
  private var nextKey = 0L
  private val mutableScreens = MutableStateFlow<List<Screen>>(emptyList())
  private val front = FrontScreen { mutableScreens.value.lastOrNull() }

  val screens: StateFlow<List<Screen>> = mutableScreens.asStateFlow()

  val canGoBack: Boolean get() = screens.value.size > 1

  fun send(action: Action) {
    when (action) {
      Action.GoBack -> pop()
    }
  }

  /** Does nothing when [route] is already on top: the second tap of a double tap opens no second screen. */
  fun push(route: Route) = mutate { if (it.lastOrNull()?.route == route) it else it + screen(route) }

  /** Never empties the stack: at the root, back belongs to the platform (Android finishes the task). */
  fun pop() = mutate { if (it.size > 1) it.dropLast(1) else it }

  /** Pops back to the last screen whose route matches [isTarget], in one change; false, popping nothing, without one. */
  fun popTo(isTarget: (Route) -> Boolean): Boolean {
    var found = false
    mutate { screens ->
      val index = screens.indexOfLast { isTarget(it.route) }
      found = index >= 0
      if (!found || index == screens.lastIndex) screens else screens.take(index + 1)
    }
    return found
  }

  /** Swaps the top screen for [route] in one step, so the screen below never shows in between. */
  fun replaceTop(route: Route) = mutate { it.dropLast(1) + screen(route) }

  fun replaceAll(vararg routes: Route) = mutate { routes.map(::screen) }

  /** Puts [routes] over the root screen, which stays alive with its state; everything else is closed. */
  fun replaceAboveRoot(vararg routes: Route) = mutate { it.take(1) + routes.map(::screen) }

  override fun shown() = front.show()

  override fun hidden() = front.hide()

  override fun close() = synchronized(lock) { mutableScreens.value }.forEach { it.model.close() }

  private fun screen(route: Route) = Screen("${route::class.simpleName}#${nextKey++}", route, factory.create(route))

  private fun mutate(transform: (List<Screen>) -> List<Screen>) {
    val (added, removed) = synchronized(lock) {
      val old = mutableScreens.value
      val new = transform(old)
      if (new === old) return
      mutableScreens.value = new
      new.filterNot { it in old } to old.filterNot { it in new }
    }
    // Outside the lock: hiding, closing or starting a screen may navigate again.
    front.hidePrevious()
    removed.forEach { it.model.close() }
    onChange()
    added.forEach { it.model.start() }
    front.showCurrent()
  }
}
