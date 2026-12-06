package com.github.andreyasadchy.xtra.util.chat

import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.Animatable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.LayerDrawable
import android.text.SpannableStringBuilder
import android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
import android.text.TextPaint
import android.text.style.ClickableSpan
import android.text.style.ForegroundColorSpan
import android.text.style.StrikethroughSpan
import android.text.style.StyleSpan
import android.text.style.URLSpan
import android.util.Patterns
import android.view.View
import androidx.core.graphics.ColorUtils
import coil3.asDrawable
import coil3.imageLoader
import coil3.network.NetworkHeaders
import coil3.network.httpHeaders
import coil3.request.ImageRequest
import com.github.andreyasadchy.xtra.BuildConfig
import com.github.andreyasadchy.xtra.R
import androidx.core.graphics.toColorInt
import com.github.andreyasadchy.xtra.model.chat.ChannelPointReward
import com.github.andreyasadchy.xtra.model.chat.ChannelRewardChatInfo
import com.github.andreyasadchy.xtra.model.chat.StvEmoteEvent
import com.github.andreyasadchy.xtra.ui.view.ChatAccentBarDrawable
import com.github.andreyasadchy.xtra.model.chat.ChatMessage
import com.github.andreyasadchy.xtra.model.chat.CheerEmote
import com.github.andreyasadchy.xtra.model.chat.Emote
import com.github.andreyasadchy.xtra.model.chat.Image
import com.github.andreyasadchy.xtra.model.chat.NamePaint
import com.github.andreyasadchy.xtra.model.chat.StvBadge
import com.github.andreyasadchy.xtra.model.chat.StvUser
import com.github.andreyasadchy.xtra.model.chat.TwitchBadge
import com.github.andreyasadchy.xtra.model.chat.TwitchEmote
import com.github.andreyasadchy.xtra.svagaplus.SvagaBadge
import com.github.andreyasadchy.xtra.svagaplus.SvagaRepository
import com.github.andreyasadchy.xtra.ui.chat.EmoteNameIndex
import com.github.andreyasadchy.xtra.ui.view.CenteredImageSpan
import com.github.andreyasadchy.xtra.svagaplus.SvagaCssStyleParser
import com.github.andreyasadchy.xtra.ui.view.NamePaintImageSpan
import com.github.andreyasadchy.xtra.ui.view.SvagaImageNameSpan
import com.github.andreyasadchy.xtra.ui.view.NamePaintSpan
import com.github.andreyasadchy.xtra.util.TwitchApiHelper
import java.text.NumberFormat
import java.util.Random
import kotlin.math.floor
import kotlin.math.pow

object ChatAdapterUtils {

    private val twitchColors = intArrayOf(-65536, -16776961, -16744448, -5103070, -32944, -6632142, -47872, -13726889, -2448096, -2987746, -10510688, -14774017, -38476, -7722014, -16711809)
    private const val RED_HUE_DEGREES = 0f
    private const val GREEN_HUE_DEGREES = 120f
    private const val BLUE_HUE_DEGREES = 240f
    private const val PI_DEGREES = 180f
    private const val TWO_PI_DEGREES = 360f

    data class SvagaChatContext(
        val channelLogin: String?,
        val repository: SvagaRepository,
        val onBadgeClick: ((SvagaBadge) -> Unit)? = null,
        val enableZebraStripes: Boolean = false,
        val rowPosition: Int = 0,
    )

    fun prepareChatMessage(chatMessage: ChatMessage, itemView: View, enableTimestamps: Boolean, timestampFormat: String?, firstMsgVisibility: Int, firstChatMsg: String, redeemedChatMsg: String, redeemedNoMsg: String, rewardChatMsg: String, replyMessage: String, imageClick: ((String?, String?, String?, Boolean?, Int?, Boolean?, String?) -> Unit)?, useRandomColors: Boolean, random: Random, useReadableColors: Boolean, isLightTheme: Boolean, nameDisplay: String?, useBoldNames: Boolean, showNamePaints: Boolean, namePaints: List<NamePaint>, showStvBadges: Boolean, stvBadges: List<StvBadge>, showPersonalEmotes: Boolean, personalEmoteSets: Map<String, List<Emote>>, stvUsers: Map<String, StvUser>, enableOverlayEmotes: Boolean, showSystemMessageEmotes: Boolean, loggedInUser: String?, chatUrl: String?, getEmoteBytes: ((String, Pair<Long, Int>) -> ByteArray?)?, userColors: HashMap<String, Int>, savedColors: HashMap<String, Int>, translateAllMessages: Boolean, translateMessage: (ChatMessage, String?) -> Unit, showLanguageDownloadDialog: (ChatMessage, String) -> Unit, hideErrors: Boolean, localTwitchEmotes: List<TwitchEmote>, thirdPartyEmotes: EmoteNameIndex, globalBadges: List<TwitchBadge>, channelBadges: List<TwitchBadge>, cheerEmotes: List<CheerEmote>, savedLocalTwitchEmotes: MutableMap<String, ByteArray>, savedLocalBadges: MutableMap<String, ByteArray>, savedLocalCheerEmotes: MutableMap<String, ByteArray>, savedLocalEmotes: MutableMap<String, ByteArray>, svagaContext: SvagaChatContext? = null): MessageResult {
        val builder = SpannableStringBuilder()
        val images = ArrayList<Image>()
        var imagePaint: NamePaint? = null
        var userName: String? = null
        // Twitch's system-msg is English only; rebuild it in the app's language.
        val noticeType = UserNoticeText.type(chatMessage)
        val systemMsg = chatMessage.systemMsg?.let { UserNoticeText.format(itemView.context, chatMessage) ?: it }
        var userNameStartIndex: Int? = null
        var wasMentioned = false
        var translated = false
        var builderIndex = 0
        when {
            chatMessage.stvEvent != null -> {
                val event = chatMessage.stvEvent
                val gray = getSavedColor("#999999", savedColors, useReadableColors, isLightTheme)
                if (chatMessage.timestamp != null && enableTimestamps) {
                    TwitchApiHelper.getTimestamp(chatMessage.timestamp, timestampFormat)?.let { timestamp ->
                        builder.append("$timestamp ")
                        builder.setSpan(ForegroundColorSpan(gray), 0, timestamp.length, SPAN_EXCLUSIVE_EXCLUSIVE)
                        builderIndex += timestamp.length + 1
                    }
                }
                builder.append("7TV ")
                builder.setSpan(ForegroundColorSpan(ChatAccentBarDrawable.STV_BLUE), builderIndex, builderIndex + 3, SPAN_EXCLUSIVE_EXCLUSIVE)
                builder.setSpan(StyleSpan(Typeface.BOLD), builderIndex, builderIndex + 3, SPAN_EXCLUSIVE_EXCLUSIVE)
                builderIndex = builder.length
                builder.append("${event.before} ")
                builder.setSpan(ForegroundColorSpan(gray), builderIndex, builder.length, SPAN_EXCLUSIVE_EXCLUSIVE)
                builderIndex = builder.length
                builder.append(". ")
                builder.setSpan(ForegroundColorSpan(Color.TRANSPARENT), builderIndex, builderIndex + 1, SPAN_EXCLUSIVE_EXCLUSIVE)
                images.add(Image(
                    url1x = event.emote.url1x,
                    url2x = event.emote.url2x,
                    url3x = event.emote.url3x,
                    url4x = event.emote.url4x,
                    format = event.emote.format,
                    isAnimated = event.emote.isAnimated,
                    isEmote = true,
                    thirdParty = true,
                    start = builderIndex++,
                    end = builderIndex++
                ))
                builder.append(event.after)
                builder.setSpan(ForegroundColorSpan(gray), builderIndex, builder.length, SPAN_EXCLUSIVE_EXCLUSIVE)
                builderIndex = builder.length
                itemView.background = ChatAccentBarDrawable(
                    when (event.kind) {
                        StvEmoteEvent.Kind.ADDED -> ChatAccentBarDrawable.ADDED
                        StvEmoteEvent.Kind.REMOVED -> ChatAccentBarDrawable.REMOVED
                        StvEmoteEvent.Kind.RENAMED -> ChatAccentBarDrawable.RENAMED
                    }
                )
            }
            chatMessage.isReply -> {
                val replyAlias = svagaContext?.repository?.aliasManager?.getAlias(chatMessage.reply?.userLogin)
                val userName = if (!replyAlias.isNullOrBlank()) {
                    if (nameDisplay == "1") replyAlias else "$replyAlias(${chatMessage.reply?.userLogin})"
                } else if (chatMessage.reply?.userName != null && chatMessage.reply.userLogin != null && !chatMessage.reply.userLogin.equals(chatMessage.reply.userName, true)) {
                    when (nameDisplay) {
                        "0" -> "${chatMessage.reply.userName}(${chatMessage.reply.userLogin})"
                        "1" -> chatMessage.reply.userName
                        else -> chatMessage.reply.userLogin
                    }
                } else {
                    chatMessage.reply?.userName ?: chatMessage.reply?.userLogin
                }
                val string = replyMessage.format(userName, "")
                builder.append(string)
                builder.setSpan(ForegroundColorSpan(getSavedColor("#999999", savedColors, useReadableColors, isLightTheme)), 0, string.length, SPAN_EXCLUSIVE_EXCLUSIVE)
                builderIndex += string.length
                val message = chatMessage.reply?.message
                if (message != null) {
                    builder.append(message)
                    builder.setSpan(ForegroundColorSpan(getSavedColor("#999999", savedColors, useReadableColors, isLightTheme)), builderIndex, builderIndex + message.length, SPAN_EXCLUSIVE_EXCLUSIVE)
                    prepareEmotes(chatMessage, message, builder, builderIndex, images, null, useReadableColors, isLightTheme, enableOverlayEmotes, useBoldNames, loggedInUser, chatUrl, getEmoteBytes, savedColors, localTwitchEmotes, showPersonalEmotes, personalEmoteSets, null, thirdPartyEmotes, cheerEmotes, savedLocalTwitchEmotes, savedLocalCheerEmotes, savedLocalEmotes)
                    builderIndex = builder.length
                }
                itemView.setBackgroundResource(0)
            }
            chatMessage.message.isNullOrBlank() && (chatMessage.systemMsg != null || chatMessage.reward?.title != null) -> {
                if (chatMessage.timestamp != null && enableTimestamps) {
                    val timestamp = TwitchApiHelper.getTimestamp(chatMessage.timestamp, timestampFormat)
                    if (timestamp != null) {
                        builder.append("$timestamp ")
                        builder.setSpan(ForegroundColorSpan(getSavedColor("#999999", savedColors, useReadableColors, isLightTheme)), 0, timestamp.length, SPAN_EXCLUSIVE_EXCLUSIVE)
                        builderIndex += timestamp.length + 1
                    }
                }
                if (systemMsg != null) {
                    val noticeIcon = eventIcon(noticeType)
                    if (noticeIcon != null) builderIndex = appendIcon(builder, noticeIcon, itemView, isLightTheme)
                    builder.append(systemMsg)
                    builder.setSpan(ForegroundColorSpan(getSavedColor("#999999", savedColors, useReadableColors, isLightTheme)), builderIndex, builderIndex + systemMsg.length, SPAN_EXCLUSIVE_EXCLUSIVE)
                    if (noticeIcon != null) {
                        builder.setSpan(ForegroundColorSpan(primaryText(isLightTheme)), builderIndex, builderIndex + systemMsg.length, SPAN_EXCLUSIVE_EXCLUSIVE)
                        builder.setSpan(StyleSpan(Typeface.BOLD), builderIndex, builderIndex + systemMsg.length, SPAN_EXCLUSIVE_EXCLUSIVE)
                    }
                    if (showSystemMessageEmotes) {
                        prepareEmotes(chatMessage, systemMsg, builder, builderIndex, images, imageClick, useReadableColors, isLightTheme, enableOverlayEmotes, useBoldNames, loggedInUser, chatUrl, getEmoteBytes, savedColors, localTwitchEmotes, showPersonalEmotes, personalEmoteSets, null, thirdPartyEmotes, cheerEmotes, savedLocalTwitchEmotes, savedLocalCheerEmotes, savedLocalEmotes)
                    }
                    builderIndex = builder.length
                    if (chatMessage.translatedMessage != null) {
                        translated = true
                        val result = addTranslation(chatMessage, builder, builderIndex, savedColors, useReadableColors, isLightTheme, showLanguageDownloadDialog, hideErrors)
                        builderIndex = result
                    } else {
                        if (translateAllMessages) {
                            translateMessage(chatMessage, null)
                        }
                    }
                } else {
                    if (chatMessage.reward?.title != null) {
                        val userName = if (chatMessage.userLogin != null && !chatMessage.userLogin.equals(chatMessage.userName, true)) {
                            when (nameDisplay) {
                                "0" -> "${chatMessage.userName}(${chatMessage.userLogin})"
                                "1" -> chatMessage.userName
                                else -> chatMessage.userLogin
                            }
                        } else {
                            chatMessage.userName
                        }
                        val gray = getSavedColor("#999999", savedColors, useReadableColors, isLightTheme)
                        val title = chatMessage.reward.title!!
                        val string = redeemedNoMsg.format(userName, title)
                        builder.append(string)
                        builder.setSpan(ForegroundColorSpan(gray), builderIndex, builderIndex + string.length, SPAN_EXCLUSIVE_EXCLUSIVE)
                        boldRewardTitle(builder, builderIndex, string, title, isLightTheme)
                        builderIndex = appendRewardCost(builder, chatMessage.reward, images, gray)
                    }
                }
                when {
                    chatMessage.reward?.title != null && chatMessage.systemMsg == null ->
                        itemView.background = ChatAccentBarDrawable(accentOf(chatMessage) ?: rewardColor(chatMessage.reward))
                    eventIcon(noticeType) != null ->
                        itemView.background = ChatAccentBarDrawable(noticeAccent(noticeType) ?: accentOf(chatMessage) ?: ChatAccentBarDrawable.TWITCH_PURPLE)
                    else -> itemView.setBackgroundResource(0)
                }
            }
            else -> {
                // Twitch gives "Highlight my message" no title; name it so it reads like any redemption.
                if (chatMessage.reward?.id == ChannelRewardChatInfo.HIGHLIGHT_ID && chatMessage.reward.title == null) {
                    chatMessage.reward.title = itemView.context.getString(R.string.channel_rewards_highlight)
                }
                if (systemMsg != null) {
                    builderIndex = appendEventHeader(builder, systemMsg, eventIcon(noticeType), itemView, isLightTheme)
                } else if (chatMessage.msgId != null && chatMessage.reward?.title == null) {
                    val msgId = TwitchApiHelper.getMessageIdString(chatMessage.msgId) ?: chatMessage.msgId
                    builderIndex = appendEventHeader(builder, msgId, eventIcon(noticeType), itemView, isLightTheme)
                }
                if (chatMessage.isFirst && firstMsgVisibility == 0) {
                    builderIndex = appendEventHeader(builder, firstChatMsg, R.drawable.ic_chat_first, itemView, isLightTheme)
                }
                if (chatMessage.reward?.title != null) {
                    val gray = getSavedColor("#999999", savedColors, useReadableColors, isLightTheme)
                    val title = chatMessage.reward.title!!
                    val string = redeemedChatMsg.format(title)
                    builder.append(string)
                    builder.setSpan(ForegroundColorSpan(gray), builderIndex, builderIndex + string.length, SPAN_EXCLUSIVE_EXCLUSIVE)
                    boldRewardTitle(builder, builderIndex, string, title, isLightTheme)
                    builderIndex = appendRewardCost(builder, chatMessage.reward, images, gray)
                    builder.append("\n")
                    builderIndex += 1
                } else {
                    if (chatMessage.reward?.id != null && chatMessage.reward.id != ChannelRewardChatInfo.HIGHLIGHT_ID && firstMsgVisibility == 0) {
                        builder.append("$rewardChatMsg\n")
                        builderIndex += rewardChatMsg.length + 1
                    }
                }
                if (chatMessage.timestamp != null && enableTimestamps) {
                    val timestamp = TwitchApiHelper.getTimestamp(chatMessage.timestamp, timestampFormat)
                    if (timestamp != null) {
                        builder.append("$timestamp ")
                        builder.setSpan(ForegroundColorSpan(getSavedColor("#999999", savedColors, useReadableColors, isLightTheme)), builderIndex, builderIndex + timestamp.length, SPAN_EXCLUSIVE_EXCLUSIVE)
                        builderIndex += timestamp.length + 1
                    }
                }
                chatMessage.sourceChannelImage?.let { image ->
                    builder.append(". ")
                    builder.setSpan(ForegroundColorSpan(Color.TRANSPARENT), builderIndex, builderIndex + 1, SPAN_EXCLUSIVE_EXCLUSIVE)
                    images.add(Image(url1x = image, url2x = image, url3x = image, url4x = image, start = builderIndex++, end = builderIndex++))
                }
                chatMessage.badges?.forEach { chatBadge ->
                    val badge = synchronized(channelBadges) {
                        channelBadges.find { it.setId == chatBadge.setId && it.version == chatBadge.version }
                    } ?:
                    synchronized(globalBadges) {
                        globalBadges.find { it.setId == chatBadge.setId && it.version == chatBadge.version }
                    }
                    if (badge != null) {
                        builder.append(". ")
                        builder.setSpan(ForegroundColorSpan(Color.TRANSPARENT), builderIndex, builderIndex + 1, SPAN_EXCLUSIVE_EXCLUSIVE)
                        if (imageClick != null) {
                            builder.setSpan(object : ClickableSpan() {
                                override fun onClick(widget: View) {
                                    imageClick(badge.url4x ?: badge.url3x ?: badge.url2x ?: badge.url1x, badge.title, null, null, null, null, null)
                                }

                                override fun updateDrawState(ds: TextPaint) {}
                            }, builderIndex, builderIndex + 1, SPAN_EXCLUSIVE_EXCLUSIVE)
                        }
                        images.add(Image(
                            localData = badge.localData?.let { getLocalEmoteData(badge.setId + badge.version, it, savedLocalBadges, chatUrl, getEmoteBytes) },
                            url1x = badge.url1x,
                            url2x = badge.url2x,
                            url3x = badge.url3x,
                            url4x = badge.url4x,
                            start = builderIndex++,
                            end = builderIndex++
                        ))
                    }
                }
                val stvUser = if (showStvBadges || showNamePaints || showPersonalEmotes) {
                    chatMessage.userId?.takeIf { it.isNotBlank() }?.let { userId ->
                        synchronized(stvUsers) {
                            stvUsers[userId]
                        }
                    }
                } else null
                if (showStvBadges && !chatMessage.userId.isNullOrBlank()) {
                    val badge = stvUser?.badgeId?.let { badgeId ->
                        synchronized(stvBadges) {
                            stvBadges.find { it.id == badgeId }
                        }
                    }
                    if (badge != null) {
                        builder.append(". ")
                        builder.setSpan(ForegroundColorSpan(Color.TRANSPARENT), builderIndex, builderIndex + 1, SPAN_EXCLUSIVE_EXCLUSIVE)
                        if (imageClick != null) {
                            builder.setSpan(object : ClickableSpan() {
                                override fun onClick(widget: View) {
                                    imageClick(badge.url4x ?: badge.url3x ?: badge.url2x ?: badge.url1x, badge.name, badge.format, true, null, true, null)
                                }

                                override fun updateDrawState(ds: TextPaint) {}
                            }, builderIndex, builderIndex + 1, SPAN_EXCLUSIVE_EXCLUSIVE)
                        }
                        images.add(Image(
                            url1x = badge.url1x,
                            url2x = badge.url2x,
                            url3x = badge.url3x,
                            url4x = badge.url4x,
                            format = badge.format,
                            isAnimated = true,
                            thirdParty = true,
                            start = builderIndex++,
                            end = builderIndex++
                        ))
                    }
                }
                val svagaProfile = svagaContext?.let { ctx ->
                    if (ctx.repository.isBadgesEnabled() || ctx.repository.isStylesEnabled()) {
                        ctx.repository.getViewerProfile(ctx.channelLogin, chatMessage.userLogin)
                    } else null
                }
                if (svagaContext != null && svagaContext.repository.isBadgesEnabled() && svagaProfile != null) {
                    svagaProfile.badges.forEach { svagaBadge ->
                        builder.append(". ")
                        builder.setSpan(ForegroundColorSpan(Color.TRANSPARENT), builderIndex, builderIndex + 1, SPAN_EXCLUSIVE_EXCLUSIVE)
                        if (svagaContext.onBadgeClick != null || imageClick != null) {
                            builder.setSpan(object : ClickableSpan() {
                                override fun onClick(widget: View) {
                                    if (svagaContext.onBadgeClick != null) {
                                        svagaContext.onBadgeClick.invoke(svagaBadge)
                                    } else {
                                        imageClick?.invoke(svagaBadge.url, svagaBadge.title, null, svagaBadge.isAnimated, null, true, null)
                                    }
                                }

                                override fun updateDrawState(ds: TextPaint) {}
                            }, builderIndex, builderIndex + 1, SPAN_EXCLUSIVE_EXCLUSIVE)
                        }
                        images.add(Image(
                            url1x = svagaBadge.url,
                            url2x = svagaBadge.url,
                            url3x = svagaBadge.url,
                            url4x = svagaBadge.url,
                            isAnimated = svagaBadge.isAnimated,
                            thirdParty = true,
                            start = builderIndex++,
                            end = builderIndex++
                        ))
                    }
                }
                val svagaColorOverride = if (svagaContext != null && svagaContext.repository.isStylesEnabled()) {
                    svagaProfile?.nameColor
                } else null
                val color = svagaColorOverride ?: if (chatMessage.color != null) {
                    getSavedColor(chatMessage.color, savedColors, useReadableColors, isLightTheme)
                } else {
                    userColors[chatMessage.userName] ?: if (useRandomColors) {
                        twitchColors[random.nextInt(twitchColors.size)]
                    } else {
                        -10066329
                    }.let { newColor ->
                        if (useReadableColors) {
                            adaptUsernameColor(newColor, isLightTheme)
                        } else {
                            newColor
                        }.also { if (chatMessage.userName != null) userColors[chatMessage.userName] = it }
                    }
                }
                if (!chatMessage.userName.isNullOrBlank()) {
                    val customAlias = svagaContext?.repository?.aliasManager?.getAlias(chatMessage.userLogin)
                    userName = if (!customAlias.isNullOrBlank()) {
                        when (nameDisplay) {
                            "1" -> customAlias
                            else -> "$customAlias(${chatMessage.userLogin ?: chatMessage.userName})"
                        }
                    } else if (chatMessage.userLogin != null && !chatMessage.userLogin.equals(chatMessage.userName, true)) {
                        when (nameDisplay) {
                            "0" -> "${chatMessage.userName}(${chatMessage.userLogin})"
                            "1" -> chatMessage.userName
                            else -> chatMessage.userLogin
                        }
                    } else {
                        chatMessage.userName
                    }
                    builder.append(userName)
                    builder.setSpan(ForegroundColorSpan(color), builderIndex, builderIndex + userName.length, SPAN_EXCLUSIVE_EXCLUSIVE)
                    if (useBoldNames) {
                        builder.setSpan(StyleSpan(Typeface.BOLD), builderIndex, builderIndex + userName.length, SPAN_EXCLUSIVE_EXCLUSIVE)
                    }
                    if (svagaContext != null && svagaContext.repository.isStylesEnabled() && svagaProfile?.fontPresetId != null) {
                        svagaContext.repository.fontManager.createSpanIfAvailable(svagaProfile.fontPresetId)?.let { fontSpan ->
                            builder.setSpan(fontSpan, builderIndex, builderIndex + userName.length, SPAN_EXCLUSIVE_EXCLUSIVE)
                        }
                    }
                    var appliedStvPaint = false
                    if (showNamePaints && !chatMessage.userId.isNullOrBlank()) {
                        stvUser?.paintId?.let { paintId ->
                            synchronized(namePaints) {
                                namePaints.find { it.id == paintId }
                            }
                        }?.let { paint ->
                            when (paint.type) {
                                "LINEAR_GRADIENT", "RADIAL_GRADIENT" -> {
                                    if (paint.colors != null && paint.colorPositions != null) {
                                        appliedStvPaint = true
                                        builder.setSpan(
                                            NamePaintSpan(
                                                userName,
                                                paint.type,
                                                paint.colors,
                                                paint.colorPositions,
                                                paint.angle,
                                                paint.repeat,
                                                paint.shadows
                                            ),
                                            builderIndex,
                                            builderIndex + userName.length,
                                            SPAN_EXCLUSIVE_EXCLUSIVE
                                        )
                                    }
                                }
                                "URL" -> {
                                    if (!paint.imageUrl.isNullOrBlank()) {
                                        appliedStvPaint = true
                                        imagePaint = paint
                                        userNameStartIndex = builderIndex
                                    }
                                }
                            }
                        }
                    }
                    if (!appliedStvPaint && svagaContext != null && svagaContext.repository.isStylesEnabled()) {
                        svagaProfile?.paint?.let { svagaPaint ->
                            if (svagaPaint.type == SvagaCssStyleParser.TYPE_IMAGE && !svagaPaint.imageUrl.isNullOrBlank()) {
                                // Image presets load like 7TV image paints (see loadImages).
                                imagePaint = svagaPaint
                                userNameStartIndex = builderIndex
                            } else if (svagaPaint.type != null && svagaPaint.colors != null && svagaPaint.colorPositions != null) {
                                builder.setSpan(
                                    NamePaintSpan(
                                        userName,
                                        svagaPaint.type,
                                        svagaPaint.colors,
                                        svagaPaint.colorPositions,
                                        svagaPaint.angle,
                                        svagaPaint.repeat,
                                        svagaPaint.shadows
                                    ),
                                    builderIndex,
                                    builderIndex + userName.length,
                                    SPAN_EXCLUSIVE_EXCLUSIVE
                                )
                            }
                        }
                    }
                    builderIndex += userName.length
                    if (!chatMessage.isAction) {
                        builder.append(": ")
                        builderIndex += 2
                    } else {
                        builder.append(" ")
                        builderIndex += 1
                    }
                }
                if (chatMessage.message != null) {
                    val msgStart = builderIndex
                    builder.append(chatMessage.message)
                    if (chatMessage.isAction) {
                        builder.setSpan(ForegroundColorSpan(color), builderIndex, builderIndex + chatMessage.message.length, SPAN_EXCLUSIVE_EXCLUSIVE)
                    }
                    val result = prepareEmotes(chatMessage, chatMessage.message, builder, builderIndex, images, imageClick, useReadableColors, isLightTheme, enableOverlayEmotes, useBoldNames, loggedInUser, chatUrl, getEmoteBytes, savedColors, localTwitchEmotes, showPersonalEmotes, personalEmoteSets, stvUser, thirdPartyEmotes, cheerEmotes, savedLocalTwitchEmotes, savedLocalCheerEmotes, savedLocalEmotes)
                    wasMentioned = result
                    builderIndex = builder.length
                    // Only the text gets the highlight purple; the row keeps the redemption's background.
                    if (chatMessage.reward?.id == ChannelRewardChatInfo.HIGHLIGHT_ID && builderIndex > msgStart) {
                        builder.setSpan(android.text.style.BackgroundColorSpan(HIGHLIGHT_BLOCK), msgStart, builderIndex, SPAN_EXCLUSIVE_EXCLUSIVE)
                        builder.setSpan(ForegroundColorSpan(android.graphics.Color.WHITE), msgStart, builderIndex, SPAN_EXCLUSIVE_EXCLUSIVE)
                    }
                    if (chatMessage.isDeleted && builderIndex > msgStart) {
                        builder.setSpan(StrikethroughSpan(), msgStart, builderIndex, SPAN_EXCLUSIVE_EXCLUSIVE)
                        builder.setSpan(ForegroundColorSpan(getSavedColor("#888888", savedColors, useReadableColors, isLightTheme)), msgStart, builderIndex, SPAN_EXCLUSIVE_EXCLUSIVE)
                    }
                }
                if (chatMessage.translatedMessage != null) {
                    translated = true
                    val result = addTranslation(chatMessage, builder, builderIndex, savedColors, useReadableColors, isLightTheme, showLanguageDownloadDialog, hideErrors)
                    builderIndex = result
                } else {
                    if (translateAllMessages) {
                        translateMessage(chatMessage, null)
                    }
                }
                when {
                    chatMessage.msgId == "announcement" -> itemView.background = announcementBar(chatMessage)
                    chatMessage.isFirst && firstMsgVisibility < 2 -> itemView.background = ChatAccentBarDrawable(FIRST_CHAT_COLOR)
                    chatMessage.reward?.id != null && firstMsgVisibility < 2 ->
                        itemView.background = ChatAccentBarDrawable(accentOf(chatMessage) ?: rewardColor(chatMessage.reward))
                    chatMessage.systemMsg != null || chatMessage.msgId != null ->
                        itemView.background = ChatAccentBarDrawable(noticeAccent(noticeType) ?: accentOf(chatMessage) ?: ChatAccentBarDrawable.TWITCH_PURPLE)
                    wasMentioned -> itemView.setBackgroundResource(R.color.chatMessageMention)
                    svagaContext?.enableZebraStripes == true && svagaContext.rowPosition % 2 == 1 -> {
                        itemView.setBackgroundColor(if (isLightTheme) 0x0A000000 else 0x10FFFFFF)
                    }
                    else -> itemView.setBackgroundResource(0)
                }
            }
        }
        return MessageResult(builder, images, imagePaint, userName, userNameStartIndex, translated)
    }

    private val EVENT_ICONS = mapOf(
        "announcement" to R.drawable.ic_chat_announcement,
        "modiversary" to R.drawable.ic_chat_mod,
        "charitydonation" to R.drawable.ic_chat_gift,
        "rewardgift" to R.drawable.ic_chat_gift,
        "ritual" to R.drawable.ic_chat_first,
        "unraid" to R.drawable.ic_chat_raid,
        "sub" to R.drawable.ic_chat_sub,
        "resub" to R.drawable.ic_chat_sub,
        "primepaidupgrade" to R.drawable.ic_chat_sub,
        "giftpaidupgrade" to R.drawable.ic_chat_sub,
        "anongiftpaidupgrade" to R.drawable.ic_chat_sub,
        "standardpayforward" to R.drawable.ic_chat_gift,
        "communitypayforward" to R.drawable.ic_chat_gift,
        "subgift" to R.drawable.ic_chat_gift,
        "submysterygift" to R.drawable.ic_chat_gift,
        "anonsubgift" to R.drawable.ic_chat_gift,
        "anonsubmysterygift" to R.drawable.ic_chat_gift,
        "raid" to R.drawable.ic_chat_raid,
        "viewermilestone" to R.drawable.ic_chat_first,
        "bitsbadgetier" to R.drawable.ic_chat_first,
    )

    private const val FIRST_CHAT_COLOR = 0xFF9147FF.toInt()

    fun eventIcon(msgId: String?): Int? = msgId?.let { EVENT_ICONS[it] }

    private fun noticeAccent(type: String?): Int? = if (type == "modiversary") MOD_GREEN else null

    private const val MOD_GREEN = 0xFF00AD03.toInt()

    /** Twitch's highlighted-message purple. */
    private const val HIGHLIGHT_BLOCK = 0xFF755EBC.toInt()

    private fun primaryText(isLightTheme: Boolean) = if (isLightTheme) 0xFF0E0E10.toInt() else 0xFFEFEFF1.toInt()

    /** Returns the new end index. */
    private fun appendIcon(builder: SpannableStringBuilder, iconRes: Int, itemView: View, isLightTheme: Boolean): Int {
        val drawable = androidx.core.content.ContextCompat.getDrawable(itemView.context, iconRes)?.mutate() ?: return builder.length
        val size = ((itemView as? android.widget.TextView)?.textSize ?: (14f * itemView.resources.displayMetrics.density)).toInt()
        drawable.setBounds(0, 0, size, size)
        drawable.setTint(primaryText(isLightTheme))
        val start = builder.length
        builder.append("\u00A0 ")
        // Centred like emotes; ALIGN_BOTTOM sat below the header text.
        builder.setSpan(CenteredImageSpan(drawable), start, start + 1, SPAN_EXCLUSIVE_EXCLUSIVE)
        return builder.length
    }

    /** Returns the new end index. */
    private fun appendEventHeader(builder: SpannableStringBuilder, text: String, iconRes: Int?, itemView: View, isLightTheme: Boolean): Int {
        if (iconRes != null) appendIcon(builder, iconRes, itemView, isLightTheme)
        val start = builder.length
        builder.append(text)
        builder.setSpan(ForegroundColorSpan(primaryText(isLightTheme)), start, builder.length, SPAN_EXCLUSIVE_EXCLUSIVE)
        builder.setSpan(StyleSpan(Typeface.BOLD), start, builder.length, SPAN_EXCLUSIVE_EXCLUSIVE)
        builder.append("\n")
        return builder.length
    }

    private fun accentOf(message: ChatMessage): Int? =
        message.accentColor?.let { runCatching { "#$it".toColorInt() }.getOrNull() }

    /** Twitch's announcement colours; PRIMARY is the channel colour. */
    private fun announcementBar(message: ChatMessage): ChatAccentBarDrawable {
        val (top, bottom) = when (message.noticeColor?.uppercase()) {
            "BLUE" -> 0xFF00D6D6.toInt() to 0xFF9146FF.toInt()
            "GREEN" -> 0xFF00DB84.toInt() to 0xFF57BEE6.toInt()
            "ORANGE" -> 0xFFFFB31A.toInt() to 0xFFE0E000.toInt()
            "PURPLE" -> 0xFF9146FF.toInt() to 0xFFFF75E6.toInt()
            else -> (accentOf(message) ?: ChatAccentBarDrawable.TWITCH_PURPLE).let { it to it }
        }
        return ChatAccentBarDrawable(top, endColor = bottom, bothSides = true)
    }

    private fun boldRewardTitle(builder: SpannableStringBuilder, start: Int, string: String, title: String, isLightTheme: Boolean) {
        val at = string.lastIndexOf(title)
        if (at < 0) return
        // Set after the grey span over the whole line, so the title keeps the normal text colour.
        builder.setSpan(ForegroundColorSpan(if (isLightTheme) 0xFF0E0E10.toInt() else 0xFFEFEFF1.toInt()), start + at, start + at + title.length, SPAN_EXCLUSIVE_EXCLUSIVE)
        builder.setSpan(StyleSpan(Typeface.BOLD), start + at, start + at + title.length, SPAN_EXCLUSIVE_EXCLUSIVE)
    }

    /** Returns the new end index. */
    private fun appendRewardCost(builder: SpannableStringBuilder, reward: ChannelPointReward, images: ArrayList<Image>, gray: Int): Int {
        val cost = reward.cost ?: return builder.length
        var index = builder.length
        builder.append(" (")
        builder.setSpan(ForegroundColorSpan(gray), index, index + 2, SPAN_EXCLUSIVE_EXCLUSIVE)
        index += 2
        val iconUrl = reward.pointsIconUrl
        if (iconUrl != null || reward.url1x != null || reward.url2x != null || reward.url4x != null) {
            builder.append(". ")
            builder.setSpan(ForegroundColorSpan(Color.TRANSPARENT), index, index + 1, SPAN_EXCLUSIVE_EXCLUSIVE)
            images.add(Image(
                url1x = iconUrl ?: reward.url1x,
                url2x = iconUrl ?: reward.url2x,
                url3x = iconUrl ?: reward.url4x,
                url4x = iconUrl ?: reward.url4x,
                start = index++,
                end = index++
            ))
        }
        val text = NumberFormat.getInstance().format(cost) + ")"
        builder.append(text)
        builder.setSpan(ForegroundColorSpan(gray), index, index + text.length, SPAN_EXCLUSIVE_EXCLUSIVE)
        return builder.length
    }

    private fun rewardColor(reward: ChannelPointReward): Int =
        reward.backgroundColor?.let { runCatching { it.toColorInt() }.getOrNull() } ?: ChatAccentBarDrawable.TWITCH_PURPLE

    class MessageResult(
        val builder: SpannableStringBuilder,
        val images: ArrayList<Image>,
        val imagePaint: NamePaint?,
        val userName: String?,
        val userNameStartIndex: Int?,
        val translated: Boolean,
    )

    fun addTranslation(chatMessage: ChatMessage, builder: SpannableStringBuilder, startIndex: Int, savedColors: HashMap<String, Int>, useReadableColors: Boolean, isLightTheme: Boolean, showLanguageDownloadDialog: (ChatMessage, String) -> Unit, hideErrors: Boolean): Int {
        var builderIndex = startIndex
        if (!hideErrors || !chatMessage.translationFailed) {
            val translatedMessage = "\n${chatMessage.translatedMessage}"
            builder.append(translatedMessage)
            builder.setSpan(ForegroundColorSpan(getSavedColor("#999999", savedColors, useReadableColors, isLightTheme)), builderIndex, builderIndex + translatedMessage.length, SPAN_EXCLUSIVE_EXCLUSIVE)
            val messageLanguage = chatMessage.messageLanguage
            if (messageLanguage != null) {
                builder.setSpan(object : ClickableSpan() {
                    override fun onClick(widget: View) {
                        showLanguageDownloadDialog(chatMessage, messageLanguage)
                    }

                    override fun updateDrawState(ds: TextPaint) {}
                }, builderIndex, builderIndex + translatedMessage.length, SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            builderIndex += translatedMessage.length
        }
        return builderIndex
    }

    private fun getSavedColor(color: String, savedColors: HashMap<String, Int>, useReadableColors: Boolean, isLightTheme: Boolean): Int {
        return savedColors[color] ?: Color.parseColor(color).let { newColor ->
            if (useReadableColors) {
                adaptUsernameColor(newColor, isLightTheme)
            } else {
                newColor
            }.also { savedColors[color] = it }
        }
    }

    private fun adaptUsernameColor(color: Int, isLightTheme: Boolean): Int {
        val colorArray = FloatArray(3)
        ColorUtils.colorToHSL(color, colorArray)
        if (isLightTheme) {
            val luminanceMax = 0.75f -
                    maxOf(1f - ((colorArray[0] - GREEN_HUE_DEGREES) / 100f).pow(2f), RED_HUE_DEGREES) * 0.4f
            colorArray[2] = minOf(colorArray[2], luminanceMax)
        } else {
            val distToRed = RED_HUE_DEGREES - colorArray[0]
            val distToBlue = BLUE_HUE_DEGREES - colorArray[0]
            val normDistanceToRed = distToRed - TWO_PI_DEGREES * floor((distToRed + PI_DEGREES) / TWO_PI_DEGREES)
            val normDistanceToBlue = distToBlue - TWO_PI_DEGREES * floor((distToBlue + PI_DEGREES) / TWO_PI_DEGREES)

            val luminanceMin = 0.3f +
                    maxOf((1f - (normDistanceToBlue / 40f).pow(2f)) * 0.35f, RED_HUE_DEGREES) +
                    maxOf((1f - (normDistanceToRed / 40f).pow(2f)) * 0.1f, RED_HUE_DEGREES)
            colorArray[2] = maxOf(colorArray[2], luminanceMin)
        }

        return ColorUtils.HSLToColor(colorArray)
    }

    private fun prepareEmotes(chatMessage: ChatMessage, message: String, builder: SpannableStringBuilder, startIndex: Int, images: ArrayList<Image>, imageClick: ((String?, String?, String?, Boolean?, Int?, Boolean?, String?) -> Unit)?, useReadableColors: Boolean, isLightTheme: Boolean, enableOverlayEmotes: Boolean, useBoldNames: Boolean, loggedInUser: String?, chatUrl: String?, getEmoteBytes: ((String, Pair<Long, Int>) -> ByteArray?)?, savedColors: HashMap<String, Int>, localTwitchEmotes: List<TwitchEmote>, showPersonalEmotes: Boolean, personalEmoteSets: Map<String, List<Emote>>, stvUser: StvUser?, thirdPartyEmotes: EmoteNameIndex, cheerEmotes: List<CheerEmote>, savedLocalTwitchEmotes: MutableMap<String, ByteArray>, savedLocalCheerEmotes: MutableMap<String, ByteArray>, savedLocalEmotes: MutableMap<String, ByteArray>): Boolean {
        var wasMentioned = false
        try {
            var builderIndex = startIndex
            val split = builder.substring(builderIndex).split(" ")
            var previousImage: Image? = null
            val twitchEmotes = chatMessage.emotes?.map {
                val realBegin = message.offsetByCodePoints(0, it.begin)
                val realEnd = if (it.begin == realBegin) {
                    it.end
                } else {
                    it.end + realBegin - it.begin
                }
                localTwitchEmotes.find { emote -> emote.id == it.id }?.let { emote ->
                    TwitchEmote(
                        id = emote.id,
                        name = emote.name,
                        localData = emote.localData,
                        format = emote.format,
                        isAnimated = emote.isAnimated,
                        begin = realBegin,
                        end = realEnd,
                        setId = emote.setId,
                        ownerId = emote.ownerId
                    )
                } ?: TwitchEmote(id = it.id, begin = realBegin, end = realEnd)
            }?.sortedBy { it.begin }?.toMutableList()
            val personalEmotes = if (showPersonalEmotes) {
                stvUser?.emoteSetId?.let { setId ->
                    synchronized(personalEmoteSets) {
                        personalEmoteSets[setId]
                    }
                }
            } else null
            for (value in split) {
                if (chatMessage.bits != null) {
                    val bitsCount = value.takeLastWhile { it.isDigit() }
                    val bitsName = value.substringBeforeLast(bitsCount)
                    if (bitsCount.isNotEmpty()) {
                        val emote = synchronized(cheerEmotes) {
                            cheerEmotes.findLast { it.name.equals(bitsName, true) && it.minBits <= bitsCount.toInt() }
                        }
                        if (emote != null) {
                            builder.replace(builderIndex, builderIndex + bitsName.length, ".")
                            builder.setSpan(ForegroundColorSpan(Color.TRANSPARENT), builderIndex, builderIndex + 1, SPAN_EXCLUSIVE_EXCLUSIVE)
                            if (imageClick != null) {
                                builder.setSpan(object : ClickableSpan() {
                                    override fun onClick(widget: View) {
                                        imageClick(emote.url4x ?: emote.url3x ?: emote.url2x ?: emote.url1x, value, emote.format, emote.isAnimated, null, null, null)
                                    }

                                    override fun updateDrawState(ds: TextPaint) {}
                                }, builderIndex, builderIndex + 1, SPAN_EXCLUSIVE_EXCLUSIVE)
                            }
                            images.add(Image(
                                localData = emote.localData?.let { getLocalEmoteData(emote.name + emote.minBits, it, savedLocalCheerEmotes, chatUrl, getEmoteBytes) },
                                url1x = emote.url1x,
                                url2x = emote.url2x,
                                url3x = emote.url3x,
                                url4x = emote.url4x,
                                format = emote.format,
                                isAnimated = emote.isAnimated,
                                isEmote = true,
                                start = builderIndex,
                                end = builderIndex + 1
                            ))
                            builderIndex += 1
                            if (!emote.color.isNullOrBlank()) {
                                builder.setSpan(ForegroundColorSpan(getSavedColor(emote.color, savedColors, useReadableColors, isLightTheme)), builderIndex, builderIndex + bitsCount.length, SPAN_EXCLUSIVE_EXCLUSIVE)
                            }
                            if (!twitchEmotes.isNullOrEmpty()) {
                                val removed = bitsName.length - 1
                                twitchEmotes.forEach {
                                    it.begin -= removed
                                    it.end -= removed
                                }
                            }
                            previousImage = null
                            builderIndex += bitsCount.length + 1
                            continue
                        }
                    }
                }
                val emote = personalEmotes?.find {
                    it.name == value
                } ?: thirdPartyEmotes[value]
                if (emote != null) {
                    if (emote.isOverlayEmote && enableOverlayEmotes && previousImage != null) {
                        builder.replace(builderIndex - 1, builderIndex + value.length, "")
                        val image = Image(
                            localData = emote.localData?.let { getLocalEmoteData(emote.name!!, it, savedLocalEmotes, chatUrl, getEmoteBytes) },
                            url1x = emote.url1x,
                            url2x = emote.url2x,
                            url3x = emote.url3x,
                            url4x = emote.url4x,
                            format = emote.format,
                            isAnimated = emote.isAnimated,
                            isEmote = true,
                            thirdParty = emote.thirdParty,
                            start = previousImage.start,
                            end = previousImage.end
                        )
                        if (!twitchEmotes.isNullOrEmpty()) {
                            val removed = value.length + 1
                            twitchEmotes.forEach {
                                it.begin -= removed
                                it.end -= removed
                            }
                        }
                        previousImage.overlayEmote = image
                        previousImage = image
                        continue
                    } else {
                        builder.replace(builderIndex, builderIndex + value.length, ".")
                        builder.setSpan(ForegroundColorSpan(Color.TRANSPARENT), builderIndex, builderIndex + 1, SPAN_EXCLUSIVE_EXCLUSIVE)
                        if (imageClick != null) {
                            builder.setSpan(object : ClickableSpan() {
                                override fun onClick(widget: View) {
                                    imageClick(emote.url4x ?: emote.url3x ?: emote.url2x ?: emote.url1x, emote.name, emote.format, emote.isAnimated, emote.source, emote.thirdParty, null)
                                }

                                override fun updateDrawState(ds: TextPaint) {}
                            }, builderIndex, builderIndex + 1, SPAN_EXCLUSIVE_EXCLUSIVE)
                        }
                        val image = Image(
                            localData = emote.localData?.let { getLocalEmoteData(emote.name!!, it, savedLocalEmotes, chatUrl, getEmoteBytes) },
                            url1x = emote.url1x,
                            url2x = emote.url2x,
                            url3x = emote.url3x,
                            url4x = emote.url4x,
                            format = emote.format,
                            isAnimated = emote.isAnimated,
                            isEmote = true,
                            thirdParty = emote.thirdParty,
                            start = builderIndex,
                            end = builderIndex + 1
                        )
                        images.add(image)
                        if (!twitchEmotes.isNullOrEmpty()) {
                            val removed = value.length - 1
                            twitchEmotes.forEach {
                                it.begin -= removed
                                it.end -= removed
                            }
                        }
                        previousImage = image
                        builderIndex += 2
                        continue
                    }
                }
                val twitchEmote = twitchEmotes?.firstOrNull()?.let { first ->
                    val messageIndex = builderIndex - startIndex
                    when {
                        first.begin == messageIndex -> first
                        first.begin < messageIndex -> {
                            twitchEmotes.remove(first)
                            twitchEmotes.firstOrNull()?.takeIf { it.begin == messageIndex }
                        }
                        else -> null
                    }
                }
                if (twitchEmote != null) {
                    twitchEmotes.remove(twitchEmote)
                    builder.replace(builderIndex, builderIndex + value.length, ".")
                    builder.setSpan(ForegroundColorSpan(Color.TRANSPARENT), builderIndex, builderIndex + 1, SPAN_EXCLUSIVE_EXCLUSIVE)
                    val emote = localTwitchEmotes.find { emote -> emote.id == twitchEmote.id }?.let { emote ->
                        TwitchEmote(
                            id = emote.id,
                            name = emote.name,
                            localData = emote.localData,
                            format = emote.format,
                            isAnimated = emote.isAnimated,
                            begin = builderIndex,
                            end = builderIndex + 1,
                            setId = emote.setId,
                            ownerId = emote.ownerId
                        )
                    } ?: TwitchEmote(id = twitchEmote.id)
                    if (imageClick != null) {
                        builder.setSpan(object : ClickableSpan() {
                            override fun onClick(widget: View) {
                                imageClick(emote.url4x ?: emote.url3x ?: emote.url2x ?: emote.url1x, value, emote.format, emote.isAnimated, null, null, emote.id)
                            }

                            override fun updateDrawState(ds: TextPaint) {}
                        }, builderIndex, builderIndex + 1, SPAN_EXCLUSIVE_EXCLUSIVE)
                    }
                    val image = Image(
                        localData = emote.localData?.let { getLocalEmoteData(emote.id!!, it, savedLocalTwitchEmotes, chatUrl, getEmoteBytes) },
                        url1x = emote.url1x,
                        url2x = emote.url2x,
                        url3x = emote.url3x,
                        url4x = emote.url4x,
                        format = emote.format,
                        isAnimated = emote.isAnimated,
                        isEmote = true,
                        start = builderIndex,
                        end = builderIndex + 1
                    )
                    images.add(image)
                    if (twitchEmotes.isNotEmpty()) {
                        val removed = value.length - 1
                        twitchEmotes.forEach {
                            it.begin -= removed
                            it.end -= removed
                        }
                    }
                    previousImage = image
                    builderIndex += 2
                    continue
                }
                if (Patterns.WEB_URL.matcher(value).matches()) {
                    val url = if (value.startsWith("http")) value else "https://$value"
                    builder.setSpan(URLSpan(url), builderIndex, builderIndex + value.length, SPAN_EXCLUSIVE_EXCLUSIVE)
                    previousImage = null
                    builderIndex += value.length + 1
                    continue
                }
                if (value.startsWith('@') && useBoldNames) {
                    builder.setSpan(StyleSpan(Typeface.BOLD), builderIndex, builderIndex + value.length, SPAN_EXCLUSIVE_EXCLUSIVE)
                }
                if (!wasMentioned &&
                    !loggedInUser.isNullOrBlank() &&
                    value.contains(loggedInUser, true) &&
                    chatMessage.userId != null &&
                    chatMessage.userLogin != loggedInUser
                ) {
                    wasMentioned = true
                }
                previousImage = null
                builderIndex += value.length + 1
            }
        } catch (e: Exception) {

        }
        return wasMentioned
    }

    private fun getLocalEmoteData(name: String, data: Pair<Long, Int>, savedLocalEmotes: MutableMap<String, ByteArray>, chatUrl: String?, getEmoteBytes: ((String, Pair<Long, Int>) -> ByteArray?)?): ByteArray? {
        return savedLocalEmotes[name] ?: chatUrl?.let { url ->
            getEmoteBytes?.let { get ->
                get(url, data)?.also {
                    if (savedLocalEmotes.size >= 100) {
                        savedLocalEmotes.remove(savedLocalEmotes.keys.first())
                    }
                    savedLocalEmotes[name] = it
                }
            }
        }
    }

    fun loadImages(itemView: View, bind: (SpannableStringBuilder) -> Unit, images: List<Image>, imagePaint: NamePaint?, userName: String?, userNameStartIndex: Int?, backgroundColor: Int, builder: SpannableStringBuilder, translated: Boolean, emoteSize: Int, badgeSize: Int, emoteQuality: String, animateGifs: Boolean, enableOverlayEmotes: Boolean, chatMessage: ChatMessage, savedColors: HashMap<String, Int>, useReadableColors: Boolean, isLightTheme: Boolean, showLanguageDownloadDialog: (ChatMessage, String) -> Unit, hideErrors: Boolean) {
        if (imagePaint != null) {
            itemView.context.imageLoader.enqueue(
                ImageRequest.Builder(itemView.context).apply {
                    data(imagePaint.imageUrl)
                    httpHeaders(NetworkHeaders.Builder().apply {
                        add("User-Agent", "ThystTV/" + BuildConfig.VERSION_NAME)
                    }.build())
                    target(
                        onSuccess = {
                            (it.asDrawable(itemView.resources)).let { result ->
                                if (result is Animatable && animateGifs) {
                                    result.callback = object : Drawable.Callback {
                                        override fun unscheduleDrawable(who: Drawable, what: Runnable) {
                                            itemView.removeCallbacks(what)
                                        }

                                        override fun invalidateDrawable(who: Drawable) {
                                            itemView.invalidate()
                                        }

                                        override fun scheduleDrawable(who: Drawable, what: Runnable, `when`: Long) {
                                            itemView.postDelayed(what, `when`)
                                        }
                                    }
                                    (result as Animatable).start()
                                }
                                try {
                                    builder.setSpan(
                                        if (imagePaint.id?.startsWith("svaga:") == true) {
                                            SvagaImageNameSpan(userName!!, imagePaint.shadows, result)
                                        } else NamePaintImageSpan(
                                            userName!!,
                                            imagePaint.shadows,
                                            (itemView.background as? ColorDrawable)?.color,
                                            backgroundColor,
                                            result
                                        ),
                                        userNameStartIndex!!,
                                        userNameStartIndex + userName.length,
                                        SPAN_EXCLUSIVE_EXCLUSIVE
                                    )
                                } catch (e: IndexOutOfBoundsException) {
                                }
                                if (!translated && chatMessage.translatedMessage != null) {
                                    addTranslation(chatMessage, builder, builder.length, savedColors, useReadableColors, isLightTheme, showLanguageDownloadDialog, hideErrors)
                                }
                                bind(builder)
                            }
                        },
                    )
                }.build()
            )
        }
        images.forEach { image ->
            loadImage(itemView, image, emoteQuality) { result ->
                val imageSize = if (image.isEmote) {
                    emoteSize
                } else {
                    badgeSize
                }
                val widthRatio = result.intrinsicWidth.toFloat() / result.intrinsicHeight.toFloat()
                val size = if (widthRatio == 1f) {
                    imageSize to imageSize
                } else {
                    (imageSize * widthRatio).toInt() to imageSize
                }
                result.setBounds(0, 0, size.first, size.second)
                if (result is Animatable && image.isAnimated && animateGifs) {
                    result.callback = object : Drawable.Callback {
                        override fun unscheduleDrawable(who: Drawable, what: Runnable) {
                            itemView.removeCallbacks(what)
                        }

                        override fun invalidateDrawable(who: Drawable) {
                            itemView.invalidate()
                        }

                        override fun scheduleDrawable(who: Drawable, what: Runnable, `when`: Long) {
                            itemView.postDelayed(what, `when`)
                        }
                    }
                    (result as Animatable).start()
                }
                if (image.overlayEmote != null) {
                    val drawables = arrayOf(result)
                    nextOverlayEmote(drawables, image.overlayEmote!!, image, itemView, bind, builder, translated, emoteSize, emoteQuality, animateGifs, enableOverlayEmotes, chatMessage, savedColors, useReadableColors, isLightTheme, showLanguageDownloadDialog, hideErrors)
                } else {
                    builder.setSpan(CenteredImageSpan(result), image.start, image.end, SPAN_EXCLUSIVE_EXCLUSIVE)
                    if (!translated && chatMessage.translatedMessage != null) {
                        addTranslation(chatMessage, builder, builder.length, savedColors, useReadableColors, isLightTheme, showLanguageDownloadDialog, hideErrors)
                    }
                    bind(builder)
                }
            }
        }
    }

    private fun nextOverlayEmote(drawables: Array<Drawable>, image: Image, bottomImage: Image, itemView: View, bind: (SpannableStringBuilder) -> Unit, builder: SpannableStringBuilder, translated: Boolean, emoteSize: Int, emoteQuality: String, animateGifs: Boolean, enableOverlayEmotes: Boolean, chatMessage: ChatMessage, savedColors: HashMap<String, Int>, useReadableColors: Boolean, isLightTheme: Boolean, showLanguageDownloadDialog: (ChatMessage, String) -> Unit, hideErrors: Boolean) {
        loadImage(itemView, image, emoteQuality) { result ->
            val widthRatio = result.intrinsicWidth.toFloat() / result.intrinsicHeight.toFloat()
            val size = if (widthRatio == 1f) {
                emoteSize to emoteSize
            } else {
                (emoteSize * widthRatio).toInt() to emoteSize
            }
            result.setBounds(0, 0, size.first, size.second)
            if (result is Animatable && image.isAnimated && animateGifs) {
                result.callback = object : Drawable.Callback {
                    override fun unscheduleDrawable(who: Drawable, what: Runnable) {
                        itemView.removeCallbacks(what)
                    }

                    override fun invalidateDrawable(who: Drawable) {
                        itemView.invalidate()
                    }

                    override fun scheduleDrawable(who: Drawable, what: Runnable, `when`: Long) {
                        itemView.postDelayed(what, `when`)
                    }
                }
                (result as Animatable).start()
            }
            val array = drawables.plus(result)
            if (image.overlayEmote != null) {
                nextOverlayEmote(array, image.overlayEmote!!, bottomImage, itemView, bind, builder, translated, emoteSize, emoteQuality, animateGifs, enableOverlayEmotes, chatMessage, savedColors, useReadableColors, isLightTheme, showLanguageDownloadDialog, hideErrors)
            } else {
                val layer = LayerDrawable(array)
                val width = array.maxOf { it.bounds.right }
                val height = array.maxOf { it.bounds.bottom }
                layer.setBounds(0, 0, width, height)
                builder.setSpan(CenteredImageSpan(layer), bottomImage.start, bottomImage.end, SPAN_EXCLUSIVE_EXCLUSIVE)
                if (!translated && chatMessage.translatedMessage != null) {
                    addTranslation(chatMessage, builder, builder.length, savedColors, useReadableColors, isLightTheme, showLanguageDownloadDialog, hideErrors)
                }
                bind(builder)
            }
        }
    }

    private fun loadImage(view: View, image: Image, emoteQuality: String, onLoaded: (Drawable) -> Unit) {
        view.context.imageLoader.enqueue(
            ImageRequest.Builder(view.context).apply {
                data(image.localData ?: when (emoteQuality) {
                    "4" -> image.url4x ?: image.url3x ?: image.url2x ?: image.url1x
                    "3" -> image.url3x ?: image.url2x ?: image.url1x
                    "2" -> image.url2x ?: image.url1x
                    else -> image.url1x
                })
                if (image.thirdParty) {
                    httpHeaders(NetworkHeaders.Builder().apply {
                        add("User-Agent", "ThystTV/" + BuildConfig.VERSION_NAME)
                    }.build())
                }
                target(
                    onSuccess = {
                        onLoaded((it.asDrawable(view.resources)))
                    },
                )
            }.build()
        )
    }

}
