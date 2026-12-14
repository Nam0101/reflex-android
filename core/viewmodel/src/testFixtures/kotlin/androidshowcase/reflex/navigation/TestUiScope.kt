package androidshowcase.reflex.navigation

import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext
import kotlinx.coroutines.test.TestScope

/**
 * The scope for a ViewModel a test builds by hand: `runTest`'s `backgroundScope`, plus [context] (an `EffectActivity`).
 * A stream or ticker that never ends cannot hang the test: `advanceUntilIdle()` stops once only background work is
 * left, and `runTest` cancels that work when the body returns. Run the ViewModel's effects with `runCurrent()`, and
 * move time with `advanceTimeBy(…)` followed by `runCurrent()`.
 */
fun TestScope.uiScope(context: CoroutineContext = EmptyCoroutineContext): UiScope =
  UiScope(backgroundScope.coroutineContext + context)
