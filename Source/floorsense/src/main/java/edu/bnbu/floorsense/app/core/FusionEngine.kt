package edu.bnbu.floorsense.app.core

class FusionEngine(model: FloorModel, startFloor: Int? = null, useGyro: Boolean = true) {
    val tracker = FloorTracker.forPolicy(model, MIN_KNOWN_APS)
    val detector = MotionDetector(useGyro)
    val fusion = FloorFusion(model.floorClasses(), startFloor)

    var lastTransition: MotionDetector.Transition? = null
        private set

    val state: FloorTracker.State get() = fused(tracker.state)

    fun onScan(scan: WifiScan): FloorTracker.Update {
        val u = tracker.onScan(scan)
        if (u.outcome == FloorTracker.Outcome.USED) {
            val r = u.raw!!
            fusion.onWifi(scan.elapsedMs.toDouble(), r.floorClasses, r.floorProba)
        }
        return u.copy(state = fused(u.state))
    }

    fun tick(nowWallMs: Long): FloorTracker.State = fused(tracker.tick(nowWallMs))

    fun onAccelerometer(tMs: Double, x: Double, y: Double, z: Double) = handle(detector.onAccelerometer(tMs, x, y, z))

    fun onGravity(tMs: Double, x: Double, y: Double, z: Double) = handle(detector.onGravity(tMs, x, y, z))

    fun onGyroscope(tMs: Double, x: Double, y: Double, z: Double) = handle(detector.onGyroscope(tMs, x, y, z))

    private fun handle(events: List<MotionDetector.Transition>): List<MotionDetector.Transition> {
        for (e in events) {
            fusion.onTransition(e)
            tracker.onTransitionEnd()
            lastTransition = e
        }
        return events
    }

    private fun fused(s: FloorTracker.State) = s.copy(floor = fusion.shownFloor, floorScore = fusion.confidence)

    companion object {
        const val MIN_KNOWN_APS = 10

        private fun FloorModel.floorClasses(): List<Int> =
            predict(DoubleArray(config.bssids.size) { config.missingRssi }).floorClasses
    }
}
