package com.angel.grimoire

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily

// Terminal palette mirroring the ncurses color pairs in grimoire's main.cpp
object Term {
    val bg = Color(0xFF0C0C0C)
    val panel = Color(0xFF121212)
    val fg = Color(0xFFD8D8D8)
    val dim = Color(0xFF8A8A8A)
    val border = Color(0xFF3A3A3A)      // CLR_BORDER dark grey
    val header = Color(0xFFE8C264)      // CLR_HEADER yellow
    val title = Color(0xFF6FCF7C)       // CLR_TITLE green
    val dir = Color(0xFF56B6C2)         // CLR_DIR cyan
    val stageNew = Color(0xFFE05252)    // CLR_STAGE_NEW red
    val stageFamiliar = Color(0xFFE8C264)
    val stageStrong = Color(0xFF6FCF7C)
    val correct = Color(0xFF6FCF7C)
    val wrong = Color(0xFFE05252)
    val codeBg = Color(0xFF1A1A1A)
    val codeKeyword = Color(0xFF56B6C2)

    val mono = FontFamily.Monospace
}

fun stageColor(stage: Int): Color = when (stage) {
    0 -> Term.stageNew
    1 -> Term.stageFamiliar
    else -> Term.stageStrong
}

fun stageLabel(stage: Int): String = when (stage) {
    0 -> "NEW"
    1 -> "FAMILIAR"
    else -> "STRONG"
}

// Streak target per stage, same as stage_target() in main.cpp
fun stageTarget(stage: Int): Int = when (stage) {
    0 -> 3
    1 -> 2
    else -> 1
}
