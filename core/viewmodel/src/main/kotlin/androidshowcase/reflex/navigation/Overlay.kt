package androidshowcase.reflex.navigation

/** How an [Overlay] shows over the screens. */
enum class OverlayPresence {
  /** Not on screen. */
  Hidden,

  /** Over part of the screen (a banner): the screen below stays usable, and the overlay's buttons sit beside its own. */
  Banner,

  /** Over everything (a popup): nothing below can be used until it goes. */
  Modal,
}

/**
 * A model the app draws over every screen, outside the navigation: a "No internet connection" popup, an invite banner.
 * The app root holds its overlays, bottom to top, and starts and closes them with itself; the views draw them over the
 * navigator. Drivers meet them as a user does: a [OverlayPresence.Modal] overlay takes the focus, and the actions of a
 * [OverlayPresence.Banner] one are offered on whatever screen is focused, so give those actions names no screen uses.
 */
interface Overlay : ScreenModel {
  /** Read on every driver request and frame: derive it from the overlay's state, never keep it apart. */
  val presence: OverlayPresence
}
