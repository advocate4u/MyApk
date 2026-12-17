package com.myapk.assistant.knowledge

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.google.mlkit.vision.text.devanagari.DevanagariTextRecognizerOptions
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * On-device OCR for image files and scanned PDFs.
 *
 * Both OCR models are bundled in the APK. This class does not download models,
 * use network services, or upload document content. OCR is deliberately bounded
 * to keep memory and processing time predictable on phones.
 */
object OfflineDocumentOcr {
    private const val MAX_PDF_PAGES = 100
    private const val MAX_TEXT_CHARS = 500_000
    private const val MAX_IMAGE_EDGE = 1_800
    private const val TASK_TIMEOUT_SECONDS = 45L

    fun extract(context: Context, file: File): String {
        require(file.isFile && file.length() > 0) { "Document is missing or empty." }
        val name = file.name.lowercase()
        return when {
            name.endsWith(".pdf") -> extractPdf(context, file)
            name.endsWith(".png") || name.endsWith(".jpg") ||
                name.endsWith(".jpeg") || name.endsWith(".webp") -> extractImage(file)
            else -> throw UnsupportedOperationException("Offline OCR supports PDF and common image files only.")
        }.take(MAX_TEXT_CHARS).trim()
    }

    private fun extractPdf(context: Context, file: File): String {
        val descriptor = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        descriptor.use { fd ->
            PdfRenderer(fd).use { renderer ->
                require(renderer.pageCount <= MAX_PDF_PAGES) {
                    "This PDF has ${renderer.pageCount} pages. Offline OCR is limited to $MAX_PDF_PAGES pages per run."
                }
                require(renderer.pageCount > 0) { "The PDF contains no pages." }
                val output = StringBuilder()
                for (index in 0 until renderer.pageCount) {
                    if (output.length >= MAX_TEXT_CHARS) break
                    renderer.openPage(index).use { page ->
                        val scale = minOf(
                            MAX_IMAGE_EDGE.toFloat() / page.width,
                            MAX_IMAGE_EDGE.toFloat() / page.height,
                            1.5f
                        ).coerceAtMost(1f).coerceAtLeast(0.1f)
                        val bitmap = Bitmap.createBitmap(
                            (page.width * scale).toInt().coerceAtLeast(1),
                            (page.height * scale).toInt().coerceAtLeast(1),
                            Bitmap.Config.ARGB_8888
                        )
                        try {
                            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_OCR)
                            val text = recognize(bitmap)
                            if (text.isNotBlank()) {
                                output.append("\n\n--- Page ").append(index + 1).append(" ---\n")
                                    .append(text.take(MAX_TEXT_CHARS - output.length))
                            }
                        } finally {
                            bitmap.recycle()
                        }
                    }
                }
                return output.toString()
            }
        }
    }

    private fun extractImage(file: File): String {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        require(bounds.outWidth > 0 && bounds.outHeight > 0) { "The selected image cannot be decoded." }
        var sample = 1
        while (bounds.outWidth / sample > MAX_IMAGE_EDGE * 2 ||
            bounds.outHeight / sample > MAX_IMAGE_EDGE * 2) sample *= 2
        val bitmap = BitmapFactory.decodeFile(file.absolutePath, BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }) ?: throw IllegalArgumentException("The selected image could not be opened.")
        val scaled = if (maxOf(bitmap.width, bitmap.height) > MAX_IMAGE_EDGE) {
            val factor = MAX_IMAGE_EDGE.toFloat() / maxOf(bitmap.width, bitmap.height)
            Bitmap.createScaledBitmap(
                bitmap,
                (bitmap.width * factor).toInt().coerceAtLeast(1),
                (bitmap.height * factor).toInt().coerceAtLeast(1),
                true
            ).also { if (it !== bitmap) bitmap.recycle() }
        } else bitmap
        return try { recognize(scaled) } finally { scaled.recycle() }
    }

    private fun recognize(bitmap: Bitmap): String {
        val input = InputImage.fromBitmap(bitmap, 0)
        val latin = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        val devanagari = TextRecognition.getClient(DevanagariTextRecognizerOptions.Builder().build())
        try {
            val latinText = Tasks.await(
                latin.process(input), TASK_TIMEOUT_SECONDS, TimeUnit.SECONDS
            ).text.trim()
            val devanagariText = Tasks.await(
                devanagari.process(input), TASK_TIMEOUT_SECONDS, TimeUnit.SECONDS
            ).text.trim()
            return when {
                latinText.isBlank() -> devanagariText
                devanagariText.isBlank() -> latinText
                latinText == devanagariText -> latinText
                else -> "$latinText\n\n[Devanagari recognition]\n$devanagariText"
            }
        } finally {
            latin.close()
            devanagari.close()
        }
    }
}
