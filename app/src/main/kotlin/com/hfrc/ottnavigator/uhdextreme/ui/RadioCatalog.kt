package com.hfrc.ottnavigator.uhdextreme.ui

import com.hfrc.ottnavigator.uhdextreme.net.XtreamCategory
import com.hfrc.ottnavigator.uhdextreme.net.XtreamLiveStream

/**
 * Pure filter for the Home Radio entry. It only reads the already-loaded IngestUiState:
 * categories whose name contains "radio" (case-insensitive) and their streams, deduplicated by
 * real ids. No network, provider call or inferred quality.
 */
internal object RadioCatalog {

    fun radioCategories(categories: List<XtreamCategory>): List<XtreamCategory> =
        categories
            .filter { it.categoryName.contains("radio", ignoreCase = true) }
            .distinctBy { it.categoryId }

    fun stations(
        categories: List<XtreamCategory>,
        streams: List<XtreamLiveStream>,
    ): List<XtreamLiveStream> {
        val radioIds = radioCategories(categories).map { it.categoryId }.toSet()
        if (radioIds.isEmpty()) return emptyList()
        return streams
            .filter { stream ->
                stream.categoryId in radioIds || stream.categoryIds.any { it in radioIds }
            }
            .distinctBy { it.streamId }
    }

    fun label(stream: XtreamLiveStream, showNumbers: Boolean): String =
        ChannelRowFormatter.format(stream.name, stream.num, showNumbers)
}
