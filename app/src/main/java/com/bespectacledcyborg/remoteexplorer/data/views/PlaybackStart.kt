package com.bespectacledcyborg.remoteexplorer.data.views

import com.bespectacledcyborg.remoteexplorer.data.db.FileView

const val FINISHED_FRACTION = 0.95

sealed interface PlaybackStart {
    data object PlayerDecides : PlaybackStart
    data object FromStart : PlaybackStart
    data class At(val millis: Long) : PlaybackStart

    companion object {
        fun of(view: FileView?): PlaybackStart {
            val position = view?.resumePositionMillis ?: return PlayerDecides
            val duration = view.resumeDurationMillis ?: return PlayerDecides
            return when {
                duration <= 0 -> PlayerDecides
                position <= 0 || position >= duration * FINISHED_FRACTION -> FromStart
                else -> At(position)
            }
        }
    }
}
