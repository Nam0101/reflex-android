@file:OptIn(ExperimentalCoroutinesApi::class)

package androidshowcase.reflex.viewmodel

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class StepTest {
  /** A pager several screens could nest: its rules live here once, as a pure value. */
  private data class Pager(val page: Int = 0, val isLoading: Boolean = false) {
    fun next(): Step<Pager, Int> = if (isLoading) Step.Ignored else Step.Run(copy(isLoading = true), page + 1)

    fun loaded(page: Int): Step<Pager, Nothing> = Step.Changed(Pager(page = page))
  }

  private class ListViewModel(scope: CoroutineScope) :
    ReflexViewModel<ListViewModel.State, ListViewModel.Action, ListViewModel.Message>(State(), scope) {
    data class State(val pager: Pager = Pager())

    sealed interface Action {
      data object NextPage : Action
    }

    sealed interface Message {
      data class ViewAction(val action: Action) : Message

      data class Loaded(val page: Int) : Message
    }

    override fun viewAction(action: Action) = Message.ViewAction(action)

    override fun update(state: State, message: Message): Next<State, Message> = when (message) {
      is Message.ViewAction -> state.embed(state.pager.next(), { copy(pager = it) }) { page ->
        task { Message.Loaded(page) }
      }

      is Message.Loaded -> state.embed(state.pager.loaded(message.page), { copy(pager = it) }) { task { null } }
    }
  }

  @Test
  fun `a nested piece's steps become the screen's state and effects, and its ignored action stays ignored`() = runTest {
    val vm = ListViewModel(CoroutineScope(StandardTestDispatcher(testScheduler)))

    assertTrue(vm.send(ListViewModel.Action.NextPage))
    assertEquals(Pager(page = 0, isLoading = true), vm.state.value.pager)
    assertFalse(vm.send(ListViewModel.Action.NextPage)) // still loading: the pager ignores it

    advanceUntilIdle()
    assertEquals(Pager(page = 1), vm.state.value.pager)
  }
}
