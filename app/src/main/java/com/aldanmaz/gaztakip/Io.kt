package com.aldanmaz.gaztakip

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

object Io {
    suspend fun pdfText(ctx: Context, uri: Uri): String = withContext(Dispatchers.IO) {
        PDFBoxResourceLoader.init(ctx.applicationContext)
        val input = ctx.contentResolver.openInputStream(uri) ?: return@withContext ""
        input.use { stream ->
            PDDocument.load(stream).use { doc -> PDFTextStripper().getText(doc) }
        }
    }

    /** Büyük fotoğrafı belleği taşırmadan, EXIF yönüne göre döndürerek en fazla [maxSide] pikselde yükler. */
    private fun decode(ctx: Context, uri: Uri, maxSide: Int = 3000): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > maxSide) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        val bmp = ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) } ?: return null
        val rot = try {
            ctx.contentResolver.openInputStream(uri)?.use {
                when (ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                    else -> 0f
                }
            } ?: 0f
        } catch (e: Exception) {
            0f
        }
        if (rot == 0f) return bmp
        return Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, Matrix().apply { postRotate(rot) }, true)
    }

    /**
     * Sayaç değerini okur. Önce tüm fotoğraf, bulunamazsa yatay şeritlere bölerek (rakamlar küçük kaldığında
     * daha iyi sonuç verir) denenir. Her adım zaman aşımlıdır, böylece uygulama takılı kalmaz.
     */
    suspend fun readMeter(ctx: Context, uri: Uri, lastIndex: Double): Double? = withContext(Dispatchers.Default) {
        val bmp = decode(ctx, uri) ?: return@withContext null
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        try {
            suspend fun ocr(b: Bitmap): Double? {
                val text = withTimeoutOrNull(15_000) { recognizer.process(InputImage.fromBitmap(b, 0)).await().text } ?: return null
                return Parsers.parseMeter(text, lastIndex)
            }
            ocr(bmp)?.let { return@withContext it }
            val h = bmp.height; val w = bmp.width
            val band = (h * 0.22).toInt().coerceAtLeast(1)
            val step = (h * 0.11).toInt().coerceAtLeast(1)
            var y = 0
            while (y < h) {
                val hh = minOf(band, h - y)
                val crop = Bitmap.createBitmap(bmp, 0, y, w, hh)
                ocr(crop)?.let { return@withContext it }
                if (y + hh >= h) break
                y += step
            }
            null
        } finally {
            recognizer.close()
        }
    }

    suspend fun imageText(ctx: Context, uri: Uri): String {
        val image = InputImage.fromFilePath(ctx, uri)
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        return try {
            recognizer.process(image).await().text
        } finally {
            recognizer.close()
        }
    }
}

class Prefs(ctx: Context) {
    private val sp = ctx.getSharedPreferences("gaz", Context.MODE_PRIVATE)
    fun get(key: String, def: String): String = sp.getString(key, def) ?: def
    fun put(vararg kv: Pair<String, String>) {
        sp.edit().apply { kv.forEach { putString(it.first, it.second) } }.apply()
    }
}
