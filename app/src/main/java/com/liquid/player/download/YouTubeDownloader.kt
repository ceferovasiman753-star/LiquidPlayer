package com.liquid.player.download

import android.content.Context
import android.content.ContentValues
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import com.liquid.player.data.MusicRepository
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.abs

data class VideoItem(
    val id: String,
    val title: String,
    val uploader: String,
    val durationSec: Int,
    val thumbnail: String,
    val url: String,
    /** Optional file name (without extension), e.g. "Artist - Title" for Spotify imports. */
    val fileBase: String? = null,
)

object YouTubeDownloader {
    private const val TAG = "YouTubeDownloader"

    @Volatile
    var ready: Boolean = false
        private set

    /** Extracts the bundled python / yt-dlp / ffmpeg. Call off the main thread. */
    @Synchronized
    fun init(context: Context) {
        if (ready) return
        try {
            YoutubeDL.getInstance().init(context.applicationContext)
            FFmpeg.getInstance().init(context.applicationContext)
            ready = true
        } catch (t: Throwable) {
            Log.e(TAG, "init failed", t)
        }
    }

    /**
     * Updates yt-dlp to the newest stable build (YouTube changes often, so old
     * versions stop working). Done through reflection so a library API change
     * can never break compilation; failure is harmless.
     */
    fun updateYtDlp(context: Context) {
        try {
            val yd = YoutubeDL.getInstance()
            val method = yd.javaClass.methods.firstOrNull {
                it.name == "updateYoutubeDL" && it.parameterTypes.size == 2
            } ?: return
            val channelClass = method.parameterTypes[1]
            val stable: Any? = findStableChannel(channelClass)
            if (stable != null) {
                method.invoke(yd, context.applicationContext, stable)
            }
        } catch (t: Throwable) {
            Log.w(TAG, "yt-dlp update skipped", t)
        }
    }

    private fun findStableChannel(cls: Class<*>): Any? {
        // Static field style: UpdateChannel.STABLE / _STABLE
        for (name in listOf("STABLE", "_STABLE")) {
            runCatching { cls.getField(name).get(null) }.getOrNull()?.let { return it }
        }
        // Kotlin `companion object`
        runCatching {
            val companion = cls.getField("Companion").get(null)
            for (getter in listOf("getSTABLE", "get_STABLE")) {
                runCatching { companion.javaClass.getMethod(getter).invoke(companion) }
                    .getOrNull()?.let { return it }
            }
        }
        // Kotlin `object STABLE`
        runCatching {
            val nested = Class.forName(cls.name + "\$STABLE")
            return nested.getField("INSTANCE").get(null)
        }
        // Enum style
        cls.enumConstants?.firstOrNull { it.toString().contains("STABLE", ignoreCase = true) }
            ?.let { return it }
        return null
    }

    /** Only recognize the media services surfaced by the app's Import Hub. */
    fun looksLikeUrl(text: String): Boolean {
        val raw = text.trim()
        val parsed = runCatching { Uri.parse(raw) }.getOrNull() ?: return false
        if (parsed.scheme != "https" && parsed.scheme != "http") return false
        val host = parsed.host?.lowercase()?.removePrefix("www.") ?: return false
        fun matches(domain: String) = host == domain || host.endsWith(".$domain")
        return host == "youtu.be" || matches("youtube.com") ||
            matches("tiktok.com") || matches("instagram.com")
    }

    private fun parseItems(out: String): List<VideoItem> {
        val items = ArrayList<VideoItem>()
        for (line in out.lines()) {
            val s = line.trim()
            if (!s.startsWith("{")) continue
            runCatching {
                val j = JSONObject(s)
                val id = j.optString("id")
                if (id.isNotBlank()) {
                    val ytThumb = "https://i.ytimg.com/vi/$id/hqdefault.jpg"
                    val isYoutube = j.optString("extractor_key").ifBlank { "Youtube" }
                        .startsWith("Youtube", ignoreCase = true)
                    val url = j.optString("webpage_url").ifBlank { j.optString("url") }
                        .takeIf { it.startsWith("http") }
                        ?: "https://www.youtube.com/watch?v=$id"
                    val title = j.optString("track").ifBlank { j.optString("title") }
                        .ifBlank { if (isYoutube) "Без названия" else "TikTok" }
                    val uploader = j.optString("artist").ifBlank {
                        j.optString("uploader").ifBlank { j.optString("channel").ifBlank { "YouTube" } }
                    }
                    items.add(
                        VideoItem(
                            id = id,
                            title = title.lines().first().take(140),
                            uploader = uploader,
                            durationSec = j.optDouble("duration", 0.0).toInt(),
                            thumbnail = j.optString("thumbnail").takeIf { it.startsWith("http") && !isYoutube }
                                ?: ytThumb,
                            url = url,
                        )
                    )
                }
            }
        }
        return items
    }

    /** Text query -> up to 12 results; any supported link (YouTube, TikTok, ...) -> single item. */
    suspend fun search(query: String): List<VideoItem> = withContext(Dispatchers.IO) {
        check(ready) { "yt-dlp ещё запускается, подожди пару секунд" }
        val q = query.trim()
        val isUrl = looksLikeUrl(q)
        val request = YoutubeDLRequest(if (isUrl) q else "ytsearch12:$q")
        request.addOption("--dump-json")
        if (isUrl) request.addOption("--no-playlist") else request.addOption("--flat-playlist")
        request.addOption("--no-warnings")
        val response = YoutubeDL.getInstance().execute(request, null) { _, _, _ -> }
        parseItems(response.out)
    }

    /** Finds the best YouTube match for a Spotify track (closest duration, no live/cover/remix). */
    suspend fun matchSpotify(t: SpTrack): VideoItem? = withContext(Dispatchers.IO) {
        check(ready) { "yt-dlp ещё запускается, подожди пару секунд" }
        val request = YoutubeDLRequest("ytsearch5:${t.artist} ${t.title}")
        request.addOption("--dump-json")
        request.addOption("--flat-playlist")
        request.addOption("--no-warnings")
        val out = YoutubeDL.getInstance().execute(request, null) { _, _, _ -> }.out
        val cands = parseItems(out)
        val target = (t.durationMs / 1000).toInt()
        val bad = listOf("live", "cover", "karaoke", "instrumental", "remix", "sped up", "slowed", "reverb", "8d", "nightcore")
        val wanted = (t.title + " " + t.artist).lowercase()
        val best = cands.minByOrNull { c ->
            var score = if (target > 0 && c.durationSec > 0) abs(c.durationSec - target).toDouble() else 15.0
            val low = c.title.lowercase()
            if (bad.any { it in low && it !in wanted }) score += 40.0
            if (c.uploader.endsWith("Topic", ignoreCase = true)) score -= 5.0
            score
        } ?: return@withContext null
        best.copy(
            title = t.title,
            uploader = t.artist,
            fileBase = "${t.artist} - ${t.title}",
        )
    }

    private fun safeName(s: String): String =
        s.replace(Regex("[\\\\/:*?\"<>|%\\p{Cntrl}]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(110)
            .ifBlank { "track" }

    /** Downloads [item] as MP3 into the app music folder. Returns the resulting file. */
    suspend fun downloadMp3(
        context: Context,
        item: VideoItem,
        onProgress: (Float) -> Unit,
    ): File = withContext(Dispatchers.IO) {
        check(ready) { "yt-dlp ещё запускается, подожди пару секунд" }
        val dir = MusicRepository.downloadsDir(context)
        val base = safeName(item.fileBase ?: item.title)
        val target = File(dir, "$base.mp3")
        if (target.exists() && target.length() > 10_000) {
            exportToPublicMusic(context, target)
            onProgress(1f)
            return@withContext target
        }
        val startedAt = System.currentTimeMillis() - 2000

        val request = YoutubeDLRequest(item.url)
        request.addOption("-f", "bestaudio/best")
        request.addOption("-x")
        request.addOption("--audio-format", "mp3")
        request.addOption("--audio-quality", "0")
        request.addOption("--no-playlist")
        request.addOption("--embed-metadata")
        request.addOption("--no-mtime")
        request.addOption("-o", dir.absolutePath + "/" + base + ".%(ext)s")

        YoutubeDL.getInstance().execute(request, item.id) { progress, _, _ ->
            onProgress((progress / 100f).coerceIn(0f, 1f))
        }

        val file = if (target.exists()) target else dir.listFiles()
            ?.filter { it.isFile && it.extension.equals("mp3", true) && it.lastModified() >= startedAt }
            ?.maxByOrNull { it.lastModified() }
            ?: throw IllegalStateException("Файл не создан. Проверь интернет или обнови приложение")

        // Title / artist sidecar so the library shows clean names.
        runCatching {
            File(dir, file.nameWithoutExtension + ".meta").writeText(item.title + "\n" + item.uploader)
        }
        // Cover art next to the file (non-fatal if it fails).
        runCatching {
            val cover = File(dir, file.nameWithoutExtension + ".jpg")
            val conn = URL(item.thumbnail).openConnection() as HttpURLConnection
            conn.connectTimeout = 8000
            conn.readTimeout = 8000
            conn.inputStream.use { input -> cover.outputStream().use { input.copyTo(it) } }
        }
        // Keep the app-private library copy and also publish a device-visible Music copy on Android 10+.
        exportToPublicMusic(context, file)
        file
    }

    /** Publishes a second copy into Music/LiquidPlayer through MediaStore (no broad storage permission). */
    private fun exportToPublicMusic(context: Context, source: File) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q || !source.exists()) return
        val resolver = context.contentResolver
        val relative = Environment.DIRECTORY_MUSIC + "/LiquidPlayer/"
        val name = source.name
        val projection = arrayOf(MediaStore.Audio.Media._ID)
        val selection = "${MediaStore.MediaColumns.DISPLAY_NAME}=? AND ${MediaStore.MediaColumns.RELATIVE_PATH}=?"
        val exists = resolver.query(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
            projection,
            selection,
            arrayOf(name, relative),
            null,
        )?.use { it.moveToFirst() } ?: false
        if (exists) return

        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, "audio/mpeg")
            put(MediaStore.MediaColumns.RELATIVE_PATH, relative)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values) ?: return
        try {
            resolver.openOutputStream(uri, "w")?.use { output -> source.inputStream().use { input -> input.copyTo(output) } }
                ?: error("Не удалось открыть файл для сохранения")
            val done = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
            resolver.update(uri, done, null, null)
        } catch (t: Throwable) {
            runCatching { resolver.delete(uri, null, null) }
            Log.w(TAG, "Public Music export failed", t)
        }
    }
}
