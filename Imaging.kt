package com.rfm.stickermaker

import android.content.Context
import android.graphics.*
import android.net.Uri
import android.os.Build
import androidx.exifinterface.media.ExifInterface
import com.google.android.gms.tasks.Task
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.google.mlkit.vision.segmentation.Segmentation
import com.google.mlkit.vision.segmentation.selfie.SelfieSegmenterOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.ByteArrayOutputStream
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

const val SIZE = 512

suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { c ->
    addOnSuccessListener { c.resume(it) }
    addOnFailureListener { c.resumeWithException(it) }
}

data class Opts(
    val text: String = "",
    val color: Int = Color.WHITE,
    val textPos: Float = 0.85f,      // 0 = top, 1 = bottom
    val textScale: Float = 1f,
    val outline: Boolean = true,
    val font: Int = 0,
    val filter: Int = 0,
    val brightness: Float = 0f,      // -1..1
    val overlay: String = ""
)

val FONTS: List<Pair<String, Typeface>> = listOf(
    "Sans" to Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD),
    "Serif" to Typeface.create(Typeface.SERIF, Typeface.BOLD),
    "Casual" to Typeface.create("casual", Typeface.BOLD),
    "Cursive" to Typeface.create("cursive", Typeface.BOLD),
    "Mono" to Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
)

fun filterNames() = listOf(T("بدون", "None"), T("أبيض وأسود", "B&W"), T("سيبيا", "Sepia"), T("زاهي", "Vivid"), T("بارد", "Cool"), T("دافئ", "Warm"))

fun decode(ctx: Context, uri: Uri, max: Int = 1600): Bitmap? = try {
    val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, o) }
    var s = 1
    while (o.outWidth / s > max * 2 || o.outHeight / s > max * 2) s *= 2
    val o2 = BitmapFactory.Options().apply { inSampleSize = s }
    var b = ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, o2) }
    if (b != null) {
        val rot = try {
            ctx.contentResolver.openInputStream(uri)?.use {
                when (ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1)) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270
                    else -> 0
                }
            } ?: 0
        } catch (e: Exception) { 0 }
        val m = Matrix()
        if (rot != 0) m.postRotate(rot.toFloat())
        val f = max.toFloat() / maxOf(b.width, b.height)
        if (f < 1f) m.postScale(f, f)
        if (rot != 0 || f < 1f) b = Bitmap.createBitmap(b, 0, 0, b.width, b.height, m, true)
    }
    b
} catch (e: Exception) { null }

/** shape: 0 square, 1 circle, 2 free (whole picture, transparent padding). */
fun renderCrop(src: Bitmap, shape: Int, scale: Float, offX: Float, offY: Float, box: Float, out: Int = SIZE): Bitmap {
    val res = Bitmap.createBitmap(out, out, Bitmap.Config.ARGB_8888)
    val c = Canvas(res)
    val k = out / box
    val base = if (shape == 2) minOf(box / src.width, box / src.height) else maxOf(box / src.width, box / src.height)
    val m = Matrix()
    m.postTranslate(-src.width / 2f, -src.height / 2f)
    m.postScale(base * scale * k, base * scale * k)
    m.postTranslate(out / 2f + offX * k, out / 2f + offY * k)
    c.drawBitmap(src, m, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
    if (shape == 1) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val mask = Bitmap.createBitmap(out, out, Bitmap.Config.ARGB_8888)
        Canvas(mask).drawCircle(out / 2f, out / 2f, out / 2f, p)
        p.xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
        c.drawBitmap(mask, 0f, 0f, p)
    }
    return res
}

fun squareFrom(src: Bitmap, r: Rect, circle: Boolean): Bitmap {
    val res = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
    val c = Canvas(res)
    c.drawBitmap(src, r, Rect(0, 0, SIZE, SIZE), Paint(Paint.FILTER_BITMAP_FLAG))
    if (circle) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val mask = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
        Canvas(mask).drawCircle(SIZE / 2f, SIZE / 2f, SIZE / 2f, p)
        p.xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
        c.drawBitmap(mask, 0f, 0f, p)
    }
    return res
}

/** Crops around the biggest face (offline ML Kit). Falls back to the centre of the picture. */
suspend fun faceCrop(src: Bitmap, circle: Boolean = true): Bitmap {
    var rect: Rect? = null
    try {
        val det = FaceDetection.getClient(FaceDetectorOptions.Builder().setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST).build())
        val faces = det.process(InputImage.fromBitmap(src, 0)).await()
        det.close()
        val f = faces.maxByOrNull { it.boundingBox.width() * it.boundingBox.height() }
        if (f != null) {
            val b = f.boundingBox
            val side = (maxOf(b.width(), b.height()) * 2.2f).toInt().coerceAtMost(minOf(src.width, src.height))
            var l = b.centerX() - side / 2
            var t = b.centerY() - side / 2 - side / 12
            l = l.coerceIn(0, src.width - side); t = t.coerceIn(0, src.height - side)
            rect = Rect(l, t, l + side, t + side)
        }
    } catch (e: Exception) { }
    if (rect == null) {
        val side = minOf(src.width, src.height)
        val l = (src.width - side) / 2; val t = (src.height - side) / 2
        rect = Rect(l, t, l + side, t + side)
    }
    return squareFrom(src, rect, circle)
}

/** Removes the background of a person using the offline selfie segmentation model. */
suspend fun removeBackground(src: Bitmap): Bitmap {
    val seg = Segmentation.getClient(SelfieSegmenterOptions.Builder().setDetectorMode(SelfieSegmenterOptions.SINGLE_IMAGE_MODE).build())
    val mask = seg.process(InputImage.fromBitmap(src, 0)).await()
    seg.close()
    val w = mask.width; val h = mask.height
    val buf = mask.buffer
    buf.rewind()
    val alpha = IntArray(w * h)
    for (i in 0 until w * h) {
        val v = buf.float
        val a = ((v - 0.35f) / 0.4f).coerceIn(0f, 1f)
        alpha[i] = (a * 255).toInt() shl 24
    }
    val m = Bitmap.createBitmap(alpha, w, h, Bitmap.Config.ARGB_8888)
    val scaled = Bitmap.createScaledBitmap(m, src.width, src.height, true)
    val res = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
    val c = Canvas(res)
    c.drawBitmap(src, 0f, 0f, null)
    val p = Paint(); p.xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
    c.drawBitmap(scaled, 0f, 0f, p)
    return res
}

private fun colorMatrix(o: Opts): ColorMatrix {
    val cm = ColorMatrix()
    when (o.filter) {
        1 -> cm.setSaturation(0f)
        2 -> cm.set(floatArrayOf(0.393f, 0.769f, 0.189f, 0f, 0f, 0.349f, 0.686f, 0.168f, 0f, 0f, 0.272f, 0.534f, 0.131f, 0f, 0f, 0f, 0f, 0f, 1f, 0f))
        3 -> cm.setSaturation(1.7f)
        4 -> cm.setScale(0.9f, 1f, 1.15f, 1f)
        5 -> cm.setScale(1.15f, 1.02f, 0.85f, 1f)
    }
    val b = o.brightness * 80f
    val br = ColorMatrix(floatArrayOf(1f, 0f, 0f, 0f, b, 0f, 1f, 0f, 0f, b, 0f, 0f, 1f, 0f, b, 0f, 0f, 0f, 1f, 0f))
    cm.postConcat(br)
    return cm
}

fun render(base: Bitmap, o: Opts): Bitmap {
    val res = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
    val c = Canvas(res)
    val p = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    p.colorFilter = ColorMatrixColorFilter(colorMatrix(o))
    c.drawBitmap(base, null, Rect(0, 0, SIZE, SIZE), p)
    if (o.overlay.isNotBlank()) {
        val tp = Paint(Paint.ANTI_ALIAS_FLAG); tp.textSize = 150f; tp.textAlign = Paint.Align.CENTER
        c.drawText(o.overlay, SIZE * 0.82f, 150f, tp)
    }
    if (o.text.isNotBlank()) {
        val lines = o.text.split("\n").take(3)
        val tp = Paint(Paint.ANTI_ALIAS_FLAG)
        tp.typeface = FONTS[o.font.coerceIn(0, FONTS.size - 1)].second
        tp.textAlign = Paint.Align.CENTER
        var size = 90f * o.textScale
        tp.textSize = size
        while (size > 18f && lines.any { tp.measureText(it) > SIZE - 40 }) { size -= 3f; tp.textSize = size }
        val lh = size * 1.15f
        val total = lh * lines.size
        val top = ((SIZE - total - 20f) * o.textPos + 10f)
        lines.forEachIndexed { i, line ->
            val y = top + lh * (i + 1) - size * 0.2f
            if (o.outline) {
                val sp = Paint(tp); sp.style = Paint.Style.STROKE; sp.strokeWidth = size / 6f
                sp.strokeJoin = Paint.Join.ROUND
                sp.color = if (isLight(o.color)) Color.BLACK else Color.WHITE
                c.drawText(line, SIZE / 2f, y, sp)
            }
            tp.color = o.color
            c.drawText(line, SIZE / 2f, y, tp)
        }
    }
    return res
}

private fun isLight(col: Int) = (Color.red(col) * 0.3 + Color.green(col) * 0.6 + Color.blue(col) * 0.1) > 140

fun webpCompress(b: Bitmap, q: Int): ByteArray {
    val o = ByteArrayOutputStream()
    @Suppress("DEPRECATION")
    b.compress(if (Build.VERSION.SDK_INT >= 30) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.WEBP, q, o)
    return o.toByteArray()
}

/** Static sticker: 512x512 WebP under 100 KB. */
fun encodeSticker(b: Bitmap): ByteArray {
    var best = ByteArray(0)
    var q = if (Prefs.highQuality) 95 else 80
    while (q >= 15) {
        best = webpCompress(b, q)
        if (best.size <= 100 * 1024) return best
        q -= 10
    }
    return best
}

/** Tray icon: 96x96 PNG under 50 KB. */
fun trayPng(b: Bitmap): ByteArray {
    val s = Bitmap.createScaledBitmap(b, 96, 96, true)
    val o = ByteArrayOutputStream()
    s.compress(Bitmap.CompressFormat.PNG, 100, o)
    return o.toByteArray()
}

fun saveStatic(p: Pack, b: Bitmap, emoji: String): Boolean {
    val data = encodeSticker(b)
    if (data.size > 100 * 1024) return false
    return Store.add(p, data, trayPng(b), emoji)
}
