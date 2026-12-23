# AGENTS.md

Multi-module Android base project built on Shopify's Reflex architecture (https://shopify.engineering/reflex) and
Clean Architecture. The app's whole behavior lives in a pure-JVM **Core**; the Compose **Mobile** layer only
renders Core state and sends actions; the **CLI** drives the same Core headlessly or over a socket to a debug build.
README.md has the module map and commands.

## Layer rules

- Core modules (`core:domain`, `core:data`, `core:viewmodel`, `core:introspection`, `feature:<name>`, `shell`) are
  Kotlin/JVM modules: `android.*` does not compile there. Put platform needs behind a port in `core:domain`
  (see `LanguageApplier`) and implement it in `:app` (`ReflexApplication.androidPlatform`).
- Navigation is Core state. `StackNavigator` / `TabNavigator` own the screens; Compose only draws them with
  Navigation 3. A ViewModel navigates by calling its feature's navigation interface (`PokedexNavigation`) from an
  effect; the shell implements each one in its own class (`AppPokedexNavigation`) over `AppNavigation`, which keeps
  only the rules they share (launch, Home and its tabs, deep links over Home).
- Whether the user is looking at a screen is Core state too: the navigators tell the one in front `shown` and
  `hidden` (a screen above it, another tab, the app in the background), and its ViewModel answers with `onShown()` /
  `onHidden()`: start and stop a ticker, pause a player, read again a permission granted in Settings. Never forward
  `ON_RESUME` / `ON_PAUSE` from a view for that. Streams of a hidden screen keep running unless `onHidden` cancels them.
- `update(state, message)` is pure: it returns the next state plus effects (`task`, `stream`, `Effect.Cancel`).
  Every suspend call and side effect runs inside an effect and reports back as a `Message`. `task(key) { }`
  replaces the running task with that key (a search as the user types). State that several screens nest (a
  drawing canvas, a pager) has its own `update` returning a `Step` (`Changed`, `Run`, `Ignored`), which each
  screen folds into its own state with `embed`.
- Errors are values: repositories return `Result<T, AppError>`; `catchingRemote` / `catchingLocal` (and
  `Flow.catchingLocal()`) rethrow `CancellationException` and fatal errors (`nonFatalOrThrow`). State exposes
  `AppError?`; views map it to text with `errorMessage`.
- Dependencies are constructor parameters, wired with the Koin DSL: data and platform ports in
  `shell/DataModule.kt`, screens in each feature's module (`pokedexModule`) as
  `factory<FooViewModel>().opens<FooRoute>()`, the ViewModel taking its route as `@InjectedParam` and its scope as
  `UiScope`. The Koin compiler plugin checks those constructors against the graph at build time (`KOIN-D001`); a
  `screen<Route> { }` lambda escapes the check, so it is kept for what a constructor cannot express (Splash, the
  Home tabs). ViewModels never call Koin, so tests construct them by hand. Each `ReflexApp` owns a
  `koinApplication`; never `startKoin`.
- What covers every screen (no network, a forced update) is an `Overlay` in `ReflexApp.overlays`, not a route: it
  states its presence (`Hidden`, `Banner`, `Modal`), the host draws it over the navigator, and introspection
  focuses a modal one as a user meets it (`OfflineViewModel`). Work that lasts as long as the app (a log, a sync)
  is an `AppService`, bound with `single { } bind AppService::class` and cancelled when the app closes.
- Analytics go through the `Analytics` port. `screen_view` and `tab_click` are logged by the shell from navigation
  (`ScreenAnalytics.kt`); a screen logs only what its user does. On Android, wire a backend inside
  `ForegroundScreenViews`: it holds `screen_view` until an Activity is resumed, since Firebase drops the ones logged
  in the background, and Splash's is logged in `Application.onCreate`.
- A host (Android, the CLI) or a behavior test that needs what no screen shows reaches the Koin graph with
  `ReflexApp.service<T>()`, behind the `@HostApi` opt-in. Do not add a `ReflexApp` property for a test.

## Adding a screen

Each step is done when its check holds.

1. **Route**: a `@Serializable` `data object` / `data class` implementing `Route` in the feature's Core module
   (the stack is saved across process death). Check: it compiles without any Compose import.
2. **ViewModel**: extend `ReflexViewModel<State, Action, Message>`. `State` is an immutable `@Serializable` data
   class holding everything the view shows; `Action` is what a user can do (`@Serializable` when it carries input);
   `Message` wraps `ViewAction(action)` plus effect results. Check: `update` is pure (no suspend call, no navigation,
   no service call outside `task` / `stream`), and the behavior test in step 6 drives every `Action`.
3. **Introspection**: annotate the ViewModel with `@Introspected`. KSP generates its node and registers it: one
   action per `Action` subclass, named after it (`ToggleFavorite` → `toggleFavorite`); add `@ActionTitle("…")` when
   the words of the name are not what the user sees. Never write a node by hand. Check: every button or gesture
   in the view is an `Action` subclass, named as a verb.
4. **Register** the screen in two places: `factory<YourViewModel>().opens<YourRoute>()` in the feature's Koin
   module, and `view<YourViewModel> { YourScreen(it) }` in the `screenViews { }` of the feature's `-ui` module
   (`pokedexViews()`). A new feature also adds its module to `modules(...)` in `ReflexApp`, its views to `views` in
   `app/.../ui/ReflexHost.kt`, a class implementing its navigation port (bound in `shellModule`), and the
   `koin-compiler` and KSP plugins with `ksp(projects.core.introspectionProcessor)` to its `build.gradle.kts`.
   Check: the build passes the Koin compile check, `WiringTest` in `:cli:test` is green, and `reflex headless`,
   then `ls` on the screen, prints its name, state and actions.
5. **View** in the feature's `-ui` module: a binding composable that collects `state` with
   `collectAsStateWithLifecycle`, and a stateless `XxxContent(state, onAction)` with a `@Preview`. Check: the view
   holds no logic beyond layout; strings exist in `values` and `values-vi`.
6. **Behavior test** in `cli/src/test/.../behavior`: a user journey through `precondition` / `act` / `ignored` /
   `refused`, asserting JSON subsets of state. `act` and `precondition` match once the app is idle (see Gotchas);
   `begin` is for a state shown while a call is in flight. `act` fails when the app ignores the action (`update`
   returned the same state and no effect); assert that with `ignored`. Every HTTP call needs a fixture file named
   after its request under `cli/src/main/resources/fixtures` (`FixtureHttp` documents the naming; `reflex headless
   --record` saves one from the real server). Check: `./gradlew :cli:test` green, and the test goes red when you
   break the behavior it covers.

## Device-only views (GL surface, camera, map, video, ads)

Some screens draw an Android `View` that Core cannot hold and a preview cannot draw. The screen's behavior still
lives in Core; the view becomes a device the ViewModel commands and listens to.

- **A command port in the feature's Core module** says what the ViewModel asks of the view, named after what it
  does (`CameraPreview.capture()`, `VideoPlayer.seekTo(ms)`), and is called from effects like any service: on
  Android they run on the main thread, where the view may be touched. The feature's `-ui` module implements it over
  the live view, which attaches itself when created and detaches when disposed (detach only the view still
  attached: the next screen's may already be). The CLI and behavior tests bind a fake that records the commands and
  answers at once.
- **State that changes every frame stays in the view**: rotation angles, playback position, camera frames, the
  map's camera. Written into `State`, it would recompose the screen and log a state change every frame. Only
  discrete events come back, as `Action`s (`MoveFinished`, `CodeScanned(code)`, `VideoEnded`, `AdClosed`), so the
  CLI and behavior tests play them as the device would.
- **The view is a slot of `XxxContent`**: `XxxContent(state, onAction, surface: @Composable (Modifier) -> Unit)`.
  The binding passes the `AndroidView`; every `@Preview` passes a placeholder `Box`, so previews never build the
  device view. Do not branch on `LocalInspectionMode` instead: a Robolectric screenshot test leaves it false.
- **The binding gets the implementation from Koin**, as the class the `-ui` module bound (`single {
  AndroidCameraPreview() }` with `single<CameraPreview> { get<AndroidCameraPreview>() }`), never by casting the port
  the ViewModel holds (`viewModel.camera as? AndroidCameraPreview`). The cast compiles against any fake, turns into
  null without a word when the binding changes, and makes the ViewModel expose a dependency only for its view. Each
  host passes these bindings in `Platform.modules` (Android the `-ui` module's, `HeadlessSession` its fakes), the
  ViewModel marks the port's parameter `@Provided` (see Gotchas), and the host hands the implementation to the
  feature's views with `ReflexApp.service<AndroidCameraPreview>()` (`xxxViews(camera)`).

Check: the screen's behavior test drives it through the fake port and the event `Action`s, with no device; its
previews render the placeholder.

## Porting a screen from Fragments/XML

Lessons from migrating a 13-screen production app. A ported screen follows "Adding a screen"; these steps make
sure nothing the legacy screen did is lost on the way. Each step is done when its check holds.

1. **Baseline** before touching the screen: a screenshot of the legacy build per state worth a preview (loaded,
   empty, error, each dialog), on the baseline phone (1080x2400 px, 420 dpi), kept as `baseline/<screen>-<state>.png`
   outside the repo. Check: one PNG per preview the new view will have.
2. **Route** carries every legacy argument: the `<argument>`s of the navigation graph, Safe Args `XxxFragmentArgs`,
   `requireArguments()` keys, and what the Fragment read from an Activity-scoped ViewModel at start (after process
   death only the route comes back). Check: grep the Fragment for `navArgs`, `arguments` and `requireArguments`;
   each value is a route field.
3. **Navigation port**: one method per legacy edge, named for where the user goes (`openDetail(id)`, `back()`):
   `navigate(...)`, `navigateUp()`, `popBackStack(...)`, `startActivity(...)`, `finish()`, `setFragmentResult(...)`
   (a result becomes an argument of the method that goes back, or a store the caller reads). The shell implements
   it in `App<X>Navigation`. Check: grep the Fragment, its adapters and its dialogs for those calls; each one has a
   method, called from an effect.
4. **Every button and gesture is an `Action`** named as a verb: `setOnClickListener`, `setOnLongClickListener`,
   `setOnCheckedChangeListener`, `addTextChangedListener`, `setOnTouchListener`, menu items, the
   `OnBackPressedCallback`. Logic in the Fragment, its adapters, dialogs and custom views moves into `update` and
   effects. Check: grep the legacy screen for listeners; each has an `Action`, and the behavior test sends it.
5. **Dialogs become Compose dialogs** in the feature's `-ui` module: `DialogFragment`, `AlertDialog.Builder` and
   `BottomSheetDialogFragment` become `AlertDialog`, `Dialog` or `ModalBottomSheet`, shown while `State` says so
   (`dialog: XxxDialog?`), their buttons `Action`s of the screen. Check: with the dialog open, `reflex headless` then
   `ls` shows it in the state and its buttons as actions.
6. **Layout, one XML view at a time**: the same hierarchy, spacing, sizes, colors, fonts and drawables (vector
   drawables load as they are with `painterResource`). `@dimen/text_size_N` becomes `N.sp`; any other dimension
   becomes the value its `dimens.xml` gives, not what its name suggests. `RecyclerView` becomes `LazyColumn` /
   `LazyVerticalGrid` with keys, `ViewPager2` `HorizontalPager`, a 2D `Canvas` view `Canvas` / `drawWithCache`; a
   GL, camera, map or ad view stays a `View` (see Device-only views). String resources keep their names, so the
   translations come along. Check: every view of the layout XML has its composable.
7. **Insets**: `enableEdgeToEdge()` draws every screen under the system bars, and each inset has one owner. A screen
   pads its own top, left and right (its `Scaffold`, or `windowInsetsPadding(WindowInsets.systemBars)`); whatever
   draws a bar along an edge pads that edge and consumes it (`HomeTabs` with `consumeWindowInsets`), so the screen
   inside does not pad it again. Legacy `fitsSystemWindows` and status-bar spacers go. Check: on a device, nothing
   hides under a system bar and no gap doubles above a bottom bar, in portrait and landscape.
8. **Visual parity**: annotate the screen's previews `@ScreenPreview` (the baseline phone), render them with
   `recordRoborazziDebug` (see Commands) and compare each with its baseline PNG side by side. Check: every
   difference is fixed or written down (a font that renders wider, a system dialog that became a Compose one), and
   the references are committed.
9. **Behavior test** as in "Adding a screen", step 6: the legacy screen's journeys, through its `Action`s.

## Gotchas

- An unmatched HTTP request in a headless run is a test failure (`fixtures.violations`), not a skipped call.
  So is a store file the app could not read (`session.storageProblems`).
- Time and chance are services: take `kotlin.time.Clock` / `kotlin.random.Random` through the constructor (Koin
  binds `Platform.clock` and `Platform.random`), never `Clock.System` or `Random.Default` in Core. Behavior tests
  move time with `session.clock.advanceDays(n)`; the headless random is seeded.
- Persisted values that are not rows go in a typed store: `createProtoStore` with a `@Serializable` class whose
  fields carry `@ProtoNumber`s (`SettingsProto` lists the evolution rules). An unreadable file is moved to
  `<file>.corrupt` and reported through `Platform.onStorageProblem`; a format change ships a `DataMigration`.
- Idle means no task running and every stream past its first value (`EffectActivity`), for 50 ms since the last
  effect ended: a value a stream delivers right after a task's write arrives in that time. `act` and `precondition`
  match a state only once the app is idle, so they see the state the app settles on, not the empty list before its
  first load; a state shown while a call is in flight is `begin`'s. A screen that is never idle (a task that waits
  on the clock, a stream with no first value) times out every step on it: give a stream a first value, make such a
  wait a stream. The timeout names what is still `busy`.
- The introspection server exists only in `app/src/debug`; `app/src/release/.../DebugTools.kt` is its no-op twin.
  Change both signatures together. The `qa` build type (`./gradlew :app:assembleQa`) is release with the debug
  server compiled in, for testers, under its own applicationId (`androidshowcase.reflex.qa`); never upload it. Any
  app on the device can reach the abstract socket, so it refuses every client but adb (shell), root and the app
  itself; keep it out of release all the same.
- The Koin compiler plugin skips a constructor parameter that has a default value: the default wins even when Koin
  has a definition. A dependency a ViewModel takes from Koin has no default (tests pass a fake). The plugin is
  `1.3.0-Beta1` because 1.2.x on Kotlin 2.5 misses `factoryOf` in its compile check; move to a stable release that
  covers the Kotlin version when one ships.
- The Koin compile check needs to see every module: one list it cannot read (`modules(listOf(…) + platform.modules)`)
  inside `koinApplication { }` turns `KOIN-D001` off for the whole graph, and the build stays green. `ReflexApp` loads
  `Platform.modules` after that block for this reason. The check then reports a port only a host binds as missing:
  mark that constructor parameter `@Provided` (`org.koin.core.annotation`), and nothing else.
- A value that animates is read while drawing or laying out (`graphicsLayer { }`, `drawWithCache { }`, a `() -> Color`
  parameter), never in a composable's body: `val color by animateColorAsState(…)` passed down as a `Color` recomposes
  the card on every frame (`Modifier.animatedBackground` in `:feature:pokedex-ui`).
- Main sources compile with `-Xreturn-value-checker=full`: a result dropped by accident is a warning. Drop one on
  purpose with `val _ = …`; mark a function whose result is optional `@IgnorableReturnValue`
  (`ReflexViewModel.send`). Tests compile without the checker.
- ktlint 1.8.0 cannot parse Kotlin 2.5's bracket destructuring (`val [a, b] = …`): keep parentheses.
- Room schemas are exported to `core/data/schemas` and committed. A schema change bumps the database version and
  ships a migration; there is no destructive fallback.
- `config/compose/compose_compiler_config.conf` marks domain models and every feature `State` as stable. Keep them
  immutable (read-only `List`, `val` only) or the marking lies to the Compose compiler.
- `ReflexViewModel` effects run on the scope passed in (`Dispatchers.Main.immediate` on Android, one
  `reflex-main` thread headless). Blocking I/O belongs in repositories, which switch to `Dispatchers.IO`.
- `runCatching` around suspend code swallows cancellation: use the `catching*` helpers in `core:data`.
- After process death only navigation comes back: `MainActivity` saves `ReflexApp.saveNavigation()` (the routes
  over Home and the selected tab) and hands it to `restoreNavigation`. Screens are created again from their
  routes and reload their data, so a route must carry everything its screen needs to start.
- The Android app has one `OkHttpClient` (`ReflexApplication.okHttp`): Ktor uses it with a disk HTTP cache, Coil
  shares its connection pool without that cache. Build it lazily; never touch it on the main thread.
- Koin modules are functions (`fun pokedexModule() = module { }`), not `val`s: a module object holds its singles'
  instances, so two live `ReflexApp`s loading the same `val` (an unclosed headless session and the next one) would
  share one HTTP client and database. `allowOverride(false)` makes a route registered twice fail at startup.
- A stream that has nothing to say yet emits a first message at once: `flow { emit(Message.Waiting); … }`, or
  `.onStart { emit(…) }` on a callback flow. A screen that waits for a timer's first tick, a scan result or a
  purchase is otherwise never idle, and every behavior-test step on it times out.
- A ViewModel test builds its scope with `uiScope()` (test fixtures of `core:viewmodel`; a feature module adds
  `testImplementation(testFixtures(projects.core.viewmodel))`). It runs effects on `runTest`'s `backgroundScope`, so
  a ticker or a stream that never ends cannot hang the test; run them with `runCurrent()` and
  `advanceTimeBy(…)`, since `advanceUntilIdle()` skips background work. Over a foreground scope, `advanceUntilIdle()`
  runs a ticker forever. Every JVM test fails after 30 s (the JUnit default timeout set in `configureJUnit`), in a
  separate thread so that even such a spin fails; a test that needs longer says so with `@Timeout`.

## Commands

- `./gradlew test` runs unit and behavior tests (JUnit 6); `./gradlew :cli:test` runs the behavior tests only.
- `./gradlew spotlessApply` formats (ktlint, 120 columns); `spotlessCheck` runs in verification.
- `./gradlew animalsnifferMain` checks that Core calls no Java API newer than `MIN_SDK`: Core compiles against the whole
  JDK, and Android lint does not read it. CI runs it.
- `./gradlew :cli:installDist`, then `cli/build/install/reflex/bin/reflex headless`, gives an interactive headless
  app: `ls`, `do <action> [json]`, `wait [screen [json]]`, `advance 1d`, `background`, `foreground`, `relaunch`. Each
  command answers once the app is idle, so a script can pipe its lines in without sleeping.
- On a device (debug or qa build): `reflex ls|do|wait|screenshot|reset --package <applicationId>`. The CLI runs
  `adb forward` to `<applicationId>.introspection` itself; pass the id of the variant you installed
  (`androidshowcase.reflex.qa` for qa).
- Screenshot tests: every `@Preview` of a Compose library module (`core:designsystem` and each `-ui` module),
  private ones too, is a Robolectric test that Roborazzi generates (`reflex.compose` convention: SDK 36, the
  baseline phone's qualifiers `w411dp-h914dp-420dpi`). A whole screen's preview uses `@ScreenPreview` (1080x2400 px
  at 420 dpi, rendered 1078x2399 in whole dp). Previews in `:app` are not covered.
  - `./gradlew recordRoborazziDebug` (or `:feature:<x>-ui:recordRoborazziDebug`) writes the references to
    `<module>/src/test/screenshots/<package>.<File>Kt.<Preview>.<params>.png`; commit them with the UI change that
    made them. A preview renamed or deleted leaves its old PNG behind: delete it.
  - `./gradlew verifyRoborazziDebug` fails on any pixel difference, and on a preview without a reference: a new
    preview, or a new Compose library module, records before it verifies. Each difference leaves
    `build/outputs/roborazzi/<name>_compare.png` (reference | diff | new); the report is in
    `build/reports/roborazzi/`. CI runs it in the `screenshots` job and uploads both, with each `<name>_actual.png`,
    as the `screenshot-diffs` artifact when it fails.
  - References are recorded on a Mac with Apple silicon, and CI verifies them on a macOS runner: Robolectric on
    Linux draws gradients and anti-aliasing up to 4 colour levels apart, on up to a tenth of a screen's pixels, which
    fails the comparison. On Linux or Windows, record nothing locally: push the change, and commit the
    `<name>_actual.png` files of the failed `screenshots` job (renamed without `_actual`) as the references.
  - `LocalInspectionMode.current` is false under Roborazzi, though Android Studio sets it: a preview cannot skip a
    device-only view by checking it. Make that view a slot of `XxxContent` (see Device-only views).
  - `android preview render` (Android CLI) renders previews to PNG for a quick look while working; it compares
    nothing, so it does not replace `verifyRoborazziDebug`.
