package com.example.data.remote

import com.example.data.local.ServerProfileEntity
import com.example.model.Album
import com.example.model.AlbumDetail
import com.example.model.AlbumSortType
import com.example.model.Artist
import com.example.model.ArtistDetail
import com.example.model.Playlist
import com.example.model.PlaylistDetail
import com.example.model.SearchResults
import com.example.model.ServerInfo
import com.example.model.ShowcaseData
import com.example.model.StarredCollection
import com.example.model.Track
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

class SubsonicRepository(
    private val apiClient: SubsonicApiClient
) {
    val downloadClient get() = apiClient.downloadClient

    suspend fun ping(profile: ServerProfileEntity): ServerInfo {
        val response = apiClient.execute(profile, "ping")
        return ServerInfo(
            apiVersion = response.version ?: "1.16.1",
            serverType = response.type,
            serverVersion = response.serverVersion,
            isOpenSubsonic = response.openSubsonic == true
        )
    }

    suspend fun getShowcase(profile: ServerProfileEntity): ShowcaseData = coroutineScope {
        val newestDeferred = async { runCatching { getAlbums(profile, AlbumSortType.NEWEST, 12) }.getOrDefault(emptyList()) }
        val randomDeferred = async { runCatching { getAlbums(profile, AlbumSortType.RANDOM, 12) }.getOrDefault(emptyList()) }
        val recentDeferred = async { runCatching { getAlbums(profile, AlbumSortType.RECENT, 12) }.getOrDefault(emptyList()) }
        val frequentDeferred = async { runCatching { getAlbums(profile, AlbumSortType.FREQUENT, 12) }.getOrDefault(emptyList()) }

        val newest = newestDeferred.await()
        val random = randomDeferred.await()
        val recent = recentDeferred.await()
        val frequent = frequentDeferred.await()

        if (newest.isEmpty() && random.isEmpty() && recent.isEmpty() && frequent.isEmpty()) {
            // Verify connectivity explicitly so caller receives a real network error if server is unreachable
            ping(profile)
        }
        ShowcaseData(newest = newest, random = random, recent = recent, frequent = frequent)
    }

    suspend fun getAlbums(
        profile: ServerProfileEntity,
        sort: AlbumSortType,
        size: Int = 40,
        offset: Int = 0
    ): List<Album> {
        val response = apiClient.execute(
            profile,
            "getAlbumList2",
            mapOf("type" to sort.apiType, "size" to size.toString(), "offset" to offset.toString())
        )
        return response.albumList2?.album.orEmpty().map { it.toDomain(profile.id) }
    }

    suspend fun getAlbumDetail(profile: ServerProfileEntity, albumId: String): AlbumDetail {
        val response = apiClient.execute(profile, "getAlbum", mapOf("id" to albumId))
        val dto = response.album ?: throw SubsonicApiException("Альбом не найден")
        val album = Album(
            id = dto.id,
            name = dto.name ?: dto.title ?: "Без названия",
            artist = dto.artist ?: "Неизвестный исполнитель",
            artistId = dto.artistId.orEmpty(),
            coverArtId = dto.coverArt ?: dto.id,
            songCount = dto.songCount ?: dto.song?.size ?: 0,
            durationSec = dto.duration ?: 0,
            year = dto.year,
            genre = dto.genre,
            starred = !dto.starred.isNullOrBlank(),
            serverId = profile.id
        )
        val tracks = dto.song.orEmpty().map { it.toDomain(profile.id) }
        return AlbumDetail(album = album, tracks = tracks)
    }

    suspend fun getArtists(profile: ServerProfileEntity): List<Artist> {
        val response = apiClient.execute(profile, "getArtists")
        return response.artists?.index.orEmpty()
            .flatMap { it.artist.orEmpty() }
            .map { it.toDomain() }
    }

    suspend fun getArtistDetail(profile: ServerProfileEntity, artistId: String): ArtistDetail {
        val response = apiClient.execute(profile, "getArtist", mapOf("id" to artistId))
        val dto = response.artist ?: throw SubsonicApiException("Исполнитель не найден")
        val artist = Artist(
            id = dto.id,
            name = dto.name ?: "Неизвестный исполнитель",
            coverArtId = dto.coverArt,
            albumCount = dto.albumCount ?: dto.album?.size ?: 0,
            starred = !dto.starred.isNullOrBlank()
        )
        val albums = dto.album.orEmpty().map { it.toDomain(profile.id) }
        return ArtistDetail(artist = artist, albums = albums)
    }

    suspend fun getRandomSongs(profile: ServerProfileEntity, size: Int = 40, genre: String? = null): List<Track> {
        val params = buildMap {
            put("size", size.toString())
            if (!genre.isNullOrBlank()) put("genre", genre)
        }
        val response = apiClient.execute(profile, "getRandomSongs", params)
        return response.randomSongs?.song.orEmpty().map { it.toDomain(profile.id) }
    }

    suspend fun getSongsByGenre(profile: ServerProfileEntity, genre: String, count: Int = 50): List<Track> {
        val response = apiClient.execute(
            profile,
            "getSongsByGenre",
            mapOf("genre" to genre, "count" to count.toString())
        )
        return response.songsByGenre?.song.orEmpty().map { it.toDomain(profile.id) }
    }

    suspend fun getGenres(profile: ServerProfileEntity): List<String> {
        val response = apiClient.execute(profile, "getGenres")
        return response.genres?.genre.orEmpty()
            .sortedByDescending { it.songCount ?: 0 }
            .mapNotNull { it.value?.takeIf { g -> g.isNotBlank() } }
            .take(20)
    }

    suspend fun getPlaylists(profile: ServerProfileEntity): List<Playlist> {
        val response = apiClient.execute(profile, "getPlaylists")
        return response.playlists?.playlist.orEmpty().map { it.toDomain() }
    }

    suspend fun getPlaylistDetail(profile: ServerProfileEntity, playlistId: String): PlaylistDetail {
        val response = apiClient.execute(profile, "getPlaylist", mapOf("id" to playlistId))
        val dto = response.playlist ?: throw SubsonicApiException("Плейлист не найден")
        val playlist = Playlist(
            id = dto.id,
            name = dto.name ?: "Без названия",
            comment = dto.comment,
            songCount = dto.songCount ?: dto.entry?.size ?: 0,
            durationSec = dto.duration ?: 0,
            coverArtId = dto.coverArt,
            owner = dto.owner
        )
        val tracks = dto.entry.orEmpty().map { it.toDomain(profile.id) }
        return PlaylistDetail(playlist = playlist, tracks = tracks)
    }

    suspend fun createPlaylist(profile: ServerProfileEntity, name: String): Playlist? {
        val response = apiClient.execute(profile, "createPlaylist", mapOf("name" to name.trim()))
        val dto = response.playlist ?: return null
        return Playlist(
            id = dto.id,
            name = dto.name ?: name.trim(),
            comment = dto.comment,
            songCount = dto.songCount ?: 0,
            durationSec = dto.duration ?: 0,
            coverArtId = dto.coverArt,
            owner = dto.owner
        )
    }

    suspend fun addTrackToPlaylist(profile: ServerProfileEntity, playlistId: String, songId: String) {
        apiClient.execute(
            profile,
            "updatePlaylist",
            mapOf("playlistId" to playlistId, "songIdToAdd" to songId)
        )
    }

    suspend fun getStarred(profile: ServerProfileEntity): StarredCollection {
        val response = apiClient.execute(profile, "getStarred2")
        val dto = response.starred2
        return StarredCollection(
            artists = dto?.artist.orEmpty().map { it.toDomain() },
            albums = dto?.album.orEmpty().map { it.toDomain(profile.id) },
            tracks = dto?.song.orEmpty().map { it.toDomain(profile.id) }
        )
    }

    suspend fun setStarred(
        profile: ServerProfileEntity,
        starred: Boolean,
        songId: String? = null,
        albumId: String? = null,
        artistId: String? = null
    ) {
        val params = buildMap {
            if (songId != null) put("id", songId)
            if (albumId != null) put("albumId", albumId)
            if (artistId != null) put("artistId", artistId)
        }
        apiClient.execute(profile, if (starred) "star" else "unstar", params)
    }

    suspend fun search(profile: ServerProfileEntity, query: String): SearchResults {
        val response = apiClient.execute(
            profile,
            "search3",
            mapOf(
                "query" to query.trim(),
                "artistCount" to "15",
                "albumCount" to "20",
                "songCount" to "35"
            )
        )
        val dto = response.searchResult3
        return SearchResults(
            artists = dto?.artist.orEmpty().map { it.toDomain() },
            albums = dto?.album.orEmpty().map { it.toDomain(profile.id) },
            tracks = dto?.song.orEmpty().map { it.toDomain(profile.id) }
        )
    }

    suspend fun scrobble(profile: ServerProfileEntity, songId: String, submission: Boolean) {
        runCatching {
            apiClient.execute(
                profile,
                "scrobble",
                mapOf(
                    "id" to songId,
                    "submission" to submission.toString(),
                    "time" to System.currentTimeMillis().toString()
                )
            )
        }
    }

    suspend fun getStructuredLyrics(profile: ServerProfileEntity, songId: String): LyricsListDto? {
        return runCatching {
            apiClient.execute(profile, "getLyricsBySongId", mapOf("id" to songId)).lyricsList
        }.getOrNull()
    }

    suspend fun getLegacyLyrics(profile: ServerProfileEntity, artist: String, title: String): LegacyLyricsDto? {
        return runCatching {
            apiClient.execute(
                profile,
                "getLyrics",
                mapOf("artist" to artist, "title" to title)
            ).lyrics
        }.getOrNull()
    }

    fun coverArtUrl(profile: ServerProfileEntity?, coverArtId: String?, size: Int = 600): String? {
        if (profile == null || coverArtId.isNullOrBlank()) return null
        return SubsonicAuth.buildCoverArtUrl(profile, coverArtId, size)
    }

    fun streamUrl(profile: ServerProfileEntity, trackId: String, quality: com.example.model.AudioQuality): String =
        SubsonicAuth.buildStreamUrl(profile, trackId, quality)

    fun offlineDownloadUrl(profile: ServerProfileEntity, trackId: String, quality: com.example.model.AudioQuality): String =
        SubsonicAuth.buildOfflineDownloadUrl(profile, trackId, quality)

    private fun AlbumDto.toDomain(serverId: Long) = Album(
        id = id,
        name = name ?: title ?: "Без названия",
        artist = artist ?: "Неизвестный исполнитель",
        artistId = artistId.orEmpty(),
        coverArtId = coverArt ?: id,
        songCount = songCount ?: 0,
        durationSec = duration ?: 0,
        year = year,
        genre = genre,
        starred = !starred.isNullOrBlank(),
        serverId = serverId
    )

    private fun SongDto.toDomain(serverId: Long) = Track(
        id = id,
        title = title ?: "Без названия",
        artist = artist ?: "Неизвестный исполнитель",
        artistId = artistId.orEmpty(),
        album = album.orEmpty(),
        albumId = albumId.orEmpty(),
        coverArtId = coverArt ?: albumId,
        durationSec = duration ?: 0,
        trackNumber = track ?: 0,
        year = year,
        genre = genre,
        suffix = suffix,
        bitRate = bitRate,
        starred = !starred.isNullOrBlank(),
        serverId = serverId
    )

    private fun ArtistDto.toDomain() = Artist(
        id = id,
        name = name ?: "Неизвестный исполнитель",
        coverArtId = coverArt,
        albumCount = albumCount ?: 0,
        starred = !starred.isNullOrBlank()
    )

    private fun PlaylistDto.toDomain() = Playlist(
        id = id,
        name = name ?: "Без названия",
        comment = comment,
        songCount = songCount ?: 0,
        durationSec = duration ?: 0,
        coverArtId = coverArt,
        owner = owner
    )
}
