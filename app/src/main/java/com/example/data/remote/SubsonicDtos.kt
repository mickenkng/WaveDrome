package com.example.data.remote

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class SubsonicEnvelope(
    @Json(name = "subsonic-response") val response: SubsonicResponse?
)

@JsonClass(generateAdapter = true)
data class SubsonicResponse(
    val status: String? = null,
    val version: String? = null,
    val type: String? = null,
    val serverVersion: String? = null,
    val openSubsonic: Boolean? = null,
    val error: SubsonicErrorDto? = null,
    val albumList2: AlbumList2Dto? = null,
    val album: AlbumDetailDto? = null,
    val artists: ArtistsIndexWrapperDto? = null,
    val artist: ArtistDetailDto? = null,
    val randomSongs: SongListDto? = null,
    val songsByGenre: SongListDto? = null,
    val genres: GenresWrapperDto? = null,
    val playlists: PlaylistsWrapperDto? = null,
    val playlist: PlaylistDetailDto? = null,
    val starred2: Starred2Dto? = null,
    val searchResult3: SearchResult3Dto? = null,
    val lyricsList: LyricsListDto? = null,
    val lyrics: LegacyLyricsDto? = null
)

@JsonClass(generateAdapter = true)
data class SubsonicErrorDto(
    val code: Int? = null,
    val message: String? = null
)

@JsonClass(generateAdapter = true)
data class AlbumList2Dto(
    val album: List<AlbumDto>? = null
)

@JsonClass(generateAdapter = true)
data class AlbumDto(
    val id: String,
    val name: String? = null,
    val title: String? = null,
    val artist: String? = null,
    val artistId: String? = null,
    val coverArt: String? = null,
    val songCount: Int? = null,
    val duration: Int? = null,
    val year: Int? = null,
    val genre: String? = null,
    val starred: String? = null
)

@JsonClass(generateAdapter = true)
data class AlbumDetailDto(
    val id: String,
    val name: String? = null,
    val title: String? = null,
    val artist: String? = null,
    val artistId: String? = null,
    val coverArt: String? = null,
    val songCount: Int? = null,
    val duration: Int? = null,
    val year: Int? = null,
    val genre: String? = null,
    val starred: String? = null,
    val song: List<SongDto>? = null
)

@JsonClass(generateAdapter = true)
data class SongListDto(
    val song: List<SongDto>? = null
)

@JsonClass(generateAdapter = true)
data class SongDto(
    val id: String,
    val title: String? = null,
    val album: String? = null,
    val albumId: String? = null,
    val artist: String? = null,
    val artistId: String? = null,
    val coverArt: String? = null,
    val duration: Int? = null,
    val track: Int? = null,
    val year: Int? = null,
    val genre: String? = null,
    val suffix: String? = null,
    val bitRate: Int? = null,
    val starred: String? = null
)

@JsonClass(generateAdapter = true)
data class ArtistsIndexWrapperDto(
    val index: List<ArtistIndexDto>? = null
)

@JsonClass(generateAdapter = true)
data class ArtistIndexDto(
    val name: String? = null,
    val artist: List<ArtistDto>? = null
)

@JsonClass(generateAdapter = true)
data class ArtistDto(
    val id: String,
    val name: String? = null,
    val coverArt: String? = null,
    val albumCount: Int? = null,
    val starred: String? = null
)

@JsonClass(generateAdapter = true)
data class ArtistDetailDto(
    val id: String,
    val name: String? = null,
    val coverArt: String? = null,
    val albumCount: Int? = null,
    val starred: String? = null,
    val album: List<AlbumDto>? = null
)

@JsonClass(generateAdapter = true)
data class GenresWrapperDto(
    val genre: List<GenreDto>? = null
)

@JsonClass(generateAdapter = true)
data class GenreDto(
    val value: String? = null,
    val songCount: Int? = null,
    val albumCount: Int? = null
)

@JsonClass(generateAdapter = true)
data class PlaylistsWrapperDto(
    val playlist: List<PlaylistDto>? = null
)

@JsonClass(generateAdapter = true)
data class PlaylistDto(
    val id: String,
    val name: String? = null,
    val comment: String? = null,
    val songCount: Int? = null,
    val duration: Int? = null,
    val coverArt: String? = null,
    val owner: String? = null
)

@JsonClass(generateAdapter = true)
data class PlaylistDetailDto(
    val id: String,
    val name: String? = null,
    val comment: String? = null,
    val songCount: Int? = null,
    val duration: Int? = null,
    val coverArt: String? = null,
    val owner: String? = null,
    val entry: List<SongDto>? = null
)

@JsonClass(generateAdapter = true)
data class Starred2Dto(
    val artist: List<ArtistDto>? = null,
    val album: List<AlbumDto>? = null,
    val song: List<SongDto>? = null
)

@JsonClass(generateAdapter = true)
data class SearchResult3Dto(
    val artist: List<ArtistDto>? = null,
    val album: List<AlbumDto>? = null,
    val song: List<SongDto>? = null
)

@JsonClass(generateAdapter = true)
data class LyricsListDto(
    val structuredLyrics: List<StructuredLyricsDto>? = null
)

@JsonClass(generateAdapter = true)
data class StructuredLyricsDto(
    val lang: String? = null,
    val synced: Boolean? = null,
    val line: List<LyricsLineDto>? = null
)

@JsonClass(generateAdapter = true)
data class LyricsLineDto(
    val start: Long? = null,
    val value: String? = null
)

@JsonClass(generateAdapter = true)
data class LegacyLyricsDto(
    val artist: String? = null,
    val title: String? = null,
    val value: String? = null
)
