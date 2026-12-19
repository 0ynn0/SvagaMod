package com.github.andreyasadchy.xtra.ui.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerChatModeHelperTest {

    @Test
    fun `sidebar chat stays hidden while floating chat is enabled`() {
        assertFalse(PlayerChatModeHelper.shouldShowSidebarChat(isChatOpen = true, isFloatingChatEnabled = true))
    }

    @Test
    fun `sidebar chat shows when chat is open and floating chat is disabled`() {
        assertTrue(PlayerChatModeHelper.shouldShowSidebarChat(isChatOpen = true, isFloatingChatEnabled = false))
    }

    @Test
    fun `sidebar chat stays hidden when chat is closed`() {
        assertFalse(PlayerChatModeHelper.shouldShowSidebarChat(isChatOpen = false, isFloatingChatEnabled = false))
    }

    @Test
    fun `floating chat cannot go under the status bar or cutout`() {
        assertEquals(120f, PlayerChatModeHelper.clampToSafeArea(0f, 600, 120, 2300))
        assertEquals(1700f, PlayerChatModeHelper.clampToSafeArea(2000f, 600, 120, 2300))
        assertEquals(500f, PlayerChatModeHelper.clampToSafeArea(500f, 600, 120, 2300))
    }

    @Test
    fun `a chat taller than the safe area keeps its top edge visible`() {
        assertEquals(120f, PlayerChatModeHelper.clampToSafeArea(-50f, 3000, 120, 2300))
    }
}
