package com.liquid.player.download

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class SpTrack(val title: String, val artist: String, val durationMs: Long)

data class SpCollection(val kind: String, val name: String, val tracks: List<SpTrack>) {
    val kindLabel: String
        get() = when (kind) {
            "playlist" -> "Плейлист"
            "album" -> "Альбом"
            else -> "Трек"
        }
}

/**
 * Reads public Spotify metadata (track / playlist / album names) from the public embed page.
 * No audio comes from Spotify: each track is matched on YouTube and downloaded from there.
 */
object Spotify {
    private val idRegex = Regex(
        """(?:open\.spotify\.com/(?:intl-[a-zA-Z-]+/)?|spotify:)(track|playlist|album)[/:]([A-Za-z0-9]{10,30})"""
    )

    private const val UA =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Mobile Safari/537.36"

    fun looksLikeSpotify(text: String): Boolean {
        val t = text.trim().lowercase()
        return t.contains("spotify.com/") || t.contains("spotify.link/") ||
            t.contains("spotify.app.link") || t.startsWith("spotify:")
    }

    suspend fun load(input: String): SpCollection = withContext(Dispatchers.IO) {
        var text = input.trim()
        if (idRegex.find(text) == null && (text.contains("spotify.link") || text.contains("app.link"))) {
            text = resolveRedirect(text)
        }
        val m = idRegex.find(text)
            ?: error("Это не похоже на ссылку Spotify на трек, плейлист или альбом")
        val kind = m.groupValues[1]
        val id = m.groupValues[2]
        val html = httpGet("https://open.spotify.com/embed/$kind/$id")
        parse(kind, html)
            ?: error("Не удалось прочитать Spotify. Плейлист должен быть публичным, а ссылка — прямой.")
    }

    private fun httpGet(url: String): String {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 12_000
        c.readTimeout = 15_000
        c.setRequestProperty("User-Agent", UA)
        c.setRequestProperty("Accept-Language", "en-US,en;q=0.9")
        return try {
            c.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            c.disconnect()
        }
    }

    private fun resolveRedirect(url: String): String {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 12_000
        c.readTimeout = 12_000
        c.instanceFollowRedirects = true
        c.setRequestProperty("User-Agent", UA)
        return try {
            c.responseCode
            c.url.toString()
        } finally {
            c.disconnect()
        }
    }

    private fun find(node: Any?, key: String): Any? {
        when (node) {
            is JSONObject -> {
                if (node.has(key)) return node.opt(key)
                val it = node.keys()
                while (it.hasNext()) {
                    val r = find(node.opt(it.next()), key)
                    if (r != null) return r
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    val r = find(node.opt(i), key)
                    if (r != null) return r
                }
            }
        }
        return null
    }

    private fun clean(s: String): String = s.replace(' ', ' ').trim()

    private fun parse(kind: String, html: String): SpCollection? {
        val m = Regex("""<script[^>]*id="__NEXT_DATA__"[^>]*>(.*?)</script>""", RegexOption.DOT_MATCHES_ALL)
            .find(html) ?: return null
        val root = try {
            JSONObject(m.groupValues[1])
        } catch (_: Throwable) {
            return null
        }
        val entity = find(root, "entity") as? JSONObject
        val name = clean(
            entity?.optString("name").orEmpty().ifBlank { entity?.optString("title").orEmpty() }
        ).ifBlank { "Spotify" }

        val tracks = ArrayList<SpTrack>()
        val list = find(root, "trackList") as? JSONArray
        if (list != null) {
            for (i in 0 until list.length()) {
                val o = list.optJSONObject(i) ?: continue
                val title = clean(o.optString("title"))
                if (title.isBlank()) continue
                tracks.add(SpTrack(title, clean(o.optString("subtitle")), o.optLong("duration", 0L)))
            }
        } else if (entity != null) {
            val arr = entity.optJSONArray("artists")
            val artist = if (arr != null) {
                (0 until arr.length()).mapNotNull { arr.optJSONObject(it)?.optString("name") }
                    .filter { it.isNotBlank() }.joinToString(", ")
            } else {
                entity.optString("subtitle")
            }
            if (name.isNotBlank() && name != "Spotify") {
                tracks.add(SpTrack(name, clean(artist), entity.optLong("duration", 0L)))
            }
        }
        if (tracks.isEmpty()) return null
        return SpCollection(kind, name, tracks)
    }
}
