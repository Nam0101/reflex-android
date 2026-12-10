package androidshowcase.reflex.introspection

import androidshowcase.reflex.navigation.Overlay
import androidshowcase.reflex.navigation.OverlayPresence
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * [content] (the root navigator) with the app's [overlays] over it, bottom to top, each with its node. The topmost
 * modal overlay takes the focus; the banners above it lend their actions to whatever is focused, as their buttons sit
 * over that screen. A banner under a modal overlay is covered: it lends nothing.
 */
class OverlaysNode(
  private val content: IntrospectionNode,
  private val overlays: List<Pair<Overlay, IntrospectionNode>>,
) : IntrospectionNode {
  override val name = "Overlays"

  override val state: JsonElement
    get() = buildJsonObject { overlays.forEach { (overlay, node) -> put(node.name, overlay.presence.name) } }

  override val actions = emptyList<IntrospectionAction>()

  override val lentActions: List<IntrospectionAction>
    get() = overlays
      .drop(overlays.indexOfLast { it.first.presence == OverlayPresence.Modal } + 1)
      .filter { it.first.presence == OverlayPresence.Banner }
      .flatMap { it.second.actions }

  override val child: IntrospectionNode
    get() = overlays.lastOrNull { it.first.presence == OverlayPresence.Modal }?.second ?: content
}
