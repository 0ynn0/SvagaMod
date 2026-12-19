package com.github.andreyasadchy.xtra.util

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.ContextThemeWrapper
import android.view.LayoutInflater
import android.view.View
import android.widget.TextView
import androidx.core.content.edit
import androidx.core.graphics.ColorUtils
import com.github.andreyasadchy.xtra.R
import com.github.andreyasadchy.xtra.databinding.ActivityLoginBinding
import com.github.andreyasadchy.xtra.databinding.ActivitySvagaHubBinding
import com.github.andreyasadchy.xtra.databinding.DialogChannelPointRewardsBinding
import com.github.andreyasadchy.xtra.databinding.DialogChatImageClickBinding
import com.github.andreyasadchy.xtra.databinding.DialogChatMessageClickBinding
import com.github.andreyasadchy.xtra.databinding.DialogUpdateAvailableBinding
import com.github.andreyasadchy.xtra.databinding.FragmentChangelogSettingsBinding
import com.github.andreyasadchy.xtra.databinding.FragmentSvagaStyleBinding
import com.github.andreyasadchy.xtra.databinding.ItemStatsCategoriesBinding
import com.github.andreyasadchy.xtra.databinding.ItemStatsFavoriteChannelsBinding
import com.github.andreyasadchy.xtra.databinding.ItemStatsHeatmapBinding
import com.github.andreyasadchy.xtra.databinding.ItemStatsScreenTimeBinding
import com.github.andreyasadchy.xtra.databinding.ItemStatsStreakBinding
import com.github.andreyasadchy.xtra.databinding.LayoutStreamerPanelBinding
import com.github.andreyasadchy.xtra.databinding.PreferenceSvagaTgBannerBinding
import com.github.andreyasadchy.xtra.svagaplus.SvagaAuthDialog
import com.github.andreyasadchy.xtra.svagaplus.SvagaProgressBar
import com.github.andreyasadchy.xtra.ui.account.AccountSheet
import com.github.andreyasadchy.xtra.ui.login.LoginActivity
import com.github.andreyasadchy.xtra.ui.svaga.SvagaHubActivity
import com.github.andreyasadchy.xtra.ui.svaga.SvagaHubUi
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.chip.Chip
import com.google.android.material.color.MaterialColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@ConscryptMode(ConscryptMode.Mode.OFF)
class AppCompatThemeCompatibilityTest {

    private val appCompatThemes = listOf(
        R.style.AppCompatDarkTheme,
        R.style.AppCompatLightTheme,
        R.style.AppCompatAmoledTheme,
        R.style.AppCompatBlueTheme,
    )

    @Test
    fun `all AppCompat themes inflate Material layouts and resolve Material color tokens`() {
        val app = RuntimeEnvironment.getApplication()
        val requiredColorAttrs = listOf(
            com.google.android.material.R.attr.colorSurface,
            com.google.android.material.R.attr.colorOnSurface,
            com.google.android.material.R.attr.colorOnSurfaceVariant,
            com.google.android.material.R.attr.colorSurfaceVariant,
            com.google.android.material.R.attr.colorSurfaceContainerLowest,
            com.google.android.material.R.attr.colorSurfaceContainerLow,
            com.google.android.material.R.attr.colorSurfaceContainer,
            com.google.android.material.R.attr.colorSurfaceContainerHigh,
            com.google.android.material.R.attr.colorSurfaceContainerHighest,
            com.google.android.material.R.attr.colorOutline,
            com.google.android.material.R.attr.colorOutlineVariant,
            androidx.appcompat.R.attr.colorError,
            com.google.android.material.R.attr.colorOnError,
            com.google.android.material.R.attr.colorErrorContainer,
            com.google.android.material.R.attr.colorOnErrorContainer,
            com.google.android.material.R.attr.colorPrimaryContainer,
            com.google.android.material.R.attr.colorOnPrimaryContainer,
            com.google.android.material.R.attr.colorSecondaryContainer,
            com.google.android.material.R.attr.colorOnSecondaryContainer,
            com.google.android.material.R.attr.colorOnPrimary,
            com.google.android.material.R.attr.colorTertiary,
        )

        for (themeRes in appCompatThemes) {
            val ctx: Context = ContextThemeWrapper(app, themeRes)
            val inflater = LayoutInflater.from(ctx)

            ActivityLoginBinding.inflate(inflater)
            ActivitySvagaHubBinding.inflate(inflater)
            FragmentSvagaStyleBinding.inflate(inflater)
            DialogUpdateAvailableBinding.inflate(inflater)
            DialogChannelPointRewardsBinding.inflate(inflater)
            LayoutStreamerPanelBinding.inflate(inflater)
            FragmentChangelogSettingsBinding.inflate(inflater)
            PreferenceSvagaTgBannerBinding.inflate(inflater)
            DialogChatMessageClickBinding.inflate(inflater)
            DialogChatImageClickBinding.inflate(inflater)
            ItemStatsScreenTimeBinding.inflate(inflater)
            ItemStatsStreakBinding.inflate(inflater)
            ItemStatsCategoriesBinding.inflate(inflater)
            ItemStatsFavoriteChannelsBinding.inflate(inflater)
            ItemStatsHeatmapBinding.inflate(inflater)

            val probe = View(ctx)
            for (attr in requiredColorAttrs) {
                MaterialColors.getColor(probe, attr)
            }

            val card = MaterialCardView(ctx)
            MaterialColors.getColor(card, com.google.android.material.R.attr.colorOutlineVariant)
            SvagaHubUi.rect(Chip(ctx))
            SvagaProgressBar(ctx)

            val expectedCorner = SvagaHubUi.dp(ctx, 6)
            val borderless = SvagaHubUi.rect(MaterialButton(ctx, null, androidx.appcompat.R.attr.borderlessButtonStyle))
            val primary = SvagaHubUi.rect(MaterialButton(ctx))
            val outlined = SvagaHubUi.rect(MaterialButton(ctx, null, com.google.android.material.R.attr.materialButtonOutlinedStyle))
            assertEquals(expectedCorner, borderless.cornerRadius)
            assertEquals(expectedCorner, primary.cornerRadius)
            assertEquals(expectedCorner, outlined.cornerRadius)

            val dialogCtx = ContextThemeWrapper(ctx, com.google.android.material.R.style.ThemeOverlay_Material3_Dialog)
            MaterialColors.getColor(TextView(dialogCtx), com.google.android.material.R.attr.colorOnSurfaceVariant)
        }
    }

    @Test
    fun `AppCompatLightTheme keeps light surfaces and dark foregrounds`() {
        val ctx = ContextThemeWrapper(RuntimeEnvironment.getApplication(), R.style.AppCompatLightTheme)
        val probe = View(ctx)
        val surfaceHigh = MaterialColors.getColor(probe, com.google.android.material.R.attr.colorSurfaceContainerHigh)
        val onSurface = MaterialColors.getColor(probe, com.google.android.material.R.attr.colorOnSurface)
        val onSurfaceVariant = MaterialColors.getColor(probe, com.google.android.material.R.attr.colorOnSurfaceVariant)

        assertTrue("Expected light dialog surface", ColorUtils.calculateLuminance(surfaceHigh) > 0.7)
        assertTrue("Expected dark text on light surface", ColorUtils.calculateLuminance(onSurface) < 0.2)
        assertTrue("Expected dark variant text on light surface", ColorUtils.calculateLuminance(onSurfaceVariant) < 0.3)
    }

    @Test
    fun `SvagaHubUi rect does not crash when MaterialButton background is overwritten`() {
        val ctx = ContextThemeWrapper(RuntimeEnvironment.getApplication(), R.style.DarkTheme)
        val button = MaterialButton(ctx).apply { background = ColorDrawable(Color.DKGRAY) }
        SvagaHubUi.rect(button)

        val m3Button = SvagaHubUi.rect(MaterialButton(ctx))
        assertEquals(SvagaHubUi.dp(ctx, 6), m3Button.cornerRadius)
    }

    @Test
    fun `SvagaAuthDialog AccountSheet LoginActivity and SvagaHubActivity work with Material 3 disabled`() {
        val app = RuntimeEnvironment.getApplication()
        for (themeValue in listOf("4", "2", "1", "3")) {
            app.prefs().edit(commit = true) {
                putBoolean(C.UI_THEME_MATERIAL3, false)
                putString(C.THEME, themeValue)
            }

            val loginController = Robolectric.buildActivity(LoginActivity::class.java).setup()
            try {
                val login = loginController.get()
                val sheet = AccountSheet()
                sheet.showNow(login.supportFragmentManager, AccountSheet.TAG)
                sheet.dismissNow()

                val authDialog = SvagaAuthDialog.signIn()
                authDialog.showNow(login.supportFragmentManager, SvagaAuthDialog.TAG)
                authDialog.dismissNow()
            } finally {
                loginController.pause().stop().destroy()
            }

            val hubController = Robolectric.buildActivity(SvagaHubActivity::class.java).setup()
            try {
                val hub = hubController.get()
                val linkDialog = SvagaAuthDialog.linkTelegram()
                linkDialog.showNow(hub.supportFragmentManager, SvagaAuthDialog.TAG)
                linkDialog.dismissNow()
            } finally {
                hubController.pause().stop().destroy()
            }
        }
    }
}
