package androidshowcase.reflex.app

/**
 * Work the app does for as long as it runs, outside any screen: a log of the tabs the user picks, a subscription that
 * keeps the server in sync. Declare one in a Koin module, `single { TabClickLog(…) } bind AppService::class`: the app
 * starts every one on its UI scope when it starts, and cancels them when it closes. A feature declares its own in its
 * module, so the app root does not grow with them.
 *
 * A service never ends, so the app's idle tracking does not count it: what a test waits for must show in a screen's
 * state, or in a fake the service talks to.
 */
fun interface AppService {
  suspend fun run()
}
