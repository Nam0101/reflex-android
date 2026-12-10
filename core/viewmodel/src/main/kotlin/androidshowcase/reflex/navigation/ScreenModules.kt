package androidshowcase.reflex.navigation

import kotlin.coroutines.CoroutineContext
import kotlin.reflect.KClass
import kotlinx.coroutines.CoroutineScope
import kotlinx.serialization.KSerializer
import kotlinx.serialization.modules.PolymorphicModuleBuilder
import kotlinx.serialization.serializer
import org.koin.core.Koin
import org.koin.core.definition.KoinDefinition
import org.koin.core.module.Module
import org.koin.core.parameter.parametersOf
import org.koin.core.qualifier.TypeQualifier
import org.koin.core.scope.Scope

/**
 * The scope ViewModels run their effects on. The shell binds it to `Platform.uiScope`; tests build it on a test
 * dispatcher. A type of its own, not a qualifier on [CoroutineScope], so Koin and its compiler plugin resolve it by type.
 */
class UiScope(context: CoroutineContext) : CoroutineScope by CoroutineScope(context)

/**
 * Registers the screen for routes of type [R]: [create] receives the route being opened and resolves everything else
 * with `get()`. The route's serializer is registered with it, so the screen can be reopened after the process is
 * killed. Prefer [opens], which the Koin compiler plugin checks at build time; a lambda here escapes that check, so
 * keep it for what a constructor cannot express (a navigator, a callback).
 *
 * Declare those modules as functions (`fun pokedexModule() = module { }`), not `val`s: a Koin module holds the
 * instances of its singles, so two apps loading the same `val` would share them.
 */
inline fun <reified R : Route> Module.screen(noinline create: Scope.(R) -> ScreenModel) {
  // Resolved now, not on first use: a route that is not @Serializable fails at startup.
  val routeType = RouteType(R::class, serializer<R>())
  factory<ScreenModel>(TypeQualifier(R::class)) { params -> create(params.get()) }
  single(TypeQualifier(R::class)) { routeType }
}

/**
 * Opens routes of type [R] with this ViewModel: `factory<PokedexViewModel>().opens<PokedexRoute>()`. The ViewModel
 * stays a plain Koin factory, so the compiler plugin checks its constructor against the graph at build time (an
 * unprovided dependency fails the build with `KOIN-D001`). The route reaches the parameter marked `@InjectedParam`.
 */
inline fun <reified R : Route> KoinDefinition<out ScreenModel>.opens() {
  val viewModel = factory.beanDefinition.primaryType
  module.screen<R> { get(viewModel) { parametersOf(it) } }
}

/** A route type registered with [screen], with the serializer that carries its routes across process death. */
class RouteType<R : Route>(val type: KClass<R>, private val serializer: KSerializer<R>) {
  fun registerIn(routes: PolymorphicModuleBuilder<Route>) = routes.subclass(type, serializer)

  /**
   * The screen's name for analytics: the route's serial name without its package and `Route` suffix (`PokedexRoute`
   * is `Pokedex`). The serialization plugin writes that name as a constant at compile time, so it survives R8, which
   * renames the class itself in a release build.
   */
  val screenName: String get() = serializer.descriptor.serialName.substringAfterLast('.').removeSuffix("Route")
}

/** Every route type registered with [screen]. */
fun Koin.routeTypes(): List<RouteType<*>> = getAll()

/** Creates the screen registered for [route] with [screen]. */
fun Koin.createScreen(route: Route): ScreenModel = get(TypeQualifier(route::class)) { parametersOf(route) }
