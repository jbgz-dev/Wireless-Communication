package edu.bnbu.floorsense.app.core

class Prediction(
    val floorClasses: List<Int>,
    val floorProba: DoubleArray,
    val zoneClasses: List<String>,
    val zoneProba: DoubleArray,
) {
    val floor: Int get() = floorClasses[argmax(floorProba)]
    val floorScore: Double get() = floorProba.max()
    val zone: String get() = zoneClasses[argmax(zoneProba)]
    val zoneScore: Double get() = zoneProba.max()

    companion object {
        fun argmax(p: DoubleArray): Int {
            var best = 0
            for (i in 1 until p.size) if (p[i] > p[best]) best = i
            return best
        }
    }
}

data class RealtimePolicy(val minKnownAps: Int, val minFloorVote: Double)

interface FloorModel {
    val name: String
    val config: FeatureConfig
    val policy: RealtimePolicy? get() = null
    fun predict(x: DoubleArray): Prediction
}
