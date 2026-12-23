package androidshowcase.reflex.shell

import androidshowcase.reflex.app.AppService
import androidshowcase.reflex.feature.onboarding.onboardingModule
import androidshowcase.reflex.feature.pokedex.pokedexModule
import androidshowcase.reflex.navigation.Overlay
import androidshowcase.reflex.navigation.Route
import androidshowcase.reflex.navigation.ScreenModel
import androidshowcase.reflex.navigation.StackNavigator
import androidshowcase.reflex.navigation.createScreen
import androidshowcase.reflex.navigation.routeTypes
import androidshowcase.reflex.viewmodel.EffectActivity
import kotlin.coroutines.ContinuationInterceptor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.koin.dsl.koinApplication

/**
 * The app as an object tree: this root owns the services and the root [navigator]; navigators own
 * the screens on display; each screen is one ViewModel. Nothing here touches a view, so the whole app
 * can be walked headlessly. Views only render [navigator] and send actions.
 *
 * It only wires the parts together: [AppNavigation] decides where the app goes, `shellModule` and the feature
 * modules create the screens, [NavigationSnapshots] carries the stack across process death.
 */
class ReflexApp(private val platform: Platform) : AutoCloseable {
  val navigator = StackNavigator(::createScreen) { screenViews.topChanged() }
  private val navigation = AppNavigation(navigator)

  /** The effects in flight, for drivers to wait on instead of sleeping (`introspectionSession`). */
  internal val effects = EffectActivity()

  /** One Koin instance per app, never the global one: the CLI and the behavior tests run several apps. */
  @PublishedApi
  internal val koin = koinApplication {
    allowOverride(false)
    modules(
      dataModule(platform, effects),
      shellModule(navigation) { screenViews.topChanged() },
      onboardingModule(),
      pokedexModule(),
    )
  }.koin.apply {
    // Not in the block above: a list there turns off the compile check (KOIN-D001) of the whole graph.
    loadModules(platform.modules, allowOverride = false)
  }
  private val snapshots = NavigationSnapshots(koin::routeTypes)

  /**
   * What the views draw over the navigator, bottom to top ([Overlay]); they start with the app, before its first
   * screen, and the introspection session meets them as a user does.
   */
  val overlays: List<Overlay> = listOf(koin.get<OfflineViewModel>())

  /** `screen_view` for each screen that comes on top, from the first one on. */
  private val screenViews: ScreenViewLog by lazy { ScreenViewLog(navigator, koin.get(), koin.get()) }

  /** What runs for as long as the app does ([AppService]): a child of the UI scope, cancelled by [close]. */
  private val services =
    CoroutineScope(platform.uiScope.coroutineContext + SupervisorJob(platform.uiScope.coroutineContext[Job]))

  /** True until the first screen is decided; Android keeps the system splash up meanwhile. */
  val isLaunching: Boolean get() = navigator.screens.value.lastOrNull()?.route == SplashRoute

  /**
   * Runs [block] on the UI thread and waits for it, as a tap in a view runs: for drivers on a thread of their own (the
   * debug socket, the CLI). Called on the UI thread, it runs [block] at once.
   */
  internal fun <T> onUi(block: () -> T): T {
    val dispatcher = platform.uiScope.coroutineContext[ContinuationInterceptor] ?: return block()
    return runBlocking(dispatcher) { block() }
  }

  /** What the app's graph holds for [T] (a repository, a queue to flush), for a host or a test: see [HostApi]. */
  @HostApi
  inline fun <reified T : Any> service(): T = koin.get()

  /**
   * The host tells whether the app is in the foreground (Android: its Activity is resumed); it starts in the
   * background. The screen on top hears it as `onShown` / `onHidden`.
   */
  fun setForeground(isForeground: Boolean) = if (isForeground) navigator.shown() else navigator.hidden()

  /** Returns false for links the app does not handle. Before Home is reachable the link waits for it. */
  fun openDeepLink(uri: String): Boolean {
    val routes = DeepLinks.parse(uri) ?: return false
    navigation.showOverHome(HomeStack(routes))
    return true
  }

  /**
   * The screens over Home and the selected tab, for the platform to keep while the process may be killed
   * (Android: saved instance state). Null before Home: a relaunch decides those screens from settings.
   */
  fun saveNavigation(): String? = navigation.homeStack()?.let(snapshots::write)

  /**
   * Reopens what [saveNavigation] returned in a process that was killed since. A snapshot this app wrote
   * itself is ignored (the screens are still alive), and so is one it cannot read (another app version).
   */
  fun restoreNavigation(saved: String) {
    snapshots.read(saved)?.let(navigation::showOverHome)
  }

  override fun close() {
    services.cancel()
    overlays.forEach { it.close() }
    navigator.close()
    koin.close()
  }

  private fun createScreen(route: Route): ScreenModel = koin.createScreen(route)

  // Last, so every property above is initialized before the first screen is created.
  init {
    overlays.forEach { it.start() }
    navigator.replaceAll(SplashRoute)
    koin.getAll<AppService>().forEach { service -> services.launch { service.run() } }
  }
}
