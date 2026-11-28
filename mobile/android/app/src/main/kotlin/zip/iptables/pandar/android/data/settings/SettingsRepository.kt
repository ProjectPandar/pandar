package zip.iptables.pandar.android.data.settings

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import zip.iptables.pandar.android.data.remote.HubSession
import zip.iptables.pandar.android.data.remote.TokenProvider

private val Context.pandarDataStore by preferencesDataStore(name = "pandar_settings")

class SettingsRepository(
    private val context: Context,
    private val scope: CoroutineScope,
) : TokenProvider {

    private val stringKeys = mapOf(
        KEY_HUB_BASE_URL to stringPreferencesKey(KEY_HUB_BASE_URL),
        KEY_TENANT_ID to stringPreferencesKey(KEY_TENANT_ID),
        KEY_ACCESS_TOKEN to stringPreferencesKey(KEY_ACCESS_TOKEN),
        KEY_TENANT_NAME to stringPreferencesKey(KEY_TENANT_NAME),
        KEY_USER_NAME to stringPreferencesKey(KEY_USER_NAME),
        KEY_THEME_MODE to stringPreferencesKey(KEY_THEME_MODE),
        KEY_LANGUAGE to stringPreferencesKey(KEY_LANGUAGE),
    )
    private val expiresAtKey = longPreferencesKey(KEY_TOKEN_EXPIRES_AT)

    val settings: Flow<SettingsSnapshot> = context.pandarDataStore.data.map { prefs ->
        settingsToSnapshot(
            values = stringKeys.mapValues { (_, key) -> prefs[key] },
            tokenExpiresAt = prefs[expiresAtKey],
        )
    }

    val tenantId: Flow<String?> = settings.map { it.tenantId }

    suspend fun update(transform: (SettingsSnapshot) -> SettingsSnapshot) {
        context.pandarDataStore.edit { prefs ->
            val current = settingsToSnapshot(
                values = stringKeys.mapValues { (_, key) -> prefs[key] },
                tokenExpiresAt = prefs[expiresAtKey],
            )
            val updated = transform(current)
            val hubChanged = updated.hubBaseUrl != current.hubBaseUrl
            prefs.putOrRemove(stringKeys.getValue(KEY_HUB_BASE_URL), updated.hubBaseUrl)
            prefs.putOrRemove(
                stringKeys.getValue(KEY_TENANT_ID),
                if (hubChanged) null else updated.tenantId,
            )
            prefs.putOrRemove(
                stringKeys.getValue(KEY_ACCESS_TOKEN),
                if (hubChanged) null else updated.accessToken,
            )
            prefs.putOrRemove(
                stringKeys.getValue(KEY_TENANT_NAME),
                if (hubChanged) null else updated.tenantName,
            )
            prefs.putOrRemove(
                stringKeys.getValue(KEY_USER_NAME),
                if (hubChanged) null else updated.userName,
            )
            prefs[stringKeys.getValue(KEY_THEME_MODE)] = updated.themeMode.wireValue
            prefs[stringKeys.getValue(KEY_LANGUAGE)] = updated.language.wireValue
            if (!hubChanged && updated.tokenExpiresAtEpochMillis != null) {
                prefs[expiresAtKey] = updated.tokenExpiresAtEpochMillis
            } else {
                prefs.remove(expiresAtKey)
            }
        }
    }

    suspend fun setSession(
        tenantId: String,
        access: String,
        expiresAtMillis: Long?,
        tenantName: String? = null,
        userName: String? = null,
    ) {
        update {
            it.copy(
                tenantId = tenantId,
                accessToken = access,
                tokenExpiresAtEpochMillis = expiresAtMillis,
                tenantName = tenantName ?: it.tenantName,
                userName = userName ?: it.userName,
            )
        }
    }

    suspend fun clearTokens() {
        update {
            it.copy(
                accessToken = null,
                tokenExpiresAtEpochMillis = null,
                tenantName = null,
                userName = null,
            )
        }
    }

    suspend fun clearSessionIfCurrent(expected: HubSession) {
        update { current -> current.clearSessionIfMatches(expected) }
    }

    @Volatile
    private var lastSnapshot: SettingsSnapshot? = null

    init {
        scope.launch {
            settings.collect { lastSnapshot = it }
        }
    }

    override fun currentToken(): String? = lastSnapshot?.accessToken
}

private fun androidx.datastore.preferences.core.MutablePreferences.putOrRemove(
    key: androidx.datastore.preferences.core.Preferences.Key<String>,
    value: String?,
) {
    if (value == null) remove(key) else this[key] = value
}
