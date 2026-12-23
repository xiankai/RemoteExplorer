package com.bespectacledcyborg.remoteexplorer.data.tasks

/**
 * The long side, in pixels, every thumbnail is rendered at — and so what a grid cell shows.
 *
 * It was 128, which every cell upscaled roughly threefold (#73). 512 is about a cell's own
 * width at the default three columns: a phone's is around 360 px, a 1600 px portrait
 * tablet's around 530. It also names the cache files (see `thumbnailCacheKey`), so changing
 * it retires every thumbnail rendered at the old size instead of serving them on.
 */
const val THUMBNAIL_SIZE = 512

/**
 * How much to scale a [width] x [height] bitmap so its long side is [THUMBNAIL_SIZE].
 *
 * Never above 1: an image already smaller than a thumbnail is stored as it is. Blowing it up
 * here would cost the disk of a full-size thumbnail and look no better than letting the cell
 * scale it.
 */
internal fun thumbnailScale(width: Int, height: Int): Float =
    minOf(1f, THUMBNAIL_SIZE.toFloat() / maxOf(width, height, 1))
