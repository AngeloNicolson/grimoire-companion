package com.angel.grimoire

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ProgressMergeTest {

    @get:Rule
    val tmp = TemporaryFolder()

    @Test
    fun newerRemoteStageWins() {
        val dataDir = tmp.newFolder("data")
        val deckRoot = tmp.newFolder("decks")

        val progress = Progress(dataDir)
        progress.setStage("math/algebra:0", 2)  // stamped now
        progress.setStage("math/algebra:1", 1)  // stamped now

        val remote = JSONObject()
            .put("device", "desktop")
            .put(
                "drill_mastery",
                JSONObject()
                    // Future ts: must override local
                    .put("math/algebra:0", JSONObject().put("stage", 0).put("ts", "2099-01-01T00:00:00Z"))
                    // Ancient ts: must NOT override local
                    .put("math/algebra:1", JSONObject().put("stage", 2).put("ts", "2000-01-01T00:00:00Z"))
                    // Unknown locally: adopted
                    .put("math/algebra:2", JSONObject().put("stage", 2).put("ts", "2099-01-01T00:00:00Z"))
            )
        val dir = java.io.File(deckRoot, ".progress").apply { mkdirs() }
        java.io.File(dir, "desktop.json").writeText(remote.toString())
        // Own-device file must be ignored
        java.io.File(dir, "phone.json").writeText(
            JSONObject().put(
                "drill_mastery",
                JSONObject().put("math/algebra:0", JSONObject().put("stage", 1).put("ts", "2099-06-01T00:00:00Z"))
            ).toString()
        )

        progress.mergeShared(deckRoot)

        assertEquals(0, progress.stage("math/algebra:0"))
        assertEquals(1, progress.stage("math/algebra:1"))
        assertEquals(2, progress.stage("math/algebra:2"))

        // Export round-trips: another Progress merging our export sees our stages
        val exported = JSONObject(progress.exportShared())
        assertEquals("phone", exported.getString("device"))
        assertEquals(
            0,
            exported.getJSONObject("drill_mastery")
                .getJSONObject("math/algebra:0").getInt("stage")
        )

        // Reload from disk: merge persisted
        val reloaded = Progress(dataDir)
        assertEquals(0, reloaded.stage("math/algebra:0"))
        assertEquals(2, reloaded.stage("math/algebra:2"))
    }
}
