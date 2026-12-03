package com.miopet.app.util

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import com.miopet.app.core.Story
import com.miopet.app.core.StoryData
import java.io.File
import java.io.FileOutputStream
import java.time.ZoneId
import kotlin.math.max

/** QR code bitmap for the emergency card. */
object Qr {
    fun bitmap(text: String, size: Int = 600): Bitmap {
        val matrix = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, size, size)
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        for (x in 0 until size) for (y in 0 until size) bmp.setPixel(x, y, if (matrix.get(x, y)) Color.BLACK else Color.WHITE)
        return bmp
    }
}

/** Pet photos are stored on this phone only (no cloud storage is used). */
object PhotoStore {
    private fun file(ctx: Context, petId: String): File {
        val dir = File(ctx.filesDir, "pets")
        dir.mkdirs()
        return File(dir, "$petId.jpg")
    }

    fun save(ctx: Context, petId: String, uri: Uri): Boolean = try {
        val bmp: Bitmap = if (Build.VERSION.SDK_INT >= 28) {
            val src = ImageDecoder.createSource(ctx.contentResolver, uri)
            ImageDecoder.decodeBitmap(src) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val big = max(info.size.width, info.size.height)
                if (big > 640) decoder.setTargetSampleSize((big / 640).coerceAtLeast(1))
            }
        } else {
            val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
            ctx.contentResolver.openInputStream(uri).use { BitmapFactory.decodeStream(it, null, opts) }!!
        }
        FileOutputStream(file(ctx, petId)).use { bmp.compress(Bitmap.CompressFormat.JPEG, 85, it) }
        true
    } catch (e: Exception) {
        false
    }

    fun load(ctx: Context, petId: String): Bitmap? {
        val f = file(ctx, petId)
        return if (f.exists()) BitmapFactory.decodeFile(f.path) else null
    }

    fun delete(ctx: Context, petId: String) {
        file(ctx, petId).delete()
    }
}

/** Builds the Vet Visit Prep PDF with the platform PdfDocument API (no extra library). */
object PdfExporter {
    private const val W = 595
    private const val H = 842
    private const val M = 40f

    private class Writer(val doc: PdfDocument, val title: String) {
        var page: PdfDocument.Page? = null
        var canvas: Canvas? = null
        var y = 0f
        var pageNo = 0
        val body = Paint().apply { textSize = 11f; color = Color.rgb(30, 41, 59); isAntiAlias = true }
        val bold = Paint(body).apply { typeface = Typeface.DEFAULT_BOLD }
        val h1 = Paint(body).apply { textSize = 20f; typeface = Typeface.DEFAULT_BOLD; color = Color.rgb(15, 122, 62) }
        val h2 = Paint(body).apply { textSize = 13f; typeface = Typeface.DEFAULT_BOLD; color = Color.rgb(15, 122, 62) }
        val small = Paint(body).apply { textSize = 9f; color = Color.GRAY }

        init { newPage() }

        fun newPage() {
            page?.let { footer(); doc.finishPage(it) }
            pageNo++
            val info = PdfDocument.PageInfo.Builder(W, H, pageNo).create()
            page = doc.startPage(info)
            canvas = page!!.canvas
            y = M + 10f
        }

        private fun footer() {
            canvas!!.drawText("$title  |  ${Story.DISCLAIMER}  |  Page $pageNo", M, H - 20f, small)
        }

        fun finish() {
            page?.let { footer(); doc.finishPage(it) }
            page = null
        }

        fun ensure(h: Float) {
            if (y + h > H - 40f) newPage()
        }

        fun text(s: String, paint: Paint = body, indent: Float = 0f, gap: Float = 4f) {
            val maxW = W - 2 * M - indent
            for (para in s.split("\n")) {
                var line = ""
                for (word in para.split(" ")) {
                    val test = if (line.isEmpty()) word else "$line $word"
                    if (paint.measureText(test) > maxW && line.isNotEmpty()) {
                        ensure(paint.textSize + gap)
                        y += paint.textSize
                        canvas!!.drawText(line, M + indent, y, paint)
                        y += gap
                        line = word
                    } else line = test
                }
                ensure(paint.textSize + gap)
                y += paint.textSize
                canvas!!.drawText(line, M + indent, y, paint)
                y += gap
            }
        }

        fun space(h: Float) { y += h }

        fun heading(s: String) {
            ensure(40f)
            space(8f)
            text(s, h2, gap = 6f)
        }
    }

    fun storyToPdf(ctx: Context, story: StoryData, zone: ZoneId = ZoneId.systemDefault()): File {
        val dir = File(ctx.cacheDir, "reports").apply { mkdirs() }
        val safe = story.petName.replace(Regex("[^A-Za-z0-9]"), "_")
        val out = File(dir, "MioPet_${safe}_${story.from}_${story.to}.pdf")
        val doc = PdfDocument()
        val w = Writer(doc, "MioPet - ${story.petName}")
        w.text("MioPet - Vet Visit Prep", w.h1, gap = 8f)
        w.text("Pet: ${story.petName}", w.bold)
        w.text("Period: ${story.from} to ${story.to}")
        w.text("Created: ${Story.timeFmt(System.currentTimeMillis(), zone, "d MMM yyyy, h:mm a")}")
        w.space(4f)
        w.text(Story.DISCLAIMER + " MioPet does not diagnose illness. Please discuss these notes with your vet.", w.small)

        w.heading("Summary of this period")
        story.stats.forEach { w.text("${it.first}: ${it.second}", indent = 8f) }

        w.heading("Changes compared with usual pattern")
        if (story.changes.isEmpty()) w.text("No alerts or patterns at the moment.", indent = 8f)
        story.changes.forEach { w.text("- $it", indent = 8f) }

        w.heading("Timeline of logged symptoms, behaviour, medication and notes")
        if (story.timeline.isEmpty()) w.text("Nothing logged in this period.", indent = 8f)
        story.timeline.forEach { w.text("${Story.timeFmt(it.time, zone)}  -  ${it.text}", indent = 8f) }

        w.heading("Medications logged")
        if (story.medications.isEmpty()) w.text("None logged.", indent = 8f)
        story.medications.forEach { w.text("- $it", indent = 8f) }

        w.heading("Context tags")
        if (story.contextTags.isEmpty()) w.text("None logged.", indent = 8f)
        story.contextTags.forEach { w.text("- $it", indent = 8f) }

        w.finish()
        FileOutputStream(out).use { doc.writeTo(it) }
        doc.close()
        return out
    }

    fun share(ctx: Context, file: File) {
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "MioPet report")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        ctx.startActivity(Intent.createChooser(send, "Share report").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun view(ctx: Context, file: File) {
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", file)
        val i = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/pdf")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            ctx.startActivity(i)
        } catch (e: Exception) {
            share(ctx, file)
        }
    }
}
