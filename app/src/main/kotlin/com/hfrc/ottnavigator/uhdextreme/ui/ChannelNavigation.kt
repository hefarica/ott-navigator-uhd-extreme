package com.hfrc.ottnavigator.uhdextreme.ui

import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStoreOwner

/** Each provider/category owns a viewport. Never hold a Context, a channel list or a player here. */
class ChannelNavigationViewModel : ViewModel() {
    private val categories = mutableMapOf<String,ChannelViewport>()
    internal fun get(key: String, lastId: Int?) =
        categories.getOrPut(key) { ChannelViewport(lastId) }
    internal fun attach(key: String, viewport: ChannelViewport) { categories[key] = viewport }
}

internal class ChannelViewport(
    id: Int?, index: Int = 0, first: Int = 0, offset: Int = 0, loaded: Int = ChannelNavigator.PAGE
) {
    val list = LazyListState(first,offset)
    var selectedId by mutableStateOf(id)
    var selectedIndex by mutableStateOf(index)
    var limit by mutableStateOf(loaded)
    var query by mutableStateOf("")
        private set
    private var search: ChannelViewport? = null
    fun filter(text: String) {
        if (query == text) return
        query = text
        // Keep the unfiltered position independent. Only the most recent query is retained.
        search = if (text.isBlank()) null else ChannelViewport(null)
    }
    fun active() = search ?: this
    fun select(index: Int, id: Int) {
        selectedIndex = index
        selectedId = id
        limit = maxOf(limit,ChannelNavigator.pageFor(index))
    }

    companion object {
        val saver = Saver<ChannelViewport,IntArray>(
            save = { v ->
                intArrayOf(v.selectedId ?: 0, if (v.selectedId == null) 0 else 1, v.selectedIndex,
                    v.list.firstVisibleItemIndex, v.list.firstVisibleItemScrollOffset, v.limit)
            },
            restore = { a -> ChannelViewport(a[0].takeIf { a[1] == 1 },a[2],a[3],a[4],a[5]) }
        )
    }
}

@Composable
internal fun rememberNavigation(context: Context): ChannelNavigationViewModel = remember(context) {
    val owner = generateSequence(context) { (it as? ContextWrapper)?.baseContext }
        .filterIsInstance<ViewModelStoreOwner>().firstOrNull()
    if (owner == null) ChannelNavigationViewModel()
    else ViewModelProvider(owner)[ChannelNavigationViewModel::class.java]
}

@Composable
internal fun rememberViewport(navigator: ChannelNavigationViewModel, key: String, lastId: Int?): ChannelViewport {
    val viewport = rememberSaveable(key, key = "channelViewport:$key", saver = ChannelViewport.saver) {
        navigator.get(key,lastId)
    }
    SideEffect { navigator.attach(key,viewport) }
    return viewport
}
