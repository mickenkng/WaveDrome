package com.example.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.ServerProfileDao
import com.example.data.local.ServerProfileEntity
import com.example.data.remote.SubsonicAuth
import com.example.data.remote.SubsonicRepository
import com.example.player.PlaybackController
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ServerFormState(
    val editingId: Long? = null,
    val name: String = "",
    val baseUrl: String = "",
    val username: String = "",
    val password: String = "",
    val useLegacyAuth: Boolean = false,
    val isTesting: Boolean = false,
    val error: String? = null,
    val connectedInfo: String? = null
)

class ServerViewModel(
    private val serverDao: ServerProfileDao,
    private val subsonicRepository: SubsonicRepository,
    private val playbackController: PlaybackController
) : ViewModel() {

    val servers: StateFlow<List<ServerProfileEntity>> = serverDao.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val activeServer: StateFlow<ServerProfileEntity?> = serverDao.observeActive()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    private val _hasCheckedInitialServer = MutableStateFlow(false)
    val hasCheckedInitialServer: StateFlow<Boolean> = _hasCheckedInitialServer.asStateFlow()

    private val _formState = MutableStateFlow(ServerFormState())
    val formState: StateFlow<ServerFormState> = _formState.asStateFlow()

    init {
        viewModelScope.launch {
            serverDao.observeActive().collect { profile ->
                playbackController.setActiveProfile(profile)
                _hasCheckedInitialServer.value = true
            }
        }
    }

    fun startAddServer() {
        _formState.value = ServerFormState()
    }

    fun startEditServer(profile: ServerProfileEntity) {
        _formState.value = ServerFormState(
            editingId = profile.id,
            name = profile.name,
            baseUrl = profile.baseUrl,
            username = profile.username,
            password = profile.password,
            useLegacyAuth = profile.useLegacyAuth
        )
    }

    fun updateName(value: String) = _formState.update { it.copy(name = value, error = null) }
    fun updateBaseUrl(value: String) = _formState.update { it.copy(baseUrl = value, error = null) }
    fun updateUsername(value: String) = _formState.update { it.copy(username = value, error = null) }
    fun updatePassword(value: String) = _formState.update { it.copy(password = value, error = null) }
    fun updateLegacyAuth(value: Boolean) = _formState.update { it.copy(useLegacyAuth = value, error = null) }

    fun testAndSaveServer(onSuccess: () -> Unit) {
        val form = _formState.value
        val normalizedUrl = SubsonicAuth.normalizeAndValidateUrl(form.baseUrl)
        if (normalizedUrl == null) {
            _formState.update { it.copy(error = "Введите корректный URL (например, https://music.example.com или http://192.168.1.10:4533)") }
            return
        }
        if (form.username.isBlank()) {
            _formState.update { it.copy(error = "Введите имя пользователя") }
            return
        }
        if (form.password.isEmpty()) {
            _formState.update { it.copy(error = "Введите пароль") }
            return
        }

        val displayName = form.name.trim().ifBlank {
            normalizedUrl.removePrefix("https://").removePrefix("http://").substringBefore("/")
        }

        val candidate = ServerProfileEntity(
            id = form.editingId ?: 0L,
            name = displayName,
            baseUrl = normalizedUrl,
            username = form.username.trim(),
            password = form.password,
            useLegacyAuth = form.useLegacyAuth,
            isActive = true
        )

        viewModelScope.launch {
            _formState.update { it.copy(isTesting = true, error = null, connectedInfo = null) }
            try {
                val info = subsonicRepository.ping(candidate)
                val saved = candidate.copy(
                    serverType = info.serverType ?: if (info.isOpenSubsonic) "OpenSubsonic" else "Subsonic",
                    serverVersion = info.serverVersion ?: info.apiVersion,
                    lastSyncedAt = System.currentTimeMillis()
                )
                val savedId = if (form.editingId != null) {
                    serverDao.update(saved)
                    form.editingId
                } else {
                    serverDao.insert(saved)
                }
                serverDao.setActive(savedId)
                _formState.update {
                    it.copy(
                        isTesting = false,
                        connectedInfo = "${saved.serverType} (${saved.serverVersion})"
                    )
                }
                onSuccess()
            } catch (e: Exception) {
                _formState.update {
                    it.copy(
                        isTesting = false,
                        error = e.message ?: "Не удалось подключиться к серверу"
                    )
                }
            }
        }
    }

    fun switchServer(id: Long) {
        viewModelScope.launch {
            serverDao.setActive(id)
        }
    }

    fun deleteServer(id: Long) {
        viewModelScope.launch {
            val wasActive = activeServer.value?.id == id
            serverDao.deleteById(id)
            if (wasActive) {
                val next = serverDao.getMostRecent()
                if (next != null) {
                    serverDao.setActive(next.id)
                }
            }
        }
    }
}
