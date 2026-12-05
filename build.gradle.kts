plugins {
    id("com.android.application") version "9.5.1" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.4.21" apply false
    // P4/W3 Paparazzi screenshot tests: 2.0.0-alpha05.1 is the newest on
    // Maven Central (2026-12-04) and the only line supporting AGP 9
    // (stable 1.3.5 caps at AGP 8.4.2 / Gradle 8.10.2). App modules are
    // supported since 1.3.1 (cashapp/paparazzi#105 was fixed, not wontfix).
    id("app.cash.paparazzi") version "2.0.0-alpha05.1" apply false
}
