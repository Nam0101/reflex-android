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
      }
    },
    onChange = { events += "change" },
  )

  @Test
  fun `the first tab hears it is selected after every tab started, each other tab when it is selected`() {
    navigator.start()
    navigator.send(TabNavigator.Action.SelectTab(2))
    navigator.send(TabNavigator.Action.SelectTab(2))

    assertEquals(listOf("start a", "start b", "start c", "selected a", "change", "selected c"), events)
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
