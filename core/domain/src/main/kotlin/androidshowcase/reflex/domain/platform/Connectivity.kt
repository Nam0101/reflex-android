package androidshowcase.reflex.domain.platform

import kotlinx.coroutines.flow.Flow

/**
 * Platform port: whether the device can reach the internet. [isOnline] emits the current answer at once, then each
 * change; collecting it again asks the device again. Android watches the default network; the CLI is online until a
 * test drops the connection.
 */
interface Connectivity {
  val isOnline: Flow<Boolean>
}
