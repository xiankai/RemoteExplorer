import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ListItem
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.unit.dp
import com.bespectacledcyborg.remoteexplorer.data.EntrySide
import com.bespectacledcyborg.remoteexplorer.data.db.CoverMode
import com.bespectacledcyborg.remoteexplorer.data.db.FileType
import androidx.compose.material3.Text
import com.bespectacledcyborg.remoteexplorer.ui.components.CaptionBadge
import com.bespectacledcyborg.remoteexplorer.ui.components.DIMMED_ALPHA
import com.bespectacledcyborg.remoteexplorer.ui.components.ExplorerItemIcon
import com.bespectacledcyborg.remoteexplorer.ui.components.SideBadge
import com.bespectacledcyborg.remoteexplorer.ui.components.GetImageUrl

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ListViewItem(
    name: String,
    type: FileType,
    thumbnails: List<String>,
    handleItemClick: () -> Unit,
    handleLongItemClick: () -> Unit,
    getImageUrl: GetImageUrl,
    cover: CoverMode = CoverMode.DEFAULT,
    captioned: Boolean = false,
    dimmed: Boolean = false,
    side: EntrySide? = null,
) {
    ListItem(
        modifier = Modifier
            .height(128.dp)
            .alpha(if (dimmed) DIMMED_ALPHA else 1f)
            .combinedClickable(
                onClick = handleItemClick,
                onLongClick = handleLongItemClick,
            ),
        headlineContent = { Text(name) },
        leadingContent = {
            Box(
                Modifier
                    .fillMaxHeight()
                    .aspectRatio(1f)
                    .padding(8.dp)
            ) {
                ExplorerItemIcon(getImageUrl, name, type, thumbnails, cover, Modifier.fillMaxSize())
                if (captioned) CaptionBadge(Modifier.align(Alignment.TopEnd))
                side?.let { SideBadge(it, Modifier.align(Alignment.BottomEnd)) }
            }
        }
    )
}