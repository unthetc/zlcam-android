package com.github.zlwatermarkcamera.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.github.zlwatermarkcamera.api.LocationLinePort
import com.github.zlwatermarkcamera.api.WeatherLinePort
import com.github.zlwatermarkcamera.bake.WatermarkAlbumSaver
import com.github.zlwatermarkcamera.bake.WatermarkComposer
import com.github.zlwatermarkcamera.bake.WatermarkImageIo
import com.github.zlwatermarkcamera.data.OpenMeteoWeatherPort
import com.github.zlwatermarkcamera.data.WatermarkPrefs
import com.github.zlwatermarkcamera.model.WatermarkMeta
import com.github.zlwatermarkcamera.model.WatermarkSkinId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Capture vs result phase. */
enum class ZlWmPhase { CAPTURE, RESULT }

/** One-shot UI messages. */
sealed class ZlWmEvent {
    data object BakeFailed : ZlWmEvent()
    data object Saved : ZlWmEvent()
    data object SaveFailed : ZlWmEvent()
}

/** UI snapshot. */
data class ZlWmUiState(
    val phase: ZlWmPhase = ZlWmPhase.CAPTURE,
    val cameraGranted: Boolean = false,
    val useFrontCamera: Boolean = false,
    val locationEnabled: Boolean = true,
    val logoEnabled: Boolean = false,
    val skinId: WatermarkSkinId = WatermarkSkinId.CLASSIC,
    val showSkinPicker: Boolean = false,
    val customLine: String = "",
    val timeLine: String = "",
    val locationLine: String? = null,
    val weatherLine: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val locating: Boolean = false,
    val baking: Boolean = false,
    val resultPath: String? = null,
    val showCustomEditor: Boolean = false,
    val anchorX: Float = 0.5f,
    val anchorY: Float = 0.5f,
)

/** Watermark camera view model. */
class ZlWatermarkCameraController(
    app: Application,
    private val ownerKey: String,
    private val locationPort: LocationLinePort?,
    private val weatherPort: WeatherLinePort,
) : AndroidViewModel(app) {

    private val prefs = WatermarkPrefs(app)

    private val _uiState = MutableStateFlow(
        ZlWmUiState(
            locationEnabled = prefs.locationEnabled(ownerKey),
            logoEnabled = prefs.logoEnabled(ownerKey),
            skinId = prefs.skinId(ownerKey),
            customLine = prefs.customLine(ownerKey).take(CUSTOM_MAX),
            timeLine = formatNow(),
            anchorX = prefs.anchorX(ownerKey),
            anchorY = prefs.anchorY(ownerKey),
        ),
    )
    val uiState: StateFlow<ZlWmUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<ZlWmEvent>(extraBufferCapacity = 4)
    val events: SharedFlow<ZlWmEvent> = _events.asSharedFlow()

    private var clockJob: Job? = null
    private var locationJob: Job? = null

    init {
        startClock()
        if (_uiState.value.locationEnabled) refreshLocation()
    }

    /** Apply camera permission result. */
    fun onCameraPermission(granted: Boolean) {
        _uiState.update { it.copy(cameraGranted = granted) }
    }

    /** Toggle front/back camera. */
    fun toggleCameraFacing() {
        _uiState.update { it.copy(useFrontCamera = !it.useFrontCamera) }
    }

    /** Toggle location row. */
    fun setLocationEnabled(enabled: Boolean) {
        prefs.setLocationEnabled(ownerKey, enabled)
        if (enabled) {
            _uiState.update { it.copy(locationEnabled = true) }
            refreshLocation()
        } else {
            locationJob?.cancel()
            _uiState.update {
                it.copy(
                    locationEnabled = false,
                    locating = false,
                    locationLine = null,
                    weatherLine = null,
                    latitude = null,
                    longitude = null,
                )
            }
        }
    }

    /** Toggle official logo glyph. */
    fun setLogoEnabled(enabled: Boolean) {
        prefs.setLogoEnabled(ownerKey, enabled)
        _uiState.update { it.copy(logoEnabled = enabled) }
    }

    /** Persist skin. */
    fun setSkin(skin: WatermarkSkinId) {
        prefs.setSkinId(ownerKey, skin)
        prefs.setAnchor(ownerKey, CENTER_ANCHOR, CENTER_ANCHOR)
        _uiState.update {
            it.copy(skinId = skin, anchorX = CENTER_ANCHOR, anchorY = CENTER_ANCHOR)
        }
    }

    /** Show/hide skin chooser strip. */
    fun setSkinPickerVisible(visible: Boolean) {
        _uiState.update { it.copy(showSkinPicker = visible) }
    }

    /** Persist drag anchor on finger up. */
    fun commitAnchor(x: Float, y: Float) {
        val ax = x.coerceIn(0f, 1f)
        val ay = y.coerceIn(0f, 1f)
        prefs.setAnchor(ownerKey, ax, ay)
        _uiState.update { it.copy(anchorX = ax, anchorY = ay) }
    }

    /** Open/close caption editor. */
    fun setCustomEditorVisible(visible: Boolean) {
        _uiState.update { it.copy(showCustomEditor = visible) }
    }

    /** Update caption (max [CUSTOM_MAX]). */
    fun updateCustomLine(raw: String) {
        val clipped = raw.take(CUSTOM_MAX)
        prefs.setCustomLine(ownerKey, clipped)
        _uiState.update { it.copy(customLine = clipped) }
    }

    /** Preview watermark fields. */
    fun previewMeta(): WatermarkMeta = snapshotMeta(useLiveClock = true)

    /** Decode → bake → result phase. */
    fun onCaptureSaved(rawJpegPath: String) {
        if (_uiState.value.baking) return
        viewModelScope.launch {
            _uiState.update { it.copy(baking = true) }
            val path = withContext(Dispatchers.Default) {
                val upright = WatermarkImageIo.decodeUpright(rawJpegPath) ?: return@withContext null
                val baked = try {
                    WatermarkComposer.bake(upright, snapshotMeta(useLiveClock = false))
                } finally {
                    upright.recycle()
                }
                try {
                    WatermarkImageIo.writeJpeg(getApplication(), baked)
                } finally {
                    baked.recycle()
                }
            }
            runCatching { File(rawJpegPath).delete() }
            if (path == null) {
                _uiState.update { it.copy(baking = false) }
                _events.emit(ZlWmEvent.BakeFailed)
                return@launch
            }
            _uiState.update {
                it.copy(baking = false, phase = ZlWmPhase.RESULT, resultPath = path)
            }
        }
    }

    /** Retake photo. */
    fun retake() {
        val old = _uiState.value.resultPath
        _uiState.update { it.copy(phase = ZlWmPhase.CAPTURE, resultPath = null) }
        if (old != null) runCatching { File(old).delete() }
        if (_uiState.value.locationEnabled) refreshLocation()
    }

    /** Save to album. */
    fun saveToAlbum() {
        val path = _uiState.value.resultPath ?: return
        viewModelScope.launch {
            val bmp = withContext(Dispatchers.IO) {
                android.graphics.BitmapFactory.decodeFile(path)
            } ?: run {
                _events.emit(ZlWmEvent.SaveFailed)
                return@launch
            }
            val ok = try {
                WatermarkAlbumSaver.saveJpeg(getApplication(), bmp)
            } finally {
                bmp.recycle()
            }
            _events.emit(if (ok) ZlWmEvent.Saved else ZlWmEvent.SaveFailed)
        }
    }

    /** Temp capture file for CameraX. */
    fun createCaptureFile(): File {
        val dir = File(getApplication<Application>().cacheDir, "zl_watermark_camera").apply { mkdirs() }
        return File(dir, "cap_${System.currentTimeMillis()}.jpg")
    }

    private fun snapshotMeta(useLiveClock: Boolean): WatermarkMeta {
        val s = _uiState.value
        return WatermarkMeta(
            timeLine = if (useLiveClock) s.timeLine else formatNow(),
            locationLine = if (s.locationEnabled) s.locationLine else null,
            weatherLine = if (s.locationEnabled) s.weatherLine else null,
            customLine = s.customLine.trim().ifEmpty { null },
            skinId = s.skinId,
            logoEnabled = s.logoEnabled,
            anchorX = s.anchorX,
            anchorY = s.anchorY,
            latitude = if (s.locationEnabled) s.latitude else null,
            longitude = if (s.locationEnabled) s.longitude else null,
        )
    }

    private fun startClock() {
        clockJob?.cancel()
        clockJob = viewModelScope.launch {
            while (isActive) {
                _uiState.update { it.copy(timeLine = formatNow()) }
                delay(1_000L)
            }
        }
    }

    /** 刷新地点与天气。 */
    private fun refreshLocation() {
        val port = locationPort ?: run {
            _uiState.update {
                it.copy(
                    locating = false,
                    locationLine = null,
                    weatherLine = null,
                    latitude = null,
                    longitude = null,
                )
            }
            return
        }
        locationJob?.cancel()
        locationJob = viewModelScope.launch {
            _uiState.update { it.copy(locating = true) }
            val snap = port.resolve()
            _uiState.update {
                it.copy(
                    locating = false,
                    locationLine = if (it.locationEnabled) snap?.line else null,
                    weatherLine = if (it.locationEnabled && snap != null) it.weatherLine else null,
                    latitude = if (it.locationEnabled) snap?.latitude else null,
                    longitude = if (it.locationEnabled) snap?.longitude else null,
                )
            }
            if (snap == null || !_uiState.value.locationEnabled) return@launch
            val weather = weatherPort.resolveLine(snap.latitude, snap.longitude)
            _uiState.update {
                if (!it.locationEnabled) it
                else it.copy(weatherLine = weather)
            }
        }
    }

    private fun formatNow(): String =
        SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date())

    override fun onCleared() {
        clockJob?.cancel()
        locationJob?.cancel()
        super.onCleared()
    }

    companion object {
        const val CUSTOM_MAX = 20
        private const val CENTER_ANCHOR = 0.5f

        /** Create view model. */
        fun factory(
            app: Application,
            ownerKey: String,
            locationPort: LocationLinePort?,
            weatherPort: WeatherLinePort? = null,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return ZlWatermarkCameraController(
                    app,
                    ownerKey,
                    locationPort,
                    weatherPort ?: OpenMeteoWeatherPort(),
                ) as T
            }
        }
    }
}
