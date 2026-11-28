package zip.iptables.pandar.android.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import zip.iptables.pandar.android.data.repository.PandarDataSource
import zip.iptables.pandar.android.domain.model.AuditEvent
import zip.iptables.pandar.android.domain.model.CreatedTenantToken
import zip.iptables.pandar.android.domain.model.TenantToken

data class AccessSecurityUiState(
    val loading: Boolean = true,
    val tokens: List<TenantToken> = emptyList(),
    val auditEvents: List<AuditEvent> = emptyList(),
    val busy: Boolean = false,
    val createdToken: CreatedTenantToken? = null,
    val tokensError: String? = null,
    val auditError: String? = null,
    val toast: String? = null,
)

class AccessSecurityViewModel(private val pandar: PandarDataSource) : ViewModel() {
    private val _state = MutableStateFlow(AccessSecurityUiState())
    val state: StateFlow<AccessSecurityUiState> = _state.asStateFlow()

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            _state.update { it.copy(loading = true, tokensError = null, auditError = null) }
            val tokensRes = runCatching { pandar.listTenantTokens() }
            val auditRes = runCatching { pandar.listAuditEvents(limit = 30) }
            _state.update {
                it.copy(
                    loading = false,
                    tokens = tokensRes.getOrElse { _state.value.tokens },
                    auditEvents = auditRes.getOrElse { _state.value.auditEvents },
                    tokensError = tokensRes.exceptionOrNull()?.message,
                    auditError = auditRes.exceptionOrNull()?.message,
                )
            }
        }
    }

    fun createToken(name: String, scopes: List<String>, expiresAt: String?) {
        viewModelScope.launch {
            _state.update { it.copy(busy = true, tokensError = null) }
            try {
                val created = pandar.createTenantToken(name, scopes, expiresAt)
                _state.update { it.copy(busy = false, createdToken = created) }
                load()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                _state.update { it.copy(busy = false, tokensError = error.message ?: "创建令牌失败") }
            }
        }
    }

    fun rotateToken(tokenId: String) {
        viewModelScope.launch {
            _state.update { it.copy(busy = true, tokensError = null) }
            try {
                val rotated = pandar.rotateTenantToken(tokenId, expiresAt = null)
                _state.update { it.copy(busy = false, createdToken = rotated, toast = "令牌已轮换") }
                load()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                _state.update { it.copy(busy = false, tokensError = error.message ?: "轮换令牌失败") }
            }
        }
    }

    fun revokeToken(tokenId: String) {
        viewModelScope.launch {
            _state.update { it.copy(busy = true, tokensError = null) }
            try {
                pandar.revokeTenantToken(tokenId)
                _state.update { it.copy(busy = false, toast = "令牌已吊销") }
                load()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                _state.update { it.copy(busy = false, tokensError = error.message ?: "吊销令牌失败") }
            }
        }
    }

    fun clearCreatedToken() {
        _state.update { it.copy(createdToken = null) }
    }
}
