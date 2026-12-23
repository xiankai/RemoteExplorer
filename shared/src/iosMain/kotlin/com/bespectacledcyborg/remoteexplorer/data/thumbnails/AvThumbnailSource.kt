package com.bespectacledcyborg.remoteexplorer.data.thumbnails

import com.bespectacledcyborg.remoteexplorer.data.FileDataSource
import com.bespectacledcyborg.remoteexplorer.data.FileIdentity
import com.bespectacledcyborg.remoteexplorer.data.RemoteRandomAccess
import com.bespectacledcyborg.remoteexplorer.data.tasks.THUMBNAIL_SIZE
import com.bespectacledcyborg.remoteexplorer.utils.toNSData
import kotlinx.cinterop.useContents
import okio.Path
import platform.AVFoundation.AVAssetImageGenerator
import platform.AVFoundation.AVAssetResourceLoader
import platform.AVFoundation.AVAssetResourceLoaderDelegateProtocol
import platform.AVFoundation.AVAssetResourceLoadingRequest
import platform.AVFoundation.AVURLAsset
import platform.AVFoundation.duration
import platform.AVFoundation.resourceLoader
import platform.CoreGraphics.CGImageRelease
import platform.CoreGraphics.CGSizeMake
import platform.CoreMedia.CMTimeGetSeconds
import platform.CoreMedia.CMTimeMakeWithSeconds
import platform.Foundation.NSError
import platform.Foundation.NSURL
import platform.UniformTypeIdentifiers.UTType
import platform.darwin.NSObject
import platform.darwin.dispatch_queue_create

private const val SCHEME = "remote-explorer-file"
private const val CHUNK_BYTES = 256 * 1024
private const val TIMESCALE = 600
private const val FRAME_FRACTION = 0.1
private const val MILLIS_PER_SECOND = 1000
private val DECODABLE_EXTENSIONS = setOf("mp4", "m4v", "mov", "3gp", "3g2", "mp3", "m4a", "aac", "wav", "aif", "aiff", "caf", "flac")

private class RangedLoader(
    private val reader: RemoteRandomAccess,
    private val contentType: String?,
) : NSObject(), AVAssetResourceLoaderDelegateProtocol {
    override fun resourceLoader(
        resourceLoader: AVAssetResourceLoader,
        shouldWaitForLoadingOfRequestedResource: AVAssetResourceLoadingRequest,
    ): Boolean {
        val request = shouldWaitForLoadingOfRequestedResource
        try {
            request.contentInformationRequest?.let {
                it.contentType = contentType
                it.contentLength = reader.size()
                it.byteRangeAccessSupported = true
            }
            answerRange(request)
            request.finishLoading()
        } catch (e: Exception) {
            request.finishLoadingWithError(NSError.errorWithDomain(SCHEME, code = 1, userInfo = null))
        }
        return true
    }

    private fun answerRange(request: AVAssetResourceLoadingRequest) {
        val wanted = request.dataRequest ?: return
        val end = if (wanted.requestsAllDataToEndOfResource) reader.size() else wanted.requestedOffset + wanted.requestedLength
        val buffer = ByteArray(CHUNK_BYTES)
        var position = wanted.currentOffset
        while (position < end && !request.cancelled) {
            val read = reader.readAt(position, buffer, 0, minOf(buffer.size.toLong(), end - position).toInt())
            if (read <= 0) return
            wanted.respondWithData(buffer.toNSData(read))
            position += read
        }
    }
}

private fun <T> withAsset(files: FileDataSource, connectionId: Int, path: String, block: (AVURLAsset) -> T?): T? {
    val extension = path.substringAfterLast('.', "").lowercase()
    if (extension !in DECODABLE_EXTENSIONS) return null
    val reader = RemoteRandomAccess(files, connectionId, path)
    try {
        val loader = RangedLoader(reader, UTType.typeWithFilenameExtension(extension)?.identifier)
        val asset = AVURLAsset(uRL = NSURL(string = "$SCHEME://file/media.$extension"), options = null)
        asset.resourceLoader.setDelegate(loader, dispatch_queue_create(SCHEME, null))
        val result = block(asset)
        if (result == null) reader.failure?.let { throw it }
        return result
    } finally {
        reader.close()
    }
}

private fun AVURLAsset.seconds(): Double? = CMTimeGetSeconds(duration).takeIf { it.isFinite() && it > 0 }

class AvThumbnailSource(private val files: FileDataSource) : ThumbnailSource {
    override suspend fun render(connectionId: Int, path: String, destination: Path): Boolean =
        withAsset(files, connectionId, path) { asset ->
            val generator = AVAssetImageGenerator(asset = asset).apply {
                appliesPreferredTrackTransform = true
                maximumSize = CGSizeMake(THUMBNAIL_SIZE.toDouble(), THUMBNAIL_SIZE.toDouble())
            }
            val at = CMTimeMakeWithSeconds((asset.seconds() ?: 0.0) * FRAME_FRACTION, TIMESCALE)
            generator.copyCGImageAtTime(at, actualTime = null, error = null)?.let { frame ->
                try {
                    writeJpeg(frame, destination)
                } finally {
                    CGImageRelease(frame)
                }
            }
        } == true
}

internal fun mediaDurationMillis(files: FileDataSource, served: FileIdentity): Long? =
    withAsset(files, served.connectionId, served.path) { it.seconds() }?.let { (it * MILLIS_PER_SECOND).toLong() }
