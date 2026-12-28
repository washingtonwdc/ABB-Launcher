package com.telafacil.launcher.utils

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.view.View
import android.widget.ImageView
import com.telafacil.launcher.R
import java.io.File
import java.io.FileOutputStream

object WallpaperHelper {

    private const val CUSTOM_WALLPAPER_FILENAME = "custom_wallpaper.jpg"
    private const val MAX_DIMENSION_PX = 1920

    fun applyToBackground(
        context: Context,
        imageView: ImageView?,
        scrimView: View?,
        rootView: View,
        palette: SeniorThemePalette
    ) {
        val preset = SeniorPrefs.getWallpaperPreset(context)
        if (preset == WallpaperPreset.NONE) {
            imageView?.setImageDrawable(null)
            imageView?.visibility = View.GONE
            scrimView?.visibility = View.GONE
            rootView.setBackgroundColor(palette.backgroundColor)
            return
        }

        if (preset == WallpaperPreset.CUSTOM_PHOTO) {
            val path = SeniorPrefs.getCustomWallpaperPath(context)
            val file = path?.let { File(it) }
            if (file != null && file.exists()) {
                val bmp = decodeSampledBitmap(file.absolutePath, MAX_DIMENSION_PX, MAX_DIMENSION_PX)
                if (bmp != null && imageView != null) {
                    imageView.setImageBitmap(bmp)
                    imageView.visibility = View.VISIBLE
                    scrimView?.visibility = View.VISIBLE
                    scrimView?.setBackgroundColor(
                        if (palette.theme != SeniorTheme.LIGHT_HIGH_CONTRAST) 0x55000000 else 0x33FFF8EC
                    )
                    return
                }
            }
        }

        val resId = when (preset) {
            WallpaperPreset.GATINHO -> R.drawable.wallpaper_gatinho
            WallpaperPreset.CACHORRO -> R.drawable.wallpaper_cachorro
            WallpaperPreset.COISAS_FOFAS -> R.drawable.wallpaper_coisas_fofas
            WallpaperPreset.UNIVERSO -> R.drawable.wallpaper_universo
            WallpaperPreset.FLORES -> R.drawable.wallpaper_flores
            WallpaperPreset.PAISAGEM -> R.drawable.wallpaper_paisagem
            WallpaperPreset.CUSTOM_PHOTO, WallpaperPreset.NONE -> 0
        }

        if (resId != 0 && imageView != null) {
            imageView.setImageResource(resId)
            imageView.visibility = View.VISIBLE
            scrimView?.visibility = View.VISIBLE
            scrimView?.setBackgroundColor(
                if (palette.theme != SeniorTheme.LIGHT_HIGH_CONTRAST) 0x55000000 else 0x26FFF8EC
            )
        } else {
            imageView?.setImageDrawable(null)
            imageView?.visibility = View.GONE
            scrimView?.visibility = View.GONE
            rootView.setBackgroundColor(palette.backgroundColor)
        }
    }

    fun hasActiveWallpaper(context: Context): Boolean {
        val preset = SeniorPrefs.getWallpaperPreset(context)
        if (preset == WallpaperPreset.NONE) return false
        if (preset == WallpaperPreset.CUSTOM_PHOTO) {
            val path = SeniorPrefs.getCustomWallpaperPath(context) ?: return false
            return File(path).exists()
        }
        return true
    }

    fun saveGalleryWallpaper(context: Context, uri: Uri): Boolean {
        return try {
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, boundsOpts)
            }
            if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) return false

            val sampleSize = calculateInSampleSize(boundsOpts.outWidth, boundsOpts.outHeight, MAX_DIMENSION_PX, MAX_DIMENSION_PX)
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val bitmap = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: return false

            val outFile = File(context.filesDir, CUSTOM_WALLPAPER_FILENAME)
            FileOutputStream(outFile).use { fos ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 88, fos)
            }
            bitmap.recycle()

            SeniorPrefs.setCustomWallpaperPath(context, outFile.absolutePath)
            SeniorPrefs.setWallpaperPreset(context, WallpaperPreset.CUSTOM_PHOTO)
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun decodeSampledBitmap(path: String, reqWidth: Int, reqHeight: Int): Bitmap? {
        return try {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, opts)
            opts.inSampleSize = calculateInSampleSize(opts.outWidth, opts.outHeight, reqWidth, reqHeight)
            opts.inJustDecodeBounds = false
            BitmapFactory.decodeFile(path, opts)
        } catch (_: Exception) {
            null
        }
    }

    private fun calculateInSampleSize(width: Int, height: Int, reqWidth: Int, reqHeight: Int): Int {
        var inSampleSize = 1
        if (height > reqHeight || width > reqWidth) {
            val halfHeight = height / 2
            val halfWidth = width / 2
            while ((halfHeight / inSampleSize) >= reqHeight && (halfWidth / inSampleSize) >= reqWidth) {
                inSampleSize *= 2
            }
        }
        return inSampleSize
    }
}
