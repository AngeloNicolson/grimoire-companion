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
                    // Decks, plus other devices' progress exports for merging
                    val wanted = entry.name.endsWith(".txt") ||
                        (entry.name.contains("/.progress/") && entry.name.endsWith(".json"))
                    if (!entry.isDirectory && wanted) {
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

    // Publish this phone's progress export as .progress/phone.json via the
    // GitHub Contents API. Requires the PAT to have Contents read+write.
    suspend fun uploadProgress(payload: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            if (token.isBlank()) throw RuntimeException("no token configured")
            val base = "https://api.github.com/repos/$owner/$repo/contents/.progress/phone.json"

            // Existing file's sha is required by the API to update in place
            var sha: String? = null
            val get = URL("$base?ref=$branch").openConnection() as HttpURLConnection
            get.connectTimeout = 15000
            get.setRequestProperty("Authorization", "Bearer $token")
            get.setRequestProperty("Accept", "application/vnd.github+json")
            if (get.responseCode == 200) {
                val body = get.inputStream.bufferedReader().readText()
                sha = org.json.JSONObject(body).optString("sha").ifBlank { null }
            }

            val put = URL(base).openConnection() as HttpURLConnection
            put.requestMethod = "PUT"
            put.connectTimeout = 15000
            put.doOutput = true
            put.setRequestProperty("Authorization", "Bearer $token")
            put.setRequestProperty("Accept", "application/vnd.github+json")
            val body = org.json.JSONObject()
                .put("message", "progress: phone")
                .put("branch", branch)
                .put(
                    "content",
                    java.util.Base64.getEncoder().encodeToString(payload.toByteArray())
                )
            if (sha != null) body.put("sha", sha)
            put.outputStream.use { it.write(body.toString().toByteArray()) }
            if (put.responseCode !in 200..299) {
                throw RuntimeException("HTTP ${put.responseCode}: ${put.responseMessage}")
            }
        }
    }
}
