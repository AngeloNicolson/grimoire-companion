package com.angel.grimoire

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ParserTest {

    private val vault = File(System.getProperty("user.home"), "study/knowledge_vault/Study-Vault/Grimoire")

    @Test
    fun parsesRealVault() {
        if (!vault.isDirectory) return
        val decks = DeckParser.loadAll(vault)
        assertTrue("no decks parsed", decks.isNotEmpty())

        for ((subject, subjectDecks) in decks.groupBy { it.subject }) {
            println("$subject: ${subjectDecks.size} decks, ${subjectDecks.sumOf { it.cards.size }} cards")
        }

        // Known ground truth: math progression is 20 decks / 471 cards
        val math = decks.filter { it.subject == "mathematics" }
        assertEquals(20, math.size)
        assertEquals(471, math.sumOf { it.cards.size })

        // Every card must have non-empty question and answer
        for (d in decks) for (c in d.cards) {
            assertTrue("${d.relPath}#${c.index} empty Q", c.question.isNotBlank())
            assertTrue("${d.relPath}#${c.index} empty A", c.answer.isNotBlank())
        }
    }

    @Test
    fun parsesBlockAndInlineMix() {
        val deck = DeckParser.parse(
            """
            # Test Deck
            A test.
            ---
            What is DNS? :: Domain Name System.
            Q:
            What does this print?
            A:
            Each name.

            ```python
            for n in names:
                print(n)
            ```
            ID:
            py-loop
            Port :: 53 :: id=dns-port
            """.trimIndent(),
            "test/deck.txt"
        )
        assertEquals("Test Deck", deck.title)
        assertEquals(3, deck.cards.size)
        assertEquals("Domain Name System.", deck.cards[0].answer)
        assertEquals("py-loop", deck.cards[1].id)
        assertTrue(deck.cards[1].answer.contains("print(n)"))
        assertEquals("dns-port", deck.cards[2].id)
        assertEquals("53", deck.cards[2].answer)
    }
}
