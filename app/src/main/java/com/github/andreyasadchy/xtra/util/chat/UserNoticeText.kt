package com.github.andreyasadchy.xtra.util.chat

import android.content.Context
import com.github.andreyasadchy.xtra.R
import com.github.andreyasadchy.xtra.model.chat.ChatMessage
import java.math.BigDecimal
import java.text.NumberFormat
import java.util.Currency

/**
 * Twitch sends USERNOTICE `system-msg` in English only; this rebuilds it from `msg-id` and the
 * `msg-param-*` tags (https://dev.twitch.tv/docs/chat/irc/#usernotice). Null keeps Twitch's text.
 */
object UserNoticeText {

    private val MOD_ANNIVERSARY = Regex("""has been a moderator for (\d+) months?""", RegexOption.IGNORE_CASE)

    /** The notice's real type: a shared-chat notice's source type, a moderator anniversary by its text. */
    fun type(message: ChatMessage): String? = when {
        message.msgId == "sharedchatnotice" -> message.noticeParams?.get("source-msg-id") ?: message.msgId
        message.msgId != "modiversary" && modMonths(message.systemMsg) != null -> "modiversary"
        else -> message.msgId
    }

    fun format(context: Context, message: ChatMessage): String? {
        val params = message.noticeParams.orEmpty()
        val type = type(message)
        val name = message.userName ?: message.userLogin ?: return null
        return runCatching { format(context, type, params, name, message.systemMsg) }.getOrNull()
    }

    internal fun format(context: Context, type: String?, params: Map<String, String>, name: String, systemMsg: String?): String? {
        val res = context.resources
        val number = NumberFormat.getIntegerInstance()
        fun int(key: String) = params["msg-param-$key"]?.toIntOrNull()
        fun text(key: String) = params["msg-param-$key"]?.takeIf { it.isNotBlank() }
        fun months(count: Int) = res.getQuantityString(R.plurals.notice_months, count, number.format(count))
        fun tier(): String = when (val plan = text("sub-plan")) {
            "Prime" -> context.getString(R.string.notice_tier_prime)
            null -> context.getString(R.string.notice_tier, "1")
            else -> context.getString(R.string.notice_tier, ((plan.toIntOrNull() ?: 1000) / 1000).coerceAtLeast(1).toString())
        }
        fun giftTotal() = int("sender-count")?.takeIf { it > 0 }?.let { " " + context.getString(R.string.notice_gift_total, number.format(it)) }.orEmpty()
        return when (type) {
            "sub" -> context.getString(R.string.notice_sub, name, tier())
            "resub" -> {
                val total = int("cumulative-months") ?: int("months") ?: return null
                val streak = int("streak-months")?.takeIf { it > 1 && params["msg-param-should-share-streak"] == "1" }
                context.getString(R.string.notice_resub, name, tier(), months(total)) +
                    (streak?.let { " " + context.getString(R.string.notice_streak, months(it)) } ?: "")
            }
            "subgift" -> {
                val recipient = text("recipient-display-name") ?: text("recipient-user-name") ?: return null
                context.getString(R.string.notice_subgift, name, tier(), recipient) + giftTotal()
            }
            "anonsubgift" -> {
                val recipient = text("recipient-display-name") ?: text("recipient-user-name") ?: return null
                context.getString(R.string.notice_subgift, context.getString(R.string.notice_anonymous), tier(), recipient)
            }
            "submysterygift" -> {
                val count = int("mass-gift-count") ?: return null
                context.getString(R.string.notice_mystery_gift, name, res.getQuantityString(R.plurals.notice_gift_subs, count, number.format(count)), tier()) + giftTotal()
            }
            "anonsubmysterygift" -> {
                val count = int("mass-gift-count") ?: return null
                context.getString(R.string.notice_mystery_gift, context.getString(R.string.notice_anonymous), res.getQuantityString(R.plurals.notice_gift_subs, count, number.format(count)), tier())
            }
            "giftpaidupgrade" -> context.getString(R.string.notice_gift_upgrade, name, text("sender-name") ?: text("sender-login") ?: return null)
            "anongiftpaidupgrade" -> context.getString(R.string.notice_anon_gift_upgrade, name)
            "primepaidupgrade" -> context.getString(R.string.notice_prime_upgrade, name, tier())
            "raid" -> {
                val raider = text("displayName") ?: text("login") ?: name
                val viewers = int("viewerCount") ?: return null
                context.getString(R.string.notice_raid, raider, res.getQuantityString(R.plurals.notice_viewers, viewers, number.format(viewers)))
            }
            "unraid" -> context.getString(R.string.notice_unraid)
            "bitsbadgetier" -> context.getString(R.string.notice_bits_badge, name, number.format(int("threshold") ?: return null))
            "viewermilestone" -> {
                if (text("category") != "watch-streak") return null
                val streams = int("value") ?: return null
                context.getString(R.string.notice_watch_streak, name, res.getQuantityString(R.plurals.notice_streams, streams, number.format(streams)))
            }
            "standardpayforward" -> {
                val recipient = text("recipient-display-name") ?: text("recipient-user-name") ?: return null
                val prior = text("prior-gifter-display-name")?.takeIf { params["msg-param-prior-gifter-anonymous"] != "true" }
                if (prior != null) context.getString(R.string.notice_pay_forward_user_from, name, recipient, prior)
                else context.getString(R.string.notice_pay_forward_user, name, recipient)
            }
            "communitypayforward" -> {
                val prior = text("prior-gifter-display-name")?.takeIf { params["msg-param-prior-gifter-anonymous"] != "true" }
                if (prior != null) context.getString(R.string.notice_pay_forward_community_from, name, prior)
                else context.getString(R.string.notice_pay_forward_community, name)
            }
            "charitydonation" -> {
                val charity = text("charity-name") ?: return null
                val amount = int("donation-amount") ?: return null
                val exponent = int("exponent") ?: 2
                val money = NumberFormat.getCurrencyInstance().apply {
                    text("donation-currency")?.let { code -> runCatching { currency = Currency.getInstance(code) } }
                }.format(BigDecimal.valueOf(amount.toLong(), exponent))
                context.getString(R.string.notice_charity, name, money, charity)
            }
            "ritual" -> if (text("ritual-name") == "new_chatter") context.getString(R.string.notice_new_chatter, name) else null
            "modiversary" -> context.getString(R.string.notice_modiversary, name, months(int("months") ?: modMonths(systemMsg) ?: return null))
            else -> modMonths(systemMsg)?.let { context.getString(R.string.notice_modiversary, name, months(it)) }
        }
    }

    private fun modMonths(systemMsg: String?) = systemMsg?.let { MOD_ANNIVERSARY.find(it)?.groupValues?.get(1)?.toIntOrNull() }

    /** The tags [format] needs, IRC-unescaped. */
    fun params(prefixes: Map<String, String?>): Map<String, String>? = prefixes.entries
        .filter { (key, value) -> value != null && (key.startsWith("msg-param-") || key == "source-msg-id") }
        .associate { (key, value) -> key to unescape(value!!) }
        .takeIf { it.isNotEmpty() }

    private fun unescape(value: String) = buildString {
        var i = 0
        while (i < value.length) {
            val c = value[i]
            if (c == '\\' && i + 1 < value.length) {
                when (value[i + 1]) {
                    's' -> append(' ')
                    ':' -> append(';')
                    '\\' -> append('\\')
                    'r' -> append('\r')
                    'n' -> append('\n')
                    else -> append(value[i + 1])
                }
                i += 2
            } else {
                append(c)
                i++
            }
        }
    }
}
