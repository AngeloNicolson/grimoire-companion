package com.angel.grimoire

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

@Composable
fun HomeScreen(
    decks: List<Deck>,
    progress: Progress,
    onDrill: (Deck) -> Unit,
    onSettings: () -> Unit,
) {
    val subjects = remember(decks) { decks.groupBy { it.subject } }
    var openSubject by remember { mutableStateOf<String?>(null) }

    Column(Modifier.fillMaxSize().background(Term.bg).padding(12.dp)) {
        // Header block, TUI style
        Column(
            Modifier.fillMaxWidth().border(1.dp, Term.border).background(Term.panel).padding(10.dp)
        ) {
            Text(
                "▓▓ GRIMOIRE", color = Term.header, fontFamily = Term.mono,
                fontSize = 20.sp, fontWeight = FontWeight.Bold
            )
            Text(
                "   companion", color = Term.dim, fontFamily = Term.mono, fontSize = 13.sp
            )
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                "${decks.size} decks · ${decks.sumOf { it.cards.size }} cards",
                color = Term.dim, fontFamily = Term.mono, fontSize = 12.sp
            )
            Text(
                "[settings]", color = Term.dir, fontFamily = Term.mono, fontSize = 12.sp,
                modifier = Modifier.clickable(onClick = onSettings)
            )
        }
        Spacer(Modifier.height(8.dp))

        if (decks.isEmpty()) {
            Column(
                Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    "no decks synced yet", color = Term.dim,
                    fontFamily = Term.mono, fontSize = 14.sp
                )
                Spacer(Modifier.height(16.dp))
                TermButton("GO TO SETTINGS → SYNC", Term.header, Modifier.width(260.dp), onSettings)
            }
            return
        }

        LazyColumn {
            for ((subject, subjectDecks) in subjects) {
                item(key = subject) {
                    val open = openSubject == subject
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { openSubject = if (open) null else subject }
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            if (open) "▾ " else "▸ ", color = Term.dir,
                            fontFamily = Term.mono, fontSize = 15.sp
                        )
                        Text(
                            subject, color = Term.dir, fontFamily = Term.mono,
                            fontSize = 15.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            "${subjectDecks.size}", color = Term.dim,
                            fontFamily = Term.mono, fontSize = 13.sp
                        )
                    }
                }
                if (openSubject == subject) {
                    items(subjectDecks, key = { it.relPath }) { deck ->
                        DeckRow(deck, progress) { onDrill(deck) }
                    }
                }
            }
        }
    }
}

@Composable
private fun DeckRow(deck: Deck, progress: Progress, onClick: () -> Unit) {
    val (newC, fam, strong) = progress.deckSummary(deck)
    val total = deck.cards.size.coerceAtLeast(1)
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 18.dp, top = 6.dp, bottom = 6.dp)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                deck.title, color = Term.fg, fontFamily = Term.mono, fontSize = 14.sp,
                modifier = Modifier.weight(1f)
            )
            Text(
                "${deck.cards.size}", color = Term.dim, fontFamily = Term.mono, fontSize = 12.sp
            )
        }
        Spacer(Modifier.height(3.dp))
        // Mastery bar: red/yellow/green segments like the TUI stage colors
        Row(Modifier.fillMaxWidth().height(4.dp)) {
            if (newC > 0) Box(Modifier.weight(newC / total.toFloat()).fillMaxHeight().background(Term.stageNew))
            if (fam > 0) Box(Modifier.weight(fam / total.toFloat()).fillMaxHeight().background(Term.stageFamiliar))
            if (strong > 0) Box(Modifier.weight(strong / total.toFloat()).fillMaxHeight().background(Term.stageStrong))
        }
    }
}

@Composable
fun SettingsScreen(sync: Sync, onSynced: () -> Unit, onBack: () -> Unit) {
    var owner by remember { mutableStateOf(sync.owner) }
    var repo by remember { mutableStateOf(sync.repo) }
    var branch by remember { mutableStateOf(sync.branch) }
    var token by remember { mutableStateOf(sync.token) }
    var status by remember { mutableStateOf("last sync: ${sync.lastSync}") }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    Column(Modifier.fillMaxSize().background(Term.bg).padding(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "◂ back", color = Term.dir, fontFamily = Term.mono, fontSize = 13.sp,
                modifier = Modifier.clickable(onClick = onBack)
            )
            Spacer(Modifier.weight(1f))
            Text(
                "SETTINGS", color = Term.header, fontFamily = Term.mono,
                fontSize = 15.sp, fontWeight = FontWeight.Bold
            )
        }
        Spacer(Modifier.height(16.dp))

        TermField("github owner", owner) { owner = it }
        TermField("repo", repo) { repo = it }
        TermField("branch", branch) { branch = it }
        TermField("token (repo-scoped PAT, needed for private repos)", token, password = true) { token = it }

        Spacer(Modifier.height(16.dp))
        TermButton(if (busy) "SYNCING…" else "SYNC NOW", Term.header, Modifier.fillMaxWidth()) {
            if (busy) return@TermButton
            sync.owner = owner.trim(); sync.repo = repo.trim()
            sync.branch = branch.trim(); sync.token = token.trim()
            busy = true
            status = "downloading…"
            scope.launch {
                sync.sync().fold(
                    onSuccess = { n ->
                        status = "synced $n decks"
                        onSynced()
                    },
                    onFailure = { e -> status = "error: ${e.message}" }
                )
                busy = false
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(status, color = Term.dim, fontFamily = Term.mono, fontSize = 12.sp)
    }
}

@Composable
private fun TermField(
    label: String,
    value: String,
    password: Boolean = false,
    onChange: (String) -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
        Text(label, color = Term.dim, fontFamily = Term.mono, fontSize = 11.sp)
        Spacer(Modifier.height(4.dp))
        BasicTermField(value, password, onChange)
    }
}

@Composable
private fun BasicTermField(value: String, password: Boolean, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        singleLine = true,
        textStyle = TextStyle(
            color = Term.fg, fontFamily = Term.mono, fontSize = 14.sp
        ),
        visualTransformation = if (password) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
        keyboardOptions = if (password) KeyboardOptions(keyboardType = KeyboardType.Password) else KeyboardOptions.Default,
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = Term.header,
            unfocusedBorderColor = Term.border,
            cursorColor = Term.header,
            focusedContainerColor = Term.panel,
            unfocusedContainerColor = Term.panel,
        ),
        modifier = Modifier.fillMaxWidth()
    )
}
