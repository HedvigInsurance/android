package com.hedvig.android.feature.home.yearinreview.ui

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import coil3.PlatformContext
import com.hedvig.android.logger.LogPriority
import com.hedvig.android.logger.logcat
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible

internal actual suspend fun preloadYearInReviewVideo(
  context: PlatformContext,
  url: String,
): PreloadedYearInReviewVideo? = runInterruptible(Dispatchers.IO) {
  val directory = File(context.cacheDir, "year_in_review_videos").apply { mkdirs() }
  val file = File(directory, fileNameFor(url))
  try {
    if (!file.exists()) {
      download(url, file, directory)
    }
  } catch (e: IOException) {
    logcat(LogPriority.WARN, e) { "Year in review video could not be downloaded: $url" }
    return@runInterruptible null
  }
  val firstFrameFile = File(directory, "${file.name}.first-frame.jpg")
  val retriever = MediaMetadataRetriever()
  try {
    retriever.setDataSource(file.path)
    if (!firstFrameFile.exists()) {
      saveFirstFrame(retriever, firstFrameFile, directory)
    }
    PreloadedYearInReviewVideo(
      uri = Uri.fromFile(file).toString(),
      aspectRatio = aspectRatioOf(retriever),
      firstFrameUri = if (firstFrameFile.exists()) Uri.fromFile(firstFrameFile).toString() else null,
    )
  } catch (e: Exception) {
    // The retriever throws a RuntimeException for a file it cannot read, the first frame an IOException.
    logcat(LogPriority.WARN, e) { "Year in review video could not be read: $url" }
    PreloadedYearInReviewVideo(uri = Uri.fromFile(file).toString(), aspectRatio = null, firstFrameUri = null)
  } finally {
    retriever.release()
  }
}

/** Named after the URL, so a file replaced in the CMS, which gets a new URL, is downloaded again. */
private fun fileNameFor(url: String): String {
  val hash = MessageDigest.getInstance("SHA-256").digest(url.toByteArray()).joinToString("") { "%02x".format(it) }
  val extension = url.substringBefore('?').substringBefore('#').substringAfterLast('/').substringAfterLast('.', "")
  return if (extension.isEmpty()) hash else "$hash.$extension"
}

/** Downloads into a temporary file first, so an interrupted download never leaves a partial [file] behind. */
private fun download(url: String, file: File, directory: File) {
  val connection = URL(url).openConnection() as HttpURLConnection
  connection.connectTimeout = 10_000
  connection.readTimeout = 10_000
  try {
    if (connection.responseCode !in 200..299) {
      throw IOException("HTTP ${connection.responseCode}")
    }
    val temporaryFile = File.createTempFile("download", null, directory)
    try {
      connection.inputStream.use { input -> temporaryFile.outputStream().use { output -> input.copyTo(output) } }
      if (!temporaryFile.renameTo(file)) {
        throw IOException("Could not move the downloaded video into place")
      }
    } finally {
      temporaryFile.delete()
    }
  } finally {
    connection.disconnect()
  }
}

private fun aspectRatioOf(retriever: MediaMetadataRetriever): Float? {
  val width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull()
  val height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull()
  val rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull()
  return when {
    width == null || height == null || width <= 0 || height <= 0 -> null
    rotation == 90 || rotation == 270 -> height.toFloat() / width
    else -> width.toFloat() / height
  }
}

/** Writes into a temporary file first, so an interrupted write never leaves a partial [file] behind. */
private fun saveFirstFrame(retriever: MediaMetadataRetriever, file: File, directory: File) {
  val frame = retriever.getFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC) ?: return
  val temporaryFile = File.createTempFile("frame", null, directory)
  try {
    temporaryFile.outputStream().use { output -> frame.compress(Bitmap.CompressFormat.JPEG, 90, output) }
    if (!temporaryFile.renameTo(file)) {
      throw IOException("Could not move the first frame into place")
    }
  } finally {
    temporaryFile.delete()
    frame.recycle()
  }
}
