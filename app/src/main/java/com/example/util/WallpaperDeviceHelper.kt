package com.example.util

import android.app.WallpaperManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.annotation.DrawableRes
import com.example.R
import com.example.data.model.Wallpaper
import com.example.data.remote.NetworkClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream

enum class WallpaperTarget(val label: String, val flag: Int) {
    HOME("Home Screen", WallpaperManager.FLAG_SYSTEM),
    LOCK("Lock Screen", WallpaperManager.FLAG_LOCK),
    BOTH("Home & Lock Screen", WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK),
}

object WallpaperDeviceHelper {

    @DrawableRes
    fun resolveDrawableRes(name: String?): Int? = when (name) {
        "img_daily_hero" -> R.drawable.img_daily_hero
        "img_amoled_banner" -> R.drawable.img_amoled_banner
        "img_pro_banner" -> R.drawable.img_pro_banner
        "img_auth_hero" -> R.drawable.img_auth_hero
        else -> null
    }

    fun resolveImageModel(wallpaper: Wallpaper, preferFull: Boolean = false): Any {
        val localRes = resolveDrawableRes(wallpaper.localDrawableName)
            ?: resolveDrawableRes(wallpaper.fullUrl.removePrefix("local://").takeIf { wallpaper.fullUrl.startsWith("local://") })
        if (localRes != null) return localRes
        return if (preferFull) wallpaper.fullUrl else wallpaper.thumbnailUrl
    }

    suspend fun loadBitmap(context: Context, wallpaper: Wallpaper): Result<Bitmap> =
        withContext(Dispatchers.IO) {
            try {
                val localRes = resolveDrawableRes(wallpaper.localDrawableName)
                    ?: resolveDrawableRes(wallpaper.fullUrl.removePrefix("local://").takeIf { wallpaper.fullUrl.startsWith("local://") })
                if (localRes != null) {
                    val bmp = BitmapFactory.decodeResource(context.resources, localRes)
                        ?: return@withContext Result.failure(IllegalStateException("Could not decode bundled wallpaper"))
                    return@withContext Result.success(bmp)
                }

                val request = Request.Builder()
                    .url(wallpaper.fullUrl)
                    .build()
                NetworkClient.rawOkHttpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        return@withContext Result.failure(
                            IllegalStateException("Download failed (HTTP ${response.code})")
                        )
                    }
                    val bytes = response.body?.bytes()
                        ?: return@withContext Result.failure(IllegalStateException("Empty image response"))
                    val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                        ?: return@withContext Result.failure(IllegalStateException("Invalid image format"))
                    Result.success(bmp)
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun saveToGallery(context: Context, wallpaper: Wallpaper): Result<String> =
        withContext(Dispatchers.IO) {
            val bitmapResult = loadBitmap(context, wallpaper)
            val bitmap = bitmapResult.getOrElse { return@withContext Result.failure(it) }
            try {
                val safeName = wallpaper.title
                    .lowercase()
                    .replace(Regex("[^a-z0-9]+"), "_")
                    .trim('_')
                    .take(36)
                    .ifBlank { "wallify" }
                val fileName = "Wallify_${safeName}_${System.currentTimeMillis() % 100000}.jpg"

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val values = ContentValues().apply {
                        put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                        put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                        put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Wallify")
                        put(MediaStore.Images.Media.IS_PENDING, 1)
                    }
                    val resolver = context.contentResolver
                    val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                        ?: return@withContext Result.failure(IllegalStateException("Could not create MediaStore entry"))
                    resolver.openOutputStream(uri)?.use { stream ->
                        bitmap.compress(Bitmap.CompressFormat.JPEG, 95, stream)
                    } ?: return@withContext Result.failure(IllegalStateException("Could not open output stream"))
                    values.clear()
                    values.put(MediaStore.Images.Media.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                    Result.success("Saved to Pictures/Wallify")
                } else {
                    val dir = context.getExternalFilesDir(Environment.DIRECTORY_PICTURES)
                        ?: context.filesDir
                    val wallifyDir = File(dir, "Wallify").apply { mkdirs() }
                    val file = File(wallifyDir, fileName)
                    FileOutputStream(file).use { stream ->
                        bitmap.compress(Bitmap.CompressFormat.JPEG, 95, stream)
                    }
                    Result.success("Saved to Wallify folder")
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun applyWallpaper(
        context: Context,
        wallpaper: Wallpaper,
        target: WallpaperTarget,
    ): Result<String> = withContext(Dispatchers.IO) {
        val bitmapResult = loadBitmap(context, wallpaper)
        val bitmap = bitmapResult.getOrElse { return@withContext Result.failure(it) }
        try {
            val manager = WallpaperManager.getInstance(context)
            manager.setBitmap(bitmap, null, true, target.flag)
            Result.success("Applied to ${target.label}")
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun shareWallpaper(context: Context, wallpaper: Wallpaper) {
        val shareText = buildString {
            append("${wallpaper.title} (${wallpaper.resolution})\n")
            append("Category: ${wallpaper.category} • By ${wallpaper.creator}\n")
            if (wallpaper.fullUrl.startsWith("http")) {
                append(wallpaper.fullUrl)
            } else {
                append("Discovered on Wallify — Created by Sajeel Haider")
            }
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, wallpaper.title)
            putExtra(Intent.EXTRA_TEXT, shareText)
        }
        context.startActivity(Intent.createChooser(intent, "Share wallpaper"))
    }
}
