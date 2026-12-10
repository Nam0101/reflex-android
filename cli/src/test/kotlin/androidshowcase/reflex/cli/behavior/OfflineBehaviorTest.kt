package androidshowcase.reflex.cli.behavior

import org.junit.jupiter.api.Test

class OfflineBehaviorTest : BehaviorTest() {
  @Test
  fun `offline covers the screen until the device is back online, and try again checks the network`() {
    onboard()
    session.connectivity.isOnline.value = false
    app.precondition("Offline", """{"isOffline":true}""")
    app.refused("selectTab", """{"tab":"Favorites"}""")
    app.act("retry", state = """{"failedRetries":1,"isRetrying":false}""")
    session.connectivity.isOnline.value = true
    app.precondition("Pokedex", """{"isLoading":false}""")
    app.act("selectTab", """{"tab":"Favorites"}""", expect = "Favorites")
  }
}
