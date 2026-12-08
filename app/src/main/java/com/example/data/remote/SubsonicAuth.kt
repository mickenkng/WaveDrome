package com.example.data.remote

import com.example.data.local.ServerProfileEntity
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.security.MessageDigest
import java.security.SecureRandom

object SubsonicAuth {
    private const val API_VERSION = "1.16.1"
    private const val CLIENT_NAME = "WaveDrome"
    private const val SALT_CHARS = "abcdefghijklmnopqrstuvwxyz0123456789"
    private val secureRandom = SecureRandom()

    fun normalizeAndValidateUrl(rawUrl: String): String? {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return null
        val withScheme = if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        ) {
            trimmed
        } else {
            "https://$trimmed"
        }
        val parsed = withScheme.toHttpUrlOrNull() ?: return null
        if (parsed.scheme != "http" && parsed.scheme != "https") return null
        if (parsed.host.isBlank()) return null
        return withScheme.trimEnd('/')
    }

    fun buildEndpointUrl(
        profile: ServerProfileEntity,
        endpoint: String,
        extraParams: Map<String, String> = emptyMap()
    ): HttpUrl {
        val base = (normalizeAndValidateUrl(profile.baseUrl)
            ?: throw IllegalArgumentException("Некорректный адрес сервера"))
        val parsedBase = base.toHttpUrlOrNull()
            ?: throw IllegalArgumentException("Некорректный адрес сервера")

        val builder = parsedBase.newBuilder()
            .addPathSegment("rest")
            .addPathSegment("$endpoint.view")
            .addQueryParameter("u", profile.username)
            .addQueryParameter("v", API_VERSION)
            .addQueryParameter("c", CLIENT_NAME)
            .addQueryParameter("f", "json")

        if (profile.useLegacyAuth) {
            builder.addQueryParameter("p", "enc:${toHex(profile.password.toByteArray(Charsets.UTF_8))}")
        } else {
            val salt = generateSalt()
            val token = md5Hex(profile.password + salt)
            builder.addQueryParameter("t", token)
            builder.addQueryParameter("s", salt)
        }

        extraParams.forEach { (k, v) ->
            builder.addQueryParameter(k, v)
        }

        return builder.build()
    }

    /**
     * Deterministic cover art auth params so Coil's memory & disk caches hit reliably.
     */
    fun buildCoverArtUrl(profile: ServerProfileEntity, coverArtId: String, size: Int = 600): String {
        val base = normalizeAndValidateUrl(profile.baseUrl) ?: return ""
        val parsedBase = base.toHttpUrlOrNull() ?: return ""
        val builder = parsedBase.newBuilder()
            .addPathSegment("rest")
            .addPathSegment("getCoverArt.view")
            .addQueryParameter("u", profile.username)
            .addQueryParameter("v", API_VERSION)
            .addQueryParameter("c", CLIENT_NAME)
            .addQueryParameter("id", coverArtId)
            .addQueryParameter("size", size.toString())

        if (profile.useLegacyAuth) {
            builder.addQueryParameter("p", "enc:${toHex(profile.password.toByteArray(Charsets.UTF_8))}")
        } else {
            val stableSalt = "wdcvr${profile.id}"
            val token = md5Hex(profile.password + stableSalt)
            builder.addQueryParameter("t", token)
            builder.addQueryParameter("s", stableSalt)
        }
        return builder.build().toString()
    }

    fun buildStreamUrl(profile: ServerProfileEntity, trackId: String, quality: com.example.model.AudioQuality): String {
        val params = buildMap {
            put("id", trackId)
            quality.maxBitRate?.let { put("maxBitRate", it.toString()) }
            quality.format?.let { put("format", it) }
        }
        return buildEndpointUrl(profile, "stream", params).toString()
    }

    /**
     * Build URL for permanent offline saving respecting chosen AudioQuality (Lossless FLAC, bitrate, or Raw Original).
     * Uses stream.view (same fast, reliable endpoint as Rolling Cache) because many Navidrome/Subsonic servers
     * disable download.view or restrict it separately from streaming permissions.
     */
    fun buildOfflineDownloadUrl(profile: ServerProfileEntity, trackId: String, quality: com.example.model.AudioQuality): String {
        return buildStreamUrl(profile, trackId, quality)
    }

    /**
     * Stable key for Media3 Rolling Cache that ignores per-request random salt/token and differentiates quality presets.
     */
    fun buildRollingCacheKey(serverId: Long, trackId: String, quality: com.example.model.AudioQuality): String {
        return "wd_s${serverId}_t${trackId}_q${quality.id}"
    }

    private fun generateSalt(length: Int = 12): String {
        val sb = StringBuilder(length)
        repeat(length) {
            sb.append(SALT_CHARS[secureRandom.nextInt(SALT_CHARS.length)])
        }
        return sb.toString()
    }

    private fun md5Hex(input: String): String {
        val digest = MessageDigest.getInstance("MD5").digest(input.toByteArray(Charsets.UTF_8))
        return toHex(digest)
    }

    private fun toHex(bytes: ByteArray): String {
        val sb = StringBuilder(bytes.size * 2)
        for (b in bytes) {
            sb.append(String.format("%02x", b))
        }
        return sb.toString()
    }
}
