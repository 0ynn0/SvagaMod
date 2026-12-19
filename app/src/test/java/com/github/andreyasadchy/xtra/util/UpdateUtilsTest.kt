package com.github.andreyasadchy.xtra.util

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateUtilsTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `version comparison treats v1_2_0 as newer than 1_1_6`() {
        assertTrue(UpdateUtils.isVersionNewer("v1.2.0", "1.1.6"))
    }

    @Test
    fun `version comparison rejects equal installed version`() {
        assertFalse(UpdateUtils.isVersionNewer("1.1.6", "1.1.6"))
    }

    @Test
    fun `version comparison rejects older release tag`() {
        assertFalse(UpdateUtils.isVersionNewer("v1.1.5", "1.1.6"))
    }

    @Test
    fun `release without apk asset returns no update`() {
        val release = releaseJson(
            tagName = "v1.2.0",
            assets = """
                [
                  {
                    "name": "notes.txt",
                    "content_type": "text/plain",
                    "browser_download_url": "https://example.com/notes.txt"
                  }
                ]
            """.trimIndent()
        )

        assertNull(UpdateUtils.getAvailableUpdate(release, "1.1.6"))
    }

    @Test
    fun `release parser keeps release notes even without apk asset`() {
        val release = releaseJson(
            tagName = "v1.2.0",
            body = "## Changes\n\n- Built in changelog",
            assets = """
                [
                  {
                    "name": "notes.txt",
                    "content_type": "text/plain",
                    "browser_download_url": "https://example.com/notes.txt"
                  }
                ]
            """.trimIndent()
        )

        val releaseInfo = UpdateUtils.getReleaseInfo(release)

        assertNotNull(releaseInfo)
        assertEquals("v1.2.0", releaseInfo!!.tagName)
        assertEquals("## Changes\n\n- Built in changelog", releaseInfo.releaseNotes)
        assertNull(releaseInfo.downloadUrl)
    }

    @Test
    fun `release parser selects apk asset and preserves metadata`() {
        val release = releaseJson(
            tagName = "v1.2.0",
            name = "ThystTV 1.2.0",
            publishedAt = "2026-04-25T12:00:00Z",
            body = "Player polish focused release.",
            htmlUrl = "https://github.com/tzii/ThystTV/releases/tag/v1.2.0",
            assets = """
                [
                  {
                    "name": "source.zip",
                    "content_type": "application/zip",
                    "browser_download_url": "https://example.com/source.zip"
                  },
                  {
                    "name": "ThystTV-1.2.0.apk",
                    "content_type": "application/vnd.android.package-archive",
                    "browser_download_url": "https://example.com/ThystTV-1.2.0.apk"
                  }
                ]
            """.trimIndent()
        )

        val update = UpdateUtils.getAvailableUpdate(release, "1.1.6")

        assertNotNull(update)
        assertEquals("1.2.0", update!!.versionName)
        assertEquals("v1.2.0", update.tagName)
        assertEquals("ThystTV 1.2.0", update.title)
        assertEquals("2026-04-25T12:00:00Z", update.publishedAt)
        assertEquals("Player polish focused release.", update.releaseNotes)
        assertEquals("https://github.com/tzii/ThystTV/releases/tag/v1.2.0", update.releaseUrl)
        assertEquals("https://example.com/ThystTV-1.2.0.apk", update.downloadUrl)
    }

    @Test
    fun `release api url resolver replaces legacy xtra default`() {
        assertEquals(
            UpdateUtils.DEFAULT_RELEASE_API_URL,
            UpdateUtils.resolveReleaseApiUrl("https://api.github.com/repos/crackededed/xtra/releases/tags/latest")
        )
    }

    @Test
    fun `release api url resolver preserves custom url`() {
        val customUrl = "https://example.com/releases/latest"

        assertEquals(customUrl, UpdateUtils.resolveReleaseApiUrl(customUrl))
    }

    @Test
    fun `releases api url resolver converts latest endpoint to releases list`() {
        assertEquals(
            "https://api.github.com/repos/someone/fork/releases",
            UpdateUtils.resolveReleasesApiUrl("https://api.github.com/repos/someone/fork/releases/latest")
        )
    }

    @Test
    fun `saved ThystTV and placeholder sources move to SvagaTV releases`() {
        assertEquals(
            "https://api.github.com/repos/NekitTOP4IK/svagatv/releases/latest",
            UpdateUtils.resolveReleaseApiUrl("https://api.github.com/repos/tzii/ThystTV/releases/latest")
        )
        assertEquals(UpdateUtils.DEFAULT_RELEASE_API_URL, UpdateUtils.resolveReleaseApiUrl("https://api.github.com/repos/olesha-entertainment/SvagaTV/releases/latest"))
        assertEquals("https://api.github.com/repos/NekitTOP4IK/svagatv/releases", UpdateUtils.resolveReleasesApiUrl(null))
    }

    @Test
    fun `release notes formatter converts github markdown to dialog text`() {
        val markdown = """
            ## app [2.5.1](https://github.com/ReVanced/revanced-manager/compare/v2.5.0...v2.5.1) (2026-03-24)

            ### Bug Fixes

            * Don't show update screen when there's no update ([f10cda0](https://github.com/ReVanced/revanced-manager/commit/f10cda0bc6ab82eb3085ebee8e05f0dd90b477b6))
            * Update screen padding ([6ba6a6e](https://github.com/ReVanced/revanced-manager/commit/6ba6a6e28bb6a2c228d251e18c9246e291dc1316))
        """.trimIndent()

        assertEquals(
            """
            app 2.5.1 (2026-03-24)

            Bug Fixes

            ${"\u2022"} Don't show update screen when there's no update (f10cda0)
            ${"\u2022"} Update screen padding (6ba6a6e)
            """.trimIndent(),
            UpdateUtils.formatReleaseNotes(markdown)
        )
    }

    @Test
    fun `release notes formatter removes common markdown emphasis and code`() {
        assertEquals(
            "Added custom URL handling and updater prompt polish.",
            UpdateUtils.formatReleaseNotes("Added **custom URL** handling and `updater prompt` polish.")
        )
    }

    @Test
    fun `download progress percent clamps to valid range`() {
        assertEquals(0, UpdateUtils.downloadProgressPercent(0, 100))
        assertEquals(42, UpdateUtils.downloadProgressPercent(42, 100))
        assertEquals(100, UpdateUtils.downloadProgressPercent(150, 100))
    }

    @Test
    fun `download progress percent returns null without known total`() {
        assertNull(UpdateUtils.downloadProgressPercent(42, null))
        assertNull(UpdateUtils.downloadProgressPercent(42, 0))
    }

    @Test
    fun `default check frequency is 24 hours`() {
        assertEquals(1, UpdateUtils.DEFAULT_CHECK_FREQUENCY_DAYS)
        assertEquals(1, UpdateUtils.parseCheckFrequencyDays(null))
        assertEquals(1, UpdateUtils.parseCheckFrequencyDays(""))
        assertEquals(1, UpdateUtils.parseCheckFrequencyDays("0"))
        assertEquals(1, UpdateUtils.parseCheckFrequencyDays("-3"))
        assertEquals(1, UpdateUtils.parseCheckFrequencyDays("abc"))
        assertEquals(5, UpdateUtils.parseCheckFrequencyDays(" 5 "))
    }

    @Test
    fun `update check is due on first launch and after configured interval`() {
        val dayMs = 86_400_000L
        val lastChecked = 1_700_000_000_000L

        assertTrue(UpdateUtils.isUpdateCheckDue(0L, null, lastChecked))
        assertTrue(UpdateUtils.isUpdateCheckDue(-1L, "7", lastChecked))
        assertFalse(UpdateUtils.isUpdateCheckDue(lastChecked, null, lastChecked + dayMs - 1L))
        assertTrue(UpdateUtils.isUpdateCheckDue(lastChecked, null, lastChecked + dayMs))
    }

    @Test
    fun `update check frequency does not overflow 32-bit int for 25 or more days`() {
        val dayMs = 86_400_000L
        val lastChecked = 1_700_000_000_000L

        assertFalse(UpdateUtils.isUpdateCheckDue(lastChecked, "30", lastChecked + 29L * dayMs))
        assertTrue(UpdateUtils.isUpdateCheckDue(lastChecked, "30", lastChecked + 30L * dayMs))
        assertFalse(UpdateUtils.isUpdateCheckDue(lastChecked, "365", lastChecked + 364L * dayMs))
        assertTrue(UpdateUtils.isUpdateCheckDue(lastChecked, "365", lastChecked + 365L * dayMs))
    }

    private fun releaseJson(
        tagName: String,
        name: String = "ThystTV $tagName",
        publishedAt: String = "2026-04-25T12:00:00Z",
        body: String = "Release notes",
        htmlUrl: String = "https://github.com/tzii/ThystTV/releases/tag/$tagName",
        assets: String
    ): JsonObject = json.decodeFromString(
        """
        {
          "tag_name": "$tagName",
          "name": "$name",
          "published_at": "$publishedAt",
          "body": "$body",
          "html_url": "$htmlUrl",
          "assets": $assets
        }
        """.trimIndent()
    )
}
