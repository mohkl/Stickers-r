package com.rfm.stickermaker

import android.content.Context
import android.graphics.*
import android.media.MediaMetadataRetriever
import android.net.Uri
import com.bumptech.glide.gifdecoder.GifHeaderParser
import com.bumptech.glide.gifdecoder.StandardGifDecoder
import java.io.ByteArrayOutputStream

class Frame(val bmp: Bitmap, val ms: Int)

private fun cover(src: Bitmap): Bitmap {
    val side = minOf(src.width, src.height)
    val l = (src.width - side) / 2; val t = (src.height - side) / 2
    val r = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
    Canvas(r).drawBitmap(src, Rect(l, t, l + side, t + side), Rect(0, 0, SIZE, SIZE), Paint(Paint.FILTER_BITMAP_FLAG))
    return r
}

fun gifFrames(bytes: ByteArray): List<Frame> {
    val provider = object : com.bumptech.glide.gifdecoder.GifDecoder.BitmapProvider {
        override fun obtain(w: Int, h: Int, config: Bitmap.Config): Bitmap = Bitmap.createBitmap(w, h, config)
        override fun release(bitmap: Bitmap) {}
        override fun obtainByteArray(size: Int) = ByteArray(size)
        override fun release(bytes: ByteArray) {}
        override fun obtainIntArray(size: Int) = IntArray(size)
        override fun release(array: IntArray) {}
    }
    val header = GifHeaderParser().setData(bytes).parseHeader()
    val d = StandardGifDecoder(provider)
    d.setData(header, bytes)
    val out = mutableListOf<Frame>()
    var total = 0
    for (i in 0 until d.frameCount) {
        d.advance()
        val f = d.nextFrame ?: continue
        val ms = maxOf(d.getDelay(i), 40)
        if (total + ms > 9800) break
        total += ms
        out.add(Frame(cover(f), ms))
    }
    return out
}

fun videoFrames(ctx: Context, uri: Uri): List<Frame> {
    val r = MediaMetadataRetriever()
    r.setDataSource(ctx, uri)
    val durMs = (r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 3000L).coerceAtMost(6000L)
    val step = 125L // 8 frames per second
    val out = mutableListOf<Frame>()
    var t = 0L
    while (t < durMs) {
        val f = r.getFrameAtTime(t * 1000, MediaMetadataRetriever.OPTION_CLOSEST)
        if (f != null) out.add(Frame(cover(f), step.toInt()))
        t += step
    }
    r.release()
    return out
}

private fun le(o: ByteArrayOutputStream, v: Int, n: Int) { for (i in 0 until n) o.write((v shr (8 * i)) and 0xff) }
private fun tag(o: ByteArrayOutputStream, s: String) { o.write(s.toByteArray(Charsets.US_ASCII)) }

/** Takes the image chunks (ALPH, VP8) from a single-frame WebP file, dropping the VP8X header. */
private fun frameChunks(webp: ByteArray): ByteArray {
    val o = ByteArrayOutputStream()
    var p = 12
    while (p + 8 <= webp.size) {
        val id = String(webp, p, 4, Charsets.US_ASCII)
        val size = (webp[p + 4].toInt() and 0xff) or ((webp[p + 5].toInt() and 0xff) shl 8) or
            ((webp[p + 6].toInt() and 0xff) shl 16) or ((webp[p + 7].toInt() and 0xff) shl 24)
        val padded = size + (size and 1)
        val end = minOf(p + 8 + padded, webp.size)
        if (id == "ALPH" || id == "VP8 " || id == "VP8L") o.write(webp, p, end - p)
        p += 8 + padded
    }
    return o.toByteArray()
}

/** Builds an animated WebP: VP8X + ANIM + one ANMF chunk per frame. Pure Kotlin. */
fun muxAnimated(frames: List<ByteArray>, durations: List<Int>, w: Int = SIZE, h: Int = SIZE): ByteArray {
    val body = ByteArrayOutputStream()
    tag(body, "WEBP")
    tag(body, "VP8X"); le(body, 10, 4); le(body, 0x12, 1); le(body, 0, 3); le(body, w - 1, 3); le(body, h - 1, 3)
    tag(body, "ANIM"); le(body, 6, 4); le(body, 0, 4); le(body, 0, 2)
    frames.forEachIndexed { i, f ->
        val data = frameChunks(f)
        val size = 16 + data.size
        tag(body, "ANMF"); le(body, size, 4)
        le(body, 0, 3); le(body, 0, 3); le(body, w - 1, 3); le(body, h - 1, 3)
        le(body, durations[i], 3); le(body, 3, 1)
        body.write(data)
        if (size and 1 == 1) body.write(0)
    }
    val out = ByteArrayOutputStream()
    tag(out, "RIFF"); le(out, body.size(), 4); out.write(body.toByteArray())
    return out.toByteArray()
}

/** Encodes frames under the 500 KB WhatsApp limit by lowering quality, then dropping frames. */
fun encodeAnimated(input: List<Frame>): ByteArray? {
    var frames = input
    repeat(4) {
        for (q in intArrayOf(75, 60, 45, 30)) {
            val enc = frames.map { webpCompress(it.bmp, q) }
            val data = muxAnimated(enc, frames.map { it.ms })
            if (data.size <= 500 * 1024) return data
        }
        val thinned = frames.filterIndexed { i, _ -> i % 2 == 0 }
        frames = thinned.mapIndexed { i, f -> Frame(f.bmp, minOf(f.ms * 2, 1000)) }
        if (frames.size < 2) return null
    }
    return null
}

fun saveAnimated(p: Pack, frames: List<Frame>, emoji: String): Boolean {
    if (frames.isEmpty()) return false
    val data = encodeAnimated(frames) ?: return false
    return Store.add(p, data, trayPng(frames[0].bmp), emoji)
}
