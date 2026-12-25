package com.github.zlwatermarkcamera.model

/** Built-in code-drawn skins. */
enum class WatermarkSkinId(val id: String) {
    /** Dark floating card — default. */
    CLASSIC("style_a"),
    /** Cinema subtitle skin. */
    FILM_SUBTITLE("style_film"),
    /** Seal skin. */
    STAMP("style_stamp"),
    /** Two-column badge: clock | details. */
    DUAL_BADGE("style_badge"),
    ;

    companion object {
        /** Parse stored id. */
        fun fromId(raw: String?): WatermarkSkinId =
            entries.firstOrNull { it.id == raw } ?: CLASSIC
    }
}
