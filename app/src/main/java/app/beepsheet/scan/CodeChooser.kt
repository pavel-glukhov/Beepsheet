package app.beepsheet.scan

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.beepsheet.R
import app.beepsheet.ui.theme.TabularStyle
import zxingcpp.BarcodeReader
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/** A decoded code and where it is in the picture (corners in picture pixels, clockwise from top-left). */
class FoundCode(val text: String, val format: String, val corners: List<Offset>) {
    val center: Offset get() = Offset(corners.sumOf { it.x.toDouble() }.toFloat() / corners.size, corners.sumOf { it.y.toDouble() }.toFloat() / corners.size)

    companion object {
        /** Reader results with text, one per distinct value, in reading order (top to bottom, left to right). */
        fun distinct(results: List<BarcodeReader.Result>): List<FoundCode> =
            results.filter { !it.text.isNullOrEmpty() }
                .distinctBy { it.text }
                .map { r ->
                    val p = r.position
                    FoundCode(
                        r.text!!,
                        CodeFormat.label(r.format),
                        listOf(p.topLeft, p.topRight, p.bottomRight, p.bottomLeft).map { Offset(it.x.toFloat(), it.y.toFloat()) },
                    )
                }
                .sortedWith(compareBy({ (it.center.y / 40).toInt() }, { it.center.x }))
    }
}

/**
 * A still picture with several codes, waiting for the user to tap one.
 * [refining]: the picture is still being searched again (and a full-resolution photo taken), so more codes may come.
 * [group] tells apart the choices of one camera detection from later ones.
 */
class CodeChoice(val picture: Bitmap, val codes: List<FoundCode>, val refining: Boolean = false, val group: Long = 0)

/** A second, slower search of a frozen picture: the whole picture, then each quarter of it enlarged. */
object StillReader {
    /** Longest side a photo is decoded at; a 12 MP photo is read whole. */
    const val MAX_SIDE = 4096

    /** Turns a camera photo upright and caps its size. */
    fun upright(photo: Bitmap, rotation: Int): Bitmap {
        val side = max(photo.width, photo.height)
        val scale = if (side > MAX_SIDE) MAX_SIDE / side.toFloat() else 1f
        val m = android.graphics.Matrix().apply {
            if (scale != 1f) postScale(scale, scale)
            if (rotation != 0) postRotate(rotation.toFloat())
        }
        return if (m.isIdentity) photo else Bitmap.createBitmap(photo, 0, 0, photo.width, photo.height, m, true)
    }

    /**
     * Finds every code it can: small dense barcodes that the reader misses in the whole picture are often
     * found in an overlapping quarter, enlarged [zoom] times. Positions are given in [picture] pixels.
     */
    fun deepRead(picture: Bitmap, formats: Set<BarcodeReader.Format>, zoom: Float): List<FoundCode> {
        val reader = BarcodeReader(readerOptions(formats, max = 20))
        val found = LinkedHashMap<String, FoundCode>()
        fun add(codes: List<FoundCode>) = codes.forEach { found.putIfAbsent(it.text, it) }
        add(FoundCode.distinct(reader.read(picture)))
        val tw = (picture.width * 0.62f).toInt()
        val th = (picture.height * 0.62f).toInt()
        for (x0 in listOf(0, picture.width - tw)) for (y0 in listOf(0, picture.height - th)) {
            val tile = Bitmap.createBitmap(picture, x0, y0, tw, th, android.graphics.Matrix().apply { postScale(zoom, zoom) }, true)
            add(FoundCode.distinct(reader.read(tile)).map { c ->
                FoundCode(c.text, c.format, c.corners.map { Offset(x0 + it.x / zoom, y0 + it.y / zoom) })
            })
            if (tile !== picture) tile.recycle()
        }
        return found.values.sortedWith(compareBy({ (it.center.y / 40).toInt() }, { it.center.x }))
    }
}

/** Reads codes from a photo picked in the gallery. */
object GalleryReader {
    /** Longest side the photo is decoded at: enough for small labels, light on memory. */
    private const val MAX_SIDE = StillReader.MAX_SIDE

    fun read(context: Context, uri: Uri, formats: Set<BarcodeReader.Format>): CodeChoice {
        val bitmap = decode(context, uri)
        return CodeChoice(bitmap, StillReader.deepRead(bitmap, formats, zoom = 1f))
    }

    private fun decode(context: Context, uri: Uri): Bitmap {
        val decoded = if (Build.VERSION.SDK_INT >= 28) {
            // ImageDecoder also applies the EXIF rotation, so the picture is shown upright.
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { d, info, _ ->
                d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val side = max(info.size.width, info.size.height)
                if (side > MAX_SIDE) d.setTargetSampleSize(ceil(side / MAX_SIDE.toDouble()).toInt())
            }
        } else {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            val side = max(bounds.outWidth, bounds.outHeight)
            val opts = BitmapFactory.Options().apply {
                inSampleSize = if (side > MAX_SIDE) ceil(side / MAX_SIDE.toDouble()).toInt() else 1
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            requireNotNull(context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }) { "Cannot read image" }
        }
        return if (decoded.config == Bitmap.Config.ARGB_8888) decoded else decoded.copy(Bitmap.Config.ARGB_8888, false)
    }
}

private val Accent = Color(0xFF6FD8B5)

/**
 * The frozen picture with every code outlined and numbered; tapping a code (or its line in the list) picks it.
 */
@Composable
internal fun CodeChooser(choice: CodeChoice, prompt: String, onPick: (String) -> Unit, onCancel: () -> Unit) {
    val image = remember(choice) { choice.picture.asImageBitmap() }
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    Column(Modifier.fillMaxSize().background(Color.Black).safeDrawingPadding()) {
        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onCancel, colors = IconButtonDefaults.iconButtonColors(contentColor = Color.White)) {
                Icon(Icons.Filled.Close, stringResource(R.string.close))
            }
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Text(
                    stringResource(R.string.choose_code_title, choice.codes.size),
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    if (choice.refining) stringResource(R.string.choose_code_searching)
                    else stringResource(R.string.choose_code_hint, prompt),
                    color = Color.White.copy(alpha = 0.7f),
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (choice.refining) {
            androidx.compose.material3.LinearProgressIndicator(Modifier.fillMaxWidth().height(2.dp), color = Accent, trackColor = Color.Transparent)
        } else Spacer(Modifier.height(2.dp))
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
            val boxW = with(density) { maxWidth.toPx() }
            val boxH = with(density) { maxHeight.toPx() }
            val scale = min(boxW / image.width, boxH / image.height)
            val dx = (boxW - image.width * scale) / 2f
            val dy = (boxH - image.height * scale) / 2f
            fun toScreen(p: Offset) = Offset(dx + p.x * scale, dy + p.y * scale)
            val hitSlop = with(density) { 28.dp.toPx() }

            Image(image, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
            Canvas(
                Modifier.fillMaxSize().pointerInput(choice, scale) {
                    detectTapGestures { tap ->
                        // The nearest code whose outline (with some slack for thin 1D codes) contains the tap.
                        choice.codes
                            .map { c ->
                                val pts = c.corners.map(::toScreen)
                                val inside = tap.x in (pts.minOf { it.x } - hitSlop)..(pts.maxOf { it.x } + hitSlop) &&
                                    tap.y in (pts.minOf { it.y } - hitSlop)..(pts.maxOf { it.y } + hitSlop)
                                Triple(c, inside, hypot(tap.x - toScreen(c.center).x, tap.y - toScreen(c.center).y))
                            }
                            .filter { it.second }
                            .minByOrNull { it.third }
                            ?.let { onPick(it.first.text) }
                    }
                },
            ) {
                val badge = 13.dp.toPx()
                choice.codes.forEachIndexed { i, c ->
                    val pts = c.corners.map(::toScreen)
                    val path = Path().apply {
                        moveTo(pts[0].x, pts[0].y)
                        pts.drop(1).forEach { lineTo(it.x, it.y) }
                        close()
                    }
                    drawPath(path, Accent.copy(alpha = 0.25f))
                    drawPath(path, Accent, style = Stroke(width = 3.dp.toPx(), join = StrokeJoin.Round))
                    val center = toScreen(c.center)
                    drawCircle(Accent, badge, center)
                    val label = measurer.measure((i + 1).toString(), TextStyle(color = Color.Black, fontSize = 14.sp, fontWeight = FontWeight.Bold))
                    drawText(label, topLeft = Offset(center.x - label.size.width / 2f, center.y - label.size.height / 2f))
                }
            }
        }
        LazyColumn(
            Modifier.fillMaxWidth().heightIn(max = 220.dp).padding(horizontal = 8.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            itemsIndexed(choice.codes) { i, c ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .background(Color.White.copy(alpha = 0.08f), MaterialTheme.shapes.medium)
                        .clickable { onPick(c.text) }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(26.dp).background(Accent, CircleShape), contentAlignment = Alignment.Center) {
                        Text((i + 1).toString(), color = Color.Black, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(
                        c.text,
                        color = Color.White,
                        style = MaterialTheme.typography.bodyLarge.merge(TabularStyle),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(c.format, color = Color.White.copy(alpha = 0.6f), style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}
