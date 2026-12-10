package androidshowcase.reflex.cli

import androidshowcase.reflex.domain.platform.Analytics
import java.util.concurrent.CopyOnWriteArrayList

/** The analytics backend of a headless session: it keeps every event, in order, for tests to read. */
class RecordedAnalytics : Analytics {
  data class Event(val name: String, val params: Map<String, String>)

  val events: MutableList<Event> = CopyOnWriteArrayList()

  override fun log(event: String, params: Map<String, String>) {
    events += Event(event, params)
  }

  /** The events called [name], as their parameters. */
  fun named(name: String): List<Map<String, String>> = events.filter { it.name == name }.map { it.params }
}
