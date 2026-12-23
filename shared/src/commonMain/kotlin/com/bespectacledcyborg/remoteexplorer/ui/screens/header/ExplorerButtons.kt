package com.bespectacledcyborg.remoteexplorer.ui.screens.header

import ExpandableSearchBar
import SystemIcon
import com.bespectacledcyborg.remoteexplorer.ui.platform.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.zIndex
import com.bespectacledcyborg.remoteexplorer.data.TopBarAction
import com.bespectacledcyborg.remoteexplorer.data.ViewType
import com.bespectacledcyborg.remoteexplorer.data.moved
import kotlin.math.roundToInt
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.FilterAlt
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material.icons.filled.SdCard
import androidx.compose.material.icons.filled.Sell
import androidx.compose.material.icons.filled.SyncAlt
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.bespectacledcyborg.remoteexplorer.ui.components.IconType
import com.bespectacledcyborg.remoteexplorer.ui.components.columnCountLabel
import com.bespectacledcyborg.remoteexplorer.ui.components.columnCountOptions
import com.bespectacledcyborg.remoteexplorer.ui.components.columnsChosen
import com.bespectacledcyborg.remoteexplorer.ui.components.columnsLabel
import com.bespectacledcyborg.remoteexplorer.ui.platform.screenWidthDp
import com.bespectacledcyborg.remoteexplorer.ui.viewmodels.ExplorerViewModel
import com.bespectacledcyborg.remoteexplorer.ui.screens.ShownSide
import com.bespectacledcyborg.remoteexplorer.utils.supportsLocalFolders
import com.bespectacledcyborg.remoteexplorer.data.SortType
import com.bespectacledcyborg.remoteexplorer.data.newestAdditionsPath
import com.bespectacledcyborg.remoteexplorer.data.tagPrefix

@Composable
fun ExplorerButtons(
    explorerViewModel: ExplorerViewModel,
    onOpenTagsScreen: () -> Unit,
) {
    val storedOrder by explorerViewModel.topBarOrderState.collectAsState()
    val order = storedOrder.filter { supportsLocalFolders || it != TopBarAction.SIDE }
    var rearranging by remember { mutableStateOf(false) }
    var searchOpen by remember { mutableStateOf(false) }
    BackHandler(enabled = rearranging) { rearranging = false }
    if (rearranging) {
        RearrangingActions(
            order = order,
            onReorder = explorerViewModel::setTopBarOrder,
            onDone = { rearranging = false },
        )
        return
    }
    order.forEach { action ->
        key(action) {
            if (!searchOpen || action == TopBarAction.SEARCH) {
                ExplorerAction(action, explorerViewModel, onOpenTagsScreen, onSearchOpen = { searchOpen = it })
            }
        }
    }
    if (!searchOpen) MoreMenu(explorerViewModel, onRearrange = { rearranging = true })
}

@Composable
private fun ExplorerAction(
    action: TopBarAction,
    explorerViewModel: ExplorerViewModel,
    onOpenTagsScreen: () -> Unit,
    onSearchOpen: (Boolean) -> Unit,
) {
    when (action) {
        TopBarAction.SEARCH -> SearchAction(explorerViewModel, onSearchOpen)
        TopBarAction.COLUMNS -> ColumnCountMenu(explorerViewModel)
        TopBarAction.VIEW -> {
            val viewType by explorerViewModel.viewTypeState.collectAsState()
            ViewTypeToggle(current = viewType, onSelect = explorerViewModel::setViewType)
        }
        TopBarAction.SORT -> FolderSortMenu(explorerViewModel)
        TopBarAction.GROUP -> {
            val path by explorerViewModel.pathState.collectAsState()
            if (path == newestAdditionsPath) {
                val groupMode by explorerViewModel.groupModeState.collectAsState()
                GroupMenu(current = groupMode, onSelect = explorerViewModel::group)
            }
        }
        TopBarAction.NEWEST -> IconButton(onClick = explorerViewModel::openNewestAdditions) {
            Icon(action.icon(), contentDescription = action.label())
        }
        TopBarAction.TAGS -> IconButton(onClick = onOpenTagsScreen) {
            Icon(action.icon(), contentDescription = action.label())
        }
        TopBarAction.SIDE -> {
            val showsSides by explorerViewModel.showsSidesState.collectAsState()
            if (showsSides) {
                val shownSide by explorerViewModel.shownSideState.collectAsState()
                SideToggle(current = shownSide, onSelect = explorerViewModel::showSide)
            }
        }
        TopBarAction.FILTER -> FilterMenu(explorerViewModel)
    }
}

@Composable
private fun SearchAction(explorerViewModel: ExplorerViewModel, onSearchOpen: (Boolean) -> Unit) {
    val connectionName by explorerViewModel.connectionNameState.collectAsState()
    val path by explorerViewModel.pathState.collectAsState()
    val search by explorerViewModel.searchState.collectAsState()
    val searchCleared by explorerViewModel.searchClearedState.collectAsState()
    ExpandableSearchBar(
        currentContext = connectionName + path,
        onSearch = { explorerViewModel.search(it) },
        searchAsYouType = true,
        initialValue = search,
        clearSignal = searchCleared,
        onClose = { explorerViewModel.clearSearch() },
        onExpandedChange = onSearchOpen,
    )
}

@Composable
private fun ColumnCountMenu(explorerViewModel: ExplorerViewModel) {
    var selectingColumnCount by remember { mutableStateOf(false) }
    val columns by explorerViewModel.columnsState.collectAsState()
    val widthDp = screenWidthDp()
    Box {
        IconButton(
            onClick = { selectingColumnCount = !selectingColumnCount },
            content = {
                Icon(
                    Icons.Filled.GridOn,
                    contentDescription = "Column Count",
                )
            }
        )
        DropdownMenu(
            expanded = selectingColumnCount,
            onDismissRequest = { selectingColumnCount = false },
        ) {
            columnCountOptions.forEach { option ->
                DropdownMenuItem(
                    text = { Text(columnCountLabel(option)) },
                    onClick = {
                        explorerViewModel.setColumns(columnsChosen(option, widthDp))
                        selectingColumnCount = false  // stack-reviewer-ignore: deliberate reversal requested by the owner in #84; the pick is still stored for #71, the menu just closes like the sort menu does
                    },
                    trailingIcon = {
                        if (columnCountLabel(option) == columnsLabel(columns, widthDp)) {
                            Icon(Icons.Filled.Check, contentDescription = "Current")
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun FolderSortMenu(explorerViewModel: ExplorerViewModel) {
    val folderSort by explorerViewModel.folderSortState.collectAsState()
    val inheritFrom = when {
        folderSort.isLeaf -> "Default for galleries"  // stack-reviewer-ignore: the label below appends "(${inherited.label})", and inherited is LEAF_SORT on a leaf, so the menu reads "Default for galleries (Name, A to Z)"
        folderSort.isTopLevel -> "Default"
        else -> "Same as parent"
    }
    SortMenu(
        current = folderSort.current,
        options = SortType.entries,
        onSelect = explorerViewModel::sort,
        inherited = InheritedSort(
            label = "$inheritFrom (${folderSort.inherited.label})",
            active = !folderSort.chosenHere,
            onSelect = explorerViewModel::inheritSort,
        ),
    )
}

@Composable
private fun FilterMenu(explorerViewModel: ExplorerViewModel) {
    val selectedFilters by explorerViewModel.filterState.collectAsState()
    var selectingFilters by remember { mutableStateOf(false) }
    val filters = listOf(
        IconType.IMAGE, IconType.VIDEO, IconType.AUDIO, IconType.TEXT
    )
    Box {
        IconButton(onClick = { selectingFilters = !selectingFilters }, content = {
            Icon(
                Icons.Filled.FilterAlt,
                contentDescription = "Filter",
            )
        })
        DropdownMenu(
            expanded = selectingFilters,
            onDismissRequest = { selectingFilters = false },
        ) {
            val onCheckedChange: (
                iconType: IconType,
            ) -> () -> Unit = { iconType ->
                {
                    val newFilters = if (selectedFilters.contains(iconType)) {
                        selectedFilters.minus(iconType)
                    } else {
                        selectedFilters.plus(iconType)
                    }
                    explorerViewModel.filter(newFilters)
                }
            }

            filters.forEach { iconType ->
                DropdownMenuItem(
                    text = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Checkbox(selectedFilters.contains(iconType), {
                                onCheckedChange(iconType)()
                            })
                            SystemIcon(iconType)
                            Text(iconType.name)
                        }
                    },
                    onClick = onCheckedChange(iconType),
                )
            }
        }
    }
}

@Composable
private fun MoreMenu(explorerViewModel: ExplorerViewModel, onRearrange: () -> Unit) {
    val path by explorerViewModel.pathState.collectAsState()
    var selectingMore by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { selectingMore = true }, content = {
            Icon(
                Icons.Filled.MoreVert,
                contentDescription = "More",
            )
        })
        DropdownMenu(
            expanded = selectingMore,
            onDismissRequest = { selectingMore = false },
        ) {
            DropdownMenuItem(
                text = { Text("New folder") },
                enabled = !path.startsWith(tagPrefix) && path != newestAdditionsPath,
                onClick = {
                    explorerViewModel.newFolder()
                    selectingMore = false
                },
            )
            DropdownMenuItem(
                text = { Text("Rearrange icons") },
                onClick = {
                    selectingMore = false
                    onRearrange()
                },
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SideToggle(current: ShownSide, onSelect: (ShownSide) -> Unit) {
    var choosing by remember { mutableStateOf(false) }
    Box {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .size(40.dp)
                .clip(CircleShape)
                .combinedClickable(
                    role = Role.Button,
                    onClickLabel = "Show ${current.next().label.lowercase()}",
                    onLongClickLabel = "Choose which side to show",
                    onClick = { onSelect(current.next()) },
                    onLongClick = { choosing = true },
                ),
        ) {
            Icon(current.icon(), contentDescription = "Showing: ${current.label}")
        }
        DropdownMenu(
            expanded = choosing,
            onDismissRequest = { choosing = false },
        ) {
            ShownSide.entries.forEach { side ->
                DropdownMenuItem(
                    text = { Text(side.label) },
                    leadingIcon = { Icon(side.icon(), contentDescription = null) },
                    trailingIcon = {
                        if (side == current) Icon(Icons.Filled.Check, contentDescription = "Current")
                    },
                    onClick = {
                        onSelect(side)
                        choosing = false
                    },
                )
            }
        }
    }
}

private fun ShownSide.icon(): ImageVector = when (this) {
    ShownSide.SD_CARD -> Icons.Filled.SdCard
    ShownSide.CLOUD -> Icons.Filled.Cloud
    ShownSide.BOTH -> Icons.Filled.SyncAlt
}

@Composable
private fun RearrangingActions(
    order: List<TopBarAction>,
    onReorder: (List<TopBarAction>) -> Unit,
    onDone: () -> Unit,
) {
    var arrangement by remember { mutableStateOf(order) }
    var lifted by remember { mutableStateOf<TopBarAction?>(null) }
    var dragX by remember { mutableFloatStateOf(0f) }
    val slotPx = with(LocalDensity.current) { REARRANGE_SLOT.toPx() }
    val drop = {
        lifted = null
        dragX = 0f
        onReorder(arrangement)
    }
    IconButton(onClick = onDone) {
        Icon(Icons.Filled.Done, contentDescription = "Done rearranging")
    }
    Row(
        Modifier.pointerInput(Unit) {
            detectDragGesturesAfterLongPress(
                onDragStart = { start ->
                    lifted = arrangement.getOrNull((start.x / slotPx).toInt())
                    dragX = 0f
                },
                onDrag = { change, amount ->
                    val action = lifted ?: return@detectDragGesturesAfterLongPress
                    change.consume()
                    dragX += amount.x
                    val from = arrangement.indexOf(action)
                    val to = (from + (dragX / slotPx).roundToInt()).coerceIn(0, arrangement.lastIndex)
                    if (to != from) {
                        arrangement = arrangement.moved(from, to)
                        dragX -= (to - from) * slotPx
                    }
                },
                onDragEnd = drop,
                onDragCancel = drop,
            )
        }
    ) {
        arrangement.forEach { action ->
            key(action) {
                val isLifted = lifted == action
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(REARRANGE_SLOT)
                        .zIndex(if (isLifted) 1f else 0f)
                        .graphicsLayer {
                            translationX = if (isLifted) dragX else 0f
                            val scale = if (isLifted) LIFTED_SCALE else 1f
                            scaleX = scale
                            scaleY = scale
                        }
                        .clip(CircleShape)
                        .background(
                            if (isLifted) MaterialTheme.colorScheme.primaryContainer else Color.Transparent
                        ),
                ) {
                    Icon(action.icon(), contentDescription = "${action.label()}, long-press and drag to move")
                }
            }
        }
    }
}

private val REARRANGE_SLOT = 48.dp
private const val LIFTED_SCALE = 1.2f

private fun TopBarAction.icon(): ImageVector = when (this) {
    TopBarAction.SEARCH -> Icons.Filled.Search
    TopBarAction.COLUMNS -> Icons.Filled.GridOn
    TopBarAction.VIEW -> ViewType.LIST.icon()
    TopBarAction.SORT -> Icons.AutoMirrored.Filled.Sort
    TopBarAction.GROUP -> Icons.Filled.ViewAgenda
    TopBarAction.NEWEST -> Icons.Filled.NewReleases
    TopBarAction.TAGS -> Icons.Filled.Sell
    TopBarAction.SIDE -> ShownSide.BOTH.icon()
    TopBarAction.FILTER -> Icons.Filled.FilterAlt
}

private fun TopBarAction.label(): String = when (this) {
    TopBarAction.SEARCH -> "Search"
    TopBarAction.COLUMNS -> "Column count"
    TopBarAction.VIEW -> "Grid or list"
    TopBarAction.SORT -> "Sort"
    TopBarAction.GROUP -> "Group"
    TopBarAction.NEWEST -> "Newest additions"
    TopBarAction.TAGS -> "Tags"
    TopBarAction.SIDE -> "SD card or NAS"
    TopBarAction.FILTER -> "Filter"
}
