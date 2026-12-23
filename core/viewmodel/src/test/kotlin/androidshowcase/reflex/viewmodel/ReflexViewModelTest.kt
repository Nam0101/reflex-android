@file:OptIn(ExperimentalCoroutinesApi::class)

package androidshowcase.reflex.viewmodel

import androidshowcase.reflex.navigation.uiScope
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ReflexViewModelTest {
  private class CounterViewModel(scope: CoroutineScope, private val ticks: Flow<Int>) :
    ReflexViewModel<CounterViewModel.State, CounterViewModel.Action, CounterViewModel.Message>(State(), scope) {
    data class State(val count: Int = 0, val loaded: Int? = null, val starts: Int = 0)

    sealed interface Action {
      data object Increment : Action

      data object Load : Action

      data object StopTicks : Action

      data object Ignore : Action
    }

    sealed interface Message {
      data class ViewAction(val action: Action) : Message

      data class Loaded(val value: Int) : Message

      data class Tick(val value: Int) : Message

      data object Started : Message
    }

    override fun viewAction(action: Action) = Message.ViewAction(action)

    override fun onStart() = listOf(task { Message.Started }, stream<Message>("ticks", ticks.map { Message.Tick(it) }))

    override fun onTabSelected() = Message.ViewAction(Action.Increment)

    override fun onTabReselected() = Message.Tick(100)

    override fun onShown() = Message.Tick(1000)

    override fun onHidden() = Message.ViewAction(Action.StopTicks)

    override fun update(state: State, message: Message): Next<State, Message> = when (message) {
      is Message.ViewAction -> when (message.action) {
        Action.Increment -> state.copy(count = state.count + 1).next()
        Action.Load -> state.next(task { Message.Loaded(42) })
        Action.StopTicks -> state.next(Effect.Cancel("ticks"))
        Action.Ignore -> state.next()
      }

      is Message.Loaded -> state.copy(loaded = message.value).next()

      is Message.Tick -> state.copy(count = state.count + message.value).next()

      Message.Started -> state.copy(starts = state.starts + 1).next()
    }
  }

  @Test
  fun `actions go through update and effect results come back as messages`() = runTest {
    val vm = CounterViewModel(uiScope(), MutableSharedFlow())
    vm.send(CounterViewModel.Action.Increment)
    vm.send(CounterViewModel.Action.Load)
    runCurrent()
    assertEquals(CounterViewModel.State(count = 1, loaded = 42), vm.state.value)
  }

  @Test
  fun `start runs its effects once and streams stop when cancelled or closed`() = runTest {
    val ticks = MutableSharedFlow<Int>()
    val vm = CounterViewModel(uiScope(), ticks)
    vm.start()
    vm.start()
    runCurrent()
    ticks.emit(10)
    runCurrent()
    assertEquals(1, vm.state.value.starts)
    assertEquals(10, vm.state.value.count)

    vm.send(CounterViewModel.Action.StopTicks)
    runCurrent()
    ticks.emit(5)
    runCurrent()
    assertEquals(10, vm.state.value.count)

    vm.close()
    vm.send(CounterViewModel.Action.Load)
    runCurrent()
    assertEquals(null, vm.state.value.loaded)
  }

  @Test
  fun `a tab selected sends the screen's onTabSelected message through update`() = runTest {
    val vm = CounterViewModel(uiScope(), MutableSharedFlow())
    vm.tabSelected()
    vm.tabSelected()
    assertEquals(2, vm.state.value.count)
  }

  @Test
  fun `a tab picked again, shown and hidden send their messages through update`() = runTest {
    val ticks = MutableSharedFlow<Int>()
    val vm = CounterViewModel(uiScope(), ticks)
    vm.start()
    vm.tabReselected()
    vm.shown()
    runCurrent()
    assertEquals(1100, vm.state.value.count)

    vm.hidden() // stops the ticks
    runCurrent()
    ticks.emit(5)
    runCurrent()
    assertEquals(1100, vm.state.value.count)
  }

  @Test
  fun `send tells whether update did anything, and the scope's activity is busy until effects end`() = runTest {
    val activity = EffectActivity()
    val ticks = MutableSharedFlow<Int>()
    val vm = CounterViewModel(uiScope(activity), ticks)
    assertEquals(false, vm.send(CounterViewModel.Action.Ignore))
    assertEquals(true, vm.send(CounterViewModel.Action.Increment))
    assertEquals(true, activity.isIdle)

    assertEquals(true, vm.send(CounterViewModel.Action.Load)) // same state, but a task runs
    assertEquals(false, activity.isIdle)
    runCurrent()
    assertEquals(true, activity.isIdle)

    vm.start() // one task, and a stream that is busy until its first value
    runCurrent()
    assertEquals(false, activity.isIdle)
    assertEquals(null, activity.idleFor)
    assertTrue(activity.busy.single().startsWith("CounterViewModel stream")) { "${activity.busy}" }
    ticks.emit(1)
    runCurrent()
    assertEquals(true, activity.isIdle)
  }

  @Test
  fun `a stream that never ends neither hangs advanceUntilIdle nor outlives the test`() = runTest {
    val vm = CounterViewModel(
      uiScope(),
      flow {
        while (true) {
          emit(1)
          delay(1.seconds)
        }
      },
    )
    vm.start()
    advanceUntilIdle() // returns at once: on a foreground scope it would run the ticker forever
    runCurrent()
    assertEquals(1, vm.state.value.count)
    advanceTimeBy(3.seconds)
    runCurrent()
    assertEquals(4, vm.state.value.count)
  }
}
