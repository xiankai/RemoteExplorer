package com.bespectacledcyborg.remoteexplorer.data.thumbnails

import com.bespectacledcyborg.remoteexplorer.data.FileDataSource
import com.bespectacledcyborg.remoteexplorer.data.tasks.THUMBNAIL_SIZE
import com.bespectacledcyborg.remoteexplorer.utils.toNSData
import kotlinx.cinterop.autoreleasepool
import okio.Path
import platform.CoreFoundation.CFDictionaryRef
import platform.CoreFoundation.CFRelease
import platform.CoreGraphics.CGImageRef
import platform.CoreGraphics.CGImageRelease
import platform.Foundation.CFBridgingRelease
import platform.Foundation.CFBridgingRetain
import platform.Foundation.NSData
import platform.Foundation.NSMutableData
import platform.Foundation.appendData
import platform.Foundation.writeToFile
import platform.ImageIO.CGImageSourceCreateThumbnailAtIndex
import platform.ImageIO.CGImageSourceCreateWithData
import platform.ImageIO.kCGImageSourceCreateThumbnailFromImageAlways
import platform.ImageIO.kCGImageSourceCreateThumbnailWithTransform
import platform.ImageIO.kCGImageSourceThumbnailMaxPixelSize
import platform.UIKit.UIImage
import platform.UIKit.UIImageJPEGRepresentation

private const val READ_CHUNK_BYTES = 1024 * 1024
private const val JPEG_QUALITY = 0.9

class ImageIoThumbnailSource(private val files: FileDataSource) : ThumbnailSource {
    override suspend fun render(connectionId: Int, path: String, destination: Path): Boolean = autoreleasepool {
        val image = thumbnailOf(readAll(connectionId, path)) ?: return@autoreleasepool false
        try {
            writeJpeg(image, destination)
        } finally {
            CGImageRelease(image)
        }
    }

    private fun readAll(connectionId: Int, path: String): NSData =
        files.openFile(connectionId, path).use { file ->
            val content = NSMutableData()
            val buffer = ByteArray(READ_CHUNK_BYTES)
            var position = 0L
            while (true) {
                val read = file.read(buffer, position, 0, buffer.size)
                if (read <= 0) break
                content.appendData(buffer.toNSData(read))
                position += read
            }
            content
        }

    private fun thumbnailOf(content: NSData): CGImageRef? {
        val retainedContent = CFBridgingRetain(content)
        val options = CFBridgingRetain(
            mapOf<Any?, Any?>(
                keyOf(kCGImageSourceCreateThumbnailFromImageAlways) to true,
                keyOf(kCGImageSourceCreateThumbnailWithTransform) to true,
                keyOf(kCGImageSourceThumbnailMaxPixelSize) to THUMBNAIL_SIZE,
            )
        )
        try {
            @Suppress("UNCHECKED_CAST")
            val source = CGImageSourceCreateWithData(retainedContent as platform.CoreFoundation.CFDataRef?, null)
                ?: return null
            @Suppress("UNCHECKED_CAST")
            val image = CGImageSourceCreateThumbnailAtIndex(source, 0u, options as CFDictionaryRef?)
            CFRelease(source)
            return image
        } finally {
            CFRelease(options)
            CFRelease(retainedContent)
        }
    }
}

private fun keyOf(key: platform.CoreFoundation.CFStringRef?): Any? =
    CFBridgingRelease(platform.CoreFoundation.CFRetain(key))

internal fun writeJpeg(image: CGImageRef, destination: Path): Boolean =
    UIImageJPEGRepresentation(UIImage.imageWithCGImage(image), JPEG_QUALITY)
        ?.writeToFile(destination.toString(), atomically = true) == true
