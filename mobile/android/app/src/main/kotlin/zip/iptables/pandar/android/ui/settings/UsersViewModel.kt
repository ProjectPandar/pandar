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
import zip.iptables.pandar.android.domain.model.CreatedJoinLink
import zip.iptables.pandar.android.domain.model.JoinLink
import zip.iptables.pandar.android.domain.model.TenantUser

enum class RoleFilter(val label: String, val wireValue: String?) {
    ALL("全部", null),
    ADMIN("Admin", "admin"),
    OPERATOR("Operator", "operator"),
    VIEWER("Viewer", "viewer"),
}

data class UsersUiState(
    val loading: Boolean = true,
    val users: List<TenantUser> = emptyList(),
    val joinLinks: List<JoinLink> = emptyList(),
    val searchQuery: String = "",
    val roleFilter: RoleFilter = RoleFilter.ALL,
    val busy: Boolean = false,
    val createdLink: CreatedJoinLink? = null,
    val usersError: String? = null,
    val linksError: String? = null,
    val toast: String? = null,
) {
    val filteredUsers: List<TenantUser>
        get() = users.filter { user ->
            val matchesRole = roleFilter.wireValue == null || user.role.equals(roleFilter.wireValue, ignoreCase = true)
            if (!matchesRole) return@filter false
            val q = searchQuery.trim()
            if (q.isEmpty()) return@filter true
            user.displayName.contains(q, ignoreCase = true) ||
                user.email.contains(q, ignoreCase = true) ||
                user.role.contains(q, ignoreCase = true)
        }
}

class UsersViewModel(private val pandar: PandarDataSource) : ViewModel() {
    private val _state = MutableStateFlow(UsersUiState())
    val state: StateFlow<UsersUiState> = _state.asStateFlow()

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            _state.update { it.copy(loading = true, usersError = null, linksError = null) }
            val usersResult = runCatching { pandar.listUsers() }
            val linksResult = runCatching { pandar.listJoinLinks() }
            _state.update {
                it.copy(
                    loading = false,
                    users = usersResult.getOrElse { _state.value.users },
                    joinLinks = linksResult.getOrElse { _state.value.joinLinks },
                    usersError = usersResult.exceptionOrNull()?.message,
                    linksError = linksResult.exceptionOrNull()?.message,
                )
            }
        }
    }

    fun setSearchQuery(query: String) {
        _state.update { it.copy(searchQuery = query) }
    }

    fun setRoleFilter(filter: RoleFilter) {
        _state.update { it.copy(roleFilter = filter) }
    }

    fun updateRole(userId: String, newRole: String) {
        viewModelScope.launch {
            _state.update { it.copy(busy = true, toast = null) }
            try {
                pandar.updateUserRole(userId, newRole)
                _state.update { it.copy(busy = false, toast = "成员角色已更新为 $newRole") }
                load()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                _state.update { it.copy(busy = false, usersError = error.message ?: "修改角色失败") }
            }
        }
    }

    fun removeUser(userId: String) {
        viewModelScope.launch {
            _state.update { it.copy(busy = true, toast = null) }
            try {
                pandar.removeUser(userId)
                _state.update { it.copy(busy = false, toast = "已移除成员") }
                load()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                _state.update { it.copy(busy = false, usersError = error.message ?: "移除成员失败") }
            }
        }
    }

    fun createJoinLink(role: String, emailConstraint: String?, expiresInSeconds: Long, maxUses: Int) {
        viewModelScope.launch {
            _state.update { it.copy(busy = true, linksError = null) }
            try {
                val created = pandar.createJoinLink(role, emailConstraint, expiresInSeconds, maxUses)
                _state.update { it.copy(busy = false, createdLink = created) }
                load()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                _state.update { it.copy(busy = false, linksError = error.message ?: "创建邀请链接失败") }
            }
        }
    }

    fun clearCreatedLink() {
        _state.update { it.copy(createdLink = null) }
    }

    fun revokeJoinLink(linkId: String) {
        viewModelScope.launch {
            _state.update { it.copy(busy = true, toast = null) }
            try {
                pandar.revokeJoinLink(linkId)
                _state.update { it.copy(busy = false, toast = "邀请链接已撤销") }
                load()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                _state.update { it.copy(busy = false, linksError = error.message ?: "撤销邀请链接失败") }
            }
        }
    }
}
