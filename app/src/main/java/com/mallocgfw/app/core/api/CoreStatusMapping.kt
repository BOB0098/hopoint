package com.mallocgfw.app.core.api

import com.mallocgfw.app.model.ConnectionStatus
import com.mallocgfw.app.xray.XrayCoreStatus

/**
 * The rule that turns the app's two existing state sources into one [CorePhase].
 *
 * Kept pure and separate so the rule can be tested without a Context, and so a
 * Go implementation can reproduce it exactly: the spec states this table and
 * both sides must agree, or the UI's "connected" dot would mean two things.
 *
 * The tunnel wins. A core that says Running while the service is down is the
 * standalone probe instance ([standalone]), not a connection; a core that says
 * Failed while the service is still Connecting is a retry in progress.
 */
internal object CoreStatusMapping {

    data class Mapped(val phase: CorePhase, val standalone: Boolean)

    fun of(tunnel: ConnectionStatus, core: XrayCoreStatus): Mapped = when (tunnel) {
        ConnectionStatus.Connecting -> Mapped(CorePhase.Connecting, false)
        ConnectionStatus.Connected -> Mapped(CorePhase.Connected, false)
        ConnectionStatus.Disconnecting -> Mapped(CorePhase.Disconnecting, false)
        ConnectionStatus.Disconnected -> when (core) {
            XrayCoreStatus.Running -> Mapped(CorePhase.Connected, true)
            XrayCoreStatus.Failed -> Mapped(CorePhase.Failed, false)
            XrayCoreStatus.Preparing, XrayCoreStatus.Starting -> Mapped(CorePhase.Preparing, false)
            XrayCoreStatus.Idle, XrayCoreStatus.Ready -> Mapped(CorePhase.Idle, false)
        }
    }
}

/** Parses the app log's `2026-12-03 18:40:01 [Tag] message` lines. */
internal object CoreLogParser {

    private val line = Regex("""^(\d{4}-\d{2}-\d{2} \d{2}:\d{2}:\d{2}) \[([^\]]+)] (.*)$""")

    fun parse(raw: String): CoreLogEntry {
        val match = line.find(raw) ?: return CoreLogEntry(timestamp = "", tag = "", message = raw)
        return CoreLogEntry(
            timestamp = match.groupValues[1],
            tag = match.groupValues[2],
            message = match.groupValues[3],
        )
    }
}
