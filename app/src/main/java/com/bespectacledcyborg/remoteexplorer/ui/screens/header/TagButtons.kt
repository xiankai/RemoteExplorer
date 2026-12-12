package com.bespectacledcyborg.remoteexplorer.ui.screens.header

import ExpandableSearchBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.bespectacledcyborg.remoteexplorer.ui.viewmodels.ExplorerViewModel
import com.bespectacledcyborg.remoteexplorer.data.SortType

@Composable
fun TagButtons(
    explorerViewModel: ExplorerViewModel
) {
    val sortState = explorerViewModel.tagSortState.collectAsState()
    val tagQuery = explorerViewModel.tagQueryState.collectAsState()

    ExpandableSearchBar(
        currentContext = "tags",
        onSearch = { explorerViewModel.searchTags(it) },
        searchAsYouType = true,
        initialValue = tagQuery.value,
    )
    val viewType by explorerViewModel.viewTypeState.collectAsState()
    ViewTypeToggle(current = viewType, onSelect = explorerViewModel::setViewType)
    SortMenu(
        current = sortState.value,
        options = SortType.entries.filter {
            it != SortType.LAST_MODIFIED_DESC && it != SortType.ADDED_DESC
        },
        onSelect = explorerViewModel::sortTags,
    )
}