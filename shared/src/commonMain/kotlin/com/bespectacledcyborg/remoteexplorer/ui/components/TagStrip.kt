package com.bespectacledcyborg.remoteexplorer.ui.components

import com.bespectacledcyborg.remoteexplorer.ui.platform.rememberSourcePageOpener
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Sell
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp
import com.bespectacledcyborg.remoteexplorer.data.SourcePage
import com.bespectacledcyborg.remoteexplorer.data.TagChip

@Composable
fun TagStrip(
    tags: List<TagChip>,
    onOpenTag: (TagChip) -> Unit,
    modifier: Modifier = Modifier,
    onDark: Boolean = false,
    sourcePages: List<SourcePage> = emptyList(),
    collapseKey: Any? = null,
) {
    if (tags.isEmpty() && sourcePages.isEmpty()) return
    val content = if (onDark) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
    var expanded by rememberSaveable(collapseKey) { mutableStateOf(false) }
    val scroll = rememberScrollState()
    val overflows = expanded || scroll.maxValue > 0
    val halfWindowHeight = with(LocalDensity.current) { (LocalWindowInfo.current.containerSize.height / 2).toDp() }

    val chips: @Composable RowScope.() -> Unit = {
        sourcePages.forEach { page -> SourcePageChip(page, content) }
        if (tags.isNotEmpty()) {
            Icon(
                Icons.Filled.Sell,
                contentDescription = "Tags",
                tint = content,
                modifier = Modifier
                    .align(Alignment.CenterVertically)
                    .padding(horizontal = 4.dp)
                    .size(18.dp),
            )
        }
        tags.forEach { tag ->
            AssistChip(
                onClick = { onOpenTag(tag) },
                label = { Text(tag.label, maxLines = 1) },
                colors = AssistChipDefaults.assistChipColors(labelColor = content),
                border = BorderStroke(1.dp, content.copy(alpha = 0.5f)),
            )
        }
    }

    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        if (expanded) {
            FlowRow(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(max = halfWindowHeight)
                    .verticalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) { chips() }
        } else {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(scroll),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) { chips() }
        }
        if (overflows) {
            IconButton(onClick = { expanded = !expanded }) {
                Icon(
                    if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = if (expanded) "Show tags in one row" else "Show every tag",
                    tint = content,
                )
            }
        }
    }
}

@Composable
private fun SourcePageChip(page: SourcePage, content: Color) {
    val openSourcePage = rememberSourcePageOpener()
    val label = if (page.isCopy) "${page.site} · this copy" else page.site
    AssistChip(
        onClick = { openSourcePage(page) },
        label = { Text(label, maxLines = 1) },
        leadingIcon = {
            Icon(
                Icons.AutoMirrored.Filled.OpenInNew,
                contentDescription = "${page.label} on ${page.site}",
                tint = content,
                modifier = Modifier.size(AssistChipDefaults.IconSize),
            )
        },
        colors = AssistChipDefaults.assistChipColors(labelColor = content),
        border = BorderStroke(1.dp, content.copy(alpha = 0.5f)),
    )
}
