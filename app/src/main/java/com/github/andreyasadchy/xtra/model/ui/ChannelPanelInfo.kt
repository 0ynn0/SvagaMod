package com.github.andreyasadchy.xtra.model.ui

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull

data class ChannelPanelInfo(
    val login: String,
    val displayName: String,
    val avatarUrl: String?,
    val title: String?,
    val game: String?,
    val tags: List<String>,
    /** Twitch's localized label names; empty when none. */
    val contentLabels: List<String>,
    val giftLeaders: List<Leader>,
    val bitsLeaders: List<Leader>,
    /** Which board the channel shows first on Twitch. */
    val bitsFirst: Boolean,
) {
    data class Leader(val rank: Int, val score: Int, val name: String, val avatarUrl: String?)
}

object ChannelPanelParser {

    /** Works anonymously. */
    const val QUERY = "query ChannelPanel(\$login: String!) { user(login: \$login) { id login displayName profileImageURL(width: 70) " +
        "broadcastSettings { title game { displayName } } " +
        "stream { id freeformTags { name } contentClassificationLabels { id localizedName } } " +
        "channel { leaderboardSet(first: 3) { " +
        "bits { items { edges { node { rank score user { id login displayName profileImageURL(width: 50) } } } } } " +
        "subGift { items { edges { node { rank score user { id login displayName profileImageURL(width: 50) } } } } } } } " +
        "settings { leaderboard { isCheerEnabled isSubGiftEnabled defaultLeaderboard } } } }"

    private fun JsonObject.obj(key: String) = this[key] as? JsonObject
    private fun JsonObject.arr(key: String) = this[key] as? JsonArray
    private fun JsonObject.str(key: String) = (this[key] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
    private fun JsonObject.int(key: String) = (this[key] as? JsonPrimitive)?.intOrNull
    private fun JsonObject.bool(key: String) = (this[key] as? JsonPrimitive)?.booleanOrNull

    fun parse(body: String, json: Json): ChannelPanelInfo? {
        val root = runCatching { json.parseToJsonElement(body) as? JsonObject }.getOrNull() ?: return null
        val user = root.obj("data")?.obj("user") ?: return null
        val login = user.str("login") ?: return null
        val settings = user.obj("settings")?.obj("leaderboard")
        val boards = user.obj("channel")?.obj("leaderboardSet")
        val stream = user.obj("stream")
        return ChannelPanelInfo(
            login = login,
            displayName = user.str("displayName") ?: login,
            avatarUrl = user.str("profileImageURL"),
            title = user.obj("broadcastSettings")?.str("title"),
            game = user.obj("broadcastSettings")?.obj("game")?.str("displayName"),
            tags = stream?.arr("freeformTags").orEmpty().mapNotNull { (it as? JsonObject)?.str("name") },
            contentLabels = stream?.arr("contentClassificationLabels").orEmpty().mapNotNull { (it as? JsonObject)?.str("localizedName") },
            giftLeaders = if (settings?.bool("isSubGiftEnabled") == false) emptyList() else leaders(boards?.obj("subGift")),
            bitsLeaders = if (settings?.bool("isCheerEnabled") == false) emptyList() else leaders(boards?.obj("bits")),
            bitsFirst = settings?.str("defaultLeaderboard") == "BITS",
        )
    }

    private fun leaders(board: JsonObject?): List<ChannelPanelInfo.Leader> =
        board?.obj("items")?.arr("edges").orEmpty().mapNotNull { edge ->
            val node = (edge as? JsonObject)?.obj("node") ?: return@mapNotNull null
            val user = node.obj("user") ?: return@mapNotNull null
            ChannelPanelInfo.Leader(
                rank = node.int("rank") ?: return@mapNotNull null,
                score = node.int("score") ?: 0,
                name = user.str("displayName") ?: user.str("login") ?: return@mapNotNull null,
                avatarUrl = user.str("profileImageURL"),
            )
        }.sortedBy { it.rank }.take(3)
}
