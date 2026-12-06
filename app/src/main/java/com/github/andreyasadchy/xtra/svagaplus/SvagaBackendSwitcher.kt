package com.github.andreyasadchy.xtra.svagaplus

import android.content.Context
import androidx.core.content.edit
import com.github.andreyasadchy.xtra.util.prefs
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SvagaBackendSwitcher @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val api: SvagaPlusApi,
    private val authManager: SvagaAuthManager,
    private val repository: SvagaRepository,
) {
    val currentUrl: String get() = api.getBackendUrl()

    fun switchTo(rawUrl: String?): String? {
        val url = SvagaBackend.normalize(rawUrl) ?: return null
        if (url == currentUrl) return url
        context.prefs().edit(commit = true) {
            putString(SvagaPlusApi.PREF_SVAGA_BACKEND_URL, url)
        }
        authManager.onBackendChanged()
        repository.resetForBackendChange()
        return url
    }
}
