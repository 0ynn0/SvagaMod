package com.github.andreyasadchy.xtra.ui.player.debug

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.SystemClock
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.annotation.OptIn
import androidx.core.content.getSystemService
import androidx.core.view.isVisible
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import com.github.andreyasadchy.xtra.devtools.DebugSection
import kotlin.math.roundToLong

/** Debug-only floating diagnostics panel over the player. */
@OptIn(UnstableApi::class)
internal class PlayerDebugPanel(
    private val host: ViewGroup,
    private val videoFrame: ViewGroup,
    private val source: Source,
) {

    interface Source {
        /** MediaController or ExoPlayer; used for frame stepping. */
        fun player(): Player?
        fun isSeekableVideo(): Boolean
        fun chatSections(): List<DebugSection>
        fun displayRows(): List<Pair<String, String>>
        fun reconnectChat()
    }

    private enum class Tab(val label: String) { VIDEO("Видео"), CHAT("Чат"), SVAGA("Свага+") }

    private val context = host.context
    private val density = context.resources.displayMetrics.density

    private var tab = Tab.VIDEO
    private var collapsed = false
    private var lastRendered = -1L
    private var lastRenderedAt = 0L
    private var renderFps: Double? = null

    private val overlay = PlayerDebugOverlay(context)
    private lateinit var card: LinearLayout
    private lateinit var body: TextView
    private lateinit var bodyScroll: ScrollView
    private lateinit var tools: LinearLayout
    private lateinit var toolsScroll: HorizontalScrollView
    private val tabViews = mutableMapOf<Tab, TextView>()

    private val refresh = object : Runnable {
        override fun run() {
            render()
            card.postDelayed(this, REFRESH_MS)
        }
    }

    fun show() {
        card = buildCard()
        val width = (host.width - dp(16)).coerceAtMost(dp(360)).takeIf { it > 0 } ?: dp(320)
        host.addView(card, ViewGroup.MarginLayoutParams(width, ViewGroup.LayoutParams.WRAP_CONTENT).let {
            if (host is FrameLayout) FrameLayout.LayoutParams(it) else it
        })
        card.translationX = dp(8).toFloat()
        card.translationY = dp(8).toFloat()
        videoFrame.addView(overlay, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        selectTab(Tab.VIDEO)
        card.post(refresh)
    }

    fun dismiss() {
        card.removeCallbacks(refresh)
        (card.parent as? ViewGroup)?.removeView(card)
        (overlay.parent as? ViewGroup)?.removeView(overlay)
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun buildCard(): LinearLayout {
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), dp(8), dp(10), dp(10))
            background = GradientDrawable().apply {
                cornerRadius = dp(6).toFloat()
                setColor(Color.argb(232, 14, 14, 18))
                setStroke(dp(1), Color.argb(60, 255, 255, 255))
            }
            elevation = dp(32).toFloat()
            isClickable = true
        }

        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        header.addView(text("DEBUG", 11f, ACCENT, bold = true).apply { setPadding(0, 0, dp(8), 0) })
        Tab.entries.forEach { t ->
            val view = text(t.label, 12f, Color.WHITE).apply {
                setPadding(dp(8), dp(4), dp(8), dp(4))
                setOnClickListener { selectTab(t) }
            }
            tabViews[t] = view
            header.addView(view)
        }
        header.addView(View(context), LinearLayout.LayoutParams(0, 1, 1f))
        header.addView(iconButton("–") { toggleCollapsed() })
        header.addView(iconButton("✕") { dismissFromUser() })
        attachDrag(header)
        root.addView(header)

        toolsScroll = HorizontalScrollView(context).apply { isHorizontalScrollBarEnabled = false }
        tools = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        toolsScroll.addView(tools)
        root.addView(toolsScroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(6)
        })

        bodyScroll = ScrollView(context).apply { isVerticalScrollBarEnabled = true }
        body = TextView(context).apply {
            typeface = Typeface.MONOSPACE
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            setTextColor(Color.WHITE)
            setLineSpacing(0f, 1.05f)
            setTextIsSelectable(false)
        }
        bodyScroll.addView(body)
        val maxBody = (host.height * 0.5f).toInt().coerceIn(dp(160), dp(440))
        root.addView(bodyScroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, maxBody).apply {
            topMargin = dp(6)
        })
        return root
    }

    private fun selectTab(t: Tab) {
        tab = t
        if (collapsed) toggleCollapsed()
        tabViews.forEach { (key, view) ->
            view.background = if (key == t) pill(Color.argb(70, 255, 255, 255)) else null
            view.alpha = if (key == t) 1f else 0.7f
        }
        buildTools()
        bodyScroll.scrollTo(0, 0)
        render()
    }

    private fun buildTools() {
        tools.removeAllViews()
        when (tab) {
            Tab.VIDEO -> {
                tools.addView(toggleChip("Рамка кадра", overlay.showOutline) { overlay.showOutline = it })
                tools.addView(toggleChip("Сетка", overlay.showGrid) { overlay.showGrid = it })
                if (source.isSeekableVideo()) {
                    tools.addView(chip("◀ кадр") { stepFrame(-1) })
                    tools.addView(chip("кадр ▶") { stepFrame(1) })
                }
            }
            Tab.CHAT -> tools.addView(chip("Переподключить чат") {
                source.reconnectChat()
                toast("Чат переподключается")
            })
            Tab.SVAGA -> Unit
        }
        tools.addView(chip("Копировать всё") { copyAll() })
    }

    private fun toggleCollapsed() {
        collapsed = !collapsed
        toolsScroll.isVisible = !collapsed
        bodyScroll.isVisible = !collapsed
        if (!collapsed) render()
    }

    private fun dismissFromUser() {
        dismiss()
        onClosed?.invoke()
    }

    var onClosed: (() -> Unit)? = null

    @SuppressLint("ClickableViewAccessibility")
    private fun attachDrag(handle: View) {
        var startX = 0f
        var startY = 0f
        var originX = 0f
        var originY = 0f
        handle.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startX = event.rawX
                    startY = event.rawY
                    originX = card.translationX
                    originY = card.translationY
                    false
                }
                MotionEvent.ACTION_MOVE -> {
                    val maxX = (host.width - card.width).coerceAtLeast(0).toFloat()
                    val maxY = (host.height - card.height).coerceAtLeast(0).toFloat()
                    card.translationX = (originX + event.rawX - startX).coerceIn(0f, maxX)
                    card.translationY = (originY + event.rawY - startY).coerceIn(0f, maxY)
                    true
                }
                else -> false
            }
        }
    }

    private fun render() {
        if (collapsed) return
        val sections = when (tab) {
            Tab.VIDEO -> videoSections()
            Tab.CHAT -> safeChatSections().filterNot { it.title.startsWith(SVAGA_PREFIX) }
            Tab.SVAGA -> safeChatSections().filter { it.title.startsWith(SVAGA_PREFIX) }
                .ifEmpty { listOf(DebugSection("Свага+", listOf("Состояние" to "чат не открыт"))) }
        }
        body.text = format(sections)
    }

    private fun videoSections(): List<DebugSection> {
        val exo = PlayerDebugStats.player
        val counters = exo?.videoDecoderCounters?.also { it.ensureUpdated() }
        val now = SystemClock.elapsedRealtime()
        if (counters != null) {
            val rendered = counters.renderedOutputBufferCount.toLong()
            if (lastRendered >= 0 && now > lastRenderedAt && rendered >= lastRendered) {
                renderFps = (rendered - lastRendered) * 1000.0 / (now - lastRenderedAt)
            }
            lastRendered = rendered
            lastRenderedAt = now
        }
        return PlayerDebugReport.videoSections(exo, source.player(), renderFps, source.displayRows())
    }

    private fun safeChatSections(): List<DebugSection> = try {
        source.chatSections()
    } catch (e: Exception) {
        listOf(DebugSection("Чат", listOf("Ошибка" to (e.message ?: e.javaClass.simpleName))))
    }

    private fun format(sections: List<DebugSection>): CharSequence {
        val out = SpannableStringBuilder()
        sections.forEachIndexed { index, section ->
            if (index > 0) out.append('\n')
            val titleStart = out.length
            out.append(section.title).append('\n')
            out.setSpan(ForegroundColorSpan(ACCENT), titleStart, out.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            out.setSpan(StyleSpan(Typeface.BOLD), titleStart, out.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            section.rows.forEach { (label, value) ->
                val labelStart = out.length
                out.append(label).append(": ")
                out.setSpan(ForegroundColorSpan(LABEL), labelStart, out.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                out.append(value).append('\n')
            }
        }
        return out
    }

    private fun copyAll() {
        val text = buildString {
            append(videoSections().joinToString("\n") { it.toPlainText() })
            append('\n')
            append(safeChatSections().joinToString("\n") { it.toPlainText() })
        }
        context.getSystemService<ClipboardManager>()?.setPrimaryClip(ClipData.newPlainText("player debug", text))
        toast("Отчёт скопирован")
    }

    private fun stepFrame(direction: Int) {
        val player = source.player() ?: return
        val fps = PlayerDebugStats.player?.videoFormat?.frameRate?.takeIf { it > 0f } ?: 30f
        val step = (1000f / fps).roundToLong().coerceAtLeast(1L)
        player.pause()
        player.seekTo((player.currentPosition + direction * step).coerceAtLeast(0L))
    }

    private fun text(value: String, sp: Float, color: Int, bold: Boolean = false) = TextView(context).apply {
        text = value
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
        setTextColor(color)
        if (bold) setTypeface(typeface, Typeface.BOLD)
    }

    private fun iconButton(label: String, onClick: () -> Unit) = text(label, 15f, Color.WHITE).apply {
        gravity = Gravity.CENTER
        minWidth = dp(32)
        setPadding(dp(6), dp(2), dp(6), dp(2))
        setOnClickListener { onClick() }
    }

    private fun chip(label: String, onClick: () -> Unit) = text(label, 11.5f, Color.WHITE).apply {
        background = pill(Color.argb(46, 255, 255, 255))
        setPadding(dp(10), dp(5), dp(10), dp(5))
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            marginEnd = dp(6)
        }
        setOnClickListener { onClick() }
    }

    private fun toggleChip(label: String, initial: Boolean, onChange: (Boolean) -> Unit): TextView {
        var on = initial
        return chip(label) {}.apply {
            fun paint() {
                background = pill(if (on) Color.argb(200, 255, 196, 0) else Color.argb(46, 255, 255, 255))
                setTextColor(if (on) Color.BLACK else Color.WHITE)
            }
            paint()
            setOnClickListener {
                on = !on
                onChange(on)
                paint()
            }
        }
    }

    private fun pill(color: Int) = GradientDrawable().apply {
        cornerRadius = dp(4).toFloat()
        setColor(color)
    }

    private fun toast(message: String) = Toast.makeText(context, message, Toast.LENGTH_SHORT).show()

    private fun dp(value: Int): Int = (value * density).toInt()

    private companion object {
        const val REFRESH_MS = 500L
        const val SVAGA_PREFIX = "Свага+"
        val ACCENT = Color.rgb(255, 196, 0)
        val LABEL = Color.rgb(160, 168, 184)
    }
}
