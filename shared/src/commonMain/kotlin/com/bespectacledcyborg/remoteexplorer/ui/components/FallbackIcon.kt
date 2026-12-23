import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.bespectacledcyborg.remoteexplorer.shared.resources.Res
import com.bespectacledcyborg.remoteexplorer.shared.resources.folder_24px
import com.bespectacledcyborg.remoteexplorer.ui.components.fileTypeIcon
import com.bespectacledcyborg.remoteexplorer.utils.Utils
import org.jetbrains.compose.resources.painterResource

@Composable
fun FallbackIcon(filename: String?, modifier: Modifier) {
    val fallback = filename?.let { fileTypeIcon(Utils.guessIconType(it)) } ?: Res.drawable.folder_24px

    return Image(
        painter = painterResource(fallback),
        contentDescription = filename,
        modifier = modifier,
    )
}
