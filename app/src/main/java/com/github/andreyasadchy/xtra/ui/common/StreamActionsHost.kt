package com.github.andreyasadchy.xtra.ui.common

import com.github.andreyasadchy.xtra.model.ui.Stream

interface StreamActionsHost {
    fun streamActions(stream: Stream): List<Pair<String, () -> Unit>>
}
