package com.mallocgfw.app.model

/**
 * A deterministic configuration problem with this node (or its chain):
 * the generated config can never run as-is, so retrying the same node is
 * pointless — the failure must be recorded against the node, shown to the
 * user, and never fed into an automatic retry / failover loop.
 *
 * NOTE (sub-task B placeholder): sub-task A owns this type and raises it
 * from the config-generation layer. It is defined here, with exactly the
 * agreed name / package / supertype, so the failure classification in
 * `xray/CoreFailure.kt` can compile against the contract before A's code
 * lands; the integration pass deduplicates it if A ships its own copy.
 */
class NodeIncompatibleException(message: String) : IllegalStateException(message)
