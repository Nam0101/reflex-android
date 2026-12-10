package androidshowcase.reflex.feature.onboarding.ui

import androidshowcase.reflex.designsystem.ScreenViews
import androidshowcase.reflex.designsystem.screenViews
import androidshowcase.reflex.feature.onboarding.LanguageViewModel
import androidshowcase.reflex.feature.onboarding.OnboardingViewModel

/** The views of the onboarding screens, for the app host to add to its own. */
fun onboardingViews(): ScreenViews = screenViews {
  view<LanguageViewModel> { LanguageScreen(it) }
  view<OnboardingViewModel> { OnboardingScreen(it) }
}
