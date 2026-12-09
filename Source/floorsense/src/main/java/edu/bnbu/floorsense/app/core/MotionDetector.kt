package edu.bnbu.floorsense.app.core

import kotlin.math.sqrt

class MotionDetector(private val useGyro: Boolean = true) {
    enum class Kind { ELEVATOR, STAIRS }

    data class Transition(
        val kind: Kind,
        val delta: Int,
        val t0Ms: Double,
        val t1Ms: Double,
        val dispM: Double? = null,
        val std: Double? = null,
        val turnDeg: Double? = null,
    )

    private val acc = ArrayDeque<DoubleArray>()
    private val grav = ArrayDeque<DoubleArray>()
    private val gyro = ArrayDeque<DoubleArray>()
    private val yr = ArrayList<Double>()
    private var gridStart = Double.NaN
    private var nextK = 0L
    private val gt = ArrayList<Double>()
    private val av = ArrayList<Double>()
    private var lastRunMs = Double.NEGATIVE_INFINITY
    private var emittedUntilMs = Double.NEGATIVE_INFINITY
    private var trimmed = false

    val transitions = mutableListOf<Transition>()

    fun onAccelerometer(tMs: Double, x: Double, y: Double, z: Double): List<Transition> {
        acc.addLast(doubleArrayOf(tMs, x, y, z))
        return advance()
    }

    fun onGravity(tMs: Double, x: Double, y: Double, z: Double): List<Transition> {
        grav.addLast(doubleArrayOf(tMs, x, y, z))
        return advance()
    }

    fun onGyroscope(tMs: Double, x: Double, y: Double, z: Double): List<Transition> {
        if (!useGyro) return emptyList()
        gyro.addLast(doubleArrayOf(tMs, x, y, z))
        return advance()
    }

    private fun advance(): List<Transition> {
        if (acc.isEmpty() || grav.isEmpty() || (useGyro && gyro.isEmpty())) return emptyList()
        if (gridStart.isNaN()) gridStart = maxOf(acc.first()[0], grav.first()[0])
        val out = mutableListOf<Transition>()
        while (true) {
            val t = gridStart + nextK * STEP_MS
            if (acc.last()[0] < t || grav.last()[0] < t || (useGyro && gyro.last()[0] < t)) break
            val a = interp(acc, t)
            val g = interp(grav, t)
            val gn = sqrt(g[0] * g[0] + g[1] * g[1] + g[2] * g[2])
            gt.add(t)
            av.add((a[0] * g[0] + a[1] * g[1] + a[2] * g[2]) / gn - gn)
            if (useGyro) {
                val w = interp(gyro, t)
                yr.add(Math.toDegrees((w[0] * g[0] + w[1] * g[1] + w[2] * g[2]) / gn))
            }
            nextK++
            if (t - lastRunMs >= RUN_EVERY_MS) {
                lastRunMs = t
                trim()
                out += analyze()
            }
        }
        return out
    }

    private fun interp(q: ArrayDeque<DoubleArray>, t: Double): DoubleArray {
        while (q.size >= 2 && q[1][0] <= t) q.removeFirst()
        val p0 = q[0]
        if (q.size == 1 || p0[0] >= t) return doubleArrayOf(p0[1], p0[2], p0[3])
        val p1 = q[1]
        val w = (t - p0[0]) / (p1[0] - p0[0])
        return DoubleArray(3) { p0[it + 1] + w * (p1[it + 1] - p0[it + 1]) }
    }

    private fun trim() {
        val keep = (BUFFER_S * HZ).toInt()
        if (gt.size > keep) {
            val drop = gt.size - keep
            gt.subList(0, drop).clear()
            av.subList(0, drop).clear()
            if (useGyro) yr.subList(0, drop).clear()
            trimmed = true
        }
    }

    private fun analyze(): List<Transition> {
        val n = gt.size
        if (n < 2 * HZ) return emptyList()
        val t = gt.toDoubleArray()
        val aV = av.toDoubleArray()
        val rawStd = rollingStd(aV, HZ)
        val quiet = aV.indices.filter { rawStd[it] < 0.15 }
        val bias = if (quiet.size > HZ) median(DoubleArray(quiet.size) { aV[quiet[it]] }) else median(aV)
        val a = rollingMean(DoubleArray(n) { aV[it] - bias }, HZ / 2)
        val finalBefore = n - (LAG_S * HZ).toInt()

        val found = mutableListOf<Transition>()
        data class Pulse(val i: Int, val j: Int, val sign: Int)
        val pulses = mutableListOf<Pulse>()
        for (sign in intArrayOf(1, -1)) {
            for ((i, j) in runs(BooleanArray(n) { sign * a[it] > PULSE_A && rawStd[it] < HAND_STD_MAX + 0.25 })) {
                if ((j - i).toDouble() / HZ >= PULSE_MIN_S && median(rawStd.copyOfRange(i, j)) < HAND_STD_MAX) {
                    pulses += Pulse(i, j, sign)
                }
            }
        }
        pulses.sortWith(compareBy<Pulse> { it.i }.thenBy { it.j }.thenBy { it.sign })
        var k = 0
        while (k < pulses.size - 1) {
            val p0 = pulses[k]
            val p1 = pulses[k + 1]
            val gap = (p1.i - p0.j).toDouble() / HZ
            if (p1.sign == -p0.sign && gap <= MAX_RIDE_GAP_S) {
                if (p1.j <= finalBefore) {
                    val from = maxOf(p0.i - HZ / 2, 0)
                    val to = minOf(p1.j + HZ / 2, n)
                    val v = DoubleArray(to - from)
                    var s = 0.0
                    for (m in v.indices) { s += a[from + m]; v[m] = s / HZ }
                    val last = v.last()
                    var disp = 0.0
                    for (m in v.indices) {
                        val lin = if (v.size == 1) 0.0 else last * m / (v.size - 1)
                        disp += v[m] - lin
                    }
                    disp /= HZ
                    val delta = Math.rint(disp / FLOOR_H).toInt()  
                    if (delta != 0) {
                        found += Transition(Kind.ELEVATOR, delta, t[p0.i], t[minOf(p1.j, n - 1)], dispM = disp)
                    }
                }
                k += 2
            } else {
                k += 1
            }
        }
        val yaw = if (useGyro) yr.toDoubleArray() else null
        val yawSmooth = yaw?.let { rollingMean(it, HZ) }
        val moving = rollingMean(DoubleArray(n) { if (rawStd[it] > 0.5) 1.0 else 0.0 }, 2 * HZ)
        for ((i, j) in runs(BooleanArray(n) { moving[it] > 0.5 })) {
            if (j > finalBefore || (i == 0 && trimmed)) continue
            val dur = (j - i).toDouble() / HZ
            val std = std0(aV, i, j)
            if (yaw == null || yawSmooth == null) {
                if (dur < MIN_BOUT_S || dur < STAIRS_MIN_S || dur > STAIRS_MAX_S) continue
                found += Transition(Kind.STAIRS, if (std > STAIRS_DOWN_STD) -1 else 1, t[i], t[j - 1], std = std)
                continue
            }
            if (dur < MIN_BOUT_S || dur < STAIRS_MIN_S || dur > STAIRS_GYRO_MAX_S) continue
            var net = 0.0
            for (q in i until j) net += yaw[q]
            net /= HZ
            var maxTurn = 0.0
            for ((a0, a1) in runs(BooleanArray(j - i) { kotlin.math.abs(yawSmooth[i + it]) > TURN_RATE })) {
                var turn = 0.0
                for (q in a0 until a1) turn += yawSmooth[i + q]
                maxTurn = maxOf(maxTurn, kotlin.math.abs(turn / HZ))
            }
            if (maxTurn < TURN_MIN || kotlin.math.abs(net) < STAIRS_NET_MIN) continue
            found += Transition(Kind.STAIRS, if (net > 0) 1 else -1, t[i], t[j - 1], std = std, turnDeg = net)
        }

        val emitted = mutableListOf<Transition>()
        for (e in found.sortedBy { it.t1Ms }) {
            if (e.t0Ms <= emittedUntilMs) continue
            emitted += e
            emittedUntilMs = e.t1Ms
        }
        transitions += emitted
        return emitted
    }

    companion object {
        const val HZ = 25
        const val STEP_MS = 1000.0 / HZ
        const val PULSE_A = 0.25
        const val PULSE_MIN_S = 0.6
        
        const val HAND_STD_MAX = 1.0
        const val MAX_RIDE_GAP_S = 60.0
        const val FLOOR_H = 4.0
        const val STAIRS_DOWN_STD = 1.45
        const val STAIRS_MIN_S = 5.0
        const val STAIRS_MAX_S = 30.0
        const val TURN_RATE = 15.0
        const val TURN_MIN = 60.0
        const val STAIRS_NET_MIN = 150.0
        const val STAIRS_GYRO_MAX_S = 60.0
        const val MIN_BOUT_S = 6.0
        const val BUFFER_S = 120
        const val LAG_S = 1.5
        const val RUN_EVERY_MS = 250.0

        internal fun rollingMean(x: DoubleArray, w: Int): DoubleArray {
            val pre = DoubleArray(x.size + 1)
            for (i in x.indices) pre[i + 1] = pre[i] + x[i]
            return DoubleArray(x.size) {
                val lo = maxOf(it - w / 2, 0)
                val hi = minOf(it + (w - 1) / 2, x.size - 1)
                (pre[hi + 1] - pre[lo]) / (hi - lo + 1)
            }
        }

        internal fun rollingStd(x: DoubleArray, w: Int): DoubleArray = DoubleArray(x.size) {
            val lo = maxOf(it - w / 2, 0)
            val hi = minOf(it + (w - 1) / 2, x.size - 1)
            val m = hi - lo + 1
            if (m < 2) 0.0 else {
                var mean = 0.0
                for (q in lo..hi) mean += x[q]
                mean /= m
                var ss = 0.0
                for (q in lo..hi) ss += (x[q] - mean) * (x[q] - mean)
                sqrt(ss / (m - 1))
            }
        }

        internal fun std0(x: DoubleArray, from: Int, to: Int): Double {
            val m = to - from
            var mean = 0.0
            for (q in from until to) mean += x[q]
            mean /= m
            var ss = 0.0
            for (q in from until to) ss += (x[q] - mean) * (x[q] - mean)
            return sqrt(ss / m)
        }

        internal fun median(x: DoubleArray): Double {
            val s = x.sorted()
            val n = s.size
            return if (n % 2 == 1) s[n / 2] else (s[n / 2 - 1] + s[n / 2]) / 2
        }

        internal fun runs(mask: BooleanArray): List<Pair<Int, Int>> {
            val out = mutableListOf<Pair<Int, Int>>()
            var i = 0
            while (i < mask.size) {
                if (!mask[i]) { i++; continue }
                var j = i
                while (j < mask.size && mask[j]) j++
                out += i to j
                i = j
            }
            return out
        }
    }
}
