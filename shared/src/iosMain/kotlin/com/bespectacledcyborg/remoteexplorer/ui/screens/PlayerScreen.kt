package com.bespectacledcyborg.remoteexplorer.ui.screens

import com.bespectacledcyborg.remoteexplorer.data.views.PlaybackStart
import platform.AVFAudio.AVAudioSession
import platform.AVFAudio.AVAudioSessionCategoryPlayback
import platform.AVFAudio.setActive
import platform.AVFoundation.AVPlayer
import platform.AVFoundation.AVPlayerItem
import platform.AVFoundation.currentItem
import platform.AVFoundation.currentTime
import platform.AVFoundation.duration
import platform.AVFoundation.pause
import platform.AVFoundation.play
import platform.AVFoundation.seekToTime
import platform.AVKit.AVPlayerViewController
import platform.CoreMedia.CMTimeGetSeconds
import platform.CoreMedia.CMTimeMake
import platform.Foundation.NSURL
import platform.UIKit.UIModalPresentationFullScreen
import platform.UIKit.UIViewController
import platform.UIKit.addChildViewController
import platform.UIKit.didMoveToParentViewController

private const val MILLIS_PER_SECOND = 1000

data class StoppedAt(val positionMillis: Long, val durationMillis: Long)

class PlayerScreen(
    url: NSURL,
    private val start: PlaybackStart,
    private val onStopped: (StoppedAt) -> Unit,
) : UIViewController(nibName = null, bundle = null) {
    private val player = AVPlayer(playerItem = AVPlayerItem(uRL = url))
    private val controls = AVPlayerViewController()

    init {
        modalPresentationStyle = UIModalPresentationFullScreen
    }

    override fun viewDidLoad() {
        super.viewDidLoad()
        controls.player = player
        addChildViewController(controls)
        controls.view.setFrame(view.bounds)
        controls.view.autoresizingMask = FILLS_PARENT
        view.addSubview(controls.view)
        controls.didMoveToParentViewController(this)
        AVAudioSession.sharedInstance().setCategory(AVAudioSessionCategoryPlayback, error = null)
        AVAudioSession.sharedInstance().setActive(true, error = null)
        if (start is PlaybackStart.At) player.seekToTime(CMTimeMake(start.millis, MILLIS_PER_SECOND))
        player.play()
    }

    override fun viewDidDisappear(animated: Boolean) {
        super.viewDidDisappear(animated)
        player.pause()
        val position = CMTimeGetSeconds(player.currentTime())
        val duration = player.currentItem?.let { CMTimeGetSeconds(it.duration) } ?: return
        if (!position.isFinite() || !duration.isFinite()) return
        onStopped(StoppedAt((position * MILLIS_PER_SECOND).toLong(), (duration * MILLIS_PER_SECOND).toLong()))
    }
}

private val FILLS_PARENT =
    platform.UIKit.UIViewAutoresizingFlexibleWidth or platform.UIKit.UIViewAutoresizingFlexibleHeight
