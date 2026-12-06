package com.github.andreyasadchy.xtra.ui.account

import android.content.Context
import androidx.core.content.edit
import com.github.andreyasadchy.xtra.repository.GraphQLRepository
import com.github.andreyasadchy.xtra.util.C
import com.github.andreyasadchy.xtra.util.TwitchApiHelper
import com.github.andreyasadchy.xtra.util.prefs
import com.github.andreyasadchy.xtra.util.tokenPrefs
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

data class TwitchAccount(
    val userId: String,
    val login: String,
    val displayName: String?,
    val avatarUrl: String?,
)

/** Avatar and display name, fetched with one `User` query per account and cached in prefs. */
@Singleton
class TwitchAccountProfile @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val graphQLRepository: GraphQLRepository,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _account = MutableStateFlow(stored())
    val account: StateFlow<TwitchAccount?> = _account.asStateFlow()

    @Volatile
    private var loadingFor: String? = null

    fun isLoggedIn(): Boolean {
        val login = context.tokenPrefs().getString(C.USERNAME, null)
        return !login.isNullOrBlank() &&
            (!TwitchApiHelper.getGQLHeaders(context, true)[C.HEADER_TOKEN].isNullOrBlank() ||
                !TwitchApiHelper.getHelixHeaders(context)[C.HEADER_TOKEN].isNullOrBlank())
    }

    fun refresh() {
        val current = stored()
        _account.value = current
        if (current == null || current.avatarUrl != null || loadingFor == current.userId) return
        loadingFor = current.userId
        scope.launch {
            try {
                val response = graphQLRepository.loadQueryUser(
                    context.prefs().getString(C.NETWORK_LIBRARY, "OkHttp"),
                    TwitchApiHelper.getGQLHeaders(context),
                    id = current.userId,
                )
                val user = response.data?.user ?: return@launch
                context.prefs().edit {
                    putString(KEY_AVATAR + current.userId, user.profileImageURL)
                    putString(KEY_NAME + current.userId, user.displayName)
                }
                if (stored()?.userId == current.userId) _account.value = stored()
            } catch (_: Exception) {
            } finally {
                loadingFor = null
            }
        }
    }

    private fun stored(): TwitchAccount? {
        if (!isLoggedIn()) return null
        val tokens = context.tokenPrefs()
        val userId = tokens.getString(C.USER_ID, null)?.takeIf { it.isNotBlank() } ?: return null
        val login = tokens.getString(C.USERNAME, null) ?: return null
        val prefs = context.prefs()
        return TwitchAccount(
            userId = userId,
            login = login,
            displayName = prefs.getString(KEY_NAME + userId, null),
            avatarUrl = prefs.getString(KEY_AVATAR + userId, null),
        )
    }

    private companion object {
        const val KEY_AVATAR = "account_avatar_url_"
        const val KEY_NAME = "account_display_name_"
    }
}
