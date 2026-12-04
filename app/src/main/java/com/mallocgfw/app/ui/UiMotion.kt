package com.mallocgfw.app.ui

import android.provider.Settings
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext

/**
 * Animation tokens (P1, P0 H3/H4). Single source for durations, easings and
 * springs. Durations and curves follow the UI motion guidelines §04
 * (AGENTS.md; full text in ~/workspace/nodes-fix-work/ui-motion-guidelines.md):
 * press 100–160ms, icon 150–250ms, menu 150–250ms, card 200–350ms,
 * sheet 200–500ms, page 300–600ms; enter ease-out, exit ease-in (or fast
 * accelerate-out), spring for drag/gesture. Existing ad-hoc values these
 * replace: tween(90–1100ms) scattered across LaunchScreens / MainScreens /
 * ServerGroupComponents / RuleAnalysisUi, and 6+ hand-tuned spring configs
 * in LiquidGlassTabBar. P2 migrates call sites to these tokens.
 *
 * Performance rules (animation-performance skill): animate transform/opacity
 * only — never width/height/margin/padding/top/left, never `transition: all`
 * (Compose equivalent: animating layout values per frame), and never
 * scale(0) — enter from scale(0.9–0.97) + opacity 0.
 *
 * Choreography rules (choreograph skill): one entrance per container (the
 * panel moves, its content is already there); no stagger on high-frequency
 * or keyboard-triggered UI; list stagger 20–40ms, card stagger 50–100ms,
 * whole-group stagger budget under ~300ms; exits are simultaneous, shorter
 * and simpler than entries; every sequence must survive interruption
 * (retarget from the current value — use transitions/springs, not keyframes
 * restarted from zero).
 *
 * Frequency gate (animate skill): >100x/day = no animation; tens/day =
 * near-imperceptible or nothing; occasional = standard animation; rare /
 * first-time = the delight budget lives here. If a motion has no named
 * purpose (Feedback / Spatial Consistency / State Indication / Preventing
 * Jarring Change / Explanation / Delight), delete it.
 */

/** Durations in milliseconds. */
internal object MotionDuration {
    /** Button press feedback: 100–160ms. */
    const val Press = 130
    /** Icon switch: 150–250ms. */
    const val Icon = 200
    /** Tooltip / small popover: 125–200ms. */
    const val Tooltip = 160
    /** Dropdown / menu: 150–250ms. */
    const val Menu = 200
    /** Ordinary card enter/exit: 200–350ms. */
    const val Card = 275
    /** Drawer / bottom sheet / modal: 200–500ms. */
    const val Sheet = 350
    /** Page transition: 300–600ms. */
    const val Page = 450
    /** First-run / onboarding: 600–1000ms. */
    const val Onboarding = 800
    /** Stagger step between list items: 20–40ms. */
    const val StaggerList = 30
    /** Stagger step between cards: 50–100ms. */
    const val StaggerCard = 60
    /** Exits run shorter than entries: exit = ~60% of the matching enter. */
    const val ExitRatioNumerator = 3
    const val ExitRatioDenominator = 5
}

/** Easings. Enter ease-out, exit ease-in, on-screen movement ease-in-out. */
internal object MotionEasing {
    /** Strong ease-out for entrances (default). */
    val Enter: Easing = CubicBezierEasing(0.23f, 1f, 0.32f, 1f)
    /** Ease-in for exits (fast accelerate-out). Never use on an entrance. */
    val Exit: Easing = CubicBezierEasing(0.42f, 0f, 1f, 1f)
    /** Strong ease-in-out for on-screen movement / morphing. */
    val InOut: Easing = CubicBezierEasing(0.77f, 0f, 0.175f, 1f)
    /** iOS-like drawer curve. */
    val Drawer: Easing = CubicBezierEasing(0.32f, 0.72f, 0f, 1f)
    /** Constant motion (marquee, progress). */
    val Linear: Easing = LinearEasing
}

/** Springs for drag / gesture / interruptible motion. */
internal object MotionSpring {
    /** Default: soft, settles without visible bounce. */
    val Default: SpringSpec<Float> = spring(
        dampingRatio = 0.8f,
        stiffness = Spring.StiffnessMediumLow,
    )
    /** Stiffer, snappier — tab indicator, toggle thumb. */
    val Stiff: SpringSpec<Float> = spring(
        dampingRatio = 0.9f,
        stiffness = Spring.StiffnessMedium,
    )
    /** Looser, more alive — drag-to-dismiss, playful feedback only. */
    val Bouncy: SpringSpec<Float> = spring(
        dampingRatio = 0.7f,
        stiffness = Spring.StiffnessLow,
    )
}

/**
 * True when the user has reduced motion on: the system animator-duration
 * scale ([Settings.Global.ANIMATOR_DURATION_SCALE]) is 0 (Animator duration
 * scale "Off" in Developer options, or the accessibility reduced-motion
 * setting that drives it to 0). Read fresh on every composition; a change
 * made while the app is running is picked up on the next recomposition.
 */
@Composable
fun isReducedMotion(): Boolean {
    val context = LocalContext.current
    val scale = Settings.Global.getFloat(
        context.contentResolver,
        Settings.Global.ANIMATOR_DURATION_SCALE,
        1f,
    )
    return scale == 0f
}

/**
 * True when looping / infinite animations may run — the inverse of
 * [isReducedMotion]. Gate every `infiniteRepeatable` / `rememberInfiniteTransition`
 * on this. Under reduced motion, infinite motion must stop and the element
 * must show its resting state (opacity fades and instant state changes may
 * stay; slides, pulses, shimmer and ripples must not run).
 *
 * P2 MUST gate these 4 sites (P0 H4) — P1 does not rewire them:
 * - LaunchScreens.kt:374-377 (1600ms pulse)
 * - LaunchScreens.kt:514-517 (1400ms flow)
 * - MainScreens.kt:308-311 (2800ms connection ripple)
 * - RuleAnalysisUi.kt:175-178 (2200ms shimmer)
 * Pattern at each site: `val infinite = infiniteAnimationsEnabled()` and
 * only start the infinite transition when it is true; otherwise render the
 * static resting frame.
 */
@Composable
fun infiniteAnimationsEnabled(): Boolean = !isReducedMotion()

/**
 * Tween spec for animate*AsState / AnimatedVisibility etc. that honours
 * reduced motion: returns a zero-duration tween when [isReducedMotion] is
 * true, so the state change applies instantly with no movement; otherwise
 * a [tween] of [baseDurationMillis] with [easing].
 *
 * Generic over the animated type so it works for Float, Dp and Color:
 * `animateFloatAsState(target, animationSpec = motionSpec(MotionDuration.Card))`,
 * `animateDpAsState(target, animationSpec = motionSpec(MotionDuration.Icon))`.
 * For exit specs pass [MotionEasing.Exit] and ~60% of the enter duration.
 */
@Composable
fun <T> motionSpec(
    baseDurationMillis: Int,
    easing: Easing = MotionEasing.Enter,
): FiniteAnimationSpec<T> {
    return if (isReducedMotion()) {
        tween(durationMillis = 0)
    } else {
        tween(durationMillis = baseDurationMillis, easing = easing)
    }
}

/**
 * Spring spec that honours reduced motion: returns [snap] (instant, no
 * movement) when [isReducedMotion] is true, otherwise a spring with the
 * given damping/stiffness. Use for drag, gesture-driven and interruptible
 * motion — springs carry velocity through interruption instead of
 * restarting from zero.
 */
@Composable
fun <T> motionSpring(
    dampingRatio: Float = 0.8f,
    stiffness: Float = Spring.StiffnessMediumLow,
): FiniteAnimationSpec<T> {
    return if (isReducedMotion()) {
        snap()
    } else {
        spring(dampingRatio = dampingRatio, stiffness = stiffness)
    }
}
