package com.mallocgfw.app.core.api

import android.content.Context
import java.io.File

/**
 * Where the app gets its [CoreApi].
 *
 * A single slot rather than a builder: there is exactly one core in a process
 * (libXray is a global singleton, and a second tunnel would fight the first),
 * so the choice is made once, at startup, and never changes. Installing a Go
 * implementation later means calling [install] with it instead — no caller
 * changes.
 */
object CoreApiProvider {

    @Volatile
    private var installed: CoreApi? = null

    /** Installs [api] unless one is already installed; returns the live one. */
    fun install(api: CoreApi): CoreApi {
        synchronized(this) {
            installed?.let { return it }
            installed = api
            return api
        }
    }

    /**
     * Installs the bundled-Xray implementation if nothing is installed yet.
     * Idempotent, so both the Activity and the MCP entry point can call it.
     */
    fun installDefault(context: Context): CoreApi =
        install(XrayCoreApi(context))

    val current: CoreApi
        get() = checkNotNull(installed) { "CoreApiProvider.installDefault was not called" }

    val isInstalled: Boolean
        get() = installed != null
}

/**
 * The [CoreConfig] the Android side can honestly fill in today: the directories
 * [XrayCoreApi] actually uses. Kept next to the provider so callers don't
 * invent their own paths.
 */
fun androidCoreConfig(context: Context): CoreConfig {
    val root = File(context.filesDir, "xray-runtime")
    return CoreConfig(
        assetDir = File(context.filesDir, "xray-runtime").absolutePath,
        workDir = root.absolutePath,
    )
}
