package com.angel.grimoire

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.ZipInputStream

// Pulls the deck library from a GitHub repo as a zipball and unpacks the
// .txt decks into filesDir/decks. Works offline after the first sync.
class Sync(private val context: Context) {

    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var owner: String
        get() = prefs.getString("owner", "AngeloNicolson")!!
        set(v) = prefs.edit().putString("owner", v).apply()
    var repo: String
        get() = prefs.getString("repo", "grimoire-decks")!!
        set(v) = prefs.edit().putString("repo", v).apply()
    var branch: String
        get() = prefs.getString("branch", "main")!!
        set(v) = prefs.edit().putString("branch", v).apply()
    var token: String
        get() = prefs.getString("token", "")!!
        set(v) = prefs.edit().putString("token", v).apply()
    var lastSync: String
        get() = prefs.getString("last_sync", "never")!!
        set(v) = prefs.edit().putString("last_sync", v).apply()

    val deckRoot: File get() = File(context.filesDir, "decks")

    suspend fun sync(): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val url = URL("https://api.github.com/repos/$owner/$repo/zipball/$branch")
            val conn = url.openConnection() as HttpURLConnection
            conn.connectTimeout = 15000
            conn.readTimeout = 60000
            conn.instanceFollowRedirects = true
            if (token.isNotBlank()) {
                conn.setRequestProperty("Authorization", "Bearer $token")
            }
            conn.setRequestProperty("Accept", "application/vnd.github+json")
            if (conn.responseCode !in 200..299) {
                throw RuntimeException("HTTP ${conn.responseCode}: ${conn.responseMessage}")
            }

            val staging = File(context.filesDir, "decks.staging")
            staging.deleteRecursively()
            staging.mkdirs()
            var count = 0

            ZipInputStream(conn.inputStream.buffered()).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    if (!entry.isDirectory && entry.name.endsWith(".txt")) {
                        // Strip the "<owner>-<repo>-<sha>/" zipball prefix
                        val rel = entry.name.substringAfter('/')
                        if (rel.isNotEmpty() && !rel.contains("..")) {
                            val out = File(staging, rel)
                            out.parentFile?.mkdirs()
                            out.outputStream().use { zip.copyTo(it) }
                            count++
                        }
                    }
                    entry = zip.nextEntry
                }
            }
            if (count == 0) throw RuntimeException("No .txt decks found in repo")

            deckRoot.deleteRecursively()
            staging.renameTo(deckRoot)
            lastSync = java.time.LocalDateTime.now().withNano(0).toString().replace('T', ' ')
            count
        }
    }
}
