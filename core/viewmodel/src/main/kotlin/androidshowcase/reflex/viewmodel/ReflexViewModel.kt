package androidshowcase.reflex.viewmodel

import androidshowcase.reflex.navigation.ScreenModel
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Every screen ViewModel has this shape (Elm-style):
 *
 * - [State]: everything the screen shows. Views and the CLI read it, nobody writes it from outside.
 * - [Action]: the public surface, dispatched with [send]. Views and the CLI use the same actions.
 * - [Message]: the internal surface. Actions arrive wrapped by [viewAction]; effect results arrive as
 *   their own messages.
 * - [update]: the only place state changes. Every path converges there.
 * - Services (network, storage, platform) come in through the constructor as interfaces.
 *
 * The owner (a navigator) calls [start] once after construction and [close] when the screen leaves, [shown] and
 * [hidden] as the screen comes in front of the user and leaves it; a tab's owner also calls [tabSelected] each time the
 * tab is selected and [tabReselected] when the user picks it again.
 */
abstract class ReflexViewModel<State : Any, Action : Any, Message : Any>(
  initialState: State,
  parentScope: CoroutineScope,
) : ScreenModel {
  private val scope = CoroutineScope(parentScope.coroutineContext + SupervisorJob(parentScope.coroutineContext[Job]))
  private val mutableState = MutableStateFlow(initialState)

  /** The running tasks and streams that have a key: one per key. */
  private val keyed = ConcurrentHashMap<Any, Job>()
  private val activity = parentScope.coroutineContext[EffectActivity]
  private val started = AtomicBoolean(false)

  val state: StateFlow<State> = mutableState.asStateFlow()

  /** Returns false when [update] ignored the action: it returned the same state and no effect. */
  @IgnorableReturnValue
  fun send(action: Action): Boolean = dispatch(viewAction(action))

  /** Wraps a public action into the internal message type, by convention `Message.ViewAction(action)`. */
  protected abstract fun viewAction(action: Action): Message

  /** Effects to run once when the screen is created: initial loads, subscriptions. */
  protected open fun onStart(): List<Effect<Message>> = emptyList()

  /**
   * The message [update] gets each time the screen's tab is selected (refresh what may have changed elsewhere); null,
   * the default, sends none. Only a screen hosted by a `TabNavigator` hears it.
   */
  protected open fun onTabSelected(): Message? = null

  /** The message [update] gets when the user picks the tab already selected (scroll to the top); null, none. */
  protected open fun onTabReselected(): Message? = null

  /**
   * The message [update] gets each time the screen comes in front of the user, after [onStart] the first time (resume a
   * ticker, read again a permission granted in another app); null, the default, sends none. See [ScreenModel.shown].
   */
  protected open fun onShown(): Message? = null

  /**
   * The message [update] gets each time the screen leaves the front (stop a ticker with [Effect.Cancel], pause a
   * player); null, the default, sends none. When it leaves for good, the effects it still runs are cancelled right
   * after: work that must finish belongs in an `AppService` or a repository.
   */
  protected open fun onHidden(): Message? = null

  /**
   * Returns the next state and the effects to run. Must be pure and fast: no I/O, no navigation,
   * no service calls (put those in effects). Under contention it can run more than once per message.
   */
  protected abstract fun update(state: State, message: Message): Next<State, Message>

  final override fun start() {
    if (started.compareAndSet(false, true)) onStart().forEach(::run)
  }

  final override fun tabSelected() = tell(onTabSelected())

  final override fun tabReselected() = tell(onTabReselected())

  final override fun shown() = tell(onShown())

  final override fun hidden() = tell(onHidden())

  override fun close() = scope.cancel()

  private fun tell(message: Message?) {
    if (message != null) dispatch(message)
  }

  @IgnorableReturnValue
  private fun dispatch(message: Message): Boolean {
    var effects: List<Effect<Message>> = emptyList()
    var changed = false
    mutableState.update { current ->
      val next = update(current, message)
      effects = next.effects
      changed = next.state != current
      next.state
    }
    effects.forEach(::run)
    return changed || effects.isNotEmpty()
  }

  private fun run(effect: Effect<Message>) {
    when (effect) {
      is Effect.Task -> {
        val done = activity?.begin("${javaClass.simpleName} task${effect.key?.let { " '$it'" }.orEmpty()}")
        val job = scope.launch(start = CoroutineStart.LAZY) { effect.block()?.let { val _ = dispatch(it) } }
        job.invokeOnCompletion { done?.invoke() }
        effect.key?.let { key -> replace(key, job) }
        job.start()
      }

      is Effect.Stream -> {
        // A stream counts as busy until its first value: the screen is still loading until then.
        val done = activity?.begin("${javaClass.simpleName} stream '${effect.key}' before its first value")
        val job = scope.launch(start = CoroutineStart.LAZY) {
          effect.flow.collect {
            dispatch(it)
            done?.invoke()
          }
        }
        job.invokeOnCompletion { done?.invoke() }
        replace(effect.key, job)
        job.start()
      }

      is Effect.Cancel -> keyed.remove(effect.key)?.cancel()
    }
  }

  /** Makes [job] the one running with [key], cancelling the one before; an ended job is forgotten unless replaced. */
  private fun replace(key: Any, job: Job) {
    keyed.put(key, job)?.cancel()
    job.invokeOnCompletion { keyed.remove(key, job) }
  }
}
