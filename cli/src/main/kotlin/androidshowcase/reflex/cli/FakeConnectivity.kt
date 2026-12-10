package androidshowcase.reflex.cli

import androidshowcase.reflex.domain.platform.Connectivity
import kotlinx.coroutines.flow.MutableStateFlow

/** The network of a headless session: online until a test sets [isOnline] to false. */
class FakeConnectivity : Connectivity {
  override val isOnline = MutableStateFlow(true)
}
