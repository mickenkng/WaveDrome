package com.example.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.ServerProfileDao
import com.example.data.local.ServerProfileEntity
import com.example.data.offline.OfflineRepository
import com.example.data.remote.SubsonicRepository
import com.example.model.Album
import com.example.model.AlbumDetail
import com.example.model.AlbumSortType
import com.example.model.Artist
import com.example.model.ArtistDetail
import com.example.model.ConnectionStatus
import com.example.model.Playlist
import com.example.model.PlaylistDetail
import com.example.model.SearchResults
import com.example.model.ServerSyncState
import com.example.model.ShowcaseData
import com.example.model.StarredCollection
import com.example.model.Track
import com.example.model.UiState
import com.example.player.PlaybackController
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File

enum class TracksFilterMode(val label: String) {
    RANDOM("Случайные"),
    STARRED("Избранные"),
    GENRE("По жанру")
}

class LibraryViewModel(
    private val serverDao: ServerProfileDao,
    private val subsonicRepository: SubsonicRepository,
    private val offlineRepository: OfflineRepository,
    private val playbackController: PlaybackController
) : ViewModel() {

    private var currentProfile: ServerProfileEntity? = null

    private val _showcaseState = MutableStateFlow<UiState<ShowcaseData>>(UiState.Loading)
    val showcaseState: StateFlow<UiState<ShowcaseData>> = _showcaseState.asStateFlow()

    private val _isRefreshingShowcase = MutableStateFlow(false)
    val isRefreshingShowcase: StateFlow<Boolean> = _isRefreshingShowcase.asStateFlow()

    private val _albumSort = MutableStateFlow(AlbumSortType.NEWEST)
    val albumSort: StateFlow<AlbumSortType> = _albumSort.asStateFlow()

    private val _albumsState = MutableStateFlow<UiState<List<Album>>>(UiState.Loading)
    val albumsState: StateFlow<UiState<List<Album>>> = _albumsState.asStateFlow()

    private val _tracksFilter = MutableStateFlow(TracksFilterMode.RANDOM)
    val tracksFilter: StateFlow<TracksFilterMode> = _tracksFilter.asStateFlow()

    private val _genres = MutableStateFlow<List<String>>(emptyList())
    val genres: StateFlow<List<String>> = _genres.asStateFlow()

    private val _selectedGenre = MutableStateFlow<String?>(null)
    val selectedGenre: StateFlow<String?> = _selectedGenre.asStateFlow()

    private val _tracksState = MutableStateFlow<UiState<List<Track>>>(UiState.Loading)
    val tracksState: StateFlow<UiState<List<Track>>> = _tracksState.asStateFlow()

    private val _artistsState = MutableStateFlow<UiState<List<Artist>>>(UiState.Loading)
    val artistsState: StateFlow<UiState<List<Artist>>> = _artistsState.asStateFlow()

    private val _playlistsState = MutableStateFlow<UiState<List<Playlist>>>(UiState.Loading)
    val playlistsState: StateFlow<UiState<List<Playlist>>> = _playlistsState.asStateFlow()

    private val _favoritesState = MutableStateFlow<UiState<StarredCollection>>(UiState.Loading)
    val favoritesState: StateFlow<UiState<StarredCollection>> = _favoritesState.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _searchState = MutableStateFlow<UiState<SearchResults>>(UiState.Success(SearchResults()))
    val searchState: StateFlow<UiState<SearchResults>> = _searchState.asStateFlow()

    private val _albumDetailState = MutableStateFlow<UiState<AlbumDetail>>(UiState.Loading)
    val albumDetailState: StateFlow<UiState<AlbumDetail>> = _albumDetailState.asStateFlow()

    private val _artistDetailState = MutableStateFlow<UiState<ArtistDetail>>(UiState.Loading)
    val artistDetailState: StateFlow<UiState<ArtistDetail>> = _artistDetailState.asStateFlow()

    private val _playlistDetailState = MutableStateFlow<UiState<PlaylistDetail>>(UiState.Loading)
    val playlistDetailState: StateFlow<UiState<PlaylistDetail>> = _playlistDetailState.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private val _syncState = MutableStateFlow(ServerSyncState())
    val syncState: StateFlow<ServerSyncState> = _syncState.asStateFlow()

    private var searchJob: Job? = null

    init {
        viewModelScope.launch {
            serverDao.observeActive().collect { profile ->
                val changed = currentProfile?.id != profile?.id || currentProfile?.baseUrl != profile?.baseUrl
                currentProfile = profile
                if (profile != null) {
                    _syncState.value = _syncState.value.copy(lastSyncedAt = profile.lastSyncedAt)
                    if (changed) {
                        loadShowcase()
                        loadAlbums(_albumSort.value)
                        loadTracks()
                        loadFavorites()
                        loadPlaylists()
                        loadGenres()
                    }
                }
            }
        }
    }

    fun consumeSnackbar() {
        _snackbarMessage.value = null
    }

    fun resolveCoverModel(coverArtId: String?, localCoverPath: String? = null, size: Int = 500): Any? {
        if (!localCoverPath.isNullOrBlank()) {
            val file = File(localCoverPath)
            if (file.exists() && file.length() > 0L) return file
        }
        return subsonicRepository.coverArtUrl(currentProfile, coverArtId, size)
    }

    fun loadShowcase(isPullRefresh: Boolean = false) {
        val profile = currentProfile ?: return
        viewModelScope.launch {
            if (isPullRefresh) _isRefreshingShowcase.value = true else _showcaseState.value = UiState.Loading
            _syncState.value = _syncState.value.copy(status = ConnectionStatus.SYNCING, errorMessage = null)
            runCatching { subsonicRepository.getShowcase(profile) }
                .onSuccess {
                    val now = System.currentTimeMillis()
                    serverDao.updateLastSyncedAt(profile.id, now)
                    _showcaseState.value = UiState.Success(it)
                    _syncState.value = ServerSyncState(
                        status = ConnectionStatus.ONLINE,
                        lastSyncedAt = now,
                        errorMessage = null
                    )
                }
                .onFailure { err ->
                    val msg = err.message ?: "Сервер недоступен"
                    _showcaseState.value = UiState.Error(msg)
                    _syncState.value = _syncState.value.copy(
                        status = ConnectionStatus.OFFLINE,
                        errorMessage = msg
                    )
                }
            _isRefreshingShowcase.value = false
        }
    }

    /**
     * Forces a full library sync with the active Subsonic/Navidrome server and updates status + timestamp.
     */
    fun forceSyncAll() {
        val profile = currentProfile ?: return
        viewModelScope.launch {
            _syncState.value = _syncState.value.copy(status = ConnectionStatus.SYNCING, errorMessage = null)
            _isRefreshingShowcase.value = true
            val result = runCatching {
                subsonicRepository.ping(profile)
                coroutineScope {
                    val showcaseDef = async { subsonicRepository.getShowcase(profile) }
                    val albumsDef = async { runCatching { subsonicRepository.getAlbums(profile, _albumSort.value, size = 60) }.getOrNull() }
                    val artistsDef = async { runCatching { subsonicRepository.getArtists(profile) }.getOrNull() }
                    val playlistsDef = async { runCatching { subsonicRepository.getPlaylists(profile) }.getOrNull() }
                    val favoritesDef = async { runCatching { subsonicRepository.getStarred(profile) }.getOrNull() }
                    val genresDef = async { runCatching { subsonicRepository.getGenres(profile) }.getOrNull() }
                    val tracksDef = async { runCatching { subsonicRepository.getRandomSongs(profile, size = 50) }.getOrNull() }

                    _showcaseState.value = UiState.Success(showcaseDef.await())
                    albumsDef.await()?.let { _albumsState.value = UiState.Success(it) }
                    artistsDef.await()?.let { _artistsState.value = UiState.Success(it) }
                    playlistsDef.await()?.let { _playlistsState.value = UiState.Success(it) }
                    favoritesDef.await()?.let { _favoritesState.value = UiState.Success(it) }
                    genresDef.await()?.let { _genres.value = it }
                    tracksDef.await()?.let { _tracksState.value = UiState.Success(it) }
                }
            }
            _isRefreshingShowcase.value = false
            result.onSuccess {
                val now = System.currentTimeMillis()
                serverDao.updateLastSyncedAt(profile.id, now)
                _syncState.value = ServerSyncState(
                    status = ConnectionStatus.ONLINE,
                    lastSyncedAt = now,
                    errorMessage = null
                )
                _snackbarMessage.value = "Библиотека синхронизирована"
            }.onFailure { err ->
                val msg = err.message ?: "Нет связи с сервером"
                _syncState.value = _syncState.value.copy(
                    status = ConnectionStatus.OFFLINE,
                    errorMessage = msg
                )
                _snackbarMessage.value = "Ошибка синхронизации: $msg"
            }
        }
    }

    fun refreshRandomAlbums() {
        val profile = currentProfile ?: return
        val existing = (_showcaseState.value as? UiState.Success)?.data ?: return
        viewModelScope.launch {
            runCatching { subsonicRepository.getAlbums(profile, AlbumSortType.RANDOM, 12) }
                .onSuccess { randomAlbums ->
                    _showcaseState.value = UiState.Success(existing.copy(random = randomAlbums))
                }
        }
    }

    fun setAlbumSort(sort: AlbumSortType) {
        _albumSort.value = sort
        loadAlbums(sort)
    }

    fun loadAlbums(sort: AlbumSortType = _albumSort.value) {
        val profile = currentProfile ?: return
        viewModelScope.launch {
            _albumsState.value = UiState.Loading
            runCatching { subsonicRepository.getAlbums(profile, sort, size = 60) }
                .onSuccess { _albumsState.value = UiState.Success(it) }
                .onFailure { _albumsState.value = UiState.Error(it.message ?: "Ошибка загрузки альбомов") }
        }
    }

    fun setTracksFilter(mode: TracksFilterMode, genre: String? = _selectedGenre.value) {
        _tracksFilter.value = mode
        if (genre != null) _selectedGenre.value = genre
        loadTracks()
    }

    fun loadGenres() {
        val profile = currentProfile ?: return
        viewModelScope.launch {
            runCatching { subsonicRepository.getGenres(profile) }
                .onSuccess { list ->
                    _genres.value = list
                    if (_selectedGenre.value == null && list.isNotEmpty()) {
                        _selectedGenre.value = list.first()
                    }
                }
        }
    }

    fun loadTracks() {
        val profile = currentProfile ?: return
        viewModelScope.launch {
            _tracksState.value = UiState.Loading
            runCatching {
                when (_tracksFilter.value) {
                    TracksFilterMode.RANDOM -> subsonicRepository.getRandomSongs(profile, size = 50)
                    TracksFilterMode.STARRED -> subsonicRepository.getStarred(profile).tracks
                    TracksFilterMode.GENRE -> {
                        val g = _selectedGenre.value ?: _genres.value.firstOrNull()
                        if (g != null) subsonicRepository.getSongsByGenre(profile, g, count = 50)
                        else subsonicRepository.getRandomSongs(profile, size = 40)
                    }
                }
            }
                .onSuccess { _tracksState.value = UiState.Success(it) }
                .onFailure { _tracksState.value = UiState.Error(it.message ?: "Ошибка загрузки треков") }
        }
    }

    fun loadArtists() {
        val profile = currentProfile ?: return
        viewModelScope.launch {
            _artistsState.value = UiState.Loading
            runCatching { subsonicRepository.getArtists(profile) }
                .onSuccess { _artistsState.value = UiState.Success(it) }
                .onFailure { _artistsState.value = UiState.Error(it.message ?: "Ошибка загрузки исполнителей") }
        }
    }

    fun loadPlaylists() {
        val profile = currentProfile ?: return
        viewModelScope.launch {
            _playlistsState.value = UiState.Loading
            runCatching { subsonicRepository.getPlaylists(profile) }
                .onSuccess { _playlistsState.value = UiState.Success(it) }
                .onFailure { _playlistsState.value = UiState.Error(it.message ?: "Ошибка загрузки плейлистов") }
        }
    }

    fun createPlaylist(name: String) {
        val profile = currentProfile ?: return
        if (name.isBlank()) return
        viewModelScope.launch {
            runCatching { subsonicRepository.createPlaylist(profile, name) }
                .onSuccess {
                    _snackbarMessage.value = "Плейлист «${name.trim()}» создан"
                    loadPlaylists()
                }
                .onFailure { _snackbarMessage.value = it.message ?: "Не удалось создать плейлист" }
        }
    }

    fun addTrackToPlaylist(playlistId: String, playlistName: String, track: Track) {
        val profile = currentProfile ?: return
        viewModelScope.launch {
            runCatching { subsonicRepository.addTrackToPlaylist(profile, playlistId, track.id) }
                .onSuccess {
                    _snackbarMessage.value = "Добавлено в «$playlistName»"
                    loadPlaylists()
                }
                .onFailure { _snackbarMessage.value = it.message ?: "Не удалось добавить трек" }
        }
    }

    fun loadFavorites() {
        val profile = currentProfile ?: return
        viewModelScope.launch {
            _favoritesState.value = UiState.Loading
            runCatching { subsonicRepository.getStarred(profile) }
                .onSuccess { _favoritesState.value = UiState.Success(it) }
                .onFailure { _favoritesState.value = UiState.Error(it.message ?: "Ошибка загрузки избранного") }
        }
    }

    fun onSearchQueryChange(query: String) {
        _searchQuery.value = query
        searchJob?.cancel()
        if (query.isBlank()) {
            _searchState.value = UiState.Success(SearchResults())
            return
        }
        val profile = currentProfile ?: return
        searchJob = viewModelScope.launch {
            delay(320L)
            _searchState.value = UiState.Loading
            runCatching { subsonicRepository.search(profile, query) }
                .onSuccess { _searchState.value = UiState.Success(it) }
                .onFailure { _searchState.value = UiState.Error(it.message ?: "Ошибка поиска") }
        }
    }

    /**
     * Loads album details online when reachable, or falls back seamlessly to saved offline album data!
     */
    fun loadAlbumDetail(albumId: String, preferOffline: Boolean = false) {
        viewModelScope.launch {
            _albumDetailState.value = UiState.Loading
            if (preferOffline) {
                val offline = offlineRepository.getOfflineAlbumDetail(albumId)
                if (offline != null) {
                    _albumDetailState.value = UiState.Success(offline)
                    return@launch
                }
            }
            val profile = currentProfile
            if (profile != null) {
                val online = runCatching { subsonicRepository.getAlbumDetail(profile, albumId) }
                if (online.isSuccess) {
                    _albumDetailState.value = UiState.Success(online.getOrThrow())
                    return@launch
                }
            }
            val fallbackOffline = offlineRepository.getOfflineAlbumDetail(albumId)
            if (fallbackOffline != null) {
                _albumDetailState.value = UiState.Success(fallbackOffline)
            } else {
                _albumDetailState.value = UiState.Error("Не удалось загрузить альбом (нет связи с сервером)")
            }
        }
    }

    fun loadArtistDetail(artistId: String) {
        val profile = currentProfile ?: return
        viewModelScope.launch {
            _artistDetailState.value = UiState.Loading
            runCatching { subsonicRepository.getArtistDetail(profile, artistId) }
                .onSuccess { _artistDetailState.value = UiState.Success(it) }
                .onFailure { _artistDetailState.value = UiState.Error(it.message ?: "Ошибка загрузки исполнителя") }
        }
    }

    fun loadPlaylistDetail(playlistId: String) {
        val profile = currentProfile ?: return
        viewModelScope.launch {
            _playlistDetailState.value = UiState.Loading
            runCatching { subsonicRepository.getPlaylistDetail(profile, playlistId) }
                .onSuccess { _playlistDetailState.value = UiState.Success(it) }
                .onFailure { _playlistDetailState.value = UiState.Error(it.message ?: "Ошибка загрузки плейлиста") }
        }
    }

    fun playRandomMix() {
        val profile = currentProfile ?: return
        viewModelScope.launch {
            runCatching { subsonicRepository.getRandomSongs(profile, size = 40) }
                .onSuccess { songs ->
                    if (songs.isNotEmpty()) {
                        playbackController.playTracks(songs, 0)
                    } else {
                        _snackbarMessage.value = "На сервере не найдено треков"
                    }
                }
                .onFailure { _snackbarMessage.value = it.message ?: "Сервер недоступен" }
        }
    }

    fun playFavoritesMix() {
        val profile = currentProfile ?: return
        viewModelScope.launch {
            runCatching { subsonicRepository.getStarred(profile).tracks }
                .onSuccess { songs ->
                    if (songs.isNotEmpty()) {
                        playbackController.playTracks(songs, 0, shuffle = true)
                    } else {
                        _snackbarMessage.value = "В избранном пока нет треков"
                    }
                }
                .onFailure { _snackbarMessage.value = it.message ?: "Сервер недоступен" }
        }
    }

    fun toggleStarTrack(track: Track) {
        val profile = currentProfile ?: return
        val targetStarred = !track.starred
        applyTrackStarLocally(track.id, targetStarred)
        playbackController.updateStarredState(track.id, targetStarred)

        viewModelScope.launch {
            runCatching {
                subsonicRepository.setStarred(profile, starred = targetStarred, songId = track.id)
            }.onSuccess {
                _snackbarMessage.value = if (targetStarred) "Добавлено в избранное" else "Убрано из избранного"
                loadFavorites()
            }.onFailure {
                applyTrackStarLocally(track.id, !targetStarred)
                playbackController.updateStarredState(track.id, !targetStarred)
                _snackbarMessage.value = "Не удалось обновить избранное"
            }
        }
    }

    fun toggleStarAlbum(album: Album) {
        val profile = currentProfile ?: return
        val targetStarred = !album.starred
        (_albumDetailState.value as? UiState.Success)?.let { state ->
            if (state.data.album.id == album.id) {
                _albumDetailState.value = UiState.Success(
                    state.data.copy(album = state.data.album.copy(starred = targetStarred))
                )
            }
        }

        viewModelScope.launch {
            runCatching {
                subsonicRepository.setStarred(profile, starred = targetStarred, albumId = album.id)
            }.onSuccess {
                _snackbarMessage.value = if (targetStarred) "Альбом в избранном" else "Альбом убран из избранного"
                loadFavorites()
            }.onFailure {
                _snackbarMessage.value = "Не удалось обновить избранное"
            }
        }
    }

    private fun applyTrackStarLocally(trackId: String, starred: Boolean) {
        (_tracksState.value as? UiState.Success)?.let { s ->
            _tracksState.value = UiState.Success(s.data.map { if (it.id == trackId) it.copy(starred = starred) else it })
        }
        (_albumDetailState.value as? UiState.Success)?.let { s ->
            _albumDetailState.value = UiState.Success(
                s.data.copy(tracks = s.data.tracks.map { if (it.id == trackId) it.copy(starred = starred) else it })
            )
        }
        (_playlistDetailState.value as? UiState.Success)?.let { s ->
            _playlistDetailState.value = UiState.Success(
                s.data.copy(tracks = s.data.tracks.map { if (it.id == trackId) it.copy(starred = starred) else it })
            )
        }
    }
}
