package edu.bnbu.floorsense.app.core

class FloorTracker(
    private val model: FloorModel,
    private val minKnownAps: Int = 5,
    private val window: Int = 5,
    private val staleAfterMs: Long = 15_000,
    private val minFloorVote: Double = 0.0,
) {
    enum class Status { WAITING, OK, LOW_SIGNAL, LOW_VOTE, STALE, MOVING }

    enum class Outcome { CACHED, LOW_SIGNAL, LOW_VOTE, DUPLICATE, USED, MOVING }

    data class State(
        val status: Status = Status.WAITING,
        val floor: Int? = null,
        val floorScore: Double = 0.0,
        val zone: String? = null,
        val zoneScore: Double = 0.0,
        val knownAps: Int = 0,
        val observedAps: Int = 0,
        val lastFreshMs: Long? = null,
        val windowSize: Int = 0,
    )

    data class Update(val state: State, val outcome: Outcome, val raw: Prediction?)

    var state = State()
        private set

    private val history = ArrayDeque<Prediction>()
    private var lastFp: Map<String, Double>? = null
    private var moving = false

    fun onScan(scan: WifiScan): Update {
        if (!scan.usable) return Update(state, Outcome.CACHED, null)
        val fp = model.config.fingerprint(scan.aps)
        val known = model.config.knownCount(fp)
        val base = state.copy(knownAps = known, observedAps = fp.size, lastFreshMs = scan.tMs)
        if (known < minKnownAps) {
            val held = if (minFloorVote > 0) base.copy(zone = null, zoneScore = 0.0) else base
            state = held.copy(status = if (moving) Status.MOVING else Status.LOW_SIGNAL)
            return Update(state, Outcome.LOW_SIGNAL, null)
        }
        val raw = model.predict(model.config.encode(fp))
        if (moving) {
            state = base.copy(status = Status.MOVING)
            return Update(state, Outcome.MOVING, raw)
        }
        if (raw.floorScore < minFloorVote) {
            state = base.copy(status = Status.LOW_VOTE, zone = null, zoneScore = 0.0)
            return Update(state, Outcome.LOW_VOTE, raw)
        }
        val duplicate = fp == lastFp
        lastFp = fp
        if (!duplicate) {
            history.addLast(raw)
            while (history.size > window) history.removeFirst()
        }
        state = withAverage(base.copy(status = Status.OK))
        return Update(state, if (duplicate) Outcome.DUPLICATE else Outcome.USED, raw)
    }

    fun tick(nowMs: Long): State {
        val last = state.lastFreshMs
        if (!moving && last != null && nowMs - last > staleAfterMs && state.status != Status.STALE) {
            state = state.copy(status = Status.STALE)
        }
        return state
    }

    internal fun seed(floor: Int) {
        state = state.copy(status = Status.OK, floor = floor)
    }

    fun onTransitionStart() {
        moving = true
        state = state.copy(status = Status.MOVING)
    }

    fun onTransitionEnd() {
        moving = false
        history.clear()
        lastFp = null
        state = state.copy(status = Status.WAITING, windowSize = 0)
    }

    companion object {
        fun forPolicy(model: FloorModel, fallbackMinKnownAps: Int = 10): FloorTracker {
            val p = model.policy ?: return FloorTracker(model, minKnownAps = fallbackMinKnownAps)
            return FloorTracker(model, minKnownAps = p.minKnownAps, window = 1, minFloorVote = p.minFloorVote)
        }
    }

    private fun withAverage(s: State): State {
        if (history.isEmpty()) return s
        val first = history.first()
        val floorAvg = average { it.floorProba }
        val zoneAvg = average { it.zoneProba }
        val fi = Prediction.argmax(floorAvg)
        val zi = Prediction.argmax(zoneAvg)
        return s.copy(
            floor = first.floorClasses[fi], floorScore = floorAvg[fi],
            zone = first.zoneClasses[zi], zoneScore = zoneAvg[zi],
            windowSize = history.size,
        )
    }

    private fun average(pick: (Prediction) -> DoubleArray): DoubleArray {
        val out = DoubleArray(pick(history.first()).size)
        for (p in history) pick(p).forEachIndexed { i, v -> out[i] += v / history.size }
        return out
    }
}
