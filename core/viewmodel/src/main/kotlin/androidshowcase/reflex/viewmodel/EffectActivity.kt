package androidshowcase.reflex.viewmodel

import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext
import kotlin.time.Duration
import kotlin.time.TimeSource

/**
 * Counts the effects in flight on the UI scope that carries it, so a driver can wait for the app to settle
 * instead of sleeping. A task is busy until it ends (its result is dispatched before that, so a chain of
 * tasks never looks idle in between); a stream is busy until its first value.
 */
class EffectActivity : AbstractCoroutineContextElement(Key) {
  private val lock = Any()
  private val running = HashMap<Any, String>()
  private var idleSince = TimeSource.Monotonic.markNow()

  val isIdle: Boolean get() = synchronized(lock) { running.isEmpty() }

  /**
   * How long no effect has run, counted from the end of the last one; null while one runs. A driver waits for a
   * short stretch of it: a value a stream delivers right after a task's write comes in that time.
   */
  val idleFor: Duration? get() = synchronized(lock) { if (running.isEmpty()) idleSince.elapsedNow() else null }

  /** The effects in flight, by the label each began with: what a driver that timed out was waiting for. */
  val busy: List<String> get() = synchronized(lock) { running.values.toList() }

  /** Marks one effect as started. Call the result when it is done; calling it again does nothing. */
  internal fun begin(label: String): () -> Unit {
    val token = Any()
    synchronized(lock) { running[token] = label }
    return {
      synchronized(lock) {
        if (running.remove(token) != null && running.isEmpty()) idleSince = TimeSource.Monotonic.markNow()
      }
    }
  }

  companion object Key : CoroutineContext.Key<EffectActivity>
}
