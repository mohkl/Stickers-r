package com.rfm.stickermaker

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Translate helper: pick Arabic or English text. */
fun T(ar: String, en: String): String = if (Prefs.ar) ar else en

object Prefs {
    private lateinit var sp: SharedPreferences
    var ar by mutableStateOf(true)
    var theme by mutableStateOf(0) // 0 colors, 1 black-and-white light, 2 black-and-white dark
    var highQuality by mutableStateOf(true)
    fun init(c: Context) {
        sp = c.getSharedPreferences("prefs", Context.MODE_PRIVATE)
        ar = sp.getBoolean("ar", true)
        theme = sp.getInt("theme", 0)
        highQuality = sp.getBoolean("hq", true)
    }
    fun save() { sp.edit().putBoolean("ar", ar).putInt("theme", theme).putBoolean("hq", highQuality).apply() }
}

data class Sticker(val file: String, val emoji: String)

class Pack(
    val id: String,
    var name: String,
    var publisher: String,
    val animated: Boolean,
    var version: Int,
    val stickers: MutableList<Sticker>
) {
    val valid get() = stickers.size >= 3
}

object Store {
    lateinit var root: File
    const val MAX = 30
    fun init(c: Context) { root = File(c.filesDir, "packs").apply { mkdirs() } }
    fun dir(id: String) = File(root, id)
    fun file(id: String, name: String) = File(dir(id), name)

    fun list(): List<Pack> =
        (root.listFiles() ?: emptyArray()).mapNotNull { load(it.name) }.sortedBy { it.id }

    fun load(id: String): Pack? = try {
        val f = File(dir(id), "meta.json")
        if (!f.exists()) null else {
            val j = JSONObject(f.readText())
            val arr = j.getJSONArray("stickers")
            val l = mutableListOf<Sticker>()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i); l.add(Sticker(o.getString("file"), o.getString("emoji")))
            }
            Pack(id, j.getString("name"), j.getString("publisher"), j.getBoolean("animated"), j.getInt("version"), l)
        }
    } catch (e: Exception) { null }

    fun save(p: Pack) {
        p.version++
        val arr = JSONArray()
        p.stickers.forEach { arr.put(JSONObject().put("file", it.file).put("emoji", it.emoji)) }
        val j = JSONObject().put("name", p.name).put("publisher", p.publisher).put("animated", p.animated)
            .put("version", p.version).put("stickers", arr)
        dir(p.id).mkdirs()
        File(dir(p.id), "meta.json").writeText(j.toString())
    }

    fun create(name: String, animated: Boolean): Pack {
        val p = Pack("p" + System.currentTimeMillis(), name.ifBlank { "Stickers" }.take(60), "rFM", animated, 0, mutableListOf())
        save(p); return p
    }

    fun add(p: Pack, webp: ByteArray, trayPng: ByteArray?, emoji: String): Boolean {
        if (p.stickers.size >= MAX) return false
        val name = "s" + System.nanoTime() + ".webp"
        file(p.id, name).writeBytes(webp)
        if (!file(p.id, "tray.png").exists() && trayPng != null) file(p.id, "tray.png").writeBytes(trayPng)
        p.stickers.add(Sticker(name, emoji.ifBlank { "😀" }))
        save(p); return true
    }

    fun remove(p: Pack, s: Sticker) {
        file(p.id, s.file).delete(); p.stickers.remove(s); save(p)
    }

    fun delete(p: Pack) { dir(p.id).deleteRecursively() }

    fun copyTo(from: Pack, s: Sticker, to: Pack): Boolean {
        if (from.animated != to.animated || to.stickers.size >= MAX) return false
        val tray = file(to.id, "tray.png")
        return add(to, file(from.id, s.file).readBytes(), if (tray.exists()) null else file(from.id, "tray.png").takeIf { it.exists() }?.readBytes(), s.emoji)
    }
}
