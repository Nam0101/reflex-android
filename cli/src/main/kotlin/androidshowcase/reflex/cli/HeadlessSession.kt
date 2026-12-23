package androidshowcase.reflex.cli

import androidshowcase.reflex.data.local.ReflexDatabase
import androidshowcase.reflex.data.local.StorageProblem
import androidshowcase.reflex.domain.model.AppLanguage
import androidshowcase.reflex.shell.Platform
import androidshowcase.reflex.shell.ReflexApp
import androidshowcase.reflex.shell.introspectionSession
import androidx.room3.Room
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import kotlin.coroutines.CoroutineContext
import kotlin.random.Random
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.koin.core.module.Module

/**
 * The real app with fixtures at the edges: no device, no network, a fresh database and settings file
 * in a temp directory, a clock that stands still and a seeded random. ViewModel effects run on one "main"
 * thread, like on Android. [modules] go to `Platform.modules`: a test's own screens and fakes.
 */
class HeadlessSession(val fixtures: FixtureHttp = FixtureHttp(), private val modules: List<Module> = emptyList()) :
  AutoCloseable {
  /** Where the app keeps its files. A test may plant or damage a file here before [relaunch]. */
  val dataDir: Path = Files.createTempDirectory("reflex-headless")
  private val mainThread = Executors.newSingleThreadExecutor { Thread(it, "reflex-main").apply { isDaemon = true } }
  private val mainDispatcher = mainThread.asCoroutineDispatcher()

  /** Where ViewModels run, like `Dispatchers.Main.immediate`: work started on the main thread runs at once. */
  private val uiDispatcher =
    ImmediateDispatcher(mainThread.submit<Thread> { Thread.currentThread() }.get(), mainDispatcher)

  /** Time as the app sees it: `clock.advanceDays(1)` is tomorrow. It keeps its value across [relaunch]. */
  val clock = FakeClock()

  /** Languages the app asked the platform to apply, in order. */
  val appliedLanguages: MutableList<AppLanguage> = CopyOnWriteArrayList()

  /** The analytics events the app logged, in order. Kept across [relaunch], like the backend that received them. */
  val analytics = RecordedAnalytics()

  /** The device's network, online at first. Kept across [relaunch]. */
  val connectivity = FakeConnectivity()

  /** Store files the app could not read. A behavior test fails on one it did not expect. */
  val storageProblems: MutableList<StorageProblem> = CopyOnWriteArrayList()

  private var scope = newScope()
  var app: ReflexApp = runBlocking(uiDispatcher) { newApp() }
    private set
  private var introspection = app.introspectionSession()

  /** One protocol line in, one out. See [androidshowcase.reflex.introspection.IntrospectionSession]. */
  fun handle(line: String): String = introspection.handle(line)

  /**
   * Calls the app on its main thread, where Android calls it from (`saveNavigation`, `restoreNavigation`,
   * `openDeepLink`). From any other thread such a call races with the navigation the app is doing.
   */
  fun <T> onMain(block: ReflexApp.() -> T): T = runBlocking(uiDispatcher) { app.block() }

  /**
   * Kills and restarts the app on the same disk, like a process restart. [saved], what the killed app's
   * `saveNavigation()` returned, is restored on the main thread in the same turn that creates the app, with the effects
   * the app starts held until that turn ends: its launch cannot report back first, however fast the settings are read.
   * Restored in a later call ([onMain]), it races with that launch.
   */
  fun relaunch(saved: String? = null) {
    shutdown()
    scope = newScope()
    app = runBlocking(uiDispatcher) {
      uiDispatcher.holdEffects { newApp().also { app -> saved?.let(app::restoreNavigation) } }
    }
    introspection = app.introspectionSession()
  }

  override fun close() {
    shutdown()
    fixtures.close()
    mainDispatcher.close()
    dataDir.toFile().deleteRecursively()
  }

  private fun shutdown() {
    app.close()
    scope.cancel()
  }

  private fun newScope() = CoroutineScope(SupervisorJob() + uiDispatcher)

  /** Created on the main thread, as Android does: the first screen's effects then run in the order they do there. */
  private fun newApp() = ReflexApp(
    Platform(
      uiScope = scope,
      databaseBuilder = { Room.databaseBuilder<ReflexDatabase>(dataDir.resolve(ReflexDatabase.FILE_NAME).toString()) },
      storageDir = dataDir.toString(),
      onStorageProblem = { storageProblems += it },
      languageApplier = { appliedLanguages += it },
      analytics = analytics,
      connectivity = connectivity,
      httpEngine = { fixtures.engine },
      clock = clock,
      // The same sequence on every launch: a journey that depends on chance is still reproducible.
      random = Random(RANDOM_SEED),
      modules = modules,
    ),
  ).also { it.setForeground(true) }

  private companion object {
    const val RANDOM_SEED = 42
  }
}

/**
 * `Dispatchers.Main.immediate` for the headless main [thread]: a coroutine started there runs at once until it
 * suspends, as one an Android tap starts does; from any other thread it is queued on [queued]. A plain dispatcher
 * would queue every effect instead, and run them in an order no device does.
 */
private class ImmediateDispatcher(private val thread: Thread, private val queued: CoroutineDispatcher) :
  CoroutineDispatcher() {
  @Volatile
  private var isHolding = false

  override fun isDispatchNeeded(context: CoroutineContext) = isHolding || Thread.currentThread() !== thread

  override fun dispatch(context: CoroutineContext, block: Runnable) = queued.dispatch(context, block)

  /** Runs [block], on [thread], with every coroutine it starts queued behind it. */
  inline fun <T> holdEffects(block: () -> T): T {
    isHolding = true
    return try {
      block()
    } finally {
      isHolding = false
    }
  }
}
