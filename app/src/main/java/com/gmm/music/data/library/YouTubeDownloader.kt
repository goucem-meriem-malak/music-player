package com.gmm.music.data.library

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import androidx.annotation.RequiresApi
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

@RequiresApi(Build.VERSION_CODES.P)
suspend fun downloadYouTubeToMp3(
    url: String,
    context: Context,
    onProgress: (Int) -> Unit,
    onComplete: (Boolean, String?) -> Unit
) = withContext(Dispatchers.IO) {
    try {
        // Ensure initialized even if user pastes immediately on app launch
        YoutubeDL.getInstance().init(context.applicationContext)
        FFmpeg.getInstance().init(context.applicationContext)

        val tempDir = File(context.cacheDir, "yt_downloads").apply {
            deleteRecursively()
            mkdirs()
        }

        val request = YoutubeDLRequest(url).apply {
            addOption("-o", "${tempDir.absolutePath}/%(title)s.%(ext)s")

            // Prefer downloading audio directly instead of unnecessary video
            addOption("-f", "bestaudio/best")

            // Convert downloaded audio to MP3
            addOption("-x")
            addOption("--audio-format", "mp3")
            addOption("--audio-quality", "5")

            addOption("--no-playlist")

            // Network reliability
            addOption("--socket-timeout", "30")
            addOption("--retries", "5")
            addOption("--fragment-retries", "5")
            addOption("--throttled-rate", "100K")

            addOption("--add-metadata")
        }

        YoutubeDL.getInstance().execute(request) { progress, _, _ ->
            if (progress >= 0) {
                context.mainExecutor.execute {
                    onProgress(progress.toInt().coerceIn(0, 100))
                }
            }
        }



        val downloadedFile = tempDir.listFiles()?.firstOrNull { it.extension.equals("mp3", true) }
            ?: throw IllegalStateException("MP3 conversion failed")

        // Save cleanly via MediaStore (works on Android 10–16 without storage permission errors)
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Audio.Media.DISPLAY_NAME, downloadedFile.name)
            put(MediaStore.Audio.Media.MIME_TYPE, "audio/mpeg")
            put(MediaStore.Audio.Media.IS_MUSIC, 1)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Audio.Media.RELATIVE_PATH, Environment.DIRECTORY_MUSIC)
                put(MediaStore.Audio.Media.IS_PENDING, 1)
            }
        }

        val uri = resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values)
            ?: throw IllegalStateException("MediaStore insert failed")

        resolver.openOutputStream(uri)?.use { out ->
            downloadedFile.inputStream().use { input -> input.copyTo(out) }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            values.clear()
            values.put(MediaStore.Audio.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        }

        downloadedFile.delete()
        withContext(Dispatchers.Main) { onComplete(true, null) }
    } catch (e: Exception) {
        Log.e("YouTubeDownloader", "Download error", e)
        withContext(Dispatchers.Main) { onComplete(false, e.localizedMessage ?: "Download failed") }
    }
}
