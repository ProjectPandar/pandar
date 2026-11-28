package zip.iptables.pandar.android.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import zip.iptables.pandar.android.core.di.AppContainer
import zip.iptables.pandar.android.data.auth.AuthState
import zip.iptables.pandar.android.data.remote.ws.LiveState
import zip.iptables.pandar.android.data.settings.SettingsSnapshot
import zip.iptables.pandar.android.domain.model.AppLanguage
import zip.iptables.pandar.android.domain.model.HubProbeResult
import zip.iptables.pandar.android.domain.model.ThemeMode
import zip.iptables.pandar.android.domain.model.WhoamiProfile

data class SettingsUiState(
    val snapshot: SettingsSnapshot = SettingsSnapshot(),
    val authState: AuthState = AuthState.NEEDS_CONFIG,
    val liveState: LiveState = LiveState.DISCONNECTED,
    val saved: Boolean = false,
    val identitySubject: String? = null,
    val identityIssuer: String? = null,
    val endSessionUrl: String? = null,
    val whoami: WhoamiProfile? = null,
    val busy: Boolean = false,
    val toast: String? = null,
    val error: String? = null,
)

class SettingsViewModel(private val container: AppContainer) : ViewModel() {

    private val _state = MutableStateFlow(SettingsUiState())
    val state: StateFlow<SettingsUiState> = _state.asStateFlow()

    private val draft = MutableStateFlow(SettingsSnapshot())

    init {
        container.settings.settings.onEach { snap ->
            draft.value = snap
            _state.update {
                it.copy(
                    snapshot = snap,
                    authState = container.auth.state.value,
                    identitySubject = container.auth.identity.value?.subject,
                    identityIssuer = container.auth.identity.value?.issuer,
                    endSessionUrl = container.auth.endSessionUrl(),
                )
            }
        }.launchIn(viewModelScope)

        container.auth.state.onEach { auth ->
            _state.update { it.copy(authState = auth) }
            if (auth == AuthState.SIGNED_IN) {
                loadProfile()
            }
        }.launchIn(viewModelScope)

        container.auth.identity.onEach { identity ->
            _state.update {
                it.copy(
                    identitySubject = identity?.subject,
                    identityIssuer = identity?.issuer,
                )
            }
        }.launchIn(viewModelScope)

        container.pandar.liveState.onEach { live ->
            _state.update { it.copy(liveState = live) }
        }.launchIn(viewModelScope)
    }

    fun loadProfile() {
        viewModelScope.launch {
            runCatching { container.pandar.whoami() }
                .onSuccess { profile ->
                    _state.update { it.copy(whoami = profile) }
                    container.settings.update {
                        it.copy(
                            tenantName = profile.tenantDisplayName,
                            userName = profile.user?.displayName ?: it.userName,
                        )
                    }
                }
        }
    }

    fun edit(transform: (SettingsSnapshot) -> SettingsSnapshot) {
        draft.value = transform(draft.value)
        _state.update { it.copy(snapshot = draft.value, saved = false) }
    }

    fun save() {
        viewModelScope.launch {
            container.settings.update { draft.value }
            _state.update { it.copy(saved = true, toast = "配置已保存") }
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            container.settings.update { it.copy(themeMode = mode) }
        }
    }

    fun setLanguage(language: AppLanguage) {
        viewModelScope.launch {
            container.settings.update { it.copy(language = language) }
            _state.update { it.copy(toast = "语言偏好已保存") }
        }
    }

    fun updateHubUrl(url: String) {
        viewModelScope.launch {
            container.settings.update { it.copy(hubBaseUrl = url.trim()) }
            _state.update { it.copy(saved = true, toast = "Hub 地址已更新") }
        }
    }

    suspend fun probeHub(url: String): HubProbeResult = container.probeHub(url)

    fun reconnectLiveUpdates() {
        container.reconnectLiveUpdates()
        _state.update { it.copy(toast = "正在重连实时推送通道…") }
    }

    fun renameWorkspace(newName: String) {
        viewModelScope.launch {
            _state.update { it.copy(busy = true, error = null, toast = null) }
            try {
                val updated = container.pandar.updateTenantName(newName)
                container.settings.update { it.copy(tenantName = updated) }
                _state.update {
                    it.copy(
                        busy = false,
                        whoami = it.whoami?.copy(tenantDisplayName = updated),
                        toast = "工作空间已重命名为「$updated」",
                    )
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                _state.update {
                    it.copy(
                        busy = false,
                        error = error.message ?: "重命名工作空间失败",
                    )
                }
            }
        }
    }

    fun signOut() {
        viewModelScope.launch { container.auth.signOut() }
    }
}
