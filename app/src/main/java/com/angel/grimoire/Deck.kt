package com.angel.grimoire

import java.io.File

data class Card(
    val index: Int,
    val id: String?,
    val question: String,
    val answer: String,
) {
    // Progress key matches the desktop app: stable id if present, else line-order index
    fun key(deckId: String): String = "$deckId:${id ?: index.toString()}"
}

data class Deck(
    val deckId: String,
    val title: String,
    val description: String,
    val relPath: String,
    val subject: String,
    val cards: List<Card>,
)

object DeckParser {

    fun loadAll(root: File): List<Deck> {
        if (!root.isDirectory) return emptyList()
        return root.walkTopDown()
            .filter { it.isFile && it.extension == "txt" }
            .mapNotNull { file ->
                val rel = file.relativeTo(root).path
                runCatching { parse(file.readText(), rel) }.getOrNull()
            }
            .filter { it.cards.isNotEmpty() }
            .sortedBy { it.relPath }
            .toList()
    }

    fun parse(text: String, relPath: String): Deck {
        val lines = text.lines()
        var i = 0
        var title = File(relPath).nameWithoutExtension
        var description = ""
        var deckId = relPath.removeSuffix(".txt")

        // Optional metadata frontmatter: --- / key: value / --- / description / ---
        if (i < lines.size && lines[i].trim() == "---") {
            val metaEnd = findLine(lines, i + 1, "---")
            if (metaEnd > 0) {
                for (j in i + 1 until metaEnd) {
                    val sep = lines[j].indexOf(':')
                    if (sep > 0) {
                        val k = lines[j].substring(0, sep).trim()
                        val v = lines[j].substring(sep + 1).trim()
                        when (k) {
                            "deck_id" -> deckId = v
                            "title" -> title = v
                        }
                    }
                }
                i = metaEnd + 1
                val bodyStart = findLine(lines, i, "---")
                if (bodyStart > 0) {
                    description = lines.subList(i, bodyStart)
                        .joinToString(" ") { it.trim() }.trim()
                    i = bodyStart + 1
                }
            }
        }
        // Plain header: "# Title" / description line / ---
        else if (i < lines.size && lines[i].startsWith("# ")) {
            title = lines[i].removePrefix("# ").trim()
            i++
            val bodyStart = findLine(lines, i, "---")
            if (bodyStart > 0) {
                description = lines.subList(i, bodyStart)
                    .joinToString(" ") { it.trim() }.trim()
                i = bodyStart + 1
            }
        }

        val cards = parseCards(lines, i)
        val subject = relPath.substringBefore('/', "misc")
        return Deck(deckId, title, description, relPath, subject, cards)
    }

    private fun findLine(lines: List<String>, from: Int, needle: String): Int {
        for (j in from until lines.size) if (lines[j].trim() == needle) return j
        return -1
    }

    private fun parseCards(lines: List<String>, start: Int): List<Card> {
        val cards = mutableListOf<Card>()
        var inFence = false
        var i = start

        var blockQ: StringBuilder? = null
        var blockA: StringBuilder? = null
        var blockId: String? = null
        var mode = 0 // 0=none, 1=in Q, 2=in A, 3=in ID, 4=in NOTE
        // Answer continuation for the most recent inline card
        var inlinePending: Int = -1

        fun flushBlock() {
            val q = blockQ?.toString()?.trim()
            val a = blockA?.toString()?.trim()
            if (!q.isNullOrEmpty() && !a.isNullOrEmpty()) {
                cards.add(Card(cards.size, blockId, q, a))
            }
            blockQ = null; blockA = null; blockId = null; mode = 0
        }

        while (i < lines.size) {
            val line = lines[i]
            val trimmed = line.trim()

            if (trimmed.startsWith("```")) {
                inFence = !inFence
                if (mode == 1) blockQ?.appendLine(line)
                if (mode == 2) blockA?.appendLine(line)
                i++
                continue
            }
            if (inFence) {
                if (mode == 1) blockQ?.appendLine(line)
                if (mode == 2) blockA?.appendLine(line)
                i++
                continue
            }

            // Top-level inline card (col 0, outside fence) — starts a new card
            // even mid-block, matching the 2026-06 parse_deck behavior.
            if (!line.startsWith(" ") && !line.startsWith("\t") && line.contains(" :: ")) {
                if (mode != 0) flushBlock()
                inlinePending = -1
                val parts = line.split(" :: ")
                if (parts.size >= 2 && parts[0].isNotBlank()) {
                    var id: String? = null
                    val answer = StringBuilder(parts[1].trim())
                    for (extra in parts.drop(2)) {
                        val e = extra.trim()
                        when {
                            e.startsWith("id=") -> id = e.removePrefix("id=")
                            e.startsWith("note=") -> {} // note refs not shown on mobile
                            else -> answer.append(" :: ").append(e)
                        }
                    }
                    cards.add(Card(cards.size, id, parts[0].trim(), answer.toString().trim()))
                    inlinePending = cards.size - 1
                }
                i++
                continue
            }

            when {
                trimmed == "Q:" -> {
                    if (mode != 0) flushBlock()
                    inlinePending = -1
                    blockQ = StringBuilder(); mode = 1
                }
                trimmed == "A:" && mode == 1 -> { blockA = StringBuilder(); mode = 2 }
                trimmed == "ID:" && mode == 2 -> mode = 3
                trimmed == "NOTE:" && (mode == 2 || mode == 3) -> mode = 4
                mode == 1 -> blockQ?.appendLine(line)
                mode == 2 -> blockA?.appendLine(line)
                mode == 3 -> { if (trimmed.isNotEmpty()) blockId = trimmed; }
                mode == 4 -> {} // note body ignored
                else -> {
                    // Continuation line for the previous inline card's answer
                    if (inlinePending >= 0) {
                        if (trimmed.isEmpty()) {
                            inlinePending = -1
                        } else {
                            val c = cards[inlinePending]
                            cards[inlinePending] = c.copy(answer = c.answer + "\n" + trimmed)
                        }
                    }
                }
            }
            i++
        }
        if (mode != 0) flushBlock()
        return cards
    }
}
