package androidshowcase.reflex.navigation

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class StackNavigatorTest {
  private data class Page(val name: String) : Route

  private class Model : ScreenModel {
    var started = 0
    var closed = 0

    override fun start() {
      started++
    }

    override fun close() {
      closed++
    }
  }

  private val models = mutableMapOf<Route, Model>()
  private val navigator = StackNavigator(factory = { route -> Model().also { models[route] = it } })

  @Test
  fun `push starts the new screen, pop closes it, the root is never popped`() {
    navigator.replaceAll(Page("a"))
    navigator.push(Page("b"))
    assertEquals(listOf(Page("a"), Page("b")), navigator.screens.value.map { it.route })
    assertEquals(1, models.getValue(Page("b")).started)

    navigator.send(StackNavigator.Action.GoBack)
    navigator.send(StackNavigator.Action.GoBack)
    assertEquals(listOf(Page("a")), navigator.screens.value.map { it.route })
    assertEquals(1, models.getValue(Page("b")).closed)
    assertFalse(navigator.canGoBack)
  }

  @Test
  fun `replaceAll closes every previous screen and keys stay unique`() {
    navigator.replaceAll(Page("a"))
    val a = models.getValue(Page("a"))
    navigator.replaceAll(Page("a"), Page("c"))
    assertEquals(1, a.closed)
    assertEquals(2, navigator.screens.value.map { it.key }.toSet().size)
  }

  @Test
  fun `replaceAboveRoot keeps the root screen alive and closes the rest`() {
    navigator.replaceAll(Page("a"))
    navigator.push(Page("b"))
    val root = navigator.screens.value.first()

    navigator.replaceAboveRoot(Page("c"))

    assertSame(root, navigator.screens.value.first())
    assertEquals(listOf(Page("a"), Page("c")), navigator.screens.value.map { it.route })
    assertEquals(0, models.getValue(Page("a")).closed)
    assertEquals(1, models.getValue(Page("b")).closed)
    assertEquals(1, models.getValue(Page("c")).started)
  }

  @Test
  fun `replaceTop swaps the top screen in one change, and onChange sees each change before new screens start`() {
    val events = mutableListOf<String>()
    val navigator = StackNavigator(
      factory = { route ->
        object : ScreenModel {
          override fun start() {
            events += "start ${(route as Page).name}"
          }
        }
      },
      onChange = { events += "change" },
    )
    navigator.replaceAll(Page("a"))
    navigator.push(Page("b"))
    navigator.replaceTop(Page("c"))

    assertEquals(listOf(Page("a"), Page("c")), navigator.screens.value.map { it.route })
    assertEquals(listOf("change", "start a", "change", "start b", "change", "start c"), events)
  }

  @Test
  fun `the route already on top is not pushed again, and that change is not announced`() {
    var changes = 0
    val navigator = StackNavigator(factory = { Model() }, onChange = { changes++ })
    navigator.replaceAll(Page("a"))
    navigator.push(Page("b"))
    navigator.push(Page("b"))
    assertEquals(listOf(Page("a"), Page("b")), navigator.screens.value.map { it.route })
    assertEquals(2, changes)

    navigator.push(Page("a")) // on the stack, but not on top
    assertEquals(3, navigator.screens.value.size)
  }

  @Test
  fun `popTo closes everything over the last matching screen in one change`() {
    var changes = 0
    val navigator = StackNavigator(factory = { route -> Model().also { models[route] = it } }, onChange = { changes++ })
    navigator.replaceAll(Page("a"), Page("b"), Page("c"), Page("d"))

    assertFalse(navigator.popTo { it == Page("z") })
    assertTrue(navigator.popTo { it == Page("d") })
    assertEquals(4, navigator.screens.value.size)
    assertEquals(1, changes)

    assertTrue(navigator.popTo { it == Page("b") })
    assertEquals(listOf(Page("a"), Page("b")), navigator.screens.value.map { it.route })
    assertEquals(listOf(0, 0, 1, 1), listOf("a", "b", "c", "d").map { models.getValue(Page(it)).closed })
    assertEquals(2, changes)
  }

  @Test
  fun `only the top screen is shown, while the navigator is, and each shown is followed by a hidden`() {
    val events = mutableListOf<String>()
    val navigator = recording(events)
    navigator.replaceAll(Page("a"))
    navigator.shown()
    navigator.shown()
    navigator.push(Page("b"))
    navigator.hidden()
    navigator.push(Page("c")) // pushed in the background: shown when the app comes back
    navigator.shown()
    navigator.pop()

    assertEquals(
      listOf(
        "start a", "shown a",
        "hidden a", "start b", "shown b",
        "hidden b", "start c", "shown c",
        "hidden c", "close c", "shown b",
      ),
      events,
    )
  }

  @Test
  fun `a screen that navigates as it starts or is shown is not shown under the screen it opened`() {
    val events = mutableListOf<String>()
    lateinit var navigator: StackNavigator
    navigator = recording(events) { event ->
      when (event) {
        "start b" -> navigator.push(Page("c"))
        "shown c" -> navigator.replaceTop(Page("d"))
      }
    }
    navigator.replaceAll(Page("a"))
    navigator.shown()
    events.clear()

    navigator.push(Page("b"))

    assertEquals(
      listOf("hidden a", "start b", "start c", "shown c", "hidden c", "close c", "start d", "shown d"),
      events,
    )
  }

  /** A navigator whose screens write what they hear to [events], then run [then] with it. */
  private fun recording(events: MutableList<String>, then: (String) -> Unit = {}) = StackNavigator(
    factory = { route ->
      val name = (route as Page).name
      object : ScreenModel {
        override fun start() = hear("start $name")

        override fun shown() = hear("shown $name")

        override fun hidden() = hear("hidden $name")

        override fun close() = hear("close $name")

        private fun hear(event: String) {
          events += event
          then(event)
        }
      }
    },
  )
}
