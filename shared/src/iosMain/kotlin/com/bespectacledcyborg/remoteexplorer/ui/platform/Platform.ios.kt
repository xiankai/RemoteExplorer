package com.bespectacledcyborg.remoteexplorer.ui.platform

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.getValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import com.bespectacledcyborg.remoteexplorer.data.SourcePage
import platform.Foundation.NSURL
import platform.UIKit.UIAlertAction
import platform.UIKit.UIAlertActionStyleCancel
import platform.UIKit.UIAlertActionStyleDestructive
import platform.UIKit.UIAlertController
import platform.UIKit.UIAlertControllerStyleAlert
import platform.UIKit.UIApplication
import platform.UIKit.UIViewController
import platform.UIKit.UIWindow
import platform.UIKit.UIWindowScene
import platform.darwin.DISPATCH_TIME_NOW
import platform.darwin.dispatch_after
import platform.darwin.dispatch_get_main_queue
import platform.darwin.dispatch_time

private const val TOAST_NANOS = 1_800_000_000L

internal fun appWindows(): List<UIWindow> =
    UIApplication.sharedApplication.connectedScenes.filterIsInstance<UIWindowScene>()
        .flatMap { it.windows.filterIsInstance<UIWindow>() }

internal fun topViewController(): UIViewController? {
    var top = appWindows().firstOrNull { it.isKeyWindow() }?.rootViewController
    while (top?.presentedViewController != null) top = top.presentedViewController
    return top
}

internal fun showToast(message: String) {
    val toast = UIAlertController.alertControllerWithTitle(null, message, UIAlertControllerStyleAlert)
    topViewController()?.presentViewController(toast, animated = true, completion = null)
    dispatch_after(dispatch_time(DISPATCH_TIME_NOW, TOAST_NANOS), dispatch_get_main_queue()) {
        toast.dismissViewControllerAnimated(true, null)
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
actual fun BackHandler(enabled: Boolean, onBack: () -> Unit) =
    androidx.compose.ui.backhandler.BackHandler(enabled, onBack)

@Composable
actual fun screenWidthDp(): Int {
    val width = LocalWindowInfo.current.containerSize.width
    return (width / LocalDensity.current.density).toInt()
}

@Composable
actual fun rememberToaster(): (String) -> Unit = ::showToast

@Composable
actual fun rememberSourcePageOpener(): (SourcePage) -> Unit = { page ->
    NSURL.URLWithString(page.url)?.let {
        UIApplication.sharedApplication.openURL(it, emptyMap<Any?, Any>(), null)
    }
}

@Composable
actual fun rememberConfirmation(message: String, onConfirm: () -> Unit): () -> Unit {
    val confirmed by rememberUpdatedState(onConfirm)
    return {
        val alert = UIAlertController.alertControllerWithTitle(null, message, UIAlertControllerStyleAlert)
        alert.addAction(UIAlertAction.actionWithTitle("No", UIAlertActionStyleCancel, null))
        alert.addAction(UIAlertAction.actionWithTitle("Yes", UIAlertActionStyleDestructive) { confirmed() })
        topViewController()?.presentViewController(alert, animated = true, completion = null)
    }
}

@Composable
actual fun rememberIsBeingRecreated(): () -> Boolean = { false }

@Composable
actual fun rememberAllFilesAccess(): AllFilesAccess = AllFilesAccess(isGranted = false, request = {})

@Composable
actual fun dynamicColorScheme(darkTheme: Boolean): ColorScheme? = null

@Composable
actual fun SystemBarIconsFor(darkTheme: Boolean) = Unit

@OptIn(ExperimentalComposeUiApi::class)
actual fun textClip(label: String, text: String): ClipEntry = ClipEntry.withPlainText(text)

actual fun Modifier.excludedFromSystemGestures(exclusion: (LayoutCoordinates) -> Rect): Modifier = this
