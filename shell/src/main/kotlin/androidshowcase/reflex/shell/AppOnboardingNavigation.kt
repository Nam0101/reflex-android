package androidshowcase.reflex.shell

import androidshowcase.reflex.feature.onboarding.OnboardingNavigation
import androidshowcase.reflex.feature.onboarding.OnboardingRoute

/** Where the app goes when onboarding hands control back. */
internal class AppOnboardingNavigation(private val app: AppNavigation) : OnboardingNavigation {
  override fun languageChosen() = app.root.push(OnboardingRoute)

  override fun onboardingFinished() = app.goHome()
}
