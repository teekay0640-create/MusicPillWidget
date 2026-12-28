package com.example.glassmusic

import android.graphics.*
import android.graphics.drawable.GradientDrawable

object Colors {
    const val DEFAULT = 0xFF44444E.toInt()

    fun alpha(c: Int, a: Int) = (c and 0x00FFFFFF) or (a shl 24)

    // Average of the cover, favoring colorful pixels, kept dark enough for white text
    fun from(cover: Bitmap?): Int {
        if (cover == null) return DEFAULT
        val small = Bitmap.createScaledBitmap(cover, 16, 16, true)
            .copy(Bitmap.Config.ARGB_8888, false)
        var r = 0f; var g = 0f; var b = 0f; var total = 0f
        val hsv = FloatArray(3)
        for (x in 0 until 16) for (y in 0 until 16) {
            val p = small.getPixel(x, y)
            Color.colorToHSV(p, hsv)
            val w = 0.05f + hsv[1] * hsv[2]
            r += Color.red(p) * w; g += Color.green(p) * w; b += Color.blue(p) * w
            total += w
        }
        Color.colorToHSV(Color.rgb((r / total).toInt(), (g / total).toInt(), (b / total).toInt()), hsv)
        hsv[1] = minOf(hsv[1] * 1.3f, 0.85f)
        hsv[2] = hsv[2].coerceIn(0.3f, 0.55f)
        return Color.HSVToColor(hsv)
    }

    fun glass(c: Int, radius: Float) = GradientDrawable(
        GradientDrawable.Orientation.TL_BR,
        intArrayOf(alpha(mix(c), 210), alpha(c, 190), alpha(c, 225))
    ).apply {
        cornerRadius = radius
        setStroke(2, 0x66FFFFFF)
    }

    private fun mix(c: Int) = Color.rgb(
        (Color.red(c) + 255) / 2, (Color.green(c) + 255) / 2, (Color.blue(c) + 255) / 2)

    fun wallpaper(context: android.content.Context): Int =
        (if (android.os.Build.VERSION.SDK_INT >= 27)
            android.app.WallpaperManager.getInstance(context)
                .getWallpaperColors(android.app.WallpaperManager.FLAG_SYSTEM)
                ?.primaryColor?.toArgb() else null) ?: DEFAULT

    private fun shade(c: Int) = Color.rgb((Color.red(c) * 0.75f).toInt(),
        (Color.green(c) * 0.75f).toInt(), (Color.blue(c) * 0.75f).toInt())

    fun ink(c: Int) = if (Color.luminance(shade(c)) > 0.3f) 0xFF15151A.toInt() else Color.WHITE

    // Glossy but strongly tinted
    fun tile(c: Int, radius: Float) = GradientDrawable(
        GradientDrawable.Orientation.TL_BR,
        intArrayOf(alpha(mix(shade(c)), 240), alpha(shade(c), 225), alpha(shade(c), 240))
    ).apply {
        cornerRadius = radius
        setStroke(2, 0x99FFFFFF.toInt())
    }

    fun glassBitmap(c: Int, w: Int, h: Int): Bitmap {
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        glass(c, 48f).apply { setBounds(0, 0, w, h) }.draw(Canvas(out))
        return out
    }
}
