package com.mallocgfw.app.model

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * One measured latency test of a node: [latencyMs] is null when the test
 * failed (timeout / unreachable). Kept per node, newest last.
 */
data class NodeQualitySample(
    val atMs: Long,
    val latencyMs: Int?,
)

/**
 * What automatic selection has learned about one node: its recent latency
 * tests, successes and failures alike, newest last.
 *
 * Only signals the app already measures go in here (latency tests, via
 * [com.mallocgfw.app.core.StateOps.setNodeLatencies], the single funnel
 * every test path writes through). There is no per-node record of real
 * connection success/failure in the app, so none is invented: a node that
 * fails its latency checks is penalised, but a connection that drops after
 * connecting is not — yet — part of the score.
 *
 * # Scoring formula (the one and only; a beginner never sees it, only the
 * better pick it produces)
 *
 * For each sample, with age `a` in hours since it was measured:
 *
 *     weight = 0.5 ^ (a / 24)          // half-life 24 h: yesterday counts half
 *     value  = 1000 / (latencyMs + 50) // same latency scale as AutoSelectEngine.score
 *              0                       // when the test failed
 *
 *     score = Σ(weight × value) / Σ(weight)      // over samples ≤ 7 days old
 *
 * A failure therefore drags the score down in proportion to its (decayed)
 * weight: a node that keeps failing scores below a slower-but-stable node.
 * Samples older than 7 days are dropped, so stale results fade to nothing
 * instead of haunting a node forever. A sample dated in the future —
 * restored from a device whose clock ran ahead, or left behind by a clock
 * moved backwards — is not evidence yet: [score] ignores it, and [record]
 * and read-in drop it, instead of letting it sit at full weight until the
 * clock catches up (B-F4). No successful sample in the window
 * means no score ([score] returns null) and the node ranks as untested.
 *
 * The effective latency is the inverse of the score, so the existing
 * switch thresholds (milliseconds) keep working unchanged:
 * `effectiveLatencyMs = 1000 / score − 50`.
 */
data class NodeQualityHistory(
    val samples: List<NodeQualitySample> = emptyList(),
) {
    /** How many samples a node keeps at most (storage stays small). */
    fun record(latencyMs: Int?, atMs: Long): NodeQualityHistory {
        // Future-dated samples (it.atMs > atMs) are dropped, not kept: with
        // the age-only filter their negative age passed forever, so one
        // restored future sample outlived every real sample by 7 days (B-F4).
        val kept = (samples + NodeQualitySample(atMs, latencyMs))
            .filter { it.atMs <= atMs && atMs - it.atMs <= MAX_AGE_MS }
            .takeLast(MAX_SAMPLES)
        return copy(samples = kept)
    }

    /** The learned score at [nowMs], or null when nothing usable is known. */
    fun score(nowMs: Long): Double? {
        var totalWeight = 0.0
        var weighted = 0.0
        var anySuccess = false
        for (sample in samples) {
            // A future-dated sample is not evidence yet (B-F4): the old
            // coerceAtLeast(0) gave it age 0 and full weight 1.0, letting
            // it dominate the score until the clock caught up with it.
            if (sample.atMs > nowMs) continue
            val ageMs = nowMs - sample.atMs
            if (ageMs > MAX_AGE_MS) continue
            val weight = 0.5.pow(ageMs.toDouble() / HALF_LIFE_MS)
            totalWeight += weight
            val latency = sample.latencyMs
            if (latency != null) {
                anySuccess = true
                weighted += weight * (1_000.0 / (latency.coerceAtLeast(1) + 50.0))
            }
        }
        if (!anySuccess || totalWeight <= 0.0) return null
        return weighted / totalWeight
    }

    fun toJson(): JSONArray = JSONArray().apply {
        samples.forEach { sample ->
            put(JSONObject().apply {
                put("at", sample.atMs)
                sample.latencyMs?.let { put("ms", it) }
            })
        }
    }

    companion object {
        const val MAX_SAMPLES = 12
        const val HALF_LIFE_HOURS = 24L
        const val MAX_AGE_DAYS = 7L
        const val HALF_LIFE_MS = HALF_LIFE_HOURS * 3_600_000L
        const val MAX_AGE_MS = MAX_AGE_DAYS * 24 * 3_600_000L

        /** Inverse of the score's latency scale: the ms a score stands for. */
        fun effectiveLatencyMs(score: Double): Int =
            ((1_000.0 / score) - 50.0).roundToInt().coerceAtLeast(0)

        /**
         * Missing or malformed history reads as "nothing learned yet".
         * Future-dated samples are kept as stored — saving and loading
         * round-trips losslessly — but they are inert: [score] ignores
         * them and [record] drops them (B-F4).
         */
        fun fromJson(json: JSONArray?): NodeQualityHistory {
            if (json == null) return NodeQualityHistory()
            val samples = runCatching {
                List(json.length()) { index ->
                    val item = json.getJSONObject(index)
                    NodeQualitySample(
                        atMs = item.optLong("at", 0L),
                        latencyMs = if (item.has("ms")) item.optInt("ms").takeIf { it > 0 } else null,
                    )
                }.filter { it.atMs > 0L }
            }.getOrDefault(emptyList())
            return NodeQualityHistory(samples.takeLast(MAX_SAMPLES))
        }
    }
}
