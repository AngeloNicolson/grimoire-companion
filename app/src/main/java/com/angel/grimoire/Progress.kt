package com.angel.grimoire

import org.json.JSONObject
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit

// Local mastery store, same shape as the desktop's progress.json:
// drill_mastery maps "deck:cardKey" -> stage 0..2, mastery_ts stamps each
// stage change (UTC, fixed-width, so string compare == time compare).
// Cross-device sync: each device publishes .progress/<device>.json into the
// deck repo and merges everyone else's at load — newest ts wins per card.
class Progress(private val dataDir: File) {

    companion object {
        const val DEVICE = "phone"
    }

    private val file = File(dataDir, "progress.json")
    private var mastery = mutableMapOf<String, Int>()
    private var masteryTs = mutableMapOf<String, String>()
    private var stats = mutableMapOf<String, JSONObject>()

    init { load() }

    private fun load() {
        if (!file.exists()) return
        runCatching {
            val root = JSONObject(file.readText())
            root.optJSONObject("drill_mastery")?.let { m ->
                for (k in m.keys()) mastery[k] = m.getInt(k)
            }
            root.optJSONObject("mastery_ts")?.let { m ->
                for (k in m.keys()) masteryTs[k] = m.getString(k)
            }
            root.optJSONObject("card_stats")?.let { s ->
                for (k in s.keys()) stats[k] = s.getJSONObject(k)
            }
        }
    }

    @Synchronized
    fun save() {
        val root = JSONObject()
        root.put("drill_mastery", JSONObject(mastery as Map<String, Any>))
        root.put("mastery_ts", JSONObject(masteryTs as Map<String, Any>))
        val s = JSONObject()
        for ((k, v) in stats) s.put(k, v)
        root.put("card_stats", s)
        file.writeText(root.toString(2))
    }

    // Adopt newer stages from other devices' exports under <deckRoot>/.progress/
    @Synchronized
    fun mergeShared(deckRoot: File) {
        val dir = File(deckRoot, ".progress")
        if (!dir.isDirectory) return
        var changed = false
        for (f in dir.listFiles().orEmpty()) {
            if (f.extension != "json" || f.nameWithoutExtension == DEVICE) continue
            runCatching {
                val m = JSONObject(f.readText()).optJSONObject("drill_mastery") ?: return@runCatching
                for (key in m.keys()) {
                    val entry = m.optJSONObject(key) ?: continue
                    val ts = entry.optString("ts")
                    if (ts.isEmpty()) continue
                    val localTs = masteryTs[key]
                    if (localTs != null && ts <= localTs) continue
                    mastery[key] = entry.optInt("stage", 0).coerceIn(0, 2)
                    masteryTs[key] = ts
                    changed = true
                }
            }
        }
        if (changed) save()
    }

    // This phone's export, same shape the desktop writes
    @Synchronized
    fun exportShared(): String {
        val m = JSONObject()
        for ((key, stage) in mastery) {
            m.put(key, JSONObject().put("stage", stage).put("ts", masteryTs[key] ?: ""))
        }
        val s = JSONObject()
        for ((k, v) in stats) s.put(k, v)
        return JSONObject()
            .put("device", DEVICE)
            .put("drill_mastery", m)
            .put("card_stats", s)
            .toString(2)
    }

    fun stage(key: String): Int = mastery[key] ?: 0

    @Synchronized
    fun setStage(key: String, stage: Int) {
        mastery[key] = stage.coerceIn(0, 2)
        masteryTs[key] = Instant.now().truncatedTo(ChronoUnit.SECONDS).toString()
    }

    @Synchronized
    fun record(key: String, right: Boolean) {
        val entry = stats.getOrPut(key) { JSONObject() }
        val field = if (right) "right" else "wrong"
        entry.put(field, entry.optInt(field, 0) + 1)
        entry.put("last_seen", LocalDate.now().toString())
    }

    fun deckSummary(deck: Deck): Triple<Int, Int, Int> {
        var newC = 0; var fam = 0; var strong = 0
        for (c in deck.cards) {
            when (stage(c.key(deck.deckId))) {
                0 -> newC++
                1 -> fam++
                else -> strong++
            }
        }
        return Triple(newC, fam, strong)
    }
}
