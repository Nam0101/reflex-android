package androidshowcase.reflex.shell

import androidshowcase.reflex.domain.platform.Connectivity
import androidshowcase.reflex.introspection.ActionTitle
import androidshowcase.reflex.introspection.Introspected
import androidshowcase.reflex.navigation.Overlay
import androidshowcase.reflex.navigation.OverlayPresence
import androidshowcase.reflex.navigation.UiScope
import androidshowcase.reflex.viewmodel.Next
import androidshowcase.reflex.viewmodel.ReflexViewModel
import androidshowcase.reflex.viewmodel.next
import androidshowcase.reflex.viewmodel.stream
import androidshowcase.reflex.viewmodel.task
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable

/**
 * "No internet connection" over every screen while the device is offline: an [Overlay] the app root holds, not a
 * screen on the stack, so it covers whatever is open and goes away by itself when the device is back online.
 */
@Introspected
class OfflineViewModel(private val connectivity: Connectivity, scope: UiScope) :
  ReflexViewModel<OfflineViewModel.State, OfflineViewModel.Action, OfflineViewModel.Message>(State(), scope),
  Overlay {
  @Serializable
  data class State(
    /** The popup shows. */
    val isOffline: Boolean = false,
    /** Retries that found the device still offline: the popup shakes on each one. */
    val failedRetries: Int = 0,
    val isRetrying: Boolean = false,
  )

  sealed interface Action {
    @ActionTitle("Try again")
    data object Retry : Action
  }

  sealed interface Message {
    data class ViewAction(val action: Action) : Message

    data class OnlineChanged(val online: Boolean) : Message

    data class Retried(val online: Boolean) : Message
  }

  override val presence: OverlayPresence
    get() = if (state.value.isOffline) OverlayPresence.Modal else OverlayPresence.Hidden

  override fun viewAction(action: Action) = Message.ViewAction(action)

  override fun onStart() = listOf(stream<Message>(ONLINE, connectivity.isOnline.map(Message::OnlineChanged)))

  override fun update(state: State, message: Message): Next<State, Message> = when (message) {
    is Message.ViewAction -> when (message.action) {
      Action.Retry -> if (!state.isOffline || state.isRetrying) {
        state.next()
      } else {
        state.copy(isRetrying = true).next(task { Message.Retried(connectivity.isOnline.first()) })
      }
    }

    is Message.OnlineChanged -> if (message.online) State().next() else state.copy(isOffline = true).next()

    is Message.Retried -> when {
      !state.isOffline -> state.next()

      // back online while asking
      message.online -> State().next()

      else -> state.copy(isRetrying = false, failedRetries = state.failedRetries + 1).next()
    }
  }

  private companion object {
    const val ONLINE = "online"
  }
}
