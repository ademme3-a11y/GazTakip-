package com.aldanmaz.gaztakip

import android.content.Context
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

object Io {
    suspend fun pdfText(ctx: Context, uri: Uri): String = withContext(Dispatchers.IO) {
        PDFBoxResourceLoader.init(ctx.applicationContext)
        val input = ctx.contentResolver.openInputStream(uri) ?: return@withContext ""
        input.use { stream ->
            PDDocument.load(stream).use { doc -> PDFTextStripper().getText(doc) }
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
