package androidshowcase.reflex.navigation

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Tabs as state. Every tab's model lives as long as the navigator, so switching tabs keeps their state. The first tab
 * is the start: back on any other tab returns to it ([Action.GoBack]), back on it belongs to the platform. [onChange]
 * runs after each switch and before the tab it selected hears of it ([ScreenModel.tabSelected]).
 */
class TabNavigator(
  routes: List<Route>,
  factory: ScreenFactory,
  initialIndex: Int = 0,
  private val onChange: () -> Unit = {},
) : ScreenModel {
  sealed interface Action {
    data class SelectTab(val index: Int) : Action

    /** Selects the first tab. Offered only while [canGoBack]. */
    data object GoBack : Action
  }

  val tabs: List<Screen> = routes.mapIndexed { index, route -> Screen("tab#$index", route, factory.create(route)) }

  private val mutableSelectedIndex = MutableStateFlow(initialIndex)

  val selectedIndex: StateFlow<Int> = mutableSelectedIndex.asStateFlow()

  val selected: Screen get() = tabs[selectedIndex.value]

  /** False on the first tab: back there belongs to the platform (Android leaves the app). */
  val canGoBack: Boolean get() = selectedIndex.value != 0

  private val mutablePicks = MutableSharedFlow<TabPick>(extraBufferCapacity = PICKS_BUFFER)

  /**
   * Each other tab the user picked ([Action.SelectTab]), with the one it left; never a tab the app selected itself
   * ([select]: a deep link, a restored stack). For analytics: a pick made while nobody collects is dropped.
   */
  val picks: SharedFlow<TabPick> = mutablePicks.asSharedFlow()

  init {
    require(initialIndex in tabs.indices) { "initialIndex $initialIndex out of ${tabs.indices}" }
  }

  fun send(action: Action) {
    when (action) {
      is Action.SelectTab -> {
        val from = selectedIndex.value
        select(action.index)
        if (action.index != from) {
          val _ = mutablePicks.tryEmit(TabPick(from = from, to = action.index))
        }
      }

      Action.GoBack -> select(0)
    }
  }

  /** Selects the tab at [index] for the app's own navigation: no [picks]. Selecting the selected tab does nothing. */
  fun select(index: Int) {
    require(index in tabs.indices) { "No tab at $index" }
    if (selectedIndex.value == index) return
    mutableSelectedIndex.value = index
    onChange()
    tabs[index].model.tabSelected()
  }

  override fun start() {
    tabs.forEach { it.model.start() }
    selected.model.tabSelected()
  }

  override fun close() = tabs.forEach { it.model.close() }
}

/** A tab the user picked: the indices of the tab left and the tab selected. */
data class TabPick(val from: Int, val to: Int)

private const val PICKS_BUFFER = 8
