package edu.bnbu.floorsense.app.core

data class ApReading(
    val bssid: String,
    val rssi: Double,
    val ageMs: Long? = null,
    val freqMhz: Int? = null,
)

data class WifiScan(
    val scanId: Int,
    val tMs: Long,
    val fresh: Boolean,
    val resultsUpdated: Boolean,
    val aps: List<ApReading>,
    val elapsedMs: Long = tMs,
) {
    val usable: Boolean get() = fresh && resultsUpdated
}
