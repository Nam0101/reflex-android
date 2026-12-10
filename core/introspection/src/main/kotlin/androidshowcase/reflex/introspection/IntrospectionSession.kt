package androidshowcase.reflex.introspection

import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeSource
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

/**
 * The protocol every driver speaks: one JSON request per line, one JSON response per line.
 *
 * - `{"cmd":"ls"}` → `{"ok":true,"name":…,"state":{…},"actions":[{"name":…,"title":…,"input":{schema}}]}`
 * - `{"cmd":"do","action":"selectTab","input":{"tab":"Favorites"}}` → `{"ok":true}`, with `"ignored":true` when
 *   the app accepted the action and did nothing (wrong moment: already loading, nothing selected yet).
 * - `{"cmd":"wait"}` blocks until the app is idle (see [await]), `{"cmd":"wait","screen":"Pokedex","state":{…}}`
 *   until that screen is focused and its state contains `state` (see [containsSubset]), and with `"idle":true` as
 *   well until both hold at once. All answer like `ls`, or with `"ok":false`, what was observed after `timeoutMs`
 *   (default 3000) and the effects still `busy`.
 *
 * `ls` describes the focused (deepest) node; its actions include those lent by its ancestors, the
 * nearest container first. An unavailable action is refused with the list of available ones.
 *
 * [idleFor] says how long the app has had no effect in flight (null while one runs) and [busy] names those in flight;
 * without them `wait` never waits for effects.
 * [onUi] runs an action on the thread the views send theirs from, and returns its result: a driver calls [handle]
 * from its own thread (a socket, a test), and an action run there would run `update` and start its effects off the
 * UI thread, racing with the navigation and the views.
 */
class IntrospectionSession(
  private val idleFor: () -> Duration? = { Duration.INFINITE },
  private val busy: () -> List<String> = { emptyList() },
  private val onUi: (() -> Boolean) -> Boolean = { it() },
  private val root: () -> IntrospectionNode,
) {
  fun ls(): JsonObject {
    val (focused, available) = focus()
    return buildJsonObject {
      put("ok", true)
      put("name", focused.name)
      put("state", focused.state)
      putJsonArray("actions") {
        available.forEach { action ->
          addJsonObject {
            put("name", action.name)
            put("title", action.title)
            action.inputSchema?.let { put("input", it) }
          }
        }
      }
    }
  }

  fun perform(actionName: String, input: JsonElement?): JsonObject {
    val (_, available) = focus()
    val action = available.firstOrNull { it.name == actionName }
      ?: return failure("Action '$actionName' is not available here", available)
    return try {
      val handled = onUi { action(input) }
      buildJsonObject {
        put("ok", true)
        if (!handled) put("ignored", true)
      }
    } catch (e: IntrospectionException) {
      failure(e.message.orEmpty(), available)
    }
  }

  /**
   * Without a [screen], waits until the app is idle: no effect in flight, and none for [QUIET], the time a stream
   * takes to deliver the value that follows a task's write. With a [screen], waits for it to be focused with a state
   * containing [state]; with [idle] as well, for both at once, so the state matched is the one the app settles on and
   * not one it passes through. One idle stretch covers both, so a driver pays [QUIET] at most once per step, and not
   * at all after an action that started no effect.
   */
  fun await(
    screen: String?,
    state: JsonElement?,
    timeout: Duration = DEFAULT_TIMEOUT,
    idle: Boolean = screen == null,
  ): JsonObject {
    val deadline = TimeSource.Monotonic.markNow() + timeout
    while (true) {
      val idleFor = if (idle) idleFor() else Duration.INFINITE
      if (idleFor != null && idleFor >= QUIET) {
        val observed = ls()
        val matches = observed["name"] == JsonPrimitive(screen) &&
          (state == null || observed.getValue("state").containsSubset(state))
        if (screen == null || matches) return observed
      }
      if (deadline.hasPassedNow()) return timedOut(screen, state, idle, timeout)
      // Idle but not for long enough: sleep until it would be, instead of asking again and again.
      val pause = if (idleFor != null && idleFor < QUIET) maxOf(QUIET - idleFor, POLL) else POLL
      Thread.sleep(pause.inWholeMilliseconds)
    }
  }

  private fun timedOut(screen: String?, state: JsonElement?, idle: Boolean, timeout: Duration): JsonObject {
    val expected = when {
      screen == null -> "the app to be idle"
      idle -> "screen $screen with state ⊇ ${state ?: "{}"} once the app is idle"
      else -> "screen $screen with state ⊇ ${state ?: "{}"}"
    }
    val observed = ls()
    return buildJsonObject {
      put("ok", false)
      put("error", "Timed out after $timeout waiting for $expected")
      put("name", observed.getValue("name"))
      put("state", observed.getValue("state"))
      put("actions", JsonArray(focus().second.map { JsonPrimitive(it.name) }))
      busy().takeIf { it.isNotEmpty() }?.let { put("busy", JsonArray(it.map(::JsonPrimitive))) }
    }
  }

  /** Handles one NDJSON request line and returns the response line. Never throws for bad input. */
  fun handle(line: String): String {
    val response = try {
      val request = Json.parseToJsonElement(line).jsonObject
      when (val cmd = request["cmd"]?.jsonPrimitive?.contentOrNull) {
        "ls" -> ls()

        "do" -> {
          val name = request["action"]?.jsonPrimitive?.contentOrNull
          if (name == null) failure("'do' needs an \"action\"", focus().second) else perform(name, request["input"])
        }

        "wait" -> {
          val screen = request["screen"]?.jsonPrimitive?.contentOrNull
          await(
            screen = screen,
            state = request["state"],
            timeout = request["timeoutMs"]?.jsonPrimitive?.longOrNull?.milliseconds ?: DEFAULT_TIMEOUT,
            idle = screen == null || request["idle"]?.jsonPrimitive?.booleanOrNull == true,
          )
        }

        else -> failure("Unknown cmd '$cmd'. Use \"ls\", \"do\" or \"wait\"", focus().second)
      }
    } catch (e: IllegalArgumentException) {
      failure("Malformed request: ${e.message?.lineSequence()?.first()}", focus().second)
    }
    return response.toString()
  }

  private fun focus(): Pair<IntrospectionNode, List<IntrospectionAction>> {
    var node = root()
    val lent = ArrayList<IntrospectionAction>()
    while (true) {
      val child = node.child ?: break
      lent.addAll(0, node.lentActions) // nearer containers go first
      node = child
    }
    return node to (node.actions + lent).distinctBy { it.name }
  }

  private fun failure(message: String, available: List<IntrospectionAction>) = buildJsonObject {
    put("ok", false)
    put("error", message)
    put("actions", JsonArray(available.map { JsonPrimitive(it.name) }))
  }

  private companion object {
    val DEFAULT_TIMEOUT = 3000.milliseconds
    val POLL = 5.milliseconds
    val QUIET = 50.milliseconds
  }
}

/** Builds a request line, for drivers written in Kotlin. */
fun introspectionRequest(cmd: String, action: String? = null, input: JsonElement? = null): String = buildJsonObject {
  put("cmd", cmd)
  action?.let { put("action", it) }
  input?.let { put("input", it) }
}.toString()

/**
 * Builds a `wait` request line: for [screen] with [state] (and, with [idle], the app idle at the same time), or for the
 * app to be idle when [screen] is null.
 */
fun introspectionWaitRequest(
  screen: String? = null,
  state: JsonElement? = null,
  timeout: Duration? = null,
  idle: Boolean = false,
): String = buildJsonObject {
  put("cmd", "wait")
  screen?.let { put("screen", it) }
  state?.let { put("state", it) }
  timeout?.let { put("timeoutMs", it.inWholeMilliseconds) }
  if (idle) put("idle", true)
}.toString()
