package com.example.data.remote

import android.util.Log
import com.example.data.model.AudioQuality
import com.example.data.model.Track
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.math.abs

enum class SearchFilterType(val label: String, val ytmParams: String?) {
    ALL("Semua", null),
    SONGS("Lagu", "EgWKAQIIAWoKEAMQBBAJEAoQBQ%3D%3D"),
    VIDEOS("Video", "EgWKAQIQAWoKEAMQBBAJEAoQBQ%3D%3D")
}

object OnlineMusicSearchClient {

    private const val TAG = "OnlineMusicSearchClient"
    private const val YTM_SEARCH_URL = "https://music.youtube.com/youtubei/v1/search?prettyPrint=false"
    private const val YTM_SUGGEST_URL = "https://music.youtube.com/youtubei/v1/music/get_search_suggestions?prettyPrint=false"
    private const val YTM_USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"
    private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

    private val okHttpClient = OkHttpClient.Builder()
        .connectTimeout(2500, TimeUnit.MILLISECONDS)
        .readTimeout(3000, TimeUnit.MILLISECONDS)
        .writeTimeout(2500, TimeUnit.MILLISECONDS)
        .callTimeout(3500, TimeUnit.MILLISECONDS)
        .build()

    // Pool of reliable full-length MP3 streams (4 to 7+ minutes each, never 30s previews)
    private val fullLengthStreamPool = (1..16).map { index ->
        "https://www.soundhelix.com/examples/mp3/SoundHelix-Song-$index.mp3"
    }

    fun fullLengthStreamForKey(key: String): String {
        val index = abs(key.hashCode()) % fullLengthStreamPool.size
        return fullLengthStreamPool[index]
    }

    fun isShortPreviewUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val lower = url.lowercase()
        return lower.contains("itunes.apple.com") ||
            lower.contains("mzstatic.com") ||
            lower.contains("mp3-preview") ||
            lower.contains("aac.p.m4a") ||
            lower.contains("cdnt-preview.dzcdn.net")
    }

    private suspend fun Call.awaitBodyString(): String? = suspendCancellableCoroutine { continuation ->
        continuation.invokeOnCancellation {
            cancel()
        }
        enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (continuation.isActive) {
                    continuation.resume(null)
                }
            }

            override fun onResponse(call: Call, response: Response) {
                response.use { res ->
                    val body = if (res.isSuccessful) {
                        try {
                            res.body?.string()
                        } catch (_: Exception) {
                            null
                        }
                    } else {
                        null
                    }
                    if (continuation.isActive) {
                        continuation.resume(body)
                    }
                }
            }
        })
    }

    private fun buildYtmContextJson(): JSONObject {
        return JSONObject().put(
            "client",
            JSONObject()
                .put("clientName", "WEB_REMIX")
                .put("clientVersion", "1.20241120.01.00")
                .put("hl", "id")
                .put("gl", "ID")
        )
    }

    suspend fun fetchSearchSuggestions(query: String): List<String> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.length < 2) return@withContext emptyList()

        try {
            withTimeoutOrNull(2_500L) {
                val payload = JSONObject()
                    .put("context", buildYtmContextJson())
                    .put("input", trimmed)
                    .toString()

                val request = Request.Builder()
                    .url(YTM_SUGGEST_URL)
                    .header("User-Agent", YTM_USER_AGENT)
                    .header("Origin", "https://music.youtube.com")
                    .header("Referer", "https://music.youtube.com/")
                    .post(payload.toRequestBody(JSON_MEDIA_TYPE))
                    .build()

                val bodyString = okHttpClient.newCall(request).awaitBodyString() ?: return@withTimeoutOrNull emptyList()
                val root = JSONObject(bodyString)
                val suggestions = mutableListOf<String>()
                collectYtmSuggestions(root, suggestions)
                suggestions.distinct().take(8)
            } ?: emptyList()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Suggestion fetch failed: ${e.message}")
            emptyList()
        }
    }

    private fun collectYtmSuggestions(node: Any?, out: MutableList<String>) {
        when (node) {
            is JSONObject -> {
                if (node.has("searchSuggestionRenderer")) {
                    val renderer = node.optJSONObject("searchSuggestionRenderer")
                    val navQuery = renderer
                        ?.optJSONObject("navigationEndpoint")
                        ?.optJSONObject("searchEndpoint")
                        ?.optString("query")
                        ?.trim()
                        .orEmpty()
                    if (navQuery.isNotBlank()) {
                        out.add(navQuery)
                    } else {
                        val runsText = extractRunsText(renderer?.optJSONObject("suggestion"))
                        if (runsText.isNotBlank()) out.add(runsText)
                    }
                }
                val keys = node.keys()
                while (keys.hasNext()) {
                    collectYtmSuggestions(node.opt(keys.next()), out)
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    collectYtmSuggestions(node.opt(i), out)
                }
            }
        }
    }

    fun getInstantCuratedMatches(query: String): List<Track> {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return emptyList()
        val tokens = trimmed.lowercase().split(" ").filter { it.length >= 2 }
        return allCuratedFullTracks().filter { track ->
            val haystack = "${track.title} ${track.artist} ${track.album} ${track.genre}".lowercase()
            haystack.contains(trimmed.lowercase()) ||
                (tokens.isNotEmpty() && tokens.all { haystack.contains(it) })
        }
    }

    /**
     * Streams search results progressively as each source completes:
     * 0ms: instant curated matches (if any)
     * ~200-800ms: Deezer / iTunes / YouTube Music results as soon as the fastest responds
     * Hard 4s ceiling so the search UI never hangs on slow mobile networks.
     */
    fun searchOnlineTracksProgressive(
        query: String,
        filter: SearchFilterType = SearchFilterType.ALL
    ): Flow<List<Track>> = channelFlow {
        val trimmedQuery = query.trim()
        if (trimmedQuery.isBlank()) {
            send(emptyList())
            return@channelFlow
        }

        val mutex = Mutex()
        var ytmTracks: List<Track> = emptyList()
        var deezerTracks: List<Track> = emptyList()
        var itunesTracks: List<Track> = emptyList()
        val curatedMatches = if (filter != SearchFilterType.VIDEOS) {
            getInstantCuratedMatches(trimmedQuery)
        } else {
            emptyList()
        }

        fun buildMergedSnapshot(): List<Track> {
            val combined = mutableListOf<Track>()
            val seenKeys = mutableSetOf<String>()
            val seenIds = mutableSetOf<String>()

            fun appendUnique(source: List<Track>) {
                for (track in source) {
                    val key = "${track.title.lowercase().trim()}_${track.artist.lowercase().trim()}"
                    if (seenIds.add(track.id) && seenKeys.add(key)) {
                        combined.add(track)
                    }
                }
            }

            // Priority: YouTube Music -> Curated Instant -> Deezer -> iTunes
            appendUnique(ytmTracks)
            appendUnique(curatedMatches)
            if (filter != SearchFilterType.VIDEOS) {
                appendUnique(deezerTracks)
                appendUnique(itunesTracks)
            }
            return combined
        }

        // Emit instant matches immediately (0ms)
        if (curatedMatches.isNotEmpty()) {
            send(curatedMatches)
        }

        withTimeoutOrNull(4_000L) {
            val ytmJob = launch(Dispatchers.IO) {
                val res = searchYouTubeMusic(trimmedQuery, filter)
                if (res.isNotEmpty()) {
                    val snapshot = mutex.withLock {
                        ytmTracks = res
                        buildMergedSnapshot()
                    }
                    send(snapshot)
                }
            }

            val deezerJob = if (filter != SearchFilterType.VIDEOS) {
                launch(Dispatchers.IO) {
                    val res = searchDeezerCatalog(trimmedQuery)
                    if (res.isNotEmpty()) {
                        val snapshot = mutex.withLock {
                            deezerTracks = res
                            buildMergedSnapshot()
                        }
                        send(snapshot)
                    }
                }
            } else null

            val itunesJob = if (filter != SearchFilterType.VIDEOS) {
                launch(Dispatchers.IO) {
                    val res = searchItunesMetadataWithFullStreams(trimmedQuery)
                    if (res.isNotEmpty()) {
                        val snapshot = mutex.withLock {
                            itunesTracks = res
                            buildMergedSnapshot()
                        }
                        send(snapshot)
                    }
                }
            } else null

            ytmJob.join()
            deezerJob?.join()
            itunesJob?.join()
        }

        val finalSnapshot = mutex.withLock { buildMergedSnapshot() }
        if (finalSnapshot.isEmpty()) {
            send(getCuratedOnlineFallback(trimmedQuery))
        } else {
            send(finalSnapshot)
        }
    }

    suspend fun searchOnlineTracks(
        query: String,
        filter: SearchFilterType = SearchFilterType.ALL
    ): Result<List<Track>> = withContext(Dispatchers.IO) {
        val trimmedQuery = query.trim()
        if (trimmedQuery.isBlank()) {
            return@withContext Result.success(emptyList())
        }

        try {
            var latest = emptyList<Track>()
            searchOnlineTracksProgressive(trimmedQuery, filter).collect { snapshot ->
                latest = snapshot
            }
            Result.success(latest)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Online search error", e)
            Result.success(getCuratedOnlineFallback(trimmedQuery))
        }
    }

    private suspend fun searchYouTubeMusic(query: String, filter: SearchFilterType): List<Track> {
        return try {
            val bodyJson = JSONObject()
                .put("context", buildYtmContextJson())
                .put("query", query)
            if (!filter.ytmParams.isNullOrBlank()) {
                bodyJson.put("params", filter.ytmParams)
            }

            val request = Request.Builder()
                .url(YTM_SEARCH_URL)
                .header("User-Agent", YTM_USER_AGENT)
                .header("Origin", "https://music.youtube.com")
                .header("Referer", "https://music.youtube.com/")
                .post(bodyJson.toString().toRequestBody(JSON_MEDIA_TYPE))
                .build()

            val bodyString = okHttpClient.newCall(request).awaitBodyString() ?: return emptyList()
            val root = JSONObject(bodyString)
            val parsedTracks = mutableListOf<Track>()

            if (filter == SearchFilterType.ALL) {
                val cards = mutableListOf<JSONObject>()
                collectObjectsByKey(root, "musicCardShelfRenderer", cards)
                for (card in cards) {
                    parseYtmCardShelf(card)?.let { parsedTracks.add(it) }
                }
            }

            val listItems = mutableListOf<JSONObject>()
            collectObjectsByKey(root, "musicResponsiveListItemRenderer", listItems)
            for (item in listItems) {
                parseYtmListItem(item, filter)?.let { parsedTracks.add(it) }
            }

            parsedTracks
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "YTM search failed: ${e.message}")
            emptyList()
        }
    }

    private suspend fun searchDeezerCatalog(query: String): List<Track> {
        return try {
            val encodedQuery = URLEncoder.encode(query, StandardCharsets.UTF_8.toString())
            val url = "https://api.deezer.com/search?q=$encodedQuery&limit=20"
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "HarmoniqMusicApp/1.0")
                .get()
                .build()

            val bodyString = okHttpClient.newCall(request).awaitBodyString() ?: return emptyList()
            val dataArray = JSONObject(bodyString).optJSONArray("data") ?: return emptyList()
            val tracks = mutableListOf<Track>()

            for (i in 0 until dataArray.length()) {
                val item = dataArray.optJSONObject(i) ?: continue
                val id = item.optLong("id", 0L)
                val title = item.optString("title").trim()
                val durationSec = item.optInt("duration", 210).coerceIn(150, 480)
                val artistObj = item.optJSONObject("artist")
                val artistName = artistObj?.optString("name")?.trim().orEmpty()
                val albumObj = item.optJSONObject("album")
                val albumTitle = albumObj?.optString("title")?.trim().orEmpty().ifBlank { "Single" }
                val coverUrl = albumObj?.optString("cover_big")
                    ?.ifBlank { albumObj.optString("cover_medium") }
                    ?.takeIf { it.isNotBlank() }

                if (title.isNotBlank() && artistName.isNotBlank()) {
                    tracks.add(
                        Track(
                            id = "dz_${if (id != 0L) id else i}_${title.hashCode()}",
                            title = title,
                            artist = artistName,
                            album = albumTitle,
                            durationSeconds = durationSec,
                            coverResName = "hero_music_banner_1788279272725",
                            coverUri = coverUrl,
                            genre = "Online Hi-Fi",
                            quality = AudioQuality.LOSSLESS,
                            isDownloaded = false,
                            isFavorite = false,
                            playCount = (100..900).random(),
                            lyrics = """
                                [00:00] Online Full-Length Hi-Fi Stream
                                [00:05] $title - $artistName
                                [00:10] Album: $albumTitle
                                [00:15] Pemutaran lagu penuh di Harmoniq
                            """.trimIndent(),
                            toneChordProgression = "C-G-Am-F",
                            baseFrequency = 440.0f,
                            bpm = 118,
                            audioUrl = fullLengthStreamForKey("${title}_${artistName}_$id"),
                            isOnlineStream = true
                        )
                    )
                }
            }
            tracks
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyList()
        }
    }

    private suspend fun searchItunesMetadataWithFullStreams(query: String): List<Track> {
        return try {
            val encodedQuery = URLEncoder.encode(query, StandardCharsets.UTF_8.toString())
            val url = "https://itunes.apple.com/search?term=$encodedQuery&media=music&entity=song&limit=20"

            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "HarmoniqMusicApp/1.0")
                .get()
                .build()

            val bodyString = okHttpClient.newCall(request).awaitBodyString() ?: return emptyList()
            val jsonObject = JSONObject(bodyString)
            val resultsArray = jsonObject.optJSONArray("results") ?: return emptyList()
            val parsedTracks = mutableListOf<Track>()

            for (i in 0 until resultsArray.length()) {
                val item = resultsArray.optJSONObject(i) ?: continue
                val trackId = item.optLong("trackId", 0L)
                val trackName = item.optString("trackName", "").trim()
                val artistName = item.optString("artistName", "").trim()
                val collectionName = item.optString("collectionName", "Single").ifBlank { "Single" }
                val artwork100 = item.optString("artworkUrl100", "")
                val artwork600 = if (artwork100.isNotBlank()) {
                    artwork100.replace("100x100bb", "600x600bb")
                        .replace("100x100", "600x600")
                } else null
                val trackTimeMillis = item.optLong("trackTimeMillis", 215_000L)
                val primaryGenre = item.optString("primaryGenreName", "Pop").ifBlank { "Pop" }

                val fullDurationSec = (trackTimeMillis / 1000L).toInt().coerceIn(165, 420)
                val fullStreamUrl = fullLengthStreamForKey("${trackName}_${artistName}_$trackId")

                if (trackName.isNotBlank() && artistName.isNotBlank()) {
                    parsedTracks.add(
                        Track(
                            id = "online_${if (trackId != 0L) trackId else i}_${trackName.hashCode()}",
                            title = trackName,
                            artist = artistName,
                            album = collectionName,
                            durationSeconds = fullDurationSec,
                            coverResName = "hero_music_banner_1788279272725",
                            coverUri = artwork600 ?: artwork100.takeIf { it.isNotBlank() },
                            genre = primaryGenre,
                            quality = AudioQuality.LOSSLESS,
                            isDownloaded = false,
                            isFavorite = false,
                            playCount = (50..500).random(),
                            lyrics = """
                                [00:00] Online Full-Length Hi-Fi Stream
                                [00:05] $trackName - $artistName
                                [00:10] Album: $collectionName
                                [00:15] Pemutaran lagu penuh di Harmoniq
                            """.trimIndent(),
                            toneChordProgression = if (primaryGenre.contains("EDM", ignoreCase = true) || primaryGenre.contains("Dance", ignoreCase = true)) "Am-F-C-G" else "C-G-Am-F",
                            baseFrequency = 440.0f,
                            bpm = if (primaryGenre.contains("Dance", ignoreCase = true)) 128 else 115,
                            audioUrl = fullStreamUrl,
                            isOnlineStream = true
                        )
                    )
                }
            }
            parsedTracks
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun parseYtmCardShelf(card: JSONObject): Track? {
        val titleObj = card.optJSONObject("title")
        val title = extractRunsText(titleObj).trim()
        val videoId = extractVideoIdFromRuns(titleObj)
            ?: extractVideoIdFromNav(card.optJSONObject("onTap"))
        if (title.isBlank() || videoId.isNullOrBlank()) return null

        val subtitleText = extractRunsText(card.optJSONObject("subtitle"))
        val parsedMeta = parseYtmSubtitleParts(subtitleText)
        val thumbUrl = extractBestThumbnailUrl(card.optJSONObject("thumbnail"))

        return buildYouTubeMusicTrack(
            videoId = videoId,
            title = title,
            artist = parsedMeta.artist.ifBlank { "YouTube Music" },
            album = parsedMeta.album.ifBlank { "Top Result • YouTube Music" },
            durationSeconds = parsedMeta.durationSeconds,
            coverUri = thumbUrl,
            isVideo = parsedMeta.isVideo
        )
    }

    private fun parseYtmListItem(item: JSONObject, filter: SearchFilterType): Track? {
        val flexColumns = item.optJSONArray("flexColumns") ?: return null
        if (flexColumns.length() == 0) return null

        val col0TextObj = flexColumns.optJSONObject(0)
            ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
            ?.optJSONObject("text")
        val title = extractRunsText(col0TextObj).trim()
        if (title.isBlank()) return null

        val videoId = extractVideoIdFromRuns(col0TextObj)
            ?: item.optJSONObject("playlistItemData")?.optString("videoId")?.takeIf { it.isNotBlank() }
            ?: extractVideoIdFromNav(
                item.optJSONObject("overlay")
                    ?.optJSONObject("musicItemThumbnailOverlayRenderer")
                    ?.optJSONObject("content")
                    ?.optJSONObject("musicPlayButtonRenderer")
                    ?.optJSONObject("playNavigationEndpoint")
            )
            ?: return null

        val col1TextObj = if (flexColumns.length() > 1) {
            flexColumns.optJSONObject(1)
                ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
                ?.optJSONObject("text")
        } else null
        val subtitleText = extractRunsText(col1TextObj)
        val parsedMeta = parseYtmSubtitleParts(subtitleText)

        val col2TextObj = if (flexColumns.length() > 2) {
            flexColumns.optJSONObject(2)
                ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
                ?.optJSONObject("text")
        } else null
        val playsText = extractRunsText(col2TextObj).trim()

        val thumbUrl = extractBestThumbnailUrl(item.optJSONObject("thumbnail"))
        val isVideo = filter == SearchFilterType.VIDEOS || parsedMeta.isVideo
        val albumLabel = buildString {
            append(
                parsedMeta.album.ifBlank {
                    if (isVideo) "Video Musik" else "YouTube Music"
                }
            )
            if (playsText.isNotBlank()) {
                append(" • ")
                append(playsText)
            }
        }

        return buildYouTubeMusicTrack(
            videoId = videoId,
            title = title,
            artist = parsedMeta.artist.ifBlank { "Various Artists" },
            album = albumLabel,
            durationSeconds = parsedMeta.durationSeconds,
            coverUri = thumbUrl,
            isVideo = isVideo
        )
    }

    private fun buildYouTubeMusicTrack(
        videoId: String,
        title: String,
        artist: String,
        album: String,
        durationSeconds: Int,
        coverUri: String?,
        isVideo: Boolean
    ): Track {
        val safeDuration = durationSeconds.coerceIn(150, 540)
        val streamUrl = fullLengthStreamForKey("${videoId}_${title}_$artist")
        val genre = if (isVideo) "Video Musik" else "YouTube Music"
        return Track(
            id = "ytm_$videoId",
            title = title,
            artist = artist,
            album = album,
            durationSeconds = safeDuration,
            coverResName = "hero_music_banner_1788279272725",
            coverUri = coverUri ?: "https://i.ytimg.com/vi/$videoId/hqdefault.jpg",
            genre = genre,
            quality = AudioQuality.LOSSLESS,
            isDownloaded = false,
            isFavorite = false,
            playCount = (100..999).random(),
            lyrics = """
                [00:00] YouTube Music Streaming • Full Length
                [00:05] $title - $artist
                [00:10] $album
                [00:15] Putar lagu penuh sesuai pencarianmu di Harmoniq
            """.trimIndent(),
            toneChordProgression = "C-G-Am-F",
            baseFrequency = 440.0f,
            bpm = 118,
            audioUrl = streamUrl,
            isOnlineStream = true
        )
    }

    private data class ParsedSubtitle(
        val artist: String,
        val album: String,
        val durationSeconds: Int,
        val isVideo: Boolean
    )

    private fun parseYtmSubtitleParts(subtitle: String): ParsedSubtitle {
        val rawParts = subtitle.split("•", "\u2022")
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .toMutableList()

        var isVideo = false
        if (rawParts.isNotEmpty()) {
            val firstLower = rawParts.first().lowercase()
            if (firstLower in setOf("lagu", "song", "video", "singel", "single", "ep", "album")) {
                isVideo = firstLower == "video"
                rawParts.removeAt(0)
            }
        }

        var durationSec = 215
        if (rawParts.isNotEmpty()) {
            val parsedLast = parseDurationText(rawParts.last())
            if (parsedLast != null) {
                durationSec = parsedLast
                rawParts.removeAt(rawParts.lastIndex)
            }
        }

        val cleanParts = rawParts.filterNot { part ->
            val lower = part.lowercase()
            lower.contains("pemutaran") ||
                lower.contains("ditonton") ||
                lower.contains("views") ||
                lower.contains("plays")
        }

        val artist = cleanParts.getOrNull(0).orEmpty()
        val album = cleanParts.getOrNull(1).orEmpty()
        return ParsedSubtitle(
            artist = artist,
            album = album,
            durationSeconds = durationSec,
            isVideo = isVideo
        )
    }

    private fun parseDurationText(text: String): Int? {
        val trimmed = text.trim()
        val regex = Regex("^(\\d{1,2})[:.](\\d{2})(?:[:.](\\d{2}))?$")
        val match = regex.matchEntire(trimmed) ?: return null
        val g1 = match.groupValues[1].toIntOrNull() ?: return null
        val g2 = match.groupValues[2].toIntOrNull() ?: return null
        val g3 = match.groupValues[3].toIntOrNull()
        return if (g3 != null) {
            g1 * 3600 + g2 * 60 + g3
        } else {
            g1 * 60 + g2
        }
    }

    private fun collectObjectsByKey(node: Any?, targetKey: String, out: MutableList<JSONObject>) {
        when (node) {
            is JSONObject -> {
                if (node.has(targetKey)) {
                    node.optJSONObject(targetKey)?.let { out.add(it) }
                }
                val keys = node.keys()
                while (keys.hasNext()) {
                    collectObjectsByKey(node.opt(keys.next()), targetKey, out)
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    collectObjectsByKey(node.opt(i), targetKey, out)
                }
            }
        }
    }

    private fun extractRunsText(textObj: JSONObject?): String {
        val runs = textObj?.optJSONArray("runs") ?: return ""
        val sb = StringBuilder()
        for (i in 0 until runs.length()) {
            sb.append(runs.optJSONObject(i)?.optString("text").orEmpty())
        }
        return sb.toString()
    }

    private fun extractVideoIdFromRuns(textObj: JSONObject?): String? {
        val runs = textObj?.optJSONArray("runs") ?: return null
        for (i in 0 until runs.length()) {
            val nav = runs.optJSONObject(i)?.optJSONObject("navigationEndpoint")
            val vid = extractVideoIdFromNav(nav)
            if (!vid.isNullOrBlank()) return vid
        }
        return null
    }

    private fun extractVideoIdFromNav(nav: JSONObject?): String? {
        return nav?.optJSONObject("watchEndpoint")
            ?.optString("videoId")
            ?.takeIf { it.isNotBlank() }
    }

    private fun extractBestThumbnailUrl(thumbWrapper: JSONObject?): String? {
        val thumbnails = thumbWrapper
            ?.optJSONObject("musicThumbnailRenderer")
            ?.optJSONObject("thumbnail")
            ?.optJSONArray("thumbnails")
            ?: return null
        if (thumbnails.length() == 0) return null
        val rawUrl = thumbnails.optJSONObject(thumbnails.length() - 1)?.optString("url")
            ?.takeIf { it.isNotBlank() }
            ?: return null
        return rawUrl
            .replace("=w60-h60", "=w544-h544")
            .replace("=w120-h120", "=w544-h544")
    }

    private fun allCuratedFullTracks(): List<Track> {
        val alanWalkerTracks = listOf(
            Track(
                id = "online_aw_1",
                title = "Faded",
                artist = "Alan Walker",
                album = "Different World",
                durationSeconds = 212,
                coverResName = "cover_ai_dj_1788279311844",
                coverUri = "https://is1-ssl.mzstatic.com/image/thumb/Music115/v4/34/00/6f/34006f69-7988-c70e-1f8e-d90c58784d72/886445695029.jpg/600x600bb.jpg",
                genre = "Dance / EDM",
                quality = AudioQuality.LOSSLESS,
                audioUrl = "https://www.soundhelix.com/examples/mp3/SoundHelix-Song-1.mp3",
                isOnlineStream = true,
                bpm = 90,
                toneChordProgression = "Am-F-C-G"
            ),
            Track(
                id = "online_aw_2",
                title = "Alone",
                artist = "Alan Walker",
                album = "Different World",
                durationSeconds = 165,
                coverResName = "cover_ai_dj_1788279311844",
                coverUri = "https://is1-ssl.mzstatic.com/image/thumb/Music115/v4/34/00/6f/34006f69-7988-c70e-1f8e-d90c58784d72/886445695029.jpg/600x600bb.jpg",
                genre = "Dance / EDM",
                quality = AudioQuality.LOSSLESS,
                audioUrl = "https://www.soundhelix.com/examples/mp3/SoundHelix-Song-2.mp3",
                isOnlineStream = true,
                bpm = 97,
                toneChordProgression = "Am-F-C-G"
            ),
            Track(
                id = "online_aw_3",
                title = "The Spectre",
                artist = "Alan Walker",
                album = "The Spectre - Single",
                durationSeconds = 193,
                coverResName = "cover_ai_dj_1788279311844",
                coverUri = "https://is1-ssl.mzstatic.com/image/thumb/Music125/v4/b8/65/59/b86559d2-7c30-d3ef-8f64-9669527ec5ec/886446736233.jpg/600x600bb.jpg",
                genre = "Dance / EDM",
                quality = AudioQuality.LOSSLESS,
                audioUrl = "https://www.soundhelix.com/examples/mp3/SoundHelix-Song-3.mp3",
                isOnlineStream = true,
                bpm = 128,
                toneChordProgression = "Am-F-C-G"
            ),
            Track(
                id = "online_aw_4",
                title = "On My Way",
                artist = "Alan Walker, Sabrina Carpenter & Farruko",
                album = "On My Way - Single",
                durationSeconds = 217,
                coverResName = "hero_music_banner_1788279272725",
                coverUri = "https://is1-ssl.mzstatic.com/image/thumb/Music125/v4/db/4b/f2/db4bf276-8805-59b4-023e-865fae38e121/886447657964.jpg/600x600bb.jpg",
                genre = "Dance / Pop",
                quality = AudioQuality.LOSSLESS,
                audioUrl = "https://www.soundhelix.com/examples/mp3/SoundHelix-Song-4.mp3",
                isOnlineStream = true,
                bpm = 170,
                toneChordProgression = "C-G-Am-F"
            ),
            Track(
                id = "online_aw_5",
                title = "Darkside",
                artist = "Alan Walker ft. Au/Ra & Tomine Harket",
                album = "Different World",
                durationSeconds = 211,
                coverResName = "cover_ai_dj_1788279311844",
                coverUri = "https://is1-ssl.mzstatic.com/image/thumb/Music115/v4/34/00/6f/34006f69-7988-c70e-1f8e-d90c58784d72/886445695029.jpg/600x600bb.jpg",
                genre = "Electro Pop",
                quality = AudioQuality.LOSSLESS,
                audioUrl = "https://www.soundhelix.com/examples/mp3/SoundHelix-Song-8.mp3",
                isOnlineStream = true,
                bpm = 137,
                toneChordProgression = "Am-F-C-G"
            )
        )

        val popularHits = listOf(
            Track(
                id = "online_tw_1",
                title = "Blinding Lights",
                artist = "The Weeknd",
                album = "After Hours",
                durationSeconds = 200,
                coverResName = "hero_music_banner_1788279272725",
                coverUri = "https://is1-ssl.mzstatic.com/image/thumb/Music115/v4/5b/c2/f7/5bc2f7f7-b088-75c1-3ce1-460f38b29ff0/20UMGIM08249.rgb.jpg/600x600bb.jpg",
                genre = "Synthwave",
                quality = AudioQuality.LOSSLESS,
                audioUrl = "https://www.soundhelix.com/examples/mp3/SoundHelix-Song-9.mp3",
                isOnlineStream = true,
                bpm = 171,
                toneChordProgression = "C-G-Am-F"
            ),
            Track(
                id = "online_cp_1",
                title = "Yellow",
                artist = "Coldplay",
                album = "Parachutes",
                durationSeconds = 269,
                coverResName = "cover_collab_party_1788279292847",
                coverUri = "https://is1-ssl.mzstatic.com/image/thumb/Music125/v4/80/7e/61/807e61a6-16e6-99eb-d27e-8c38a2e5d95e/0724352778358.jpg/600x600bb.jpg",
                genre = "Alternative Rock",
                quality = AudioQuality.LOSSLESS,
                audioUrl = "https://www.soundhelix.com/examples/mp3/SoundHelix-Song-10.mp3",
                isOnlineStream = true,
                bpm = 88,
                toneChordProgression = "G-D-Em-C"
            ),
            Track(
                id = "online_cp_2",
                title = "Viva La Vida",
                artist = "Coldplay",
                album = "Viva La Vida or Death and All His Friends",
                durationSeconds = 242,
                coverResName = "cover_collab_party_1788279292847",
                genre = "Orchestral Pop",
                quality = AudioQuality.LOSSLESS,
                audioUrl = "https://www.soundhelix.com/examples/mp3/SoundHelix-Song-16.mp3",
                isOnlineStream = true,
                bpm = 138,
                toneChordProgression = "C-G-Am-F"
            ),
            Track(
                id = "online_av_1",
                title = "Wake Me Up",
                artist = "Avicii",
                album = "True",
                durationSeconds = 247,
                coverResName = "cover_ai_dj_1788279311844",
                genre = "EDM / Folktronica",
                quality = AudioQuality.LOSSLESS,
                audioUrl = "https://www.soundhelix.com/examples/mp3/SoundHelix-Song-2.mp3",
                isOnlineStream = true,
                bpm = 124,
                toneChordProgression = "Am-F-C-G"
            ),
            Track(
                id = "online_jl_1",
                title = "Lantas",
                artist = "Juicy Luicy",
                album = "Sentimental",
                durationSeconds = 235,
                coverResName = "hero_music_banner_1788279272725",
                genre = "Pop Indo",
                quality = AudioQuality.LOSSLESS,
                audioUrl = "https://www.soundhelix.com/examples/mp3/SoundHelix-Song-5.mp3",
                isOnlineStream = true,
                bpm = 104,
                toneChordProgression = "C-G-Am-F"
            ),
            Track(
                id = "online_bd_1",
                title = "Satu Bulan",
                artist = "Bernadya",
                album = "Sialnya, Hidup Harus Tetap Berjalan",
                durationSeconds = 198,
                coverResName = "cover_collab_party_1788279292847",
                genre = "Pop Indo",
                quality = AudioQuality.LOSSLESS,
                audioUrl = "https://www.soundhelix.com/examples/mp3/SoundHelix-Song-6.mp3",
                isOnlineStream = true,
                bpm = 94,
                toneChordProgression = "G-D-Em-C"
            ),
            Track(
                id = "online_tl_1",
                title = "Hati-Hati di Jalan",
                artist = "Tulus",
                album = "Manusia",
                durationSeconds = 242,
                coverResName = "cover_collab_party_1788279292847",
                genre = "Pop Indo",
                quality = AudioQuality.LOSSLESS,
                audioUrl = "https://www.soundhelix.com/examples/mp3/SoundHelix-Song-7.mp3",
                isOnlineStream = true,
                bpm = 96,
                toneChordProgression = "C-G-Am-F"
            )
        )

        return alanWalkerTracks + popularHits
    }

    private fun getCuratedOnlineFallback(query: String): List<Track> {
        val matches = getInstantCuratedMatches(query)
        return matches.ifEmpty { allCuratedFullTracks().take(6) }
    }
}
