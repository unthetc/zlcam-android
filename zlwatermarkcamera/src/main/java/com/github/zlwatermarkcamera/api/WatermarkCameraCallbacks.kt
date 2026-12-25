package com.github.zlwatermarkcamera.api

/** Result button actions. */
data class WatermarkCameraCallbacks(
    /** Absolute path of the baked JPEG. */
    val onSendChat: (bakedJpegPath: String) -> Unit,
    /** Absolute path of the baked JPEG. */
    val onPublish: (bakedJpegPath: String) -> Unit = {},
    /** Album save succeeded. */
    val onSavedToAlbum: () -> Unit = {},
    /** Invoked when album save fails. */
    val onSaveAlbumFailed: () -> Unit = {},
    /** Invoked when bake fails. */
    val onBakeFailed: () -> Unit = {},
)
