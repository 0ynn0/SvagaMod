package com.github.andreyasadchy.xtra.model.gql.chat

import com.github.andreyasadchy.xtra.model.gql.Error
import kotlinx.serialization.Serializable

@Serializable
class MakePredictionResponse(val errors: List<Error>? = null, val data: Data? = null) {
    @Serializable class Data(val makePrediction: Payload? = null)
    @Serializable class Payload(val error: PredictionError? = null)
    @Serializable class PredictionError(val code: String? = null)

    fun outcome(): ChannelPointRewardRedemptionResponse.Outcome {
        val payload = data?.makePrediction
        return when {
            payload?.error != null -> ChannelPointRewardRedemptionResponse.Outcome.REJECTED
            // Refused before the mutation ran: nothing was spent.
            errors?.any { it.message == ChannelPointRewardRedemptionResponse.FAILED_INTEGRITY } == true -> ChannelPointRewardRedemptionResponse.Outcome.REJECTED
            !errors.isNullOrEmpty() -> ChannelPointRewardRedemptionResponse.Outcome.UNKNOWN
            payload == null -> ChannelPointRewardRedemptionResponse.Outcome.UNKNOWN
            else -> ChannelPointRewardRedemptionResponse.Outcome.SUCCESS
        }
    }

    /** Twitch's error code (NOT_ENOUGH_POINTS, PREDICTION_EVENT_LOCKED...) or GraphQL message. */
    fun detail(): String? = data?.makePrediction?.error?.code ?: errors?.firstOrNull()?.message

    companion object {
        fun refused(code: String) = MakePredictionResponse(data = Data(Payload(PredictionError(code))))
    }
}
