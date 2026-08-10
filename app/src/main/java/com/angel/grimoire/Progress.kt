package com.angel.grimoire

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.time.LocalDate

// Local mastery store, same shape as the desktop's progress.json:
// drill_mastery maps "deck:cardKey" -> stage 0..2, card_stats tracks totals.
class Progress(context: Context) {

    private val file = File(context.filesDir, "progress.json")
    private var mastery = mutableMapOf<String, Int>()
    private var stats = mutableMapOf<String, JSONObject>()

    init { load() }

    private fun load() {
        if (!file.exists()) return
        runCatching {
            val root = JSONObject(file.readText())
            root.optJSONObject("drill_mastery")?.let { m ->
                for (k in m.keys()) mastery[k] = m.getInt(k)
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
        val s = JSONObject()
        for ((k, v) in stats) s.put(k, v)
        root.put("card_stats", s)
        file.writeText(root.toString(2))
    }

    fun stage(key: String): Int = mastery[key] ?: 0

    @Synchronized
    fun setStage(key: String, stage: Int) {
        mastery[key] = stage.coerceIn(0, 2)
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
