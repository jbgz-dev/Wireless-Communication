package edu.bnbu.floorsense.app.core

import org.json.JSONObject
import java.io.File

object ReplayRunner {
    data class Row(
        val tMs: Long,
        val truth: Int?,
        val outcome: FloorTracker.Outcome,
        val rawFloor: Int?,
        val shown: FloorTracker.State,
    )

    class Result(val session: SessionReplay.Session, val startFloor: Int, val rows: List<Row>) {
        val scored: List<Row> get() = rows.filter { it.truth != null && it.shown.floor != null }
        val correct: Int get() = scored.count { it.shown.floor == it.truth }
        val accuracy: Double get() = if (scored.isEmpty()) Double.NaN else correct.toDouble() / scored.size
        val rawScored: List<Row> get() = rows.filter { it.truth != null && it.rawFloor != null }
        val rawAccuracy: Double
            get() = if (rawScored.isEmpty()) Double.NaN else rawScored.count { it.rawFloor == it.truth }.toDouble() / rawScored.size

        val settleMs: Long?
            get() {
                val end = session.events.firstOrNull { it.name == "move_end" } ?: return null
                val target = end.value.toIntOrNull() ?: return null
                return rows.firstOrNull { it.tMs > end.tMs && it.shown.floor == target }?.let { it.tMs - end.tMs }
            }
    }

    fun run(dir: File, model: FloorModel, useEvents: Boolean = false): Result {
        val session = SessionReplay.load(dir)
        val startFloor = JSONObject(File(dir, "meta.json").readText()).getJSONObject("labels").getInt("floor")
        val tracker = FloorTracker(model)
        val events = if (useEvents) session.events.filter { it.name == "move_start" || it.name == "move_end" } else emptyList()
        var ei = 0
        val rows = session.scans.map { scan ->
            while (ei < events.size && events[ei].tMs <= scan.tMs) {
                if (events[ei].name == "move_start") tracker.onTransitionStart() else tracker.onTransitionEnd()
                ei++
            }
            tracker.tick(scan.tMs)
            val u = tracker.onScan(scan)
            Row(scan.tMs, SessionReplay.truthAt(session, startFloor, scan.tMs), u.outcome, u.raw?.floor, u.state)
        }
        return Result(session, startFloor, rows)
    }
}
