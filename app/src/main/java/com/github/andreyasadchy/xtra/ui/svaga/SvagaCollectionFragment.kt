package com.github.andreyasadchy.xtra.ui.svaga

import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.view.isVisible
import androidx.core.widget.NestedScrollView
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.github.andreyasadchy.xtra.R
import com.github.andreyasadchy.xtra.svagaplus.SvagaCollectible
import com.github.andreyasadchy.xtra.svagaplus.SvagaHubState
import com.github.andreyasadchy.xtra.svagaplus.SvagaResult
import com.github.andreyasadchy.xtra.svagaplus.SvagaViewerRepository
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.color.MaterialColors
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class SvagaCollectionFragment : Fragment() {

    @Inject
    lateinit var repository: SvagaViewerRepository

    private var content: LinearLayout? = null
    private var focusedId: String? = null
    private var busy = false

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val ctx = requireContext()
        val column = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(24))
        }
        content = column
        focusedId = savedInstanceState?.getString(KEY_FOCUSED)
        return NestedScrollView(ctx).apply { addView(column) }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                repository.state.collect(::render)
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(KEY_FOCUSED, focusedId)
    }

    private fun render(state: SvagaHubState) {
        val column = content ?: return
        column.removeAllViews()
        val collection = state.collection
        if (collection == null || collection.badges.isEmpty()) {
            column.addView(message(
                if (collection == null && state.loading) getString(R.string.svaga_hub_loading) else getString(R.string.svaga_collection_empty),
            ))
            return
        }
        val focused = collection.badges.firstOrNull { it.id == (focusedId ?: collection.selectedId) }
        column.addView(detailCard(focused, collection.selectedId))
        column.addView(TextView(requireContext()).apply {
            setText(R.string.svaga_collection_all)
            setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_TitleSmall)
            setPadding(0, dp(20), 0, dp(8))
        })
        val tiles = listOf<SvagaCollectible?>(null) + collection.badges
        tiles.chunked(COLUMNS).forEach { rowItems ->
            val row = LinearLayout(requireContext()).apply { orientation = LinearLayout.HORIZONTAL }
            rowItems.forEach { badge -> row.addView(tile(badge, collection.selectedId, focused?.id), tileParams()) }
            repeat(COLUMNS - rowItems.size) { row.addView(View(requireContext()), tileParams()) }
            column.addView(row)
        }
    }

    private fun detailCard(badge: SvagaCollectible?, selectedId: String?): View {
        val ctx = requireContext()
        val card = MaterialCardView(ctx).apply {
            radius = dp(6).toFloat()
            cardElevation = 0f
            strokeWidth = dp(1)
            setStrokeColor(MaterialColors.getColor(this, com.google.android.material.R.attr.colorOutlineVariant))
        }
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
        }
        val image = ImageView(ctx)
        row.addView(image, LinearLayout.LayoutParams(dp(72), dp(72)))
        val text = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), 0, 0, 0)
        }
        if (badge == null) {
            image.background = emptyCircle()
            text.addView(title(getString(R.string.svaga_collection_none_title)))
            text.addView(body(getString(R.string.svaga_collection_none_text)))
        } else {
            SvagaHubUi.loadImage(image, badge.imageUrl)
            text.addView(title(badge.name))
            val rarity = SvagaHubUi.rarity(badge.rarity)
            text.addView(SvagaHubUi.tag(ctx, rarity.label, rarity.color), LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(4)
            })
            badge.description?.let { text.addView(body(it)) }
            SvagaHubUi.dayMonth(badge.grantedAt)?.let { text.addView(body(getString(R.string.svaga_collection_granted, it))) }
        }
        val wearing = badge?.id == selectedId
        text.addView(SvagaHubUi.rect(MaterialButton(ctx)).apply {
            setText(
                when {
                    badge == null && selectedId == null -> R.string.svaga_collection_wearing_none
                    badge == null -> R.string.svaga_collection_take_off
                    wearing -> R.string.svaga_collection_wearing
                    else -> R.string.svaga_collection_wear
                }
            )
            isEnabled = !busy && !wearing && !(badge == null && selectedId == null)
            setOnClickListener { select(badge?.id) }
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(10)
        })
        row.addView(text, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        card.addView(row)
        return card
    }

    private fun tile(badge: SvagaCollectible?, selectedId: String?, focused: String?): View {
        val ctx = requireContext()
        val isFocused = badge?.id == focused
        val isWorn = badge?.id == selectedId
        val color = badge?.let { SvagaHubUi.rarity(it.rarity).color } ?: 0x66FFFFFF
        val card = MaterialCardView(ctx).apply {
            radius = dp(6).toFloat()
            cardElevation = 0f
            strokeWidth = if (isFocused) dp(2) else dp(1)
            setStrokeColor(if (isFocused) MaterialColors.getColor(this, androidx.appcompat.R.attr.colorPrimary) else (color and 0x00FFFFFF) or 0x55000000)
            setOnClickListener {
                focusedId = badge?.id ?: NONE
                render(repository.state.value)
            }
            contentDescription = badge?.name ?: getString(R.string.svaga_collection_none_title)
        }
        val column = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(8), dp(10), dp(8), dp(8))
        }
        val image = ImageView(ctx)
        if (badge == null) image.background = emptyCircle() else SvagaHubUi.loadImage(image, badge.imageUrl)
        column.addView(image, LinearLayout.LayoutParams(dp(48), dp(48)))
        column.addView(TextView(ctx).apply {
            text = badge?.name ?: getString(R.string.svaga_collection_none_title)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            gravity = Gravity.CENTER
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            setPadding(0, dp(6), 0, 0)
        })
        if (isWorn || (badge == null && selectedId == null)) {
            column.addView(SvagaHubUi.tag(ctx, getString(R.string.svaga_collection_worn_tag), MaterialColors.getColor(column, androidx.appcompat.R.attr.colorPrimary)), LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(4)
            })
        }
        card.addView(column)
        return card
    }

    private fun select(badgeId: String?) {
        if (busy) return
        busy = true
        render(repository.state.value)
        viewLifecycleOwner.lifecycleScope.launch {
            val result = repository.selectCollectible(badgeId)
            busy = false
            if (result !is SvagaResult.Ok) {
                Toast.makeText(requireContext(), SvagaStyleViewModel.describe(result), Toast.LENGTH_LONG).show()
            } else {
                Toast.makeText(requireContext(), if (badgeId == null) R.string.svaga_collection_taken_off else R.string.svaga_collection_saved, Toast.LENGTH_SHORT).show()
            }
            render(repository.state.value)
        }
    }

    private fun tileParams() = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
        setMargins(dp(4), dp(4), dp(4), dp(4))
    }

    private fun emptyCircle() = GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setStroke(dp(2), 0x66FFFFFF, dp(4).toFloat(), dp(3).toFloat())
    }

    private fun title(value: String) = TextView(requireContext()).apply {
        text = value
        setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_TitleMedium)
    }

    private fun body(value: String) = TextView(requireContext()).apply {
        text = value
        setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_BodySmall)
        setPadding(0, dp(4), 0, 0)
    }

    private fun message(value: String) = TextView(requireContext()).apply {
        text = value
        gravity = Gravity.CENTER
        setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_BodyMedium)
        setPadding(dp(16), dp(48), dp(16), dp(48))
    }

    private fun dp(value: Int) = SvagaHubUi.dp(requireContext(), value)

    override fun onDestroyView() {
        content = null
        super.onDestroyView()
    }

    private companion object {
        const val COLUMNS = 3
        const val KEY_FOCUSED = "focused"
        const val NONE = "__none__"
    }
}
