package com.angel.grimoire

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import kotlinx.coroutines.launch

sealed class Screen {
    data object Home : Screen()
    data object Settings : Screen()
    data class Drill(val deck: Deck) : Screen()
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val sync = Sync(this)
        val progress = Progress(filesDir)
        progress.mergeShared(sync.deckRoot)

        setContent {
            var screen by remember { mutableStateOf<Screen>(Screen.Home) }
            var decks by remember { mutableStateOf(DeckParser.loadAll(sync.deckRoot)) }
            val scope = rememberCoroutineScope()

            fun pushProgress() {
                progress.save()
                scope.launch { sync.uploadProgress(progress.exportShared()) }
            }

            MaterialTheme(
                colorScheme = darkColorScheme(
                    background = Term.bg,
                    surface = Term.bg,
                    primary = Term.header,
                )
            ) {
                Surface(
                    Modifier.fillMaxSize().background(Term.bg).safeDrawingPadding(),
                    color = Term.bg
                ) {
                    when (val s = screen) {
                        is Screen.Home -> HomeScreen(
                            decks = decks,
                            progress = progress,
                            onDrill = { screen = Screen.Drill(it) },
                            onSettings = { screen = Screen.Settings },
                        )
                        is Screen.Settings -> {
                            BackHandler { screen = Screen.Home }
                            SettingsScreen(
                                sync = sync,
                                onSynced = {
                                    progress.mergeShared(sync.deckRoot)
                                    decks = DeckParser.loadAll(sync.deckRoot)
                                },
                                onBack = { screen = Screen.Home },
                            )
                        }
                        is Screen.Drill -> {
                            BackHandler {
                                pushProgress()
                                screen = Screen.Home
                            }
                            DrillScreen(
                                deck = s.deck,
                                progress = progress,
                                onExit = {
                                    pushProgress()
                                    screen = Screen.Home
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}
