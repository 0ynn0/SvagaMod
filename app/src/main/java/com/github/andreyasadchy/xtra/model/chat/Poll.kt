package com.github.andreyasadchy.xtra.model.chat

class Poll(
    val id: String?,
    val title: String?,
    val status: String?,
    val choices: List<PollChoice>?,
    val totalVotes: Int?,
    val remainingMilliseconds: Int?,
    val durationSeconds: Int? = null,
    /** Null when the channel does not allow voting with channel points. */
    val pointsVoteCost: Int? = null,
    val multiChoice: Boolean = false,
) {
    class PollChoice(
        val title: String?,
        val totalVotes: Int?,
        val id: String? = null,
    )
}
