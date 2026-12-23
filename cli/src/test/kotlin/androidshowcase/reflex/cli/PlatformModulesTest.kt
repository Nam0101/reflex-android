package androidshowcase.reflex.cli

import androidshowcase.reflex.domain.platform.Analytics
import androidshowcase.reflex.navigation.Route
import androidshowcase.reflex.navigation.ScreenModel
import androidshowcase.reflex.navigation.screen
import kotlinx.serialization.Serializable
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.koin.core.error.DefinitionOverrideException
import org.koin.dsl.module

/** What a host adds with `Platform.modules` is part of the app, and hears the app leave the foreground and return. */
class PlatformModulesTest {
  @Serializable
  private data object ProbeRoute : Route

  @Test
  fun `a screen from the host's modules opens, and is shown while the app is in the foreground`() {
    val events = mutableListOf<String>()
    val probe = object : ScreenModel {
      override fun shown() {
        events += "shown"
      }

      override fun hidden() {
        events += "hidden"
      }
    }
    HeadlessSession(modules = listOf(module { screen<ProbeRoute> { probe } })).use { session ->
      session.onMain { navigator.replaceAll(ProbeRoute) }
      session.onMain { setForeground(false) }
      session.onMain { setForeground(true) }
    }
    assertEquals(listOf("shown", "hidden", "shown"), events)
  }

  @Test
  fun `a host module that binds what the app already binds fails at startup`() {
    val twice = module { single { Analytics { _, _ -> } } }
    assertThrows<DefinitionOverrideException> { HeadlessSession(modules = listOf(twice)) }
  }
}
