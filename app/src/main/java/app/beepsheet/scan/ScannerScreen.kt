package app.beepsheet.scan

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Matrix
import android.net.Uri
import android.os.SystemClock
import android.provider.Settings
import android.util.Size
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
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
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.runtime.rememberCoroutineScope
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
import app.beepsheet.ui.common.FitText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import zxingcpp.BarcodeReader
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.hypot

private const val SAME_CODE_BLOCK_MS = 2000L
private const val AFTER_ACCEPT_BLOCK_MS = 1000L
/** After a choice (or cancel) the same group of codes does not open the chooser again for this long. */
private const val SAME_GROUP_BLOCK_MS = 2000L
/** A lone code that was just seen with others is not taken on its own: it may be the wrong one. */
private const val GROUP_MEMORY_MS = 1000L

/** Accept/repeat bookkeeping shared by the camera and the gallery. Main thread only. */
private class ScanGate {
    var lastText: String? = null
    var lastTextAt = 0L
    var blockedUntil = 0L
    var lastGroup: Set<String> = emptySet()
    var lastGroupAt = 0L
}

/**
 * Full-screen camera scanner. [prompt] names the field waiting for a code.
 * While [paused] (e.g. a duplicate dialog is shown) detections are ignored.
 * With [chooseAmongMany], several codes in view freeze the frame and the user taps the right one;
 * otherwise the code nearest the centre is taken.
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
    chooseAmongMany: Boolean = true,
    highResolution: Boolean = false,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var hasPermission by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    var askedOnce by remember { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        hasPermission = it
        askedOnce = true
    }
    LaunchedEffect(Unit) { if (!hasPermission) launcher.launch(Manifest.permission.CAMERA) }

    val gate = remember { ScanGate() }
    var choice by remember { mutableStateOf<CodeChoice?>(null) }
    var shownValue by remember { mutableStateOf<String?>(null) }
    var shownTick by remember { mutableIntStateOf(0) }
    var galleryBusy by remember { mutableStateOf(false) }
    val currentOnDetected by rememberUpdatedState(onDetected)
    val pausedState = rememberUpdatedState(paused)
    val repeatBlockState = rememberUpdatedState(repeatBlockMs)
    val chooseState = rememberUpdatedState(chooseAmongMany)
    // Read by the analysis thread: whether to look for groups, and whether a chooser could open now.
    val groupMode = remember { AtomicBoolean(true) }
    val groupIdle = remember { AtomicBoolean(true) }
    val groupBlocked = remember { AtomicReference<Pair<Set<String>, Long>>(emptySet<String>() to 0L) }
    groupMode.set(chooseAmongMany)
    groupIdle.set(choice == null && !paused)

    /** Passes a code on; [force] skips the repeat protection (the user picked it explicitly). */
    fun deliver(text: String, force: Boolean = false) {
        val now = SystemClock.elapsedRealtime()
        if (pausedState.value || choice != null) return
        if (!force) {
            if (now < gate.blockedUntil) return
            if (text == gate.lastText && now - gate.lastTextAt < repeatBlockState.value) return // no double reads
            if (text in gate.lastGroup && now - gate.lastGroupAt < GROUP_MEMORY_MS && chooseState.value) return
        }
        gate.lastText = text
        gate.lastTextAt = now
        gate.blockedUntil = now + AFTER_ACCEPT_BLOCK_MS
        shownValue = text
        shownTick++
        currentOnDetected(text)
    }

    fun offerGroup(found: CodeChoice) {
        val now = SystemClock.elapsedRealtime()
        val group = found.codes.map { it.text }.toSet()
        gate.lastGroup = group
        gate.lastGroupAt = now
        if (pausedState.value || choice != null || now < gate.blockedUntil) return
        val (blockedSet, until) = groupBlocked.get()
        if (blockedSet.containsAll(group) && now < until) return
        choice = found
    }

    /** A second search of the group found [better] (or, when [done], finished): show whichever has more codes. */
    fun refineGroup(better: CodeChoice?, group: Long, done: Boolean) {
        val c = choice ?: return
        if (c.group != group) return
        val best = if (better != null && better.codes.size > c.codes.size) better else c
        choice = CodeChoice(best.picture, best.codes, refining = !done, group = group)
        gate.lastGroup = gate.lastGroup + best.codes.map { it.text }
    }

    fun closeChoice(picked: String?) {
        val c = choice ?: return
        // Block every code of the group, also those only the full-resolution photo found.
        groupBlocked.set((c.codes.map { it.text } + gate.lastGroup).toSet() to SystemClock.elapsedRealtime() + SAME_GROUP_BLOCK_MS)
        choice = null
        if (picked != null) deliver(picked, force = true)
    }

    /** A photo (from the gallery or the shutter button) was read. */
    fun handlePicture(found: CodeChoice?) {
        when {
            found == null -> Toast.makeText(context, R.string.gallery_failed, Toast.LENGTH_SHORT).show()
            found.codes.isEmpty() -> Toast.makeText(context, R.string.gallery_no_code, Toast.LENGTH_LONG).show()
            found.codes.size == 1 -> deliver(found.codes.first().text, force = true)
            else -> if (!pausedState.value) choice = found
        }
    }

    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            galleryBusy = true
            val found = withContext(Dispatchers.Default) { runCatching { GalleryReader.read(context, uri, formats) }.getOrNull() }
            galleryBusy = false
            handlePicture(found)
        }
    }
    val openGallery = { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }

    LaunchedEffect(shownTick) {
        if (shownValue != null) {
            delay(AFTER_ACCEPT_BLOCK_MS)
            shownValue = null
        }
    }

    BackHandler { if (choice != null) closeChoice(null) else onClose() }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (hasPermission) {
            CameraScanner(
                prompt, step, total, formats, onClose, status, shownValue, openGallery, highResolution,
                onSingle = { deliver(it) },
                onGroup = { offerGroup(it) },
                onRefined = { better, group, done -> refineGroup(better, group, done) },
                onShotStart = { galleryBusy = true },
                onShot = { found -> galleryBusy = false; handlePicture(found) },
                onGroupSeen = { gate.lastGroup = it; gate.lastGroupAt = SystemClock.elapsedRealtime() },
                groupMode = groupMode,
                groupIdle = groupIdle,
                groupBlocked = groupBlocked,
            )
        } else {
            Column(
                Modifier.align(Alignment.Center).padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text(stringResource(R.string.camera_permission_needed), color = Color.White, textAlign = TextAlign.Center)
                if (!askedOnce) {
                    Button(onClick = { launcher.launch(Manifest.permission.CAMERA) }) { FitText(stringResource(R.string.grant)) }
                } else {
                    Button(onClick = {
                        context.startActivity(
                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                        )
                    }) { FitText(stringResource(R.string.open_settings)) }
                }
                OutlinedButton(onClick = openGallery) {
                    Icon(Icons.Filled.PhotoLibrary, null, Modifier.size(18.dp), tint = Color.White)
                    Spacer(Modifier.size(8.dp))
                    FitText(stringResource(R.string.scan_from_gallery), color = Color.White)
                }
            }
            IconButton(onClick = onClose, modifier = Modifier.safeDrawingPadding().padding(8.dp)) {
                Icon(Icons.Filled.Close, stringResource(R.string.close), tint = Color.White)
            }
        }
        if (galleryBusy) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.5f)), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }
        choice?.let { c ->
            CodeChooser(c, prompt, onPick = { closeChoice(it) }, onCancel = { closeChoice(null) })
        }
    }
}

@Composable
private fun CameraScanner(
    prompt: String,
    step: Int,
    total: Int,
    formats: Set<BarcodeReader.Format>,
    onClose: () -> Unit,
    status: String?,
    shownValue: String?,
    onGallery: () -> Unit,
    highResolution: Boolean,
    onSingle: (String) -> Unit,
    onGroup: (CodeChoice) -> Unit,
    onRefined: (better: CodeChoice?, group: Long, done: Boolean) -> Unit,
    onShotStart: () -> Unit,
    onShot: (CodeChoice?) -> Unit,
    onGroupSeen: (Set<String>) -> Unit,
    groupMode: AtomicBoolean,
    groupIdle: AtomicBoolean,
    groupBlocked: AtomicReference<Pair<Set<String>, Long>>,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val previewView = remember {
        PreviewView(context).apply { scaleType = PreviewView.ScaleType.FILL_CENTER }
    }
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
    val reader = remember { BarcodeReader() }
    val captureRef = remember { AtomicReference<ImageCapture?>(null) }
    var shooting by remember { mutableStateOf(false) }
    val settler = remember { CodeSettler() }
    var camera by remember { mutableStateOf<Camera?>(null) }
    var torchOn by remember { mutableStateOf(false) }
    var zoom by remember { mutableFloatStateOf(0f) }
    val currentOnSingle by rememberUpdatedState(onSingle)
    val currentOnGroup by rememberUpdatedState(onGroup)
    val currentOnRefined by rememberUpdatedState(onRefined)
    val currentOnShot by rememberUpdatedState(onShot)
    val currentFormats by rememberUpdatedState(formats)
    val currentOnGroupSeen by rememberUpdatedState(onGroupSeen)

    // Reader options are changed on the analysis thread so they never race with read().
    LaunchedEffect(formats) {
        analysisExecutor.execute { reader.options = readerOptions(formats) }
    }

    DisposableEffect(lifecycleOwner, highResolution) {
        val mainExecutor = ContextCompat.getMainExecutor(context)
        val providerFuture = ProcessCameraProvider.getInstance(context)
        var provider: ProcessCameraProvider? = null

        var groupCounter = 0L

        /**
         * Searches a group again, on the analysis thread: first the frozen frame, harder; then a focused
         * full-resolution photo, because dense labels (S/N, MAC) are too fine for the preview stream.
         */
        fun refine(first: CodeChoice) {
            val group = first.group
            val again = runCatching { StillReader.deepRead(first.picture, currentFormats, zoom = 2f) }.getOrNull()
            if (again != null && again.size > first.codes.size) {
                val better = CodeChoice(first.picture, again, refining = true, group = group)
                mainExecutor.execute { currentOnRefined(better, group, false) }
            }
            val c = captureRef.get()
            val cam = camera
            if (c == null || cam == null) { mainExecutor.execute { currentOnRefined(null, group, true) }; return }
            takeStill(cam, c, analysisExecutor, currentFormats, group) { better -> mainExecutor.execute { currentOnRefined(better, group, true) } }
        }

        providerFuture.addListener({
            val p = providerFuture.get()
            provider = p
            val preview = Preview.Builder().build().also { it.surfaceProvider = previewView.surfaceProvider }
            val analysis = ImageAnalysis.Builder()
                .setResolutionSelector(
                    ResolutionSelector.Builder()
                        .setResolutionStrategy(
                            // 4:3 like the sensor: small labels need every pixel across the view.
                            ResolutionStrategy(if (highResolution) Size(1920, 1440) else Size(1280, 960), ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER)
                        )
                        .setAspectRatioStrategy(androidx.camera.core.resolutionselector.AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                        .build()
                )
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()
            analysis.setAnalyzer(analysisExecutor) { image ->
                try {
                    val results = try {
                        reader.read(image)
                    } catch (_: Exception) {
                        emptyList()
                    }
                    val codes = FoundCode.distinct(results)
                    if (codes.isEmpty()) return@setAnalyzer
                    if (codes.size > 1 && groupMode.get()) {
                        settler.reset()
                        val group = codes.map { it.text }.toSet()
                        val (blockedSet, until) = groupBlocked.get()
                        val fresh = !(blockedSet.containsAll(group) && SystemClock.elapsedRealtime() < until)
                        // Never guess between several codes: either offer the chooser or wait.
                        if (!fresh || !groupIdle.get()) {
                            mainExecutor.execute { currentOnGroupSeen(group) }
                            return@setAnalyzer
                        }
                        // Several codes: freeze this frame (upright, as the reader saw it) for the chooser.
                        val frame = runCatching {
                            val raw = image.toBitmap()
                            val rotation = image.imageInfo.rotationDegrees
                            if (rotation == 0) raw
                            else android.graphics.Bitmap.createBitmap(
                                raw, 0, 0, raw.width, raw.height, Matrix().apply { postRotate(rotation.toFloat()) }, true,
                            )
                        }.getOrNull()
                        if (frame != null) {
                            val found = CodeChoice(frame, codes, refining = true, group = ++groupCounter)
                            mainExecutor.execute { currentOnGroup(found) }
                            refine(found)
                        }
                        return@setAnalyzer
                    }
                    if (codes.size == 1 && groupMode.get()) {
                        // A lone code waits a moment: its neighbours may not be readable yet.
                        val text = settler.single(codes[0].text, SystemClock.elapsedRealtime()) ?: return@setAnalyzer
                        mainExecutor.execute { currentOnSingle(text) }
                        return@setAnalyzer
                    }
                    // The chooser is off: take the code nearest the centre of the aim frame.
                    val w = if (image.imageInfo.rotationDegrees % 180 == 0) image.width else image.height
                    val h = if (image.imageInfo.rotationDegrees % 180 == 0) image.height else image.width
                    val best = codes.minBy { hypot(it.center.x - w / 2.0, it.center.y - h / 2.0) }
                    mainExecutor.execute { currentOnSingle(best.text) }
                } finally {
                    image.close()
                }
            }
            try {
                p.unbindAll()
                val still = ImageCapture.Builder()
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
                    .setResolutionSelector(
                        ResolutionSelector.Builder()
                            // About 12 MP: enough for dense labels, without the memory of a 50 MP sensor's full size.
                            .setResolutionStrategy(ResolutionStrategy(Size(4000, 3000), ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER))
                            .build()
                    )
                    .build()
                camera = try {
                    p.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis, still)
                        .also { captureRef.set(still) }
                } catch (_: Exception) {
                    // Some cameras cannot run three streams: scan without full-resolution photos.
                    p.unbindAll()
                    captureRef.set(null)
                    p.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
                }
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
                IconButton(onClick = onGallery, colors = IconButtonDefaults.iconButtonColors(contentColor = Color.White)) {
                    Icon(Icons.Filled.PhotoLibrary, stringResource(R.string.scan_from_gallery))
                }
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
            PromptPill(prompt, step, total, Modifier.align(Alignment.CenterHorizontally).padding(top = 4.dp))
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
            val cam = camera
            val still = captureRef.get()
            if (cam != null && still != null) {
                // A sharp full-resolution photo for codes too small for the live view.
                Surface(
                    onClick = {
                        if (shooting) return@Surface
                        shooting = true
                        onShotStart()
                        val main = ContextCompat.getMainExecutor(context)
                        takeStill(cam, still, analysisExecutor, formats, 0L) { found -> main.execute { shooting = false; currentOnShot(found) } }
                    },
                    shape = RoundedCornerShape(50),
                    color = Color.White,
                    shadowElevation = 6.dp,
                    enabled = !shooting,
                ) {
                    Row(Modifier.padding(horizontal = 18.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.PhotoCamera, null, Modifier.size(20.dp), tint = Color(0xFF0E7A61))
                        Spacer(Modifier.size(8.dp))
                        FitText(stringResource(R.string.scan_photo), color = Color(0xFF181D1B), style = MaterialTheme.typography.labelLarge)
                    }
                }
                Spacer(Modifier.height(12.dp))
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

/** "Scan for: <field>" with the "2 of 3" step. */
@Composable
internal fun PromptPill(prompt: String, step: Int, total: Int, modifier: Modifier = Modifier) {
    Surface(color = Color.Black.copy(alpha = 0.6f), shape = RoundedCornerShape(50), modifier = modifier) {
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
}

/**
 * Focuses on the middle of the view, takes a full-resolution photo and searches it thoroughly.
 * [onDone] gets the upright photo with its codes, or null; it runs on [executor].
 */
private fun takeStill(
    cam: Camera,
    capture: ImageCapture,
    executor: java.util.concurrent.Executor,
    formats: Set<BarcodeReader.Format>,
    group: Long,
    onDone: (CodeChoice?) -> Unit,
) {
    fun shoot() = capture.takePicture(executor, object : ImageCapture.OnImageCapturedCallback() {
        override fun onCaptureSuccess(image: ImageProxy) {
            cam.cameraControl.cancelFocusAndMetering() // back to continuous focus
            val found = try {
                runCatching {
                    val photo = StillReader.upright(image.toBitmap(), image.imageInfo.rotationDegrees)
                    CodeChoice(photo, StillReader.deepRead(photo, formats, zoom = 1f), group = group)
                }.getOrNull()
            } finally {
                image.close()
            }
            onDone(found)
        }

        override fun onError(exception: ImageCaptureException) {
            cam.cameraControl.cancelFocusAndMetering()
            onDone(null)
        }
    })
    // A photo of a label is only useful when sharp.
    val point = androidx.camera.core.SurfaceOrientedMeteringPointFactory(1f, 1f).createPoint(0.5f, 0.5f)
    val focus = cam.cameraControl.startFocusAndMetering(
        FocusMeteringAction.Builder(point, FocusMeteringAction.FLAG_AF).disableAutoCancel().build()
    )
    focus.addListener({ shoot() }, executor)
}

internal fun readerOptions(formats: Set<BarcodeReader.Format>, max: Int = 8) = BarcodeReader.Options().apply {
    this.formats = formats
    tryHarder = true
    tryRotate = true
    tryInvert = true
    tryDownscale = true
    maxNumberOfSymbols = max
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
