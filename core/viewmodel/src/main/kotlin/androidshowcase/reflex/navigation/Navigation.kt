package androidshowcase.reflex.navigation

/**
 * A destination. Features declare their routes as `@Serializable` types (the stack is saved across process
 * death); the shell's [ScreenFactory] turns each into a model.
 */
interface Route

/** Anything a navigator hosts: a screen ViewModel (leaf) or another navigator (container). */
interface ScreenModel : AutoCloseable {
  /** Called once by the owning navigator after the screen is published. */
  fun start() {}

  /** Called by a [TabNavigator] each time this screen's tab is selected, and for the first tab after [start]. */
  fun tabSelected() {}

  /** Called by a [TabNavigator] when the user picks this screen's tab while it is already selected. */
  fun tabReselected() {}

  /**
   * The screen is in front of the user: on top of its navigator, itself in front, with the app in the foreground.
   * Called after [start], and again each time the user comes back to it (from a screen above, another tab or another
   * app). An overlay over the screen does not hide it.
   */
  fun shown() {}

  /** The screen is no longer in front of the user. Follows each [shown], before [close] when the screen leaves. */
  fun hidden() {}

  override fun close() {}
}

fun interface ScreenFactory {
  fun create(route: Route): ScreenModel
}

/** A route that is on screen, with the model created for it. [key] is unique within its navigator. */
class Screen internal constructor(val key: String, val route: Route, val model: ScreenModel) {
  override fun toString() = "Screen($key, $route)"
}
