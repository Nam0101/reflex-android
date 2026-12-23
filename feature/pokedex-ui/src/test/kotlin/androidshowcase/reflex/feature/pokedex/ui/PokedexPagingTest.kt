package androidshowcase.reflex.feature.pokedex.ui

import androidshowcase.reflex.designsystem.ReflexTheme
import androidshowcase.reflex.domain.model.PokemonSummary
import androidshowcase.reflex.feature.pokedex.PokedexViewModel.Action
import androidshowcase.reflex.feature.pokedex.PokedexViewModel.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
class PokedexPagingTest {
  @get:Rule
  val rule = createComposeRule()

  private var state by mutableStateOf(State(isLoading = false, nextOffset = 20, items = pokemon(20)))

  /** The number of items on screen at each LoadMore. */
  private val asked = mutableListOf<Int>()

  @Test
  @Config(sdk = [36], qualifiers = "w800dp-h1280dp-240dpi")
  fun `a tablet that shows a whole page asks for the next one, until the end is out of sight`() {
    show()
    rule.onNodeWithText("P20", useUnmergedTree = true).assertIsDisplayed()
    assertEquals(listOf(20), asked)

    load(23) // a short page: its end is still in sight
    assertEquals(listOf(20, 23), asked)

    load(60)
    assertEquals(listOf(20, 23), asked)
  }

  @Test
  @Config(sdk = [36], qualifiers = "w411dp-h914dp-420dpi")
  fun `a phone asks for nothing before the user scrolls`() {
    show()
    assertEquals(emptyList<Int>(), asked)
  }

  private fun show() {
    // The footer's spinner never ends: the clock moves by hand.
    rule.mainClock.autoAdvance = false
    rule.setContent {
      ReflexTheme { PokedexContent(state, onAction = { if (it == Action.LoadMore) asked += state.items.size }) }
    }
    rule.mainClock.advanceTimeBy(SETTLE_MS)
  }

  private fun load(count: Int) {
    // A snapshot of its own is applied at once; the global one waits for the main looper, which nothing drains here.
    rule.runOnUiThread {
      Snapshot.withMutableSnapshot { state = state.copy(items = pokemon(count), nextOffset = count) }
    }
    rule.mainClock.advanceTimeBy(SETTLE_MS)
  }

  private fun pokemon(count: Int) = (1..count).map { PokemonSummary(it, "p$it", spriteUrl = "", artworkUrl = "") }

  private companion object {
    const val SETTLE_MS = 500L
  }
}
