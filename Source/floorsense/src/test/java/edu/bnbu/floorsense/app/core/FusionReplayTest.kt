package edu.bnbu.floorsense.app.core

import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

class FusionReplayTest {
    @Test
    fun report() {
        val roots = System.getenv("FS_DYNAMIC_DIRS")?.split(':')?.map(::File)?.filter { it.isDirectory }.orEmpty()
        assumeTrue(roots.isNotEmpty())
        val model = if (System.getenv("FS_MODEL") == "rf") ForestModel.fromJson(KnnParityTest.resource("rf_model.json")) else V1ParityTest.loadV1()
        println("model: ${model.name}")
        println("run,init,detected,detected_delta,n,wifi_only,fused_shown,fused_argmax,after_n,after_wifi_only,after_fused_shown,after_fused_argmax")
        for (root in roots) {
            val dirs = root.listFiles().orEmpty().filter { File(it, "sensors.csv").exists() }.sortedBy { it.name }
            val lookahead = System.getenv("FS_LOOKAHEAD_MS")?.toLong() ?: 0L
            for (d in dirs) for (known in listOf(false, true)) {
                val r = FusionReplay.run(d, model, knownStart = known, lookaheadMs = lookahead, useGyro = System.getenv("FS_GYRO") != "0")
                val run = org.json.JSONObject(File(d, "meta.json").readText()).getJSONObject("labels").optString("notes")
                println(listOf(
                    run, if (known) "known_start" else "uniform", r.summary(), r.detectedDelta, r.n,
                    r.wifiOnlyCorrect, r.fusedCorrect, r.argmaxCorrect,
                    r.afterN, r.afterWifiOnlyCorrect, r.afterFusedCorrect, r.afterArgmaxCorrect,
                ).joinToString(","))
            }
        }
    }
}
