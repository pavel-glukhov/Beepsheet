package app.beepsheet.scan

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.SystemClock
import android.provider.Settings
import android.util.Size
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size as GSize
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.beepsheet.R
import kotlinx.coroutines.delay
import zxingcpp.BarcodeReader
import java.util.concurrent.Executors
import kotlin.math.hypot

private const val SAME_CODE_BLOCK_MS = 2000L
private const val AFTER_ACCEPT_BLOCK_MS = 1000L

/**
 * Full-screen camera scanner. [prompt] names the field waiting for a code.
 * While [paused] (e.g. a duplicate dialog is shown) detections are ignored.
 */
@Composable
fun ScannerScreen(
    prompt: String,
    step: Int,
    total: Int,
    formats: Set<BarcodeReader.Format>,
    paused: Boolean,
    onDetected: (String) -> Unit,
    onClose: () -> Unit,
    status: String? = null,
    repeatBlockMs: Long = SAME_CODE_BLOCK_MS,
) {
    val context = LocalContext.current
    var hasPermission by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    var askedOnce by remember { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        hasPermission = it
        askedOnce = true
    }
    LaunchedEffect(Unit) { if (!hasPermission) launcher.launch(Manifest.permission.CAMERA) }
    BackHandler(onBack = onClose)

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (hasPermission) {
            CameraScanner(prompt, step, total, formats, paused, onDetected, onClose, status, repeatBlockMs)
        } else {
            Column(
                Modifier.align(Alignment.Center).padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text(stringResource(R.string.camera_permission_needed), color = Color.White, textAlign = TextAlign.Center)
                if (!askedOnce) {
                    Button(onClick = { launcher.launch(Manifest.permission.CAMERA) }) { app.beepsheet.ui.common.FitText(stringResource(R.string.grant)) }
                } else {
                    Button(onClick = {
                        context.startActivity(
                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                        )
                    }) { app.beepsheet.ui.common.FitText(stringResource(R.string.open_settings)) }
                }
            }
            IconButton(onClick = onClose, modifier = Modifier.safeDrawingPadding().padding(8.dp)) {
                Icon(Icons.Filled.Close, stringResource(R.string.close), tint = Color.White)
            }
        }
    }
}

@Composable
private fun CameraScanner(
    prompt: String,
    step: Int,
    total: Int,
    formats: Set<BarcodeReader.Format>,
    paused: Boolean,
    onDetected: (String) -> Unit,
    onClose: () -> Unit,
    status: String?,
    repeatBlockMs: Long,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val previewView = remember {
        PreviewView(context).apply { scaleType = PreviewView.ScaleType.FILL_CENTER }
    }
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
    val reader = remember { BarcodeReader() }
    var camera by remember { mutableStateOf<Camera?>(null) }
    var torchOn by remember { mutableStateOf(false) }
    var zoom by remember { mutableFloatStateOf(0f) }
    var shownValue by remember { mutableStateOf<String?>(null) }
    var shownTick by remember { mutableIntStateOf(0) }

    val currentOnDetected by rememberUpdatedState(onDetected)
    val pausedState = rememberUpdatedState(paused)
    val repeatBlockState = rememberUpdatedState(repeatBlockMs)

    // Reader options are changed on the analysis thread so they never race with read().
    LaunchedEffect(formats) {
        analysisExecutor.execute {
            reader.options = BarcodeReader.Options().apply {
                this.formats = formats
                tryHarder = true
                tryRotate = true
                tryInvert = true
                tryDownscale = true
                maxNumberOfSymbols = 8
            }
        }
    }

    DisposableEffect(lifecycleOwner) {
        val mainExecutor = ContextCompat.getMainExecutor(context)
        val providerFuture = ProcessCameraProvider.getInstance(context)
        var provider: ProcessCameraProvider? = null
        var lastText: String? = null
        var lastTextAt = 0L
        var blockedUntil = 0L

        fun handle(text: String) {
            val now = SystemClock.elapsedRealtime()
            if (pausedState.value || now < blockedUntil) return
            if (text == lastText && now - lastTextAt < repeatBlockState.value) return // no double reads
            lastText = text
            lastTextAt = now
            blockedUntil = now + AFTER_ACCEPT_BLOCK_MS
            shownValue = text
            shownTick++
            currentOnDetected(text)
        }

        providerFuture.addListener({
            val p = providerFuture.get()
            provider = p
            val preview = Preview.Builder().build().also { it.surfaceProvider = previewView.surfaceProvider }
            val analysis = ImageAnalysis.Builder()
                .setResolutionSelector(
                    ResolutionSelector.Builder()
                        .setResolutionStrategy(
                            ResolutionStrategy(Size(1280, 720), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER)
                        )
                        .build()
                )
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()
            analysis.setAnalyzer(analysisExecutor) { image ->
                val cx = image.width / 2.0
                val cy = image.height / 2.0
                val results = try {
                    reader.read(image)
                } catch (_: Exception) {
                    emptyList()
                } finally {
                    image.close()
                }
                // Several codes in view: take the one nearest the centre of the aim frame.
                val best = results
                    .filter { it.text.isNullOrEmpty().not() }
                    .minByOrNull {
                        val pos = it.position
                        val x = (pos.topLeft.x + pos.topRight.x + pos.bottomRight.x + pos.bottomLeft.x) / 4.0
                        val y = (pos.topLeft.y + pos.topRight.y + pos.bottomRight.y + pos.bottomLeft.y) / 4.0
                        hypot(x - cx, y - cy)
                    }
                if (best != null) {
                    val text = best.text!!
                    mainExecutor.execute { handle(text) }
                }
            }
            try {
                p.unbindAll()
                camera = p.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
            } catch (_: Exception) {
                camera = null
            }
        }, mainExecutor)

        onDispose {
            provider?.unbindAll()
            camera = null
        }
    }
    DisposableEffect(Unit) { onDispose { analysisExecutor.shutdown() } }

    LaunchedEffect(shownTick) {
        if (shownValue != null) {
            delay(AFTER_ACCEPT_BLOCK_MS)
            shownValue = null
        }
    }

    Box(Modifier.fillMaxSize()) {
        AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())

        // Gestures: tap to focus, pinch to zoom.
        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTapGestures { offset ->
                        val cam = camera ?: return@detectTapGestures
                        val point = previewView.meteringPointFactory.createPoint(offset.x, offset.y)
                        cam.cameraControl.startFocusAndMetering(FocusMeteringAction.Builder(point).build())
                    }
                }
                .pointerInput(Unit) {
                    detectTransformGestures { _, _, scale, _ ->
                        val cam = camera ?: return@detectTransformGestures
                        val zs = cam.cameraInfo.zoomState.value ?: return@detectTransformGestures
                        val ratio = (zs.zoomRatio * scale).coerceIn(zs.minZoomRatio, zs.maxZoomRatio)
                        cam.cameraControl.setZoomRatio(ratio)
                        val range = zs.maxZoomRatio - zs.minZoomRatio
                        if (range > 0f) zoom = ((ratio - zs.minZoomRatio) / range).coerceIn(0f, 1f)
                    }
                }
        )

        AimFrame(Modifier.fillMaxSize())

        // Top bar
        Column(Modifier.fillMaxWidth().safeDrawingPadding().padding(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onClose, colors = IconButtonDefaults.iconButtonColors(contentColor = Color.White)) {
                    Icon(Icons.Filled.Close, stringResource(R.string.close))
                }
                Spacer(Modifier.weight(1f))
                if (camera?.cameraInfo?.hasFlashUnit() == true) {
                    IconButton(
                        onClick = {
                            torchOn = !torchOn
                            camera?.cameraControl?.enableTorch(torchOn)
                        },
                        colors = IconButtonDefaults.iconButtonColors(contentColor = Color.White),
                    ) {
                        Icon(if (torchOn) Icons.Filled.FlashOn else Icons.Filled.FlashOff, stringResource(R.string.torch))
                    }
                }
            }
            Surface(
                color = Color.Black.copy(alpha = 0.6f),
                shape = RoundedCornerShape(50),
                modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 4.dp),
            ) {
                Row(Modifier.padding(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.scan_for, prompt),
                        color = Color.White,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (total > 1) {
                        Spacer(Modifier.size(10.dp))
                        Text(
                            stringResource(R.string.scan_step, step, total),
                            color = Color.White.copy(alpha = 0.7f),
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                }
            }
            if (status != null) {
                Surface(
                    color = MaterialTheme.colorScheme.primary,
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 6.dp),
                ) {
                    Text(
                        status,
                        color = MaterialTheme.colorScheme.onPrimary,
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    )
                }
            }
        }

        // Bottom: confirmed value and zoom
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().safeDrawingPadding().padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            shownValue?.let {
                Surface(color = Color.White, shape = RoundedCornerShape(16.dp), shadowElevation = 6.dp) {
                    Row(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.size(24.dp).background(Color(0xFF0E7A61), RoundedCornerShape(50)),
                            contentAlignment = Alignment.Center,
                        ) { Icon(Icons.Filled.Check, null, tint = Color.White, modifier = Modifier.size(16.dp)) }
                        Spacer(Modifier.size(10.dp))
                        Text(
                            it,
                            color = Color(0xFF181D1B),
                            style = MaterialTheme.typography.titleMedium.merge(app.beepsheet.ui.theme.TabularStyle),
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.ZoomOut, null, tint = Color.White)
                Slider(
                    value = zoom,
                    onValueChange = {
                        zoom = it
                        camera?.cameraControl?.setLinearZoom(it)
                    },
                    modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                )
                Icon(Icons.Filled.ZoomIn, null, tint = Color.White)
            }
        }
    }
}

/** Darkened surroundings, a clear window with corner brackets and a moving scan line. */
@Composable
private fun AimFrame(modifier: Modifier) {
    val transition = androidx.compose.animation.core.rememberInfiniteTransition(label = "scan")
    val line by transition.animateFloat(
        initialValue = 0.08f,
        targetValue = 0.92f,
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
            androidx.compose.animation.core.tween(1600, easing = androidx.compose.animation.core.FastOutSlowInEasing),
            androidx.compose.animation.core.RepeatMode.Reverse,
        ),
        label = "line",
    )
    val accent = Color(0xFF6FD8B5)
    Canvas(modifier.graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)) {
        val w = size.minDimension * 0.74f
        val h = w * 0.72f
        val left = (size.width - w) / 2f
        val top = (size.height - h) / 2f
        val r = 20.dp.toPx()
        drawRect(Color.Black.copy(alpha = 0.5f))
        drawRoundRect(Color.Transparent, Offset(left, top), GSize(w, h), CornerRadius(r), blendMode = BlendMode.Clear)

        // Corner brackets
        val len = 28.dp.toPx()
        val stroke = Stroke(width = 4.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round)
        val right = left + w
        val bottom = top + h
        fun corner(path: androidx.compose.ui.graphics.Path) = drawPath(path, Color.White, style = stroke)
        corner(androidx.compose.ui.graphics.Path().apply {
            moveTo(left, top + len); lineTo(left, top + r)
            quadraticTo(left, top, left + r, top); lineTo(left + len, top)
        })
        corner(androidx.compose.ui.graphics.Path().apply {
            moveTo(right - len, top); lineTo(right - r, top)
            quadraticTo(right, top, right, top + r); lineTo(right, top + len)
        })
        corner(androidx.compose.ui.graphics.Path().apply {
            moveTo(right, bottom - len); lineTo(right, bottom - r)
            quadraticTo(right, bottom, right - r, bottom); lineTo(right - len, bottom)
        })
        corner(androidx.compose.ui.graphics.Path().apply {
            moveTo(left + len, bottom); lineTo(left + r, bottom)
            quadraticTo(left, bottom, left, bottom - r); lineTo(left, bottom - len)
        })

        // Scan line
        val y = top + h * line
        drawLine(
            brush = androidx.compose.ui.graphics.Brush.horizontalGradient(
                listOf(Color.Transparent, accent, Color.Transparent), startX = left + 12.dp.toPx(), endX = right - 12.dp.toPx(),
            ),
            start = Offset(left + 12.dp.toPx(), y),
            end = Offset(right - 12.dp.toPx(), y),
            strokeWidth = 2.dp.toPx(),
        )
    }
}
