package androidshowcase.reflex.navigation

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TabNavigatorTest {
  private data class Tab(val name: String) : Route

  private val events = mutableListOf<String>()
  private val navigator = TabNavigator(
    routes = listOf(Tab("a"), Tab("b"), Tab("c")),
    factory = { route ->
      val name = (route as Tab).name
      object : ScreenModel {
        override fun start() {
          events += "start $name"
        }

        override fun tabSelected() {
          events += "selected $name"
        }

        override fun tabReselected() {
          events += "reselected $name"
        }

        override fun shown() {
          events += "shown $name"
        }

        override fun hidden() {
          events += "hidden $name"
        }
      }
    },
    onChange = { events += "change" },
  )

  @Test
  fun `a tab starts when it is first selected, and hears each time it is`() {
    navigator.start()
    assertEquals(listOf("start a", "selected a"), events)

    events.clear()
    navigator.send(TabNavigator.Action.SelectTab(2))
    navigator.send(TabNavigator.Action.GoBack)
    navigator.send(TabNavigator.Action.SelectTab(2))
    assertEquals(listOf("change", "start c", "selected c", "change", "selected a", "change", "selected c"), events)
  }

  @Test
  fun `picking the selected tab again tells the tab, and is neither a change nor a pick`() =
    runTest(UnconfinedTestDispatcher()) {
      val picks = mutableListOf<TabPick>()
      val collecting = launch { navigator.picks.toList(picks) }
      navigator.start()
      events.clear()

      navigator.send(TabNavigator.Action.SelectTab(0))
      navigator.select(0) // the app's own navigation, not a pick by the user
      collecting.cancel()

      assertEquals(listOf("reselected a"), events)
      assertEquals(emptyList<TabPick>(), picks)
    }

  @Test
  fun `the selected tab is shown while the navigator is`() {
    navigator.start()
    navigator.shown()
    navigator.send(TabNavigator.Action.SelectTab(1))
    navigator.hidden()
    navigator.select(2)
    navigator.shown()

    assertEquals(
      listOf(
        "start a", "selected a", "shown a",
        "hidden a", "change", "start b", "selected b", "shown b",
        "hidden b", "change", "start c", "selected c", "shown c",
      ),
      events,
    )
  }

  @Test
  fun `back on another tab returns to the first one, back on the first one belongs to the platform`() {
    navigator.start()
    assertFalse(navigator.canGoBack)
    navigator.send(TabNavigator.Action.SelectTab(1))
    assertTrue(navigator.canGoBack)

    navigator.send(TabNavigator.Action.GoBack)

    assertEquals(0, navigator.selectedIndex.value)
    assertFalse(navigator.canGoBack)
  }

  @Test
  fun `picks are the tabs the user chose, not those the app selected`() = runTest(UnconfinedTestDispatcher()) {
    val picks = mutableListOf<TabPick>()
    val collecting = launch { navigator.picks.toList(picks) }

    navigator.send(TabNavigator.Action.SelectTab(1))
    navigator.select(2)
    navigator.send(TabNavigator.Action.SelectTab(2))
    navigator.send(TabNavigator.Action.SelectTab(0))
    collecting.cancel()

    assertEquals(listOf(TabPick(from = 0, to = 1), TabPick(from = 2, to = 0)), picks)
  }
}
