package com.spengesturefix

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import org.json.JSONArray

/**
 * One embedded Air Command theme.
 *
 * Themes are extracted from the original third-party Air Command theme APKs
 * by `scripts/build_wheel_themes.py` and shipped as compressed WebP artwork
 * in `assets/wheel_themes` (see `index.json`).  Each theme carries two files
 * at most:
 *
 *  - [bgFile]: the fan artwork (`airbutton_global_bg` in the source APK);
 *  - [centerFile]: the center close button (`airbutton_global_center`),
 *    null when the theme has no separate center piece.
 *
 * [mode] tells the wheel how to draw the theme:
 *  - `plain`   clean fan plus a center-button image; action icons go directly
 *              on the fan (tinted dark on bright fans, white on dark fans);
 *  - `outline` transparent fan with no center artwork (the close glyph sits
 *              in the hollow center and icons go directly on the fan);
 *  - `baked`   artwork with icons and center already painted in; the wheel
 *              draws its own labeled disc buttons over the baked icons so
 *              every configured action stays visible and correct.
 */
data class WheelTheme(
    val id: String,
    val name: String,
    val category: String,
    val mode: String,
    val bgFile: String,
    val centerFile: String?,
    val light: Boolean
) {
    val isPlain: Boolean get() = mode == MODE_PLAIN
    val isOutline: Boolean get() = mode == MODE_OUTLINE
    val isBaked: Boolean get() = mode == MODE_BAKED

    companion object {
        const val MODE_PLAIN = "plain"
        const val MODE_OUTLINE = "outline"
        const val MODE_BAKED = "baked"
    }
}

/**
 * In-memory access to the embedded theme pack: parses the asset index once,
 * decodes artwork for the wheel overlay and caches downscaled previews for
 * the theme picker in a memory-bounded LRU cache.
 */
object WheelThemeCatalog {
    private const val DIR = "wheel_themes"
    private const val INDEX = "$DIR/index.json"
    private const val PREFS = "spen_wheel"
    private const val KEY_THEME = "theme_id"

    @Volatile
    private var themesCache: List<WheelTheme>? = null

    /** Thumbnails are tiny; 16 MB of cache keeps the picker scrolling smoothly. */
    private val thumbnails = object : LruCache<String, Bitmap>(16 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }

    @Synchronized
    fun all(context: Context): List<WheelTheme> {
        themesCache?.let { return it }
        val ctx = context.applicationContext
        val loaded = try {
            val text = ctx.assets.open(INDEX).bufferedReader().use { it.readText() }
            val array = JSONArray(text)
            (0 until array.length()).mapNotNull { index ->
                runCatching {
                    val obj = array.getJSONObject(index)
                    WheelTheme(
                        id = obj.getString("id"),
                        name = obj.getString("name"),
                        category = obj.optString("cat", ""),
                        mode = obj.optString("mode", WheelTheme.MODE_PLAIN),
                        bgFile = obj.getString("bg"),
                        centerFile = if (obj.isNull("center")) null
                        else obj.optString("center").takeIf { it.isNotBlank() },
                        light = obj.optBoolean("light", false)
                    )
                }.getOrNull()
            }
        } catch (_: Exception) {
            emptyList()
        }
        themesCache = loaded
        return loaded
    }

    fun byId(context: Context, id: String?): WheelTheme? {
        if (id.isNullOrBlank()) return null
        return all(context).firstOrNull { it.id == id }
    }

    fun selectedId(context: Context): String? = try {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_THEME, null)
    } catch (_: Exception) {
        null
    }

    /** Null clears the selection: the classic wheel then uses its original frames. */
    fun setSelectedId(context: Context, id: String?) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().apply {
            if (id.isNullOrBlank()) remove(KEY_THEME) else putString(KEY_THEME, id)
        }.apply()
    }

    /** Selected theme for the classic wheel, or null for the original classic frames. */
    fun selectedTheme(context: Context): WheelTheme? = byId(context, selectedId(context))

    /** Full artwork bitmap for the wheel overlay (the caller owns it). */
    fun loadArtwork(context: Context, file: String): Bitmap? = try {
        context.applicationContext.assets.open("$DIR/$file").use { stream ->
            BitmapFactory.decodeStream(stream)
        }
    } catch (_: Exception) {
        null
    }

    /**
     * Downscaled artwork for the picker, cached by file and requested size.
     * Decoding samples by powers of two so a 420 px background becomes a
     * ~210 px thumbnail when 144 px are enough.
     */
    fun thumbnail(context: Context, file: String, maxPx: Int): Bitmap? {
        val key = "$file@$maxPx"
        thumbnails.get(key)?.let { return it }
        val ctx = context.applicationContext
        val bitmap = try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            ctx.assets.open("$DIR/$file").use { BitmapFactory.decodeStream(it, null, bounds) }
            var sample = 1
            val width = bounds.outWidth.coerceAtLeast(1)
            val height = bounds.outHeight.coerceAtLeast(1)
            while (width / (sample * 2) >= maxPx && height / (sample * 2) >= maxPx) {
                sample *= 2
            }
            val options = BitmapFactory.Options().apply { inSampleSize = sample }
            ctx.assets.open("$DIR/$file").use { BitmapFactory.decodeStream(it, null, options) }
        } catch (_: Exception) {
            null
        }
        if (bitmap != null) thumbnails.put(key, bitmap)
        return bitmap
    }
}
