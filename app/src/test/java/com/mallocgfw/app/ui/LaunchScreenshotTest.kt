package com.mallocgfw.app.ui

import app.cash.paparazzi.Paparazzi
import org.junit.Rule
import org.junit.Test

/**
 * Phase 2: Launch + Onboarding screenshots, light + dark.
 *
 * These two screens had no Paparazzi coverage at all (the layout audit
 * scored Launch/Onboarding 6/10 with no rendered evidence to check
 * against), so spacing work there was blind. Both are static first
 * frames — LaunchScreen is a fixed brand mark (its 1200ms hold is the
 * caller's delay, not an animation in the composable) and the
 * onboarding pager opens on page 0 — so both are deterministic.
 */
class LaunchScreenshotTest {

    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = ScreenshotFixtures.lightConfig)

    @Test
    fun launch_light() {
        paparazzi.snapshot("launch_light") {
            ScreenshotTheme(light = true) {
                LaunchScreen(onSkip = {})
            }
        }
    }

    @Test
    fun launch_dark() {
        paparazzi.unsafeUpdateConfig(deviceConfig = ScreenshotFixtures.darkConfig)
        paparazzi.snapshot("launch_dark") {
            ScreenshotTheme(light = false) {
                LaunchScreen(onSkip = {})
            }
        }
    }

    @Test
    fun onboarding_light() {
        paparazzi.snapshot("onboarding_light") {
            ScreenshotTheme(light = true) {
                OnboardingScreen(onNext = {}, onSkip = {})
            }
        }
    }

    @Test
    fun onboarding_dark() {
        paparazzi.unsafeUpdateConfig(deviceConfig = ScreenshotFixtures.darkConfig)
        paparazzi.snapshot("onboarding_dark") {
            ScreenshotTheme(light = false) {
                OnboardingScreen(onNext = {}, onSkip = {})
            }
        }
    }
}
