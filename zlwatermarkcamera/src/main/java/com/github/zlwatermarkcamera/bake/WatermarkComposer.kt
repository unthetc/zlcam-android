package com.github.zlwatermarkcamera.bake

import android.graphics.Bitmap
import android.graphics.Canvas
import com.github.zlwatermarkcamera.bake.skin.skinRenderer
import com.github.zlwatermarkcamera.model.WatermarkMeta

/** Bake watermark onto a copy. */
object WatermarkComposer {

    /** Return baked bitmap. */
    fun bake(source: Bitmap, meta: WatermarkMeta): Bitmap {
        if (meta.textLines().isEmpty() && !meta.logoEnabled) {
            return source.copy(source.config ?: Bitmap.Config.ARGB_8888, false)
        }
        val out = source.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(out)
        skinRenderer(meta.skinId).draw(canvas, meta, out.width.toFloat(), out.height.toFloat())
        return out
    }
}
