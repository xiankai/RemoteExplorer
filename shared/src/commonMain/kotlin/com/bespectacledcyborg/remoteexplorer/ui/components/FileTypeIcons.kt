package com.bespectacledcyborg.remoteexplorer.ui.components

import com.bespectacledcyborg.remoteexplorer.shared.resources.Res
import com.bespectacledcyborg.remoteexplorer.shared.resources.description_24px
import com.bespectacledcyborg.remoteexplorer.shared.resources.draft_24px
import com.bespectacledcyborg.remoteexplorer.shared.resources.image_24px
import com.bespectacledcyborg.remoteexplorer.shared.resources.movie_24px
import com.bespectacledcyborg.remoteexplorer.shared.resources.music_note_24px
import org.jetbrains.compose.resources.DrawableResource

internal fun fileTypeIcon(iconType: IconType): DrawableResource = when (iconType) {
    IconType.IMAGE -> Res.drawable.image_24px
    IconType.VIDEO -> Res.drawable.movie_24px
    IconType.AUDIO -> Res.drawable.music_note_24px
    IconType.TEXT -> Res.drawable.description_24px
    else -> Res.drawable.draft_24px
}
