package androidshowcase.reflex.navigation

/**
 * The screen a navigator has in front of the user: calls [ScreenModel.shown] and [ScreenModel.hidden] in pairs as it
 * changes. [current] is the navigator's top screen or selected tab; it is in front only while the navigator is
 * ([show], [hide]). A navigator calls [hidePrevious] once a change is published and [showCurrent] once the new screen
 * has started. Either call may navigate again, so each one looks at the state as it is by then.
 */
internal class FrontScreen(private val current: () -> Screen?) {
  private val lock = Any()
  private var isShown = false
  private var front: Screen? = null

  fun show() {
    synchronized(lock) { isShown = true }
    showCurrent()
  }

  fun hide() {
    synchronized(lock) { isShown = false }
    hidePrevious()
  }

  fun hidePrevious() {
    val previous = synchronized(lock) {
      front?.takeIf { !isShown || it !== current() }?.also { front = null }
    }
    previous?.model?.hidden()
  }

  fun showCurrent() {
    val next = synchronized(lock) {
      if (isShown && front == null) current()?.also { front = it } else null
    }
    next?.model?.shown()
  }
}
