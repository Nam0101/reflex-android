@file:OptIn(ExperimentalCoroutinesApi::class)

package androidshowcase.reflex.viewmodel

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class KeyedTaskTest {
  /** A name field that checks each name it is given with a slow service: only the latest check may answer. */
  private class NameViewModel(scope: CoroutineScope) :
    ReflexViewModel<NameViewModel.State, NameViewModel.Action, NameViewModel.Message>(State(), scope) {
    data class State(val name: String = "", val checked: List<String> = emptyList())

    sealed interface Action {
      data class Edit(val name: String) : Action

      data object Clear : Action
    }

    sealed interface Message {
      data class ViewAction(val action: Action) : Message

      data class Checked(val name: String) : Message
    }

    override fun viewAction(action: Action) = Message.ViewAction(action)

    override fun update(state: State, message: Message): Next<State, Message> = when (message) {
      is Message.ViewAction -> when (val action = message.action) {
        is Action.Edit -> state.copy(name = action.name).next(
          task(CHECK) {
            delay(CHECK_MILLIS)
            Message.Checked(action.name)
          },
        )

        Action.Clear -> state.copy(name = "").next(Effect.Cancel(CHECK))
      }

      is Message.Checked -> state.copy(checked = state.checked + message.name).next()
    }

    companion object {
      const val CHECK = "check"
      const val CHECK_MILLIS = 100L
    }
  }

  @Test
  fun `a keyed task replaces the running one of its key, and Cancel stops it`() = runTest {
    val activity = EffectActivity()
    val vm = NameViewModel(CoroutineScope(StandardTestDispatcher(testScheduler) + activity))

    vm.send(NameViewModel.Action.Edit("a"))
    vm.send(NameViewModel.Action.Edit("ab"))
    advanceUntilIdle()
    assertEquals(listOf("ab"), vm.state.value.checked)

    vm.send(NameViewModel.Action.Edit("abc"))
    vm.send(NameViewModel.Action.Clear)
    advanceUntilIdle()
    assertEquals(listOf("ab"), vm.state.value.checked)
    assertTrue(activity.isIdle) // a replaced or cancelled task is no longer busy
  }
}
