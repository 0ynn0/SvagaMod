package com.github.andreyasadchy.xtra.model.gql.chat

import com.github.andreyasadchy.xtra.model.gql.Error
import kotlinx.serialization.Serializable

@Serializable
class VoteInPollResponse(val errors: List<Error>? = null, val data: Data? = null) {
    @Serializable class Data(val voteInPoll: Payload? = null)
    @Serializable class Payload(val error: VoteError? = null)
    @Serializable class VoteError(val code: String? = null)

    fun outcome(): ChannelPointRewardRedemptionResponse.Outcome {
        val payload = data?.voteInPoll
        return when {
            payload?.error != null -> ChannelPointRewardRedemptionResponse.Outcome.REJECTED
            errors?.any { it.message == ChannelPointRewardRedemptionResponse.FAILED_INTEGRITY } == true -> ChannelPointRewardRedemptionResponse.Outcome.REJECTED
            !errors.isNullOrEmpty() || payload == null -> ChannelPointRewardRedemptionResponse.Outcome.UNKNOWN
            else -> ChannelPointRewardRedemptionResponse.Outcome.SUCCESS
        }
    }

    /** VoteInPollErrorCode (POLL_NOT_ACTIVE, TOKENS_REQUIRED...) or the GraphQL message. */
    fun detail(): String? = data?.voteInPoll?.error?.code ?: errors?.firstOrNull()?.message

    companion object {
        fun refused(code: String) = VoteInPollResponse(data = Data(Payload(VoteError(code))))
    }
}
