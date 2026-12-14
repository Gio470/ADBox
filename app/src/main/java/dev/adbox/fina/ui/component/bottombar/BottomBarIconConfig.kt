package dev.adbox.fina.ui.component.bottombar

import dev.adbox.fina.data.switch
import dev.adbox.fina.data.storedSettings
import dev.adbox.fina.data.app
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.getValue
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.core.content.edit
import java.io.DataInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream

/**
 * Custom icon overrides for the bottom navigation destinations.
 *
 * Each destination keeps at most one picked image, copied into internal storage
 * so it survives restarts. When custom icons are disabled — or a destination has no icon — the default
 * Material vector is used.
 *
 * [revision] ticks when an image changes, because the new one can have the old one's name.
 */
object BottomBarIconConfig {
    private const val PREF_PREFIX = "nav_icon_"
    private const val ICON_SIZE = 128

    var isEnabled by switch("nav_icon_custom_enabled", false)

    var revision by mutableIntStateOf(0)
        private set

    fun getCustomIconUri(destinationName: String): String? =
        storedSettings.getString(PREF_PREFIX + destinationName, null)

    private fun setCustomIconUri(destinationName: String, uri: String?) {
        storedSettings.edit {
            if (uri != null) putString(PREF_PREFIX + destinationName, uri)
            else remove(PREF_PREFIX + destinationName)
        }
        revision++
    }

    internal fun isGif(uri: Uri): Boolean = runCatching {
        app.contentResolver.openInputStream(uri)?.use { it.hasGifHeader() } == true
    }.getOrDefault(false)

    /**
     * Decode [uriString] into a square icon bitmap (center-cropped, downscaled).
     * Returns null when the image cannot be read.
     */
    fun loadIconBitmap(uriString: String): Bitmap? {
        val uri = Uri.parse(uriString)
        val resolver = app.contentResolver
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            val width = bounds.outWidth
            val height = bounds.outHeight
            if (width <= 0 || height <= 0) return null

            val options = BitmapFactory.Options().apply {
                inSampleSize = sampleSizeFor(width, height)
            }
            val decoded = resolver.openInputStream(uri)
                ?.use { BitmapFactory.decodeStream(it, null, options) }
                ?: return null
            centerCropSquare(decoded)
        } catch (_: Throwable) {
            null
        }
    }

    /** Copy [sourceUri] into internal storage and mark it as the icon for [destinationName]. */
    fun saveCustomIcon(destinationName: String, sourceUri: Uri): Boolean {
        val gif = isGif(sourceUri)
        return storeIcon(destinationName, gif) { temp ->
            if (gif) {
                app.contentResolver.openInputStream(sourceUri)?.use { input ->
                    temp.outputStream().use { output ->
                        val buffer = ByteArray(8192)
                        var total = 0
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            total += read
                            if (total > MAX_NAV_GIF_BYTES) return@storeIcon false
                            output.write(buffer, 0, read)
                        }
                    }
                } ?: return@storeIcon false
                decodeNavGif(Uri.fromFile(temp)) != null
            } else {
                val bitmap = loadIconBitmap(sourceUri.toString()) ?: return@storeIcon false
                FileOutputStream(temp).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
        }
    }

    private fun storeIcon(destinationName: String, gif: Boolean, write: (File) -> Boolean): Boolean =
        runCatching {
            val extension = if (gif) "gif" else "png"
            val target = File(app.filesDir, "nav_icon_$destinationName.$extension")
            val temp = File.createTempFile("nav-icon-", ".tmp", app.filesDir)
            try {
                if (!write(temp) || !temp.renameTo(target)) return false
                setCustomIconUri(destinationName, Uri.fromFile(target).toString())
                File(app.filesDir, "nav_icon_$destinationName.${if (gif) "png" else "gif"}").delete()
                true
            } finally {
                temp.delete()
            }
        }.getOrDefault(false)

    fun clearCustomIcon(destinationName: String) {
        setCustomIconUri(destinationName, null)
        deleteIconFiles(destinationName)
    }

    private fun deleteIconFiles(destinationName: String) {
        File(app.filesDir, "nav_icon_$destinationName.png").delete()
        File(app.filesDir, "nav_icon_$destinationName.gif").delete()
    }

    private fun sampleSizeFor(width: Int, height: Int): Int {
        var sample = 1
        val minSide = minOf(width, height)
        while (minSide / (sample * 2) >= ICON_SIZE) sample *= 2
        return sample
    }

    private fun centerCropSquare(source: Bitmap): Bitmap {
        val side = minOf(source.width, source.height)
        val x = (source.width - side) / 2
        val y = (source.height - side) / 2
        val cropped = if (x == 0 && y == 0 && side == source.width) {
            source
        } else {
            Bitmap.createBitmap(source, x, y, side, side)
        }
        return if (cropped.width == ICON_SIZE) {
            cropped
        } else {
            Bitmap.createScaledBitmap(cropped, ICON_SIZE, ICON_SIZE, true)
        }
    }
}

internal const val MAX_NAV_GIF_BYTES = 8 * 1024 * 1024

private fun InputStream.hasGifHeader(): Boolean {
    val bytes = ByteArray(6)
    DataInputStream(this).readFully(bytes)
    val header = bytes.decodeToString()
    return header == "GIF87a" || header == "GIF89a"
}
