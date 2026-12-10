package androidshowcase.reflex.introspection

import androidshowcase.reflex.navigation.Overlay
import androidshowcase.reflex.navigation.OverlayPresence
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class OverlaysNodeTest {
  private class FakeOverlay(override var presence: OverlayPresence = OverlayPresence.Hidden) : Overlay

  private fun node(name: String, vararg actions: String) = object : IntrospectionNode {
    override val name = name
    override val state: JsonElement = JsonObject(emptyMap())
    override val actions = actions.map { action(it, it) {} }
  }

  private val banner = FakeOverlay()
  private val popup = FakeOverlay()
  private val topBanner = FakeOverlay()
  private val session = IntrospectionSession {
    OverlaysNode(
      content = node("Home", "open"),
      overlays = listOf(
        banner to node("Banner", "dismissBanner"),
        popup to node("Popup", "retry"),
        topBanner to node("TopBanner", "dismissTop"),
      ),
    )
  }

  private fun ls(): Pair<String, List<String>> {
    val ls = Json.parseToJsonElement(session.handle("""{"cmd":"ls"}""")).jsonObject
    return ls["name"]!!.jsonPrimitive.content to ls["actions"]!!.jsonArray.map {
      it.jsonObject["name"]!!.jsonPrimitive.content
    }
  }

  @Test
  fun `hidden overlays leave the screens as they are`() {
    assertEquals("Home" to listOf("open"), ls())
  }

  @Test
  fun `a banner's actions are offered on the focused screen`() {
    banner.presence = OverlayPresence.Banner
    assertEquals("Home" to listOf("open", "dismissBanner"), ls())
  }

  @Test
  fun `a modal overlay takes the focus and covers the banners under it, not those over it`() {
    banner.presence = OverlayPresence.Banner
    popup.presence = OverlayPresence.Modal
    topBanner.presence = OverlayPresence.Banner
    assertEquals("Popup" to listOf("retry", "dismissTop"), ls())
  }
}
