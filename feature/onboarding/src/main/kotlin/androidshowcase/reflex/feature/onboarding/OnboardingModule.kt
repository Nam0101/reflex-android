package androidshowcase.reflex.feature.onboarding

import androidshowcase.reflex.navigation.opens
import org.koin.core.module.Module
import org.koin.dsl.module
import org.koin.plugin.module.dsl.factory

/** The onboarding screens. The shell loads this module and implements [OnboardingNavigation]. */
fun onboardingModule(): Module = module {
  factory<LanguageViewModel>().opens<LanguageRoute>()
  factory<OnboardingViewModel>().opens<OnboardingRoute>()
}
