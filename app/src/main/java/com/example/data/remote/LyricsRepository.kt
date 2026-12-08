package com.example.data.remote

import com.example.data.local.ServerProfileEntity
import com.example.model.LyricsData
import com.example.model.LyricsLine
import com.example.model.Track
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.abs

internal data class LrcLibCandidate(
    val trackName: String,
    val artistName: String,
    val albumName: String,
    val durationSec: Double?,
    val instrumental: Boolean,
    val plainLyrics: String?,
    val syncedLyrics: String?
)

internal sealed interface GeniusLookupResult {
    data class FoundLyrics(val lines: List<LyricsLine>, val songUrl: String) : GeniusLookupResult
    data class FoundUrlOnly(val songUrl: String) : GeniusLookupResult
    data class AuthError(val message: String) : GeniusLookupResult
    data class NetworkError(val message: String) : GeniusLookupResult
    data object NotFound : GeniusLookupResult
}

class LyricsRepository(
    private val subsonicRepository: SubsonicRepository
) {
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val memoryCache = ConcurrentHashMap<String, LyricsData>()

    fun clearCache() {
        memoryCache.clear()
    }

    fun buildGeniusSearchUrl(track: Track): String {
        val query = listOf(primaryArtist(track.artist), cleanTrackTitle(track.title))
            .filter { it.isNotBlank() }
            .joinToString(" ")
            .ifBlank { listOf(track.artist, track.title).filter { it.isNotBlank() }.joinToString(" ") }
        return HttpUrl.Builder()
            .scheme("https")
            .host("genius.com")
            .addPathSegment("search")
            .addQueryParameter("q", query)
            .build()
            .toString()
    }

    suspend fun getLyrics(
        profile: ServerProfileEntity?,
        track: Track,
        geniusApiToken: String = "",
        forceRefresh: Boolean = false
    ): LyricsData? = withContext(Dispatchers.IO) {
        val sanitizedToken = geniusApiToken.trim().replace("\n", "").replace("\r", "")
        val cacheKey = "${profile?.id ?: track.serverId}:${track.id}:g${sanitizedToken.isNotBlank()}"
        if (!forceRefresh) {
            memoryCache[cacheKey]?.let { return@withContext it }
        }

        val fallbackGeniusUrl = buildGeniusSearchUrl(track)

        // 1. OpenSubsonic getLyricsBySongId on user's server
        if (profile != null) {
            val structured = subsonicRepository.getStructuredLyrics(profile, track.id)
                ?.structuredLyrics
                ?.firstOrNull { !it.line.isNullOrEmpty() }
            if (structured != null) {
                val parsedLines = structured.line.orEmpty().mapNotNull { lineDto ->
                    val text = lineDto.value?.trim().orEmpty()
                    if (text.isEmpty()) null else LyricsLine(startMs = lineDto.start, text = text)
                }
                if (parsedLines.isNotEmpty()) {
                    val isSynced = structured.synced == true && parsedLines.any { it.startMs != null }
                    val result = LyricsData(
                        trackId = track.id,
                        lines = parsedLines,
                        isSynced = isSynced,
                        sourceLabel = "Сервер OpenSubsonic",
                        geniusUrl = fallbackGeniusUrl
                    )
                    memoryCache[cacheKey] = result
                    return@withContext result
                }
            }

            // 2. Legacy Subsonic getLyrics(artist, title)
            val legacyText = subsonicRepository.getLegacyLyrics(profile, track.artist, track.title)?.value
            if (!legacyText.isNullOrBlank()) {
                val parsed = parsePlainOrLrc(legacyText)
                if (parsed.first.isNotEmpty()) {
                    val result = LyricsData(
                        trackId = track.id,
                        lines = parsed.first,
                        isSynced = parsed.second,
                        sourceLabel = "Сервер Subsonic",
                        geniusUrl = fallbackGeniusUrl
                    )
                    memoryCache[cacheKey] = result
                    return@withContext result
                }
            }
        }

        // 3. LRCLIB (keyless open HTTPS API supporting synced LRC & plain lyrics)
        var lrcError: String? = null
        val lrcEntry = try {
            fetchFromLrcLib(track)
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            lrcError = "LRCLIB недоступен: ${e.localizedMessage ?: "ошибка сети"}"
            null
        } catch (e: Exception) {
            lrcError = "Ошибка LRCLIB: ${e.localizedMessage ?: "некорректный ответ"}"
            null
        }

        if (lrcEntry != null) {
            if (!lrcEntry.syncedLyrics.isNullOrBlank()) {
                val (lines, synced) = parsePlainOrLrc(lrcEntry.syncedLyrics)
                if (lines.isNotEmpty()) {
                    val result = LyricsData(
                        trackId = track.id,
                        lines = lines,
                        isSynced = synced,
                        sourceLabel = "LRCLIB • Синхронизировано",
                        geniusUrl = fallbackGeniusUrl
                    )
                    memoryCache[cacheKey] = result
                    return@withContext result
                }
            }
            if (!lrcEntry.plainLyrics.isNullOrBlank()) {
                val (lines, synced) = parsePlainOrLrc(lrcEntry.plainLyrics)
                if (lines.isNotEmpty()) {
                    val result = LyricsData(
                        trackId = track.id,
                        lines = lines,
                        isSynced = synced,
                        sourceLabel = "LRCLIB",
                        geniusUrl = fallbackGeniusUrl
                    )
                    memoryCache[cacheKey] = result
                    return@withContext result
                }
            }
            if (lrcEntry.instrumental) {
                val result = LyricsData(
                    trackId = track.id,
                    lines = listOf(LyricsLine(startMs = null, text = "♪ Инструментальная композиция ♪")),
                    isSynced = false,
                    sourceLabel = "LRCLIB • Инструментал",
                    geniusUrl = fallbackGeniusUrl
                )
                memoryCache[cacheKey] = result
                return@withContext result
            }
        }

        // 4. Optional Genius API fallback using user's own Client Access Token
        var exactGeniusUrl: String? = null
        var geniusError: String? = null
        if (sanitizedToken.isNotBlank()) {
            when (val geniusResult = fetchFromGeniusApi(track, sanitizedToken)) {
                is GeniusLookupResult.FoundLyrics -> {
                    val result = LyricsData(
                        trackId = track.id,
                        lines = geniusResult.lines,
                        isSynced = false,
                        sourceLabel = "Genius",
                        geniusUrl = geniusResult.songUrl
                    )
                    memoryCache[cacheKey] = result
                    return@withContext result
                }
                is GeniusLookupResult.FoundUrlOnly -> {
                    exactGeniusUrl = geniusResult.songUrl
                }
                is GeniusLookupResult.AuthError -> {
                    geniusError = geniusResult.message
                }
                is GeniusLookupResult.NetworkError -> {
                    geniusError = geniusResult.message
                }
                GeniusLookupResult.NotFound -> Unit
            }
        }

        // If Genius found an exact song page (even if HTML scraping was blocked), return it so button opens exact song
        if (exactGeniusUrl != null) {
            return@withContext LyricsData(
                trackId = track.id,
                lines = emptyList(),
                isSynced = false,
                sourceLabel = "Genius",
                geniusUrl = exactGeniusUrl
            )
        }

        // Surface genuine network/auth failures instead of silently showing "Not found"
        val combinedError = listOfNotNull(geniusError, lrcError).firstOrNull()
        if (combinedError != null) {
            throw IOException(combinedError)
        }

        null
    }

    private suspend fun fetchFromLrcLib(track: Track): LrcLibCandidate? {
        val rawTitle = track.title.trim()
        val rawArtist = track.artist.trim()
        if (rawTitle.isBlank()) return null

        val cleanedTitle = cleanTrackTitle(rawTitle)
        val cleanedArtist = primaryArtist(rawArtist)
        var lastException: Exception? = null

        // Step A: Exact /api/get when all required metadata is available
        if (rawArtist.isNotBlank() && track.album.isNotBlank() && track.durationSec > 0) {
            val url = HttpUrl.Builder()
                .scheme("https")
                .host("lrclib.net")
                .addPathSegment("api")
                .addPathSegment("get")
                .addQueryParameter("artist_name", rawArtist)
                .addQueryParameter("track_name", rawTitle)
                .addQueryParameter("album_name", track.album.trim())
                .addQueryParameter("duration", track.durationSec.toString())
                .build()
            try {
                executeLrcLibSingle(url)?.let { if (it.hasUsableContent()) return it }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastException = e
            }
        }

        // Step B: Structured /api/search with cleaned track_name + primary artist_name
        if (cleanedTitle.isNotBlank() && cleanedArtist.isNotBlank()) {
            val url = HttpUrl.Builder()
                .scheme("https")
                .host("lrclib.net")
                .addPathSegment("api")
                .addPathSegment("search")
                .addQueryParameter("track_name", cleanedTitle)
                .addQueryParameter("artist_name", cleanedArtist)
                .build()
            try {
                val list = executeLrcLibSearch(url)
                pickBestLrcLibCandidate(list, cleanedTitle, cleanedArtist, track.durationSec)?.let { return it }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastException = e
            }
        }

        // Step C: Free-text /api/search?q=<artist> <title> (handles feat., Cyrillic/translit, remasters, multi-artists)
        val freeQuery = listOf(cleanedArtist, cleanedTitle)
            .filter { it.isNotBlank() }
            .joinToString(" ")
        if (freeQuery.isNotBlank()) {
            val url = HttpUrl.Builder()
                .scheme("https")
                .host("lrclib.net")
                .addPathSegment("api")
                .addPathSegment("search")
                .addQueryParameter("q", freeQuery)
                .build()
            try {
                val list = executeLrcLibSearch(url)
                pickBestLrcLibCandidate(list, cleanedTitle, cleanedArtist, track.durationSec)?.let { return it }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastException = e
            }
        }

        // Step D: Fallback /api/search?q=<title> if artist tag was mismatched (require artist or duration match)
        if (cleanedTitle.isNotBlank() && cleanedTitle != freeQuery) {
            val url = HttpUrl.Builder()
                .scheme("https")
                .host("lrclib.net")
                .addPathSegment("api")
                .addPathSegment("search")
                .addQueryParameter("q", cleanedTitle)
                .build()
            try {
                val list = executeLrcLibSearch(url)
                val filtered = list.filter { candidate ->
                    val artistOk = cleanedArtist.isBlank() ||
                        tokensOverlap(candidate.artistName, cleanedArtist)
                    val durationOk = track.durationSec <= 0 ||
                        candidate.durationSec == null ||
                        abs(candidate.durationSec - track.durationSec) <= 10.0
                    artistOk && durationOk
                }
                pickBestLrcLibCandidate(filtered, cleanedTitle, cleanedArtist, track.durationSec)?.let { return it }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastException = e
            }
        }

        if (lastException != null) throw lastException
        return null
    }

    private suspend fun executeLrcLibSingle(url: HttpUrl): LrcLibCandidate? {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", LRCLIB_USER_AGENT)
            .header("Lrclib-Client", LRCLIB_USER_AGENT)
            .header("Accept", "application/json")
            .get()
            .build()

        return client.newCall(request).awaitResponse().use { response ->
            if (response.code == 404) return@use null
            if (!response.isSuccessful) {
                throw IOException("HTTP ${response.code}")
            }
            val body = response.body?.string()?.trim().orEmpty()
            if (body.isEmpty() || !body.startsWith("{")) return@use null
            parseLrcLibObject(JSONObject(body))
        }
    }

    private suspend fun executeLrcLibSearch(url: HttpUrl): List<LrcLibCandidate> {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", LRCLIB_USER_AGENT)
            .header("Lrclib-Client", LRCLIB_USER_AGENT)
            .header("Accept", "application/json")
            .get()
            .build()

        return client.newCall(request).awaitResponse().use { response ->
            if (response.code == 404) return@use emptyList()
            if (!response.isSuccessful) {
                throw IOException("HTTP ${response.code}")
            }
            val body = response.body?.string()?.trim().orEmpty()
            if (body.isEmpty() || !body.startsWith("[")) return@use emptyList()
            val array = JSONArray(body)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    add(parseLrcLibObject(obj))
                }
            }
        }
    }

    private fun parseLrcLibObject(obj: JSONObject): LrcLibCandidate {
        return LrcLibCandidate(
            trackName = obj.optString("trackName", ""),
            artistName = obj.optString("artistName", ""),
            albumName = obj.optString("albumName", ""),
            durationSec = if (obj.isNull("duration")) null else obj.optDouble("duration").takeIf { !it.isNaN() },
            instrumental = obj.optBoolean("instrumental", false),
            plainLyrics = if (obj.isNull("plainLyrics")) null else obj.optString("plainLyrics", "").ifBlank { null },
            syncedLyrics = if (obj.isNull("syncedLyrics")) null else obj.optString("syncedLyrics", "").ifBlank { null }
        )
    }

    private fun LrcLibCandidate.hasUsableContent(): Boolean =
        !syncedLyrics.isNullOrBlank() || !plainLyrics.isNullOrBlank() || instrumental

    private fun pickBestLrcLibCandidate(
        candidates: List<LrcLibCandidate>,
        cleanedTitle: String,
        cleanedArtist: String,
        durationSec: Int
    ): LrcLibCandidate? {
        val usable = candidates.filter { it.hasUsableContent() }
        if (usable.isEmpty()) return null

        val normTitle = normalizeForMatch(cleanedTitle)
        val normArtist = normalizeForMatch(cleanedArtist)

        return usable.maxByOrNull { c ->
            var score = 0
            if (!c.syncedLyrics.isNullOrBlank()) score += 40
            else if (!c.plainLyrics.isNullOrBlank()) score += 20
            else if (c.instrumental) score += 5

            val cTitle = normalizeForMatch(cleanTrackTitle(c.trackName))
            val cArtist = normalizeForMatch(primaryArtist(c.artistName))

            if (cTitle == normTitle && normTitle.isNotBlank()) score += 30
            else if (cTitle.contains(normTitle) || normTitle.contains(cTitle)) score += 12

            if (normArtist.isNotBlank()) {
                if (cArtist == normArtist) score += 30
                else if (tokensOverlap(c.artistName, cleanedArtist)) score += 15
            }

            if (durationSec > 0 && c.durationSec != null) {
                val diff = abs(c.durationSec - durationSec)
                score += when {
                    diff <= 2.5 -> 25
                    diff <= 6.0 -> 12
                    diff <= 15.0 -> 4
                    else -> -10
                }
            }
            score
        }
    }

    private suspend fun fetchFromGeniusApi(track: Track, accessToken: String): GeniusLookupResult {
        val cleanedTitle = cleanTrackTitle(track.title)
        val cleanedArtist = primaryArtist(track.artist)
        val query = listOf(cleanedArtist, cleanedTitle)
            .filter { it.isNotBlank() }
            .joinToString(" ")
            .ifBlank { track.title.trim() }
        if (query.isBlank()) return GeniusLookupResult.NotFound

        val searchUrl = HttpUrl.Builder()
            .scheme("https")
            .host("api.genius.com")
            .addPathSegment("search")
            .addQueryParameter("q", query)
            .build()

        val searchRequest = Request.Builder()
            .url(searchUrl)
            .header("Authorization", "Bearer $accessToken")
            .header("Accept", "application/json")
            .header("User-Agent", LRCLIB_USER_AGENT)
            .get()
            .build()

        val songUrl = try {
            client.newCall(searchRequest).awaitResponse().use { response ->
                if (response.code == 401 || response.code == 403) {
                    return GeniusLookupResult.AuthError(
                        "Неверный токен Genius API (HTTP ${response.code}). Проверьте ключ в Настройках."
                    )
                }
                if (!response.isSuccessful) {
                    return GeniusLookupResult.NetworkError("Genius API вернул ошибку HTTP ${response.code}")
                }
                val body = response.body?.string().orEmpty()
                selectBestGeniusSongUrl(body, cleanedTitle, cleanedArtist)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            return GeniusLookupResult.NetworkError("Genius API недоступен: ${e.localizedMessage ?: "ошибка сети"}")
        } catch (e: Exception) {
            return GeniusLookupResult.NetworkError("Ошибка разбора ответа Genius API")
        }

        if (songUrl == null || !songUrl.startsWith("https://genius.com/", ignoreCase = true)) {
            return GeniusLookupResult.NotFound
        }

        // Fetch song page HTML and extract text inside data-lyrics-container="true" blocks
        val pageRequest = Request.Builder()
            .url(songUrl)
            .header(
                "User-Agent",
                "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
            )
            .header("Accept", "text/html,application/xhtml+xml")
            .header("Accept-Language", "en-US,en;q=0.9,ru;q=0.8")
            .get()
            .build()

        return try {
            client.newCall(pageRequest).awaitResponse().use { response ->
                if (!response.isSuccessful) {
                    return@use GeniusLookupResult.FoundUrlOnly(songUrl)
                }
                val html = response.body?.string().orEmpty()
                val extracted = extractGeniusLyricsFromHtml(html)
                if (extracted.isNotEmpty()) {
                    GeniusLookupResult.FoundLyrics(
                        lines = extracted.map { LyricsLine(startMs = null, text = it) },
                        songUrl = songUrl
                    )
                } else {
                    GeniusLookupResult.FoundUrlOnly(songUrl)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            GeniusLookupResult.FoundUrlOnly(songUrl)
        }
    }

    private suspend fun Call.awaitResponse(): Response = suspendCancellableCoroutine { cont ->
        cont.invokeOnCancellation {
            runCatching { cancel() }
        }
        enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (cont.isActive) {
                    cont.resumeWithException(e)
                }
            }

            override fun onResponse(call: Call, response: Response) {
                if (cont.isActive) {
                    cont.resume(response)
                } else {
                    response.close()
                }
            }
        })
    }

    companion object {
        private const val LRCLIB_USER_AGENT = "WaveDrome v1.0 (https://wavedrome.app)"

        private val PARENS_NOISE_REGEX = Regex(
            """\s*[\(\[](?:feat\.?|ft\.?|featuring|remaster(?:ed)?|deluxe|bonus|live|explicit|clean|radio\s+edit|album\s+version|original\s+mix|mono|stereo|\d{4}[^\)\]]*)[^\)\]]*[\)\]]""",
            RegexOption.IGNORE_CASE
        )
        private val TRAILING_FEAT_REGEX = Regex(
            """\s+(?:feat\.?|ft\.?|featuring)\s+.+$""",
            RegexOption.IGNORE_CASE
        )
        private val ARTIST_SPLIT_REGEX = Regex(
            """\s*(?:,|;|&|\bx\b|\bfeat\.?\b|\bft\.?\b|\bfeaturing\b|/)\s*""",
            RegexOption.IGNORE_CASE
        )
        private val NON_WORD_REGEX = Regex("""[^\p{L}\p{Nd}\s]+""")
        private val MULTI_SPACE_REGEX = Regex("""\s+""")

        internal fun cleanTrackTitle(raw: String): String {
            val stripped = raw
                .replace(PARENS_NOISE_REGEX, "")
                .replace(TRAILING_FEAT_REGEX, "")
                .replace(MULTI_SPACE_REGEX, " ")
                .trim()
            return stripped.ifBlank { raw.trim() }
        }

        internal fun primaryArtist(raw: String): String {
            val first = raw.split(ARTIST_SPLIT_REGEX).firstOrNull()?.trim().orEmpty()
            return first.ifBlank { raw.trim() }
        }

        private fun normalizeForMatch(value: String): String =
            value.lowercase(Locale.ROOT)
                .replace(NON_WORD_REGEX, " ")
                .replace(MULTI_SPACE_REGEX, " ")
                .trim()

        private fun tokensOverlap(a: String, b: String): Boolean {
            val tokensA = normalizeForMatch(a).split(" ").filter { it.length >= 2 }.toSet()
            val tokensB = normalizeForMatch(b).split(" ").filter { it.length >= 2 }.toSet()
            if (tokensA.isEmpty() || tokensB.isEmpty()) return false
            return tokensA.any { it in tokensB }
        }

        internal fun selectBestGeniusSongUrl(
            jsonBody: String,
            cleanedTitle: String,
            cleanedArtist: String
        ): String? {
            if (jsonBody.isBlank()) return null
            val root = JSONObject(jsonBody)
            val hits = root.optJSONObject("response")?.optJSONArray("hits") ?: return null
            if (hits.length() == 0) return null

            val normTitle = normalizeForMatch(cleanedTitle)
            val normArtist = normalizeForMatch(cleanedArtist)

            var bestUrl: String? = null
            var bestScore = Int.MIN_VALUE

            for (i in 0 until hits.length()) {
                val hit = hits.optJSONObject(i) ?: continue
                if (hit.optString("type", "song") != "song") continue
                val result = hit.optJSONObject("result") ?: continue
                val url = result.optString("url", "")
                if (!url.startsWith("https://genius.com/", ignoreCase = true)) continue

                val hitTitle = normalizeForMatch(cleanTrackTitle(result.optString("title", "")))
                val hitArtist = normalizeForMatch(
                    result.optJSONObject("primary_artist")?.optString("name", "")
                        ?: result.optString("artist_names", "")
                )

                var score = hits.length() - i // slight preference for Genius's top ranking
                if (hitTitle == normTitle && normTitle.isNotBlank()) score += 40
                else if (normTitle.isNotBlank() && (hitTitle.contains(normTitle) || normTitle.contains(hitTitle))) score += 15

                if (normArtist.isNotBlank()) {
                    if (hitArtist == normArtist) score += 40
                    else if (tokensOverlap(hitArtist, normArtist)) score += 18
                }

                if (score > bestScore) {
                    bestScore = score
                    bestUrl = url
                }
            }
            return bestUrl
        }

        internal fun extractGeniusLyricsFromHtml(html: String): List<String> {
            if (html.isBlank()) return emptyList()
            val containerOpenRegex = Regex(
                """<div\b[^>]*data-lyrics-container\s*=\s*["']true["'][^>]*>""",
                RegexOption.IGNORE_CASE
            )
            val divTagRegex = Regex("""<(/?)div\b[^>]*>""", RegexOption.IGNORE_CASE)
            val excludeHeaderRegex = Regex(
                """<div\b[^>]*data-exclude-from-selection\s*=\s*["']true["'][^>]*>.*?</div>""",
                setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
            )
            val brRegex = Regex("""<br\s*/?>""", RegexOption.IGNORE_CASE)
            val htmlTagRegex = Regex("""<[^>]+>""")

            val collected = mutableListOf<String>()
            var searchFrom = 0
            while (searchFrom < html.length) {
                val openMatch = containerOpenRegex.find(html, searchFrom) ?: break
                var depth = 1
                var cursor = openMatch.range.last + 1
                var contentEnd = -1

                while (cursor < html.length && depth > 0) {
                    val tagMatch = divTagRegex.find(html, cursor) ?: break
                    val isClosing = tagMatch.groupValues[1] == "/"
                    if (isClosing) {
                        depth--
                        if (depth == 0) {
                            contentEnd = tagMatch.range.first
                            cursor = tagMatch.range.last + 1
                            break
                        }
                    } else {
                        depth++
                    }
                    cursor = tagMatch.range.last + 1
                }

                if (contentEnd <= openMatch.range.last) {
                    searchFrom = openMatch.range.last + 1
                    continue
                }

                val rawFragment = html.substring(openMatch.range.last + 1, contentEnd)
                val cleaned = rawFragment
                    .replace(excludeHeaderRegex, "")
                    .replace(brRegex, "\n")
                    .replace(htmlTagRegex, "")
                val decoded = decodeHtmlEntities(cleaned)
                decoded.lines()
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .forEach { collected.add(it) }

                searchFrom = cursor
            }
            return collected
        }

        internal fun decodeHtmlEntities(input: String): String {
            var text = input
                .replace("&amp;", "&")
                .replace("&quot;", "\"")
                .replace("&apos;", "'")
                .replace("&#x27;", "'")
                .replace("&#39;", "'")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&nbsp;", " ")

            text = Regex("""&#x([0-9a-fA-F]+);""").replace(text) { m ->
                val code = m.groupValues[1].toIntOrNull(16)
                if (code != null && code in 1..0xFFFF) code.toChar().toString() else m.value
            }
            text = Regex("""&#(\d+);""").replace(text) { m ->
                val code = m.groupValues[1].toIntOrNull()
                if (code != null && code in 1..0xFFFF) code.toChar().toString() else m.value
            }
            return text
        }

        internal fun parsePlainOrLrc(raw: String): Pair<List<LyricsLine>, Boolean> {
            val lrcRegex = Regex("""\[(\d{1,2}):(\d{2})(?:\.(\d{1,3}))?]""")
            val timedLines = mutableListOf<LyricsLine>()
            val rawLines = raw.lines()
            var foundTimestamp = false

            for (line in rawLines) {
                val matches = lrcRegex.findAll(line).toList()
                if (matches.isNotEmpty()) {
                    foundTimestamp = true
                    val cleanedText = line.replace(lrcRegex, "").trim()
                    if (cleanedText.isNotEmpty()) {
                        for (match in matches) {
                            val mins = match.groupValues[1].toLongOrNull() ?: 0L
                            val secs = match.groupValues[2].toLongOrNull() ?: 0L
                            val fracStr = match.groupValues[3]
                            val ms = when (fracStr.length) {
                                1 -> (fracStr.toLongOrNull() ?: 0L) * 100L
                                2 -> (fracStr.toLongOrNull() ?: 0L) * 10L
                                3 -> fracStr.toLongOrNull() ?: 0L
                                else -> 0L
                            }
                            timedLines.add(
                                LyricsLine(
                                    startMs = mins * 60_000L + secs * 1_000L + ms,
                                    text = cleanedText
                                )
                            )
                        }
                    }
                }
            }

            if (foundTimestamp && timedLines.isNotEmpty()) {
                return timedLines.sortedBy { it.startMs ?: 0L } to true
            }

            val plainLines = rawLines
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .map { LyricsLine(startMs = null, text = it) }
            return plainLines to false
        }
    }
}
