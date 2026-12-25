package com.github.zlwatermarkcamera.data

import android.content.Context
import com.github.zlwatermarkcamera.model.WatermarkSkinId

/** Persist watermark prefs. */
class WatermarkPrefs(context: Context) {
    private val sp = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun customLine(ownerKey: String): String =
        sp.getString(key("custom", ownerKey), "").orEmpty()

    fun setCustomLine(ownerKey: String, value: String) {
        sp.edit().putString(key("custom", ownerKey), value).apply()
    }

    fun locationEnabled(ownerKey: String): Boolean =
        sp.getBoolean(key("loc", ownerKey), true)

    fun setLocationEnabled(ownerKey: String, enabled: Boolean) {
        sp.edit().putBoolean(key("loc", ownerKey), enabled).apply()
    }

    fun logoEnabled(ownerKey: String): Boolean =
        sp.getBoolean(key("logo", ownerKey), false)

    fun setLogoEnabled(ownerKey: String, enabled: Boolean) {
        sp.edit().putBoolean(key("logo", ownerKey), enabled).apply()
    }

    fun skinId(ownerKey: String): WatermarkSkinId =
        WatermarkSkinId.fromId(sp.getString(key("skin", ownerKey), WatermarkSkinId.CLASSIC.id))

    fun setSkinId(ownerKey: String, skin: WatermarkSkinId) {
        sp.edit().putString(key("skin", ownerKey), skin.id).apply()
    }

    fun anchorX(ownerKey: String): Float {
        ensureCenterMigration(ownerKey)
        return sp.getFloat(key("ax", ownerKey), DEFAULT_ANCHOR).coerceIn(0f, 1f)
    }

    fun anchorY(ownerKey: String): Float {
        ensureCenterMigration(ownerKey)
        return sp.getFloat(key("ay", ownerKey), DEFAULT_ANCHOR).coerceIn(0f, 1f)
    }

    fun setAnchor(ownerKey: String, x: Float, y: Float) {
        sp.edit()
            .putFloat(key("ax", ownerKey), x.coerceIn(0f, 1f))
            .putFloat(key("ay", ownerKey), y.coerceIn(0f, 1f))
            .putBoolean(key(ANCHOR_CENTER_FLAG, ownerKey), true)
            .apply()
    }

    /** Migrate old corner default. */
    private fun ensureCenterMigration(ownerKey: String) {
        val flag = key(ANCHOR_CENTER_FLAG, ownerKey)
        if (sp.contains(flag)) return
        sp.edit()
            .putFloat(key("ax", ownerKey), DEFAULT_ANCHOR)
            .putFloat(key("ay", ownerKey), DEFAULT_ANCHOR)
            .putBoolean(flag, true)
            .apply()
    }

    private fun key(prefix: String, ownerKey: String) = "${prefix}_$ownerKey"

    private companion object {
        const val PREFS = "zl_watermark_camera_prefs"
        /** Center the card. */
        const val DEFAULT_ANCHOR = 0.5f
        const val ANCHOR_CENTER_FLAG = "anchor_center_v1"
    }
}
