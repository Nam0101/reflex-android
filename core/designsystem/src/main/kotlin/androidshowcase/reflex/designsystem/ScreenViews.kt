package androidshowcase.reflex.designsystem

import androidshowcase.reflex.navigation.ScreenModel
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import kotlin.reflect.KClass

/** What a registered view gets from the host besides its model. */
class ScreenScope(
  /** Pops the screen: for a screen that draws its own back arrow. */
  val onBack: () -> Unit,
)

/** The view of one kind of model. */
class ScreenView<M : ScreenModel> @PublishedApi internal constructor(
  private val type: KClass<M>,
  private val content: @Composable ScreenScope.(M) -> Unit,
) {
  @Composable
  internal fun Render(scope: ScreenScope, model: ScreenModel) = scope.content(type.java.cast(model)!!)
}

/**
 * The views of a set of screens, keyed by the class of each screen's model. Each feature's `-ui` module declares
 * its own (`onboardingViews()`), the app host adds them up and draws a model with [Content]: the host never
 * imports a feature's screens, and adding a screen touches only its feature.
 */
class ScreenViews internal constructor(private val views: Map<KClass<out ScreenModel>, ScreenView<*>>) {
  operator fun plus(other: ScreenViews): ScreenViews {
    val twice = views.keys intersect other.views.keys
    require(twice.isEmpty()) { "Views registered twice: ${twice.joinToString { it.java.simpleName }}" }
    return ScreenViews(views + other.views)
  }

  @Composable
  fun Content(model: ScreenModel, onBack: () -> Unit) {
    val scope = remember(onBack) { ScreenScope(onBack) }
    val view = views[model::class] ?: error("No view registered for ${model::class.java.simpleName}")
    view.Render(scope, model)
  }
}

class ScreenViewsBuilder internal constructor() {
  @PublishedApi
  internal val views = mutableMapOf<KClass<out ScreenModel>, ScreenView<*>>()

  /** Draws every screen whose model is an [M] with [content]. */
  inline fun <reified M : ScreenModel> view(noinline content: @Composable ScreenScope.(M) -> Unit) {
    val previous = views.put(M::class, ScreenView(M::class, content))
    require(previous == null) { "Views registered twice: ${M::class.java.simpleName}" }
  }
}

/** `screenViews { view<LanguageViewModel> { LanguageScreen(it) } }` */
fun screenViews(block: ScreenViewsBuilder.() -> Unit): ScreenViews =
  ScreenViews(ScreenViewsBuilder().apply(block).views.toMap())
