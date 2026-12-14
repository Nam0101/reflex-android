package androidshowcase.reflex.designsystem

import androidx.compose.ui.tooling.preview.Preview

/**
 * A whole screen on the baseline phone (1080x2400 px at 420 dpi): the device the screenshot tests render on and a
 * ported screen's baseline screenshots are taken on. Smaller pieces keep a plain `@Preview`.
 */
@Preview(device = "spec:width=1080px,height=2400px,dpi=420", showBackground = true)
annotation class ScreenPreview
