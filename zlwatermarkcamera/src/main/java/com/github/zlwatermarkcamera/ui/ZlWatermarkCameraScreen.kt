package com.github.zlwatermarkcamera.ui

import android.Manifest
import android.app.Activity
import android.app.Application
import android.content.Intent
import android.content.pm.ActivityInfo
import android.net.Uri
import android.provider.Settings
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LocationOff
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.github.zlwatermarkcamera.R
import com.github.zlwatermarkcamera.api.LocationLinePort
import com.github.zlwatermarkcamera.api.WatermarkCameraCallbacks
import com.github.zlwatermarkcamera.api.WeatherLinePort
import com.github.zlwatermarkcamera.model.WatermarkMeta
import com.github.zlwatermarkcamera.model.WatermarkSkinId
import java.io.File
import java.util.concurrent.Executors
import kotlin.coroutines.resume
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.suspendCancellableCoroutine

/** Full-screen watermark camera. */
@Composable
fun ZlWatermarkCameraScreen(
    ownerKey: String,
    locationPort: LocationLinePort?,
    callbacks: WatermarkCameraCallbacks,
    onBack: () -> Unit,
    showPublishAction: Boolean = true,
    requestLocationPermission: (() -> Unit)? = null,
    /** Location grant tick. */
    locationGrantTick: Int = 0,
    /** Optional. */
    weatherPort: WeatherLinePort? = null,
) {
    val context = LocalContext.current
    val app = context.applicationContext as Application
    val activity = context as? Activity
    val controller: ZlWatermarkCameraController = viewModel(
        factory = ZlWatermarkCameraController.factory(app, ownerKey, locationPort, weatherPort),
    )
    val uiState by controller.uiState.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(Unit) {
        val prev = activity?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        onDispose { activity?.requestedOrientation = prev }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted -> controller.onCameraPermission(granted) }

    LaunchedEffect(Unit) {
        cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
    }

    LaunchedEffect(locationGrantTick) {
        if (locationGrantTick > 0) controller.setLocationEnabled(true)
    }

    LaunchedEffect(Unit) {
        controller.events.collect { event ->
            val msg = when (event) {
                ZlWmEvent.BakeFailed -> {
                    callbacks.onBakeFailed()
                    context.getString(R.string.zl_wm_bake_failed)
                }
                ZlWmEvent.Saved -> {
                    callbacks.onSavedToAlbum()
                    context.getString(R.string.zl_wm_saved)
                }
                ZlWmEvent.SaveFailed -> {
                    callbacks.onSaveAlbumFailed()
                    context.getString(R.string.zl_wm_save_failed)
                }
            }
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        when (uiState.phase) {
            ZlWmPhase.CAPTURE -> {
                if (!uiState.cameraGranted) {
                    DeniedPane(
                        onOpenSettings = {
                            context.startActivity(
                                Intent(
                                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                    Uri.fromParts("package", context.packageName, null),
                                ),
                            )
                        },
                        onBack = onBack,
                    )
                } else {
                    CapturePane(
                        uiState = uiState,
                        lifecycleOwner = lifecycleOwner,
                        createCaptureFile = controller::createCaptureFile,
                        onCaptureSaved = controller::onCaptureSaved,
                        onBack = onBack,
                        onToggleFacing = controller::toggleCameraFacing,
                        onToggleLocation = {
                            val unavailable = uiState.locationEnabled &&
                                !uiState.locating &&
                                uiState.locationLine.isNullOrBlank()
                            if (uiState.locationEnabled && !unavailable) {
                                controller.setLocationEnabled(false)
                            } else {
                                requestLocationPermission?.invoke()
                                    ?: controller.setLocationEnabled(true)
                            }
                        },
                        onToggleLogo = { controller.setLogoEnabled(!uiState.logoEnabled) },
                        onToggleSkinPicker = {
                            controller.setSkinPickerVisible(!uiState.showSkinPicker)
                        },
                        onSelectSkin = controller::setSkin,
                        onEditCustom = { controller.setCustomEditorVisible(true) },
                        onAnchorCommit = controller::commitAnchor,
                        previewMeta = controller.previewMeta(),
                        locationPlaceholder = locationPlaceholder(uiState),
                    )
                }
            }
            ZlWmPhase.RESULT -> {
                ResultPane(
                    resultPath = uiState.resultPath,
                    baking = uiState.baking,
                    showPublish = showPublishAction,
                    onRetake = controller::retake,
                    onSendChat = {
                        uiState.resultPath?.let(callbacks.onSendChat)
                    },
                    onPublish = {
                        uiState.resultPath?.let(callbacks.onPublish)
                    },
                    onSaveAlbum = controller::saveToAlbum,
                    onBack = onBack,
                )
            }
        }

        if (uiState.baking) {
            Box(
                Modifier.fillMaxSize().background(Color(0x66000000)),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(color = Color.White)
            }
        }

        if (uiState.showCustomEditor) {
            CustomLineSheet(
                value = uiState.customLine,
                onValueChange = controller::updateCustomLine,
                onDismiss = { controller.setCustomEditorVisible(false) },
            )
        }
    }
}

/** 地点已开但行空时的预览占位。 */
@Composable
private fun locationPlaceholder(uiState: ZlWmUiState): String? {
    if (!uiState.locationEnabled || !uiState.locationLine.isNullOrBlank()) return null
    return stringResource(
        if (uiState.locating) R.string.zl_wm_locating else R.string.zl_wm_location_unavailable,
    )
}

@Composable
private fun DeniedPane(onOpenSettings: () -> Unit, onBack: () -> Unit) {
    Column(
        Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(stringResource(R.string.zl_wm_need_camera), color = Color.White)
        Spacer(Modifier.height(16.dp))
        TextButton(onClick = onOpenSettings) {
            Text(stringResource(R.string.zl_wm_go_settings), color = Color.White)
        }
        TextButton(onClick = onBack) {
            Text(stringResource(R.string.zl_wm_cancel), color = Color.White)
        }
    }
}

@Composable
private fun CapturePane(
    uiState: ZlWmUiState,
    lifecycleOwner: androidx.lifecycle.LifecycleOwner,
    createCaptureFile: () -> File,
    onCaptureSaved: (String) -> Unit,
    onBack: () -> Unit,
    onToggleFacing: () -> Unit,
    onToggleLocation: () -> Unit,
    onToggleLogo: () -> Unit,
    onToggleSkinPicker: () -> Unit,
    onSelectSkin: (WatermarkSkinId) -> Unit,
    onEditCustom: () -> Unit,
    onAnchorCommit: (Float, Float) -> Unit,
    previewMeta: WatermarkMeta,
    /** 地点预览占位。 */
    locationPlaceholder: String?,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val imageCapture = remember { ImageCapture.Builder().build() }
    val cameraExecutor = remember { Executors.newSingleThreadExecutor() }
    var bindError by remember { mutableStateOf<String?>(null) }
    var previewViewRef by remember { mutableStateOf<PreviewView?>(null) }
    // 底栏避让高度。
    var bottomChromePx by remember { mutableIntStateOf(0) }
    val overlayBottomPad = with(density) {
        if (bottomChromePx > 0) bottomChromePx.toDp() else 200.dp
    }

    DisposableEffect(Unit) {
        onDispose { cameraExecutor.shutdown() }
    }

    LaunchedEffect(previewViewRef, uiState.useFrontCamera, lifecycleOwner) {
        val previewView = previewViewRef ?: return@LaunchedEffect
        val providerFuture = ProcessCameraProvider.getInstance(context)
        suspendCancellableCoroutine { cont ->
            providerFuture.addListener(
                {
                    runCatching {
                        val provider = providerFuture.get()
                        provider.unbindAll()
                        val preview = Preview.Builder().build().also {
                            it.setSurfaceProvider(previewView.surfaceProvider)
                        }
                        val selector = if (uiState.useFrontCamera) {
                            CameraSelector.DEFAULT_FRONT_CAMERA
                        } else {
                            CameraSelector.DEFAULT_BACK_CAMERA
                        }
                        provider.bindToLifecycle(
                            lifecycleOwner, selector, preview, imageCapture,
                        )
                        bindError = null
                        cont.resume(Unit)
                    }.onFailure { e ->
                        bindError = e.message
                        cont.resume(Unit)
                    }
                },
                ContextCompat.getMainExecutor(context),
            )
        }
    }

    Box(Modifier.fillMaxSize()) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                PreviewView(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                    )
                    scaleType = PreviewView.ScaleType.FILL_CENTER
                    implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                    previewViewRef = this
                }
            },
            update = {},
        )

        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, null, tint = Color.White)
            }
            Spacer(Modifier.weight(1f))
            Text(stringResource(R.string.zl_wm_title), color = Color.White)
            Spacer(Modifier.weight(1f))
            Spacer(Modifier.size(48.dp))
        }

        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .padding(bottom = overlayBottomPad)
                .statusBarsPadding()
                .padding(top = 48.dp, start = 12.dp, end = 12.dp, bottom = 8.dp)
                .zIndex(0f),
        ) {
            val areaW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
            val areaH = constraints.maxHeight.toFloat().coerceAtLeast(1f)
            var cardW by remember { mutableStateOf(0) }
            var cardH by remember { mutableStateOf(0) }
            var localAx by remember { mutableStateOf(previewMeta.anchorX) }
            var localAy by remember { mutableStateOf(previewMeta.anchorY) }
            LaunchedEffect(previewMeta.anchorX, previewMeta.anchorY) {
                localAx = previewMeta.anchorX
                localAy = previewMeta.anchorY
            }
            val maxX = (areaW - cardW).coerceAtLeast(0f)
            val maxY = (areaH - cardH).coerceAtLeast(0f)
            val cardMax = if (previewMeta.skinId == WatermarkSkinId.FILM_SUBTITLE) {
                maxWidth * 0.96f
            } else {
                maxWidth * 0.80f
            }
            WatermarkOverlayCard(
                meta = previewMeta,
                locationPlaceholder = locationPlaceholder,
                maxCardWidth = cardMax,
                modifier = Modifier
                    .onSizeChanged {
                        cardW = it.width
                        cardH = it.height
                    }
                    .offset {
                        IntOffset((localAx * maxX).roundToInt(), (localAy * maxY).roundToInt())
                    }
                    .pointerInput(areaW, areaH, cardW, cardH) {
                        detectDragGestures(
                            onDragEnd = { onAnchorCommit(localAx, localAy) },
                            onDragCancel = { onAnchorCommit(localAx, localAy) },
                        ) { change, dragAmount ->
                            change.consume()
                            val mx = (areaW - cardW).coerceAtLeast(0f)
                            val my = (areaH - cardH).coerceAtLeast(0f)
                            localAx = if (mx <= 0f) 0f else ((localAx * mx) + dragAmount.x).coerceIn(0f, mx) / mx
                            localAy = if (my <= 0f) 1f else ((localAy * my) + dragAmount.y).coerceIn(0f, my) / my
                        }
                    },
            )
        }

        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .zIndex(1f)
                .onSizeChanged { bottomChromePx = it.height }
                .navigationBarsPadding()
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0x00000000), Color(0xCC000000), Color(0xF2000000)),
                    ),
                )
                .padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 16.dp),
        ) {
            if (uiState.showSkinPicker) {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    WatermarkSkinId.entries.forEach { skin ->
                        val label = when (skin) {
                            WatermarkSkinId.CLASSIC -> stringResource(R.string.zl_wm_skin_a)
                            WatermarkSkinId.FILM_SUBTITLE -> stringResource(R.string.zl_wm_skin_film)
                            WatermarkSkinId.STAMP -> stringResource(R.string.zl_wm_skin_stamp)
                            WatermarkSkinId.DUAL_BADGE -> stringResource(R.string.zl_wm_skin_badge)
                        }
                        Text(
                            text = label,
                            color = if (uiState.skinId == skin) Color.White else Color.White.copy(0.6f),
                            fontSize = 11.sp,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (uiState.skinId == skin) Color(0xFF3D7EFF) else Color.White.copy(0.15f),
                                )
                                .clickable { onSelectSkin(skin) }
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                ToolBtn(
                    icon = { Icon(Icons.Default.Edit, null, tint = Color.White) },
                    label = stringResource(R.string.zl_wm_tool_text),
                    onClick = onEditCustom,
                )
                ToolBtn(
                    icon = {
                        Icon(
                            if (uiState.locationEnabled) Icons.Default.LocationOn else Icons.Default.LocationOff,
                            null,
                            tint = if (uiState.locationEnabled) Color.White else Color.White.copy(0.45f),
                        )
                    },
                    label = stringResource(R.string.zl_wm_tool_location),
                    onClick = onToggleLocation,
                    active = uiState.locationEnabled,
                )
                ToolBtn(
                    icon = { Icon(Icons.Default.Palette, null, tint = Color.White) },
                    label = stringResource(R.string.zl_wm_tool_skin),
                    onClick = onToggleSkinPicker,
                )
                ToolBtn(
                    icon = {
                        Icon(
                            if (uiState.logoEnabled) Icons.Default.Star else Icons.Outlined.StarOutline,
                            null,
                            tint = Color.White,
                        )
                    },
                    label = stringResource(R.string.zl_wm_tool_logo),
                    onClick = onToggleLogo,
                    active = uiState.logoEnabled,
                )
                ToolBtn(
                    icon = { Icon(Icons.Default.Cameraswitch, null, tint = Color.White) },
                    label = stringResource(R.string.zl_wm_tool_flip),
                    onClick = onToggleFacing,
                )
            }
            Spacer(Modifier.height(14.dp))
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Box(
                    Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                        .border(3.dp, Color.White, CircleShape)
                        .padding(5.dp)
                        .clip(CircleShape)
                        .background(Color.White)
                        .clickable(enabled = !uiState.baking) {
                            val file = createCaptureFile()
                            imageCapture.takePicture(
                                ImageCapture.OutputFileOptions.Builder(file).build(),
                                cameraExecutor,
                                object : ImageCapture.OnImageSavedCallback {
                                    override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                                        onCaptureSaved(file.absolutePath)
                                    }
                                    override fun onError(exception: ImageCaptureException) {
                                        ContextCompat.getMainExecutor(context).execute {
                                            Toast.makeText(
                                                context,
                                                context.getString(R.string.zl_wm_bake_failed),
                                                Toast.LENGTH_SHORT,
                                            ).show()
                                        }
                                    }
                                },
                            )
                        },
                )
            }
        }

        if (bindError != null) {
            Text(bindError.orEmpty(), color = Color.Red, modifier = Modifier.align(Alignment.Center))
        }
    }
}

@Composable
private fun ToolBtn(
    icon: @Composable () -> Unit,
    label: String,
    onClick: () -> Unit,
    active: Boolean = true,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .widthIn(min = 56.dp)
            .clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() },
                onClick = onClick,
            )
            .padding(vertical = 2.dp),
    ) {
        Box(
            Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(Color.White.copy(if (active) 0.18f else 0.08f)),
            contentAlignment = Alignment.Center,
        ) { icon() }
        Spacer(Modifier.height(4.dp))
        Text(
            label,
            color = Color.White.copy(if (active) 0.88f else 0.45f),
            style = MaterialTheme.typography.labelSmall,
            textAlign = TextAlign.Center,
        )
    }
}

/** Live watermark overlay. */
@Composable
private fun WatermarkOverlayCard(
    meta: WatermarkMeta,
    locationPlaceholder: String?,
    maxCardWidth: Dp,
    modifier: Modifier = Modifier,
) {
    val coordsPending = stringResource(R.string.zl_wm_coords_pending)
    val locationDisplay = meta.locationLine ?: locationPlaceholder
    val hasBody = meta.timeLine.isNotEmpty() ||
        locationDisplay != null ||
        meta.weatherLine != null ||
        meta.customLine != null ||
        meta.logoEnabled ||
        meta.skinId == WatermarkSkinId.STAMP
    if (!hasBody) return

    when (meta.skinId) {
        WatermarkSkinId.FILM_SUBTITLE -> FilmOverlay(
            meta = meta,
            locationDisplay = locationDisplay,
            modifier = modifier.fillMaxWidth().widthIn(max = maxCardWidth),
        )
        WatermarkSkinId.CLASSIC -> AdaptiveContentWidth(maxWidth = maxCardWidth, modifier = modifier) {
            ClassicOverlay(meta, locationDisplay, Modifier)
        }
        WatermarkSkinId.STAMP -> AdaptiveContentWidth(maxWidth = maxCardWidth, modifier = modifier) {
            StampOverlay(meta, locationDisplay, coordsPending, Modifier)
        }
        WatermarkSkinId.DUAL_BADGE -> AdaptiveContentWidth(maxWidth = maxCardWidth, modifier = modifier) {
            DualBadgeOverlay(meta, locationDisplay, Modifier)
        }
    }
}

/** Measure overlay width. */
@Composable
private fun AdaptiveContentWidth(
    maxWidth: Dp,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    SubcomposeLayout(modifier) { constraints ->
        val maxPx = min(maxWidth.roundToPx(), constraints.maxWidth).coerceAtLeast(0)
        val unbounded = constraints.copy(minWidth = 0, maxWidth = Constraints.Infinity)
        val natural = subcompose(AdaptiveSlot.Measure, content)
            .map { it.measure(unbounded) }
            .maxOfOrNull { it.width }
            ?.coerceIn(0, maxPx)
            ?: 0
        val placeables = subcompose(AdaptiveSlot.Place, content).map {
            it.measure(constraints.copy(minWidth = 0, maxWidth = natural.coerceAtLeast(0)))
        }
        val w = (placeables.maxOfOrNull { it.width } ?: 0).coerceIn(0, maxPx)
        val h = placeables.maxOfOrNull { it.height } ?: 0
        layout(w, h) {
            placeables.forEach { it.placeRelative(0, 0) }
        }
    }
}

private enum class AdaptiveSlot { Measure, Place }

@Composable
private fun OverlayLogo(enabled: Boolean) {
    if (!enabled) return
    Text("◉", color = Color.White.copy(0.9f), fontSize = 12.sp)
}

/** Classic floating card. */
@Composable
private fun ClassicOverlay(meta: WatermarkMeta, locationDisplay: String?, modifier: Modifier) {
    Column(
        modifier
            .background(Color.Black.copy(0.60f), RoundedCornerShape(8.dp))
            .padding(horizontal = 11.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        OverlayLogo(meta.logoEnabled)
        Text(meta.timeLine, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        locationDisplay?.let {
            Text(it, color = Color.White, fontSize = 11.sp, softWrap = true)
        }
        meta.weatherLine?.let {
            Text(it, color = Color.White.copy(0.92f), fontSize = 11.sp)
        }
        meta.customLine?.let {
            Text(it, color = Color.White, fontSize = 11.sp, softWrap = true)
        }
    }
}

/** Cinema subtitle preview. */
@Composable
private fun FilmOverlay(meta: WatermarkMeta, locationDisplay: String?, modifier: Modifier) {
    Column(
        modifier
            .background(Color.Black.copy(0.80f), RoundedCornerShape(6.dp))
            .border(width = 0.5.dp, color = Color.White.copy(0.28f), shape = RoundedCornerShape(6.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                meta.timeLine,
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            meta.weatherLine?.let {
                Text(it, color = Color.White.copy(0.78f), fontSize = 11.sp)
            }
            if (meta.logoEnabled) {
                Spacer(Modifier.width(8.dp))
                OverlayLogo(true)
            }
        }
        locationDisplay?.let {
            Text(it, color = Color.White.copy(0.95f), fontSize = 12.sp, softWrap = true)
        }
        meta.customLine?.let {
            Text(it, color = Color.White.copy(0.88f), fontSize = 12.sp, softWrap = true)
        }
    }
}

/** Red seal + precise coordinates. */
@Composable
private fun StampOverlay(
    meta: WatermarkMeta,
    locationDisplay: String?,
    coordsPending: String,
    modifier: Modifier,
) {
    val seal = Color(0xFFC62828)
    val coords = meta.coordLine() ?: coordsPending
    Column(
        modifier
            .background(Color.Black.copy(0.40f), RoundedCornerShape(10.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(88.dp)) {
            Box(
                Modifier
                    .size(84.dp)
                    .border(2.5.dp, seal, CircleShape),
            )
            Box(
                Modifier
                    .size(72.dp)
                    .border(1.5.dp, seal.copy(alpha = 0.85f), CircleShape),
            )
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                meta.datePart()?.let {
                    Text(it, color = seal, fontSize = 9.sp, fontWeight = FontWeight.Medium)
                }
                Text(
                    meta.clockPart(),
                    color = seal,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
        Text(
            coords,
            color = Color.White.copy(0.90f),
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
        )
        locationDisplay?.let {
            Text(
                it,
                color = Color.White.copy(0.92f),
                fontSize = 11.sp,
                softWrap = true,
                textAlign = TextAlign.Center,
            )
        }
        meta.weatherLine?.let {
            Text(it, color = Color.White.copy(0.80f), fontSize = 11.sp)
        }
        meta.customLine?.let {
            Text(it, color = Color.White, fontSize = 11.sp, softWrap = true, textAlign = TextAlign.Center)
        }
    }
}

/** Two-column badge: clock | details. */
@Composable
private fun DualBadgeOverlay(meta: WatermarkMeta, locationDisplay: String?, modifier: Modifier) {
    Row(
        modifier
            .background(Color.Black.copy(0.72f), RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            Modifier.padding(end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            meta.datePart()?.let {
                Text(it, color = Color.White.copy(0.72f), fontSize = 10.sp)
            }
            Text(
                meta.clockPart(),
                color = Color.White,
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold,
            )
            meta.weatherLine?.let {
                Text(it, color = Color.White.copy(0.75f), fontSize = 10.sp)
            }
        }
        Box(
            Modifier
                .width(1.dp)
                .height(52.dp)
                .background(Color.White.copy(0.22f)),
        )
        Column(
            Modifier.padding(start = 12.dp).widthIn(max = 160.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            if (meta.logoEnabled) OverlayLogo(true)
            locationDisplay?.let {
                Text(it, color = Color.White, fontSize = 11.sp, softWrap = true)
            }
            meta.customLine?.let {
                Text(it, color = Color.White.copy(0.90f), fontSize = 11.sp, softWrap = true)
            }
        }
    }
}

@Composable
private fun ResultPane(
    resultPath: String?,
    baking: Boolean,
    showPublish: Boolean,
    onRetake: () -> Unit,
    onSendChat: () -> Unit,
    onPublish: () -> Unit,
    onSaveAlbum: () -> Unit,
    onBack: () -> Unit,
) {
    val canAct = !baking && resultPath != null
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, null, tint = Color.White)
            }
            Spacer(Modifier.weight(1f))
            TextButton(onClick = onRetake) {
                Text(stringResource(R.string.zl_wm_retake), color = Color.White)
            }
        }
        Box(
            Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (resultPath != null) {
                AsyncImage(
                    model = File(resultPath),
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(10.dp)),
                    contentScale = ContentScale.Fit,
                )
            }
        }
        Column(
            Modifier.fillMaxWidth().padding(start = 20.dp, top = 8.dp, end = 20.dp, bottom = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ResultPrimary(
                    stringResource(R.string.zl_wm_send_chat),
                    canAct,
                    onSendChat,
                    Modifier.weight(1f),
                )
                if (showPublish) {
                    ResultSecondary(
                        stringResource(R.string.zl_wm_publish),
                        canAct,
                        onPublish,
                        Modifier.weight(1f),
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            TextButton(onClick = onSaveAlbum, enabled = canAct, modifier = Modifier.fillMaxWidth().height(40.dp)) {
                Text(
                    stringResource(R.string.zl_wm_save_album),
                    color = if (canAct) Color.White.copy(0.72f) else Color.Gray,
                )
            }
        }
    }
}

@Composable
private fun ResultPrimary(text: String, enabled: Boolean, onClick: () -> Unit, modifier: Modifier) {
    Box(
        modifier
            .height(48.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(if (enabled) Color(0xFF3D7EFF) else Color.Gray)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = Color.White)
    }
}

@Composable
private fun ResultSecondary(text: String, enabled: Boolean, onClick: () -> Unit, modifier: Modifier) {
    Box(
        modifier
            .height(48.dp)
            .clip(RoundedCornerShape(24.dp))
            .border(1.dp, if (enabled) Color.White.copy(0.55f) else Color.Gray, RoundedCornerShape(24.dp))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = if (enabled) Color.White else Color.Gray)
    }
}

@Composable
private fun CustomLineSheet(
    value: String,
    onValueChange: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
        keyboard?.show()
    }
    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0x99000000))
            .clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() },
                onClick = {
                    keyboard?.hide()
                    onDismiss()
                },
            ),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding()
                .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
                .background(Color.White)
                .clickable(
                    indication = null,
                    interactionSource = remember { MutableInteractionSource() },
                    onClick = {},
                )
                .padding(horizontal = 16.dp, vertical = 14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.zl_wm_custom_title),
                    color = Color(0xFF1A1A1A),
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = {
                    keyboard?.hide()
                    onDismiss()
                }) {
                    Text(stringResource(R.string.zl_wm_confirm), color = Color(0xFF3D7EFF))
                }
            }
            OutlinedTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
                placeholder = {
                    Text(stringResource(R.string.zl_wm_custom_hint), color = Color.Gray)
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color(0xFF1A1A1A),
                    unfocusedTextColor = Color(0xFF1A1A1A),
                    cursorColor = Color(0xFF3D7EFF),
                    focusedBorderColor = Color(0xFF3D7EFF),
                    unfocusedBorderColor = Color(0xFFDDDDDD),
                ),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = {
                    keyboard?.hide()
                    onDismiss()
                }),
            )
            Text(
                "${value.length}/${ZlWatermarkCameraController.CUSTOM_MAX}",
                color = Color.Gray,
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.align(Alignment.End),
            )
        }
    }
}
