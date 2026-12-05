package com.mallocgfw.app.model

/**
 * A deterministic configuration failure: the node (or its pre-proxy chain)
 * can never run as configured, so retrying or auto-reconnecting is pointless.
 * Thrown by the config factory at the points where a node incompatibility or
 * chain problem previously surfaced as a plain [IllegalStateException], so
 * failure classification can tell "fix the node" apart from network errors.
 */
class NodeIncompatibleException(message: String) : IllegalStateException(message)
