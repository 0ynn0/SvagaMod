package com.github.andreyasadchy.xtra.ui.following.streams

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import androidx.paging.LoadState
import androidx.paging.PagingData
import androidx.paging.PagingDataAdapter
import androidx.recyclerview.widget.ConcatAdapter
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.github.andreyasadchy.xtra.R
import com.github.andreyasadchy.xtra.databinding.CommonRecyclerViewLayoutBinding
import com.github.andreyasadchy.xtra.model.ui.Stream
import com.github.andreyasadchy.xtra.ui.common.PagedListFragment
import com.github.andreyasadchy.xtra.ui.common.Scrollable
import com.github.andreyasadchy.xtra.ui.common.SectionHeaderAdapter
import com.github.andreyasadchy.xtra.ui.common.StreamActionsHost
import com.github.andreyasadchy.xtra.ui.following.channels.FollowedChannelsAdapter
import com.github.andreyasadchy.xtra.ui.common.StreamsAdapter
import com.github.andreyasadchy.xtra.ui.common.StreamsCompactAdapter
import com.github.andreyasadchy.xtra.ui.top.TopStreamsFragmentDirections
import com.github.andreyasadchy.xtra.util.C
import com.github.andreyasadchy.xtra.util.prefs
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

@AndroidEntryPoint
class FollowedStreamsFragment : PagedListFragment(), Scrollable, StreamActionsHost {

    private var _binding: CommonRecyclerViewLayoutBinding? = null
    private val binding get() = _binding!!
    private val viewModel: FollowedStreamsViewModel by viewModels()
    private lateinit var pagingAdapter: PagingDataAdapter<Stream, out RecyclerView.ViewHolder>
    private lateinit var pinnedAdapter: PagingDataAdapter<Stream, out RecyclerView.ViewHolder>
    private lateinit var offlineAdapter: FollowedChannelsAdapter
    private lateinit var pinnedHeader: SectionHeaderAdapter
    private lateinit var allHeader: SectionHeaderAdapter
    private lateinit var offlineHeader: SectionHeaderAdapter
    private var offlineJob: Job? = null

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = CommonRecyclerViewLayoutBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        pagingAdapter = streamsAdapter()
        pinnedAdapter = streamsAdapter()
        offlineAdapter = FollowedChannelsAdapter(this)
        pinnedHeader = SectionHeaderAdapter(getString(R.string.following_pinned))
        allHeader = SectionHeaderAdapter(getString(R.string.following_all_live))
        offlineHeader = SectionHeaderAdapter(getString(R.string.following_offline), expandable = true) { expanded ->
            showOffline(expanded)
        }
        setAdapter(binding.recyclerView, pagingAdapter)
        val sections = ConcatAdapter(pinnedHeader, pinnedAdapter, allHeader, pagingAdapter, offlineHeader, offlineAdapter)
        binding.recyclerView.adapter = sections
        (binding.recyclerView.layoutManager as? GridLayoutManager)?.let { grid ->
            grid.spanSizeLookup = object : GridLayoutManager.SpanSizeLookup() {
                override fun getSpanSize(position: Int): Int =
                    if (sections.getWrappedAdapterAndPosition(position).first is SectionHeaderAdapter) grid.spanCount else 1
            }
        }
        ViewCompat.setOnApplyWindowInsetsListener(view) { _, windowInsets ->
            if (activity?.findViewById<LinearLayout>(R.id.navBarContainer)?.isVisible == false) {
                val insets = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars())
                binding.recyclerView.updatePadding(bottom = insets.bottom)
            }
            WindowInsetsCompat.CONSUMED
        }
    }

    override fun initialize() {
        viewLifecycleOwner.lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.flow.collectLatest { pagingData ->
                    pagingAdapter.submitData(pagingData)
                }
            }
        }
        viewLifecycleOwner.lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.pinnedLive.collectLatest { pinned ->
                    pinnedAdapter.submitData(PagingData.from(pinned))
                    pinnedHeader.shown = pinned.isNotEmpty()
                    allHeader.shown = pinned.isNotEmpty()
                }
            }
        }
        viewLifecycleOwner.lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                pagingAdapter.loadStateFlow.collectLatest { state ->
                    offlineHeader.shown = viewModel.isLoggedIn && state.refresh is LoadState.NotLoading
                    if (pinnedAdapter.itemCount > 0) binding.nothingHere.isVisible = false
                }
            }
        }
        initializeAdapter(binding, pagingAdapter, enableScrollTopButton = false)
    }

    private fun showOffline(expanded: Boolean) {
        offlineJob?.cancel()
        if (expanded) {
            offlineJob = viewLifecycleOwner.lifecycleScope.launch {
                viewModel.offlineFlow.collectLatest { offlineAdapter.submitData(it) }
            }
        } else {
            offlineJob = viewLifecycleOwner.lifecycleScope.launch { offlineAdapter.submitData(PagingData.empty()) }
        }
    }

    override fun streamActions(stream: Stream): List<Pair<String, () -> Unit>> {
        val id = stream.channelId ?: return emptyList()
        val name = stream.channelName ?: stream.channelLogin ?: return emptyList()
        val pinned = id in viewModel.pinnedIds.value
        return listOf(getString(if (pinned) R.string.unpin_channel else R.string.pin_channel, name) to { viewModel.togglePin(id) })
    }

    private fun streamsAdapter(): PagingDataAdapter<Stream, out RecyclerView.ViewHolder> =
        if (requireContext().prefs().getString(C.COMPACT_STREAMS, "disabled") != "disabled") {
            StreamsCompactAdapter(this, {
                findNavController().navigate(TopStreamsFragmentDirections.actionGlobalTopFragment(tags = arrayOf(it)))
            })
        } else {
            StreamsAdapter(this, {
                findNavController().navigate(TopStreamsFragmentDirections.actionGlobalTopFragment(tags = arrayOf(it)))
            })
        }

    override fun onResume() {
        super.onResume()
        val loadedAt = viewModel.loadedAt
        if (loadedAt != 0L && System.currentTimeMillis() - loadedAt >= STALE_MS && ::pagingAdapter.isInitialized) {
            pagingAdapter.refresh()
        }
    }

    override fun scrollToTop() {
        binding.recyclerView.scrollToPosition(0)
    }

    override fun onNetworkRestored() {
        pagingAdapter.retry()
        offlineAdapter.retry()
    }

    override fun onIntegrityDialogCallback(callback: String?) {
        if (callback == "refresh") {
            pagingAdapter.refresh()
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        private const val STALE_MS = 5 * 60_000L
    }
}
