package com.angel.grimoire

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Session engine replicating the desktop drill loop: every card must hit its
// stage-dependent streak target; wrong answers reset the streak, drop the
// stage, and requeue the card into the next round.
class DrillSession(val deck: Deck, private val progress: Progress) {
    val targets = IntArray(deck.cards.size)
    val streaks = IntArray(deck.cards.size)
    var queue = deck.cards.indices.shuffled().toMutableList()
    var nextRound = mutableListOf<Int>()
    var round = 1
    var sessionRight = 0
    var sessionWrong = 0

    init {
        for (i in deck.cards.indices) {
            targets[i] = stageTarget(progress.stage(deck.cards[i].key(deck.deckId)))
        }
    }

    val current: Int? get() = queue.firstOrNull()
    val remaining: Int get() = queue.size + nextRound.size
    val done: Boolean get() = queue.isEmpty() && nextRound.isEmpty()

    fun mark(right: Boolean) {
        val idx = queue.removeFirstOrNull() ?: return
        val card = deck.cards[idx]
        val key = card.key(deck.deckId)
        progress.record(key, right)
        if (right) {
            sessionRight++
            streaks[idx]++
            if (streaks[idx] >= targets[idx]) {
                progress.setStage(key, progress.stage(key) + 1)
            } else {
                nextRound.add(idx)
            }
        } else {
            sessionWrong++
            streaks[idx] = 0
            progress.setStage(key, progress.stage(key) - 1)
            targets[idx] = stageTarget(progress.stage(key))
            nextRound.add(idx)
        }
        if (queue.isEmpty() && nextRound.isNotEmpty()) {
            queue = nextRound.shuffled().toMutableList()
            nextRound = mutableListOf()
            round++
        }
        if (done) progress.save()
    }
}

@Composable
fun DrillScreen(deck: Deck, progress: Progress, onExit: () -> Unit) {
    val session = remember(deck) { DrillSession(deck, progress) }
    var revealed by remember { mutableStateOf(false) }
    var tick by remember { mutableIntStateOf(0) } // force recomposition on mark()

    Column(
        Modifier.fillMaxSize().background(Term.bg).padding(12.dp)
    ) {
        key(tick) {
            // Status bar: deck title, round, remaining — like the TUI header
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    deck.title.uppercase(),
                    color = Term.header, fontFamily = Term.mono,
                    fontSize = 13.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    "R${session.round} · ${session.remaining} left",
                    color = Term.dim, fontFamily = Term.mono, fontSize = 13.sp
                )
            }
            Spacer(Modifier.height(8.dp))

            val idx = session.current
            if (idx == null) {
                SessionSummary(session, onExit)
            } else {
                val card = session.deck.cards[idx]
                val stage = progress.stage(card.key(deck.deckId))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "[${stageLabel(stage)}]",
                        color = stageColor(stage), fontFamily = Term.mono,
                        fontSize = 12.sp, fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "streak ${session.streaks[idx]}/${session.targets[idx]}",
                        color = Term.dim, fontFamily = Term.mono, fontSize = 12.sp
                    )
                }
                Spacer(Modifier.height(8.dp))

                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .border(1.dp, Term.border)
                        .background(Term.panel)
                        .padding(14.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    CardText(card.question, Term.fg)
                    if (revealed) {
                        Spacer(Modifier.height(12.dp))
                        Text(
                            "─".repeat(40), color = Term.border,
                            fontFamily = Term.mono, fontSize = 12.sp, maxLines = 1
                        )
                        Spacer(Modifier.height(12.dp))
                        CardText(card.answer, Term.title)
                    }
                }
                Spacer(Modifier.height(12.dp))

                if (!revealed) {
                    TermButton("SHOW ANSWER", Term.header, Modifier.fillMaxWidth()) {
                        revealed = true
                    }
                } else {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        TermButton("✗ WRONG", Term.wrong, Modifier.weight(1f)) {
                            session.mark(false); revealed = false; tick++
                        }
                        TermButton("✓ RIGHT", Term.correct, Modifier.weight(1f)) {
                            session.mark(true); revealed = false; tick++
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SessionSummary(session: DrillSession, onExit: () -> Unit) {
    Column(
        Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            "SESSION COMPLETE", color = Term.title, fontFamily = Term.mono,
            fontSize = 18.sp, fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(16.dp))
        Text(
            "${session.deck.cards.size} cards · ${session.round} rounds",
            color = Term.fg, fontFamily = Term.mono, fontSize = 14.sp
        )
        Spacer(Modifier.height(4.dp))
        Row {
            Text("✓ ${session.sessionRight}  ", color = Term.correct, fontFamily = Term.mono, fontSize = 14.sp)
            Text("✗ ${session.sessionWrong}", color = Term.wrong, fontFamily = Term.mono, fontSize = 14.sp)
        }
        Spacer(Modifier.height(24.dp))
        TermButton("BACK TO DECKS", Term.header, Modifier.width(220.dp), onExit)
    }
}

@Composable
fun TermButton(label: String, color: Color, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier
            .border(1.dp, color)
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label, color = color, fontFamily = Term.mono,
            fontSize = 14.sp, fontWeight = FontWeight.Bold
        )
    }
}

// Renders card content: paragraphs wrap, ``` fences become code panels.
@Composable
fun CardText(content: String, color: Color) {
    val blocks = remember(content) { splitBlocks(content) }
    for (b in blocks) {
        if (b.code) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .background(Term.codeBg)
                    .border(1.dp, Term.border)
                    .padding(10.dp)
            ) {
                Text(b.text, color = Term.codeKeyword, fontFamily = Term.mono, fontSize = 12.sp)
            }
            Spacer(Modifier.height(8.dp))
        } else {
            Text(b.text, color = color, fontFamily = Term.mono, fontSize = 15.sp, lineHeight = 22.sp)
            Spacer(Modifier.height(8.dp))
        }
    }
}

data class Block(val text: String, val code: Boolean)

fun splitBlocks(content: String): List<Block> {
    val blocks = mutableListOf<Block>()
    val plain = StringBuilder()
    val code = StringBuilder()
    var inFence = false
    for (line in content.lines()) {
        if (line.trim().startsWith("```")) {
            if (inFence) {
                if (code.isNotBlank()) blocks.add(Block(code.toString().trimEnd(), true))
                code.clear()
            } else {
                if (plain.isNotBlank()) blocks.add(Block(plain.toString().trim(), false))
                plain.clear()
            }
            inFence = !inFence
        } else if (inFence) {
            code.appendLine(line)
        } else {
            plain.appendLine(line)
        }
    }
    if (code.isNotBlank()) blocks.add(Block(code.toString().trimEnd(), true))
    if (plain.isNotBlank()) blocks.add(Block(plain.toString().trim(), false))
    return blocks
}
