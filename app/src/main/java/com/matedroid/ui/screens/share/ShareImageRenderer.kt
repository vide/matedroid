package com.matedroid.ui.screens.share

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import com.matedroid.data.map.CountryBorders
import com.matedroid.data.map.CountryShape
import com.matedroid.data.map.SlippyMap
import com.matedroid.data.map.StaticMapRenderer
import com.matedroid.domain.share.ShareFormat
import com.matedroid.domain.share.SharePlace
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.osmdroid.util.GeoPoint
import java.util.Locale
import javax.inject.Inject
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.log2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/** What to draw, with every text already worded and formatted. */
data class ShareImageModel(
    val format: ShareFormat,
    val overline: String?,
    val title: String,
    val subtitle: String?,
    val figures: List<Figure>,
    val routes: List<List<GeoPoint>>,
    val places: List<SharePlace>,
    /** False keeps street maps, and the names printed on them, out of the picture. */
    val showPlaces: Boolean,
    val appName: String?,
    /** Set for a summary, which has the car and this headline where the others have the map. */
    val car: Car? = null,
    val chart: Chart? = null,
    val locale: Locale = Locale.getDefault()
) {
    data class Figure(val value: String, val label: String)

    /** [image] is null when the server could not say which car it is. */
    data class Car(val image: Bitmap?, val headline: String?)

    data class Chart(val label: String, val bars: List<Bar>)

    data class Bar(val label: String, val value: Double)
}

/**
 * Paints the share image: routes in amber over a dark map, with the figures on a panel beside
 * the map or below it.
 *
 * A year or all time has the car where the map would be, and a chart above the figures.
 *
 * Country outlines are all an overview needs, and they ship with the app. Up close they would be
 * an empty rectangle, so a view narrower than [STREET_MAP_MAX_KM] gets OpenStreetMap tiles
 * instead, recoloured to match. Without a connection it falls back to the outlines.
 *
 * The image is the same whatever the theme of the phone: it is meant for other people's screens.
 */
class ShareImageRenderer @Inject constructor(
    private val borders: CountryBorders,
    private val tileSource: StaticMapRenderer
) {
    suspend fun render(model: ShareImageModel): Bitmap = withContext(Dispatchers.Default) {
        val width = model.format.widthPx
        val height = model.format.heightPx
        val panel = layOutPanel(model)
        val mapArea = when {
            panel == null -> RectF(0f, 0f, width.toFloat(), height.toFloat())
            model.format == ShareFormat.LANDSCAPE -> RectF(0f, 0f, panel.rect.left, height.toFloat())
            else -> RectF(0f, 0f, width.toFloat(), panel.rect.top)
        }
        val view = MapView.fitting(model.routes, width, height, mapArea)

        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(SEA)

        var hasTiles = false
        if (view != null) {
            if (model.showPlaces && view.widthKm(mapArea.width()) < STREET_MAP_MAX_KM) {
                hasTiles = drawTiles(canvas, view, width, height)
            }
            if (!hasTiles) drawCountries(canvas, view, width, height, borders.get())
            drawRoutes(canvas, view, model.routes)
        }
        if (model.car != null) drawCar(canvas, model.car, mapArea, model.format) else drawTitleShade(canvas)
        val titleArea = drawTitle(canvas, model, mapArea)
        if (view != null) {
            val taken = mutableListOf(titleArea)
            drawPlaces(canvas, view, model, mapArea, taken)
            if (!hasTiles && model.showPlaces) {
                drawCountryNames(canvas, view, model.locale, mapArea, borders.get(), taken)
            }
        }
        if (panel != null) drawPanel(canvas, panel, model)
        drawCredits(canvas, model, mapArea, hasTiles, panel == null)
        bitmap
    }

    // region Map

    /** Web Mercator at a free scale: [scale] image pixels per world pixel at zoom 0. */
    private class MapView(val scale: Double, val originX: Double, val originY: Double) {
        fun x(longitude: Double) = (SlippyMap.lonToWorldPx(longitude, 0) * scale - originX).toFloat()
        fun y(latitude: Double) = (SlippyMap.latToWorldPx(latitude, 0) * scale - originY).toFloat()

        fun widthKm(widthPx: Float): Double {
            val latitude = SlippyMap.worldPxToLat(originY / scale, 0)
            return widthPx / (SlippyMap.TILE_SIZE * scale) * EQUATOR_KM * cos(latitude * PI / 180)
        }

        companion object {
            /** The closest view that holds every route inside [area], clear of the title. */
            fun fitting(routes: List<List<GeoPoint>>, width: Int, height: Int, area: RectF): MapView? {
                var minX = Double.MAX_VALUE
                var maxX = -Double.MAX_VALUE
                var minY = Double.MAX_VALUE
                var maxY = -Double.MAX_VALUE
                routes.forEach { route ->
                    route.forEach {
                        val x = SlippyMap.lonToWorldPx(it.longitude, 0)
                        val y = SlippyMap.latToWorldPx(it.latitude, 0)
                        minX = min(minX, x); maxX = max(maxX, x)
                        minY = min(minY, y); maxY = max(maxY, y)
                    }
                }
                if (minX > maxX) return null

                val unit = unitOf(width, height)
                val side = 90 * unit
                val top = 160 * unit
                val usableWidth = area.width() - 2 * side
                val usableHeight = area.height() - top - side
                val scale = min(
                    usableWidth / max(maxX - minX, 1e-9),
                    usableHeight / max(maxY - minY, 1e-9)
                ).coerceAtMost(2.0.pow(MAX_ZOOM))
                return MapView(
                    scale = scale,
                    originX = (minX + maxX) / 2 * scale - area.centerX(),
                    originY = (minY + maxY) / 2 * scale - (area.top + top + usableHeight / 2)
                )
            }
        }
    }

    private suspend fun drawTiles(canvas: Canvas, view: MapView, width: Int, height: Int): Boolean {
        // Tiles come at whole zoom levels; the nearest one is stretched to the scale in use.
        val zoom = log2(view.scale).roundToInt().coerceIn(0, MAX_ZOOM)
        val stretch = view.scale / 2.0.pow(zoom)
        val frame = SlippyMap.Frame(
            zoom = zoom,
            widthPx = ceil(width / stretch).toInt(),
            heightPx = ceil(height / stretch).toInt(),
            originPxX = view.originX / stretch,
            originPxY = view.originY / stretch
        )
        val tiles = tileSource.fetchTiles(frame.tiles)
        if (tiles.isEmpty()) return false

        canvas.drawColor(LAND)
        val paint = Paint(Paint.FILTER_BITMAP_FLAG).apply { colorFilter = ColorMatrixColorFilter(darkMatrix()) }
        val size = (SlippyMap.TILE_SIZE * stretch).toFloat()
        for ((placement, tile) in tiles) {
            val left = (placement.leftPx * stretch).toFloat()
            val top = (placement.topPx * stretch).toFloat()
            // Half a pixel of overlap hides the seams the stretching would open.
            canvas.drawBitmap(tile, null, RectF(left, top, left + size + 0.5f, top + size + 0.5f), paint)
            tile.recycle()
        }
        return true
    }

    /**
     * Turns OpenStreetMap's pale map into a dark one. Plain inversion would leave woods as loud
     * as motorways; weighing green against red instead sinks the woods into the land, and keeps
     * the roads, which OpenStreetMap paints in warm colours.
     */
    private fun darkMatrix(): ColorMatrix {
        fun row(tint: Float) = floatArrayOf(
            0.25f * TILE_CONTRAST * tint, -1.25f * TILE_CONTRAST * tint, 0f,
            0f, TILE_BRIGHTNESS * tint
        )
        return ColorMatrix(row(0.84f) + row(1.06f) + row(1.28f) + floatArrayOf(0f, 0f, 0f, 1f, 0f))
    }

    private fun drawCountries(
        canvas: Canvas, view: MapView, width: Int, height: Int, countries: List<CountryShape>
    ) {
        val left = view.originX / view.scale
        val top = view.originY / view.scale
        val right = (view.originX + width) / view.scale
        val bottom = (view.originY + height) / view.scale
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = LAND }
        val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = BORDER
            style = Paint.Style.STROKE
            strokeWidth = unitOf(width, height)
            strokeJoin = Paint.Join.ROUND
        }
        for (country in countries) {
            val path = Path().apply { fillType = Path.FillType.EVEN_ODD }
            for (ring in country.rings) {
                if (ring.maxX < left || ring.minX > right || ring.maxY < top || ring.minY > bottom) continue
                for (i in ring.xy.indices step 2) {
                    val x = (ring.xy[i] * view.scale - view.originX).toFloat()
                    val y = (ring.xy[i + 1] * view.scale - view.originY).toFloat()
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                path.close()
            }
            if (path.isEmpty) continue
            canvas.drawPath(path, fill)
            canvas.drawPath(path, line)
        }
    }

    private fun drawRoutes(canvas: Canvas, view: MapView, routes: List<List<GeoPoint>>) {
        val unit = unitOf(canvas.width, canvas.height)
        val paths = routes.filter { it.size >= 2 }.map { route ->
            Path().apply {
                route.forEachIndexed { i, point ->
                    val x = view.x(point.longitude)
                    val y = view.y(point.latitude)
                    if (i == 0) moveTo(x, y) else lineTo(x, y)
                }
            }
        }
        // A lone route can be bold; hundreds of them would merge into a blot.
        val lineWidth = if (paths.size <= FEW_ROUTES) 4f else 2.6f
        fun stroke(color: Int, width: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            style = Paint.Style.STROKE
            strokeWidth = width * unit
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        // The glow goes under every line, so one route never dims another.
        val glow = stroke(AMBER_GLOW, lineWidth * 2.6f)
        val line = stroke(AMBER_LINE, lineWidth)
        paths.forEach { canvas.drawPath(it, glow) }
        paths.forEach { canvas.drawPath(it, line) }
    }

    private fun drawPlaces(
        canvas: Canvas, view: MapView, model: ShareImageModel, area: RectF, taken: MutableList<RectF>
    ) {
        val unit = unitOf(canvas.width, canvas.height)
        val text = text(21 * unit, WHITE).apply { setShadowLayer(4 * unit, 0f, 0f, SEA) }
        val dot = Paint(Paint.ANTI_ALIAS_FLAG)
        val radius = 8 * unit
        val marked = mutableListOf<Pair<Float, Float>>()

        for (place in model.places) {
            if (marked.size == MAX_PLACES) break
            val x = view.x(place.point.longitude)
            val y = view.y(place.point.latitude)
            val spot = RectF(x - radius, y - radius, x + radius, y + radius)
            val isEnd = model.places.size <= 2
            if (!isEnd && (!area.contains(spot) || taken.any { RectF.intersects(it, spot) })) continue

            val name = if (model.showPlaces) place.name else ""
            var label: RectF? = null
            if (name.isNotEmpty()) {
                val w = text.measureText(name)
                val h = text.textSize
                val gap = radius + 6 * unit
                label = listOf(
                    RectF(x + gap, y - h / 2, x + gap + w, y + h / 2),
                    RectF(x - gap - w, y - h / 2, x - gap, y + h / 2),
                    RectF(x - w / 2, y + gap, x + w / 2, y + gap + h),
                    RectF(x - w / 2, y - gap - h, x + w / 2, y - gap)
                ).firstOrNull { box -> area.contains(box) && taken.none { RectF.intersects(it, box) } }
                if (label == null && !isEnd) continue
            }

            canvas.drawCircle(x, y, radius, dot.apply { color = WHITE })
            canvas.drawCircle(x, y, radius * 0.68f, dot.apply { color = SEA })
            canvas.drawCircle(x, y, radius * 0.45f, dot.apply { color = AMBER })
            label?.let { canvas.drawText(name, it.left, it.bottom - text.descent() * 0.8f, text) }
            marked += x to y
            taken += spot
            label?.let { taken += it }
        }
    }

    private fun drawCountryNames(
        canvas: Canvas, view: MapView, locale: Locale, area: RectF,
        countries: List<CountryShape>, taken: List<RectF>
    ) {
        val unit = unitOf(canvas.width, canvas.height)
        val text = text(17 * unit, FAINT)
        val zoom = log2(view.scale) - LABEL_ZOOM_MARGIN
        for (country in countries) {
            val iso = country.isoCode ?: continue
            if (country.labelZoom > zoom) continue
            val name = Locale.Builder().setRegion(iso).build().getDisplayCountry(locale).uppercase(locale)
            val x = view.x(country.label.longitude)
            val y = view.y(country.label.latitude)
            val halfWidth = text.measureText(name) / 2
            val box = RectF(x - halfWidth, y - text.textSize, x + halfWidth, y)
            if (!area.contains(box) || taken.any { RectF.intersects(it, box) }) continue
            canvas.drawText(name, box.left, box.bottom, text)
        }
    }

    // endregion

    // region Car

    private fun drawCar(
        canvas: Canvas, car: ShareImageModel.Car, area: RectF, format: ShareFormat
    ) {
        val unit = unitOf(canvas.width, canvas.height)
        val side = 40 * unit
        val headlineRoom = if (car.headline != null) 120 * unit else 30 * unit
        val below = RectF(side, 170 * unit, area.right - side, area.bottom - headlineRoom)
        // A square full of figures leaves no height under the title, but plenty beside it.
        val isBeside = below.height() < 200 * unit
        val room = if (isBeside) {
            RectF(area.width() * 0.42f, 40 * unit, area.right - side, area.bottom - side)
        } else {
            below
        }

        // A dark car on a dark background needs light behind it to have an outline.
        val glow = Paint().apply {
            shader = RadialGradient(
                room.centerX(), room.centerY(), area.width() * 0.7f, GLOW, SEA, Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, canvas.width.toFloat(), canvas.height.toFloat(), glow)

        car.image?.let { image ->
            val visible = visibleBounds(image)
            val scale = min(room.width() / visible.width(), room.height() / visible.height())
                .coerceAtMost(MAX_CAR_SCALE)
            val halfWidth = visible.width() * scale / 2
            val halfHeight = visible.height() * scale / 2
            val target = RectF(
                room.centerX() - halfWidth, room.centerY() - halfHeight,
                room.centerX() + halfWidth, room.centerY() + halfHeight
            )
            canvas.drawBitmap(image, visible, target, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
        }

        car.headline?.let { headline ->
            val paint = text((if (isBeside) 64 else 84) * unit, WHITE).fitted(headline, room.width())
            val x = if (isBeside || format == ShareFormat.LANDSCAPE) side else area.centerX() - paint.measureText(headline) / 2
            canvas.drawText(headline, x, area.bottom - 44 * unit, paint)
        }
    }

    /** The renders leave a different empty margin around each model. */
    private fun visibleBounds(image: Bitmap): Rect {
        val pixels = IntArray(image.width * image.height)
        image.getPixels(pixels, 0, image.width, 0, 0, image.width, image.height)
        val bounds = Rect(image.width, image.height, 0, 0)
        pixels.forEachIndexed { i, pixel ->
            if (pixel ushr 24 > FAINT_SHADOW_ALPHA) {
                val x = i % image.width
                val y = i / image.width
                bounds.set(min(bounds.left, x), min(bounds.top, y), max(bounds.right, x + 1), max(bounds.bottom, y + 1))
            }
        }
        return if (bounds.isEmpty) Rect(0, 0, image.width, image.height) else bounds
    }

    // endregion

    // region Title, panel and credits

    /** Keeps the title readable over roads and borders. */
    private fun drawTitleShade(canvas: Canvas) {
        val height = 230 * unitOf(canvas.width, canvas.height)
        val paint = Paint().apply {
            shader = LinearGradient(0f, 0f, 0f, height, SHADE, SHADE and 0x00FFFFFF, Shader.TileMode.CLAMP)
        }
        canvas.drawRect(0f, 0f, canvas.width.toFloat(), height, paint)
    }

    private fun drawTitle(canvas: Canvas, model: ShareImageModel, area: RectF): RectF {
        val unit = unitOf(canvas.width, canvas.height)
        val left = 40 * unit
        val maxWidth = area.width() - 2 * left
        var baseline = 36 * unit
        var right = left
        fun line(content: String, size: Float, color: Int, advance: Float) {
            val paint = text(size * unit, color).fitted(content, maxWidth)
            baseline += advance * unit
            canvas.drawText(content, left, baseline, paint)
            right = max(right, left + paint.measureText(content))
        }
        model.overline?.let { line(it.uppercase(model.locale), 20f, AMBER, 20f) }
        line(model.title, 42f, WHITE, 44f)
        model.subtitle?.let { line(it, 20f, MUTED, 32f) }
        return RectF(0f, 0f, right + 12 * unit, baseline + 16 * unit)
    }

    private class Panel(
        val rect: RectF, val columns: Int, val rowHeight: Float, val padding: Float, val chartHeight: Float
    )

    private fun layOutPanel(model: ShareImageModel): Panel? {
        val count = model.figures.size
        if (count == 0 && model.chart == null) return null
        val width = model.format.widthPx.toFloat()
        val height = model.format.heightPx.toFloat()
        val unit = unitOf(model.format.widthPx, model.format.heightPx)
        val margin = 20 * unit
        val padding = 38 * unit
        val footer = if (model.appName != null) 24 * unit else 0f

        if (model.format == ShareFormat.LANDSCAPE) {
            val chartHeight = if (model.chart != null) 210 * unit else 0f
            val maxRows = if (model.chart != null) MAX_LANDSCAPE_ROWS - 3 else MAX_LANDSCAPE_ROWS
            val columns = if (count > maxRows) 2 else 1
            val rows = ceil(count / columns.toFloat()).coerceAtLeast(1f)
            val rect = RectF(width - 556 * unit, margin, width - margin, height - margin)
            val room = rect.height() - 2 * padding - footer - chartHeight
            return Panel(rect, columns, min(room / rows, 130 * unit), padding, chartHeight)
        }
        val columns = when {
            count <= 3 -> max(count, 1)
            count == 4 || model.format == ShareFormat.STORY -> 2
            else -> 3
        }
        val rows = ceil(count / columns.toFloat())
        val rowHeight = 92 * unit
        val chartHeight = if (model.chart != null) 150 * unit else 0f
        val panelHeight = chartHeight + rows * rowHeight + 2 * padding * 0.8f + footer
        val rect = RectF(margin, height - margin - panelHeight, width - margin, height - margin)
        return Panel(rect, columns, rowHeight, padding, chartHeight)
    }

    private fun drawPanel(canvas: Canvas, panel: Panel, model: ShareImageModel) {
        val unit = unitOf(canvas.width, canvas.height)
        val corner = 18 * unit
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = PANEL }
        canvas.drawRoundRect(panel.rect, corner, corner, paint)
        paint.apply { color = BORDER; style = Paint.Style.STROKE; strokeWidth = unit }
        canvas.drawRoundRect(panel.rect, corner, corner, paint)

        val isLandscape = model.format == ShareFormat.LANDSCAPE
        val gap = 20 * unit
        val cell = (panel.rect.width() - 2 * panel.padding - gap * (panel.columns - 1)) / panel.columns
        val size = (if (panel.columns == 1) 52 else 40) * unit
        // One size for every value: the longest decides, so the columns read as a set.
        val value = text(size, WHITE)
        model.figures.maxByOrNull { value.measureText(it.value) }?.let { value.fitted(it.value, cell) }
        val chartTop = panel.rect.top + if (isLandscape) panel.padding else panel.padding * 0.8f
        model.chart?.let { chart ->
            val area = RectF(
                panel.rect.left + panel.padding, chartTop,
                panel.rect.right - panel.padding, chartTop + panel.chartHeight - 26 * unit
            )
            drawChart(canvas, chart, area)
        }
        val top = chartTop + panel.chartHeight

        model.figures.forEachIndexed { i, figure ->
            val x = panel.rect.left + panel.padding + (i % panel.columns) * (cell + gap)
            val y = top + (i / panel.columns) * panel.rowHeight + size * 0.85f
            canvas.drawText(figure.value, x, y, value)
            val label = text(20 * unit, MUTED).fitted(figure.label, cell)
            canvas.drawText(figure.label, x, y + 30 * unit, label)
        }
    }

    private fun drawChart(canvas: Canvas, chart: ShareImageModel.Chart, area: RectF) {
        val unit = unitOf(canvas.width, canvas.height)
        val small = 16 * unit
        canvas.drawText(chart.label, area.left, area.top + small, text(18 * unit, MUTED))

        val step = area.width() / chart.bars.size
        val barWidth = min(step * 0.72f, 56 * unit)
        val base = area.bottom - small - 8 * unit
        val tallest = base - (area.top + small + 16 * unit)
        val peak = chart.bars.maxOf { it.value }.coerceAtLeast(1e-9)
        val bar = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = AMBER }
        val label = text(small, MUTED)
        chart.bars.maxByOrNull { label.measureText(it.label) }?.let { label.fitted(it.label, step * 0.95f) }
        label.textAlign = Paint.Align.CENTER

        chart.bars.forEachIndexed { i, (name, value) ->
            val center = area.left + step * (i + 0.5f)
            // An empty period keeps a sliver, so it reads as zero and not as missing.
            val height = (tallest * (value / peak)).toFloat().coerceAtLeast(2 * unit)
            val corner = min(3 * unit, height / 2)
            canvas.drawRoundRect(
                center - barWidth / 2, base - height, center + barWidth / 2, base, corner, corner, bar
            )
            canvas.drawText(name, center, area.bottom, label)
        }
    }

    /** OpenStreetMap's licence asks for its credit, so that one is not up to the user. */
    private fun drawCredits(
        canvas: Canvas, model: ShareImageModel, area: RectF, hasTiles: Boolean, isMapOnly: Boolean
    ) {
        val unit = unitOf(canvas.width, canvas.height)
        val small = text(16 * unit, MUTED).apply { setShadowLayer(3 * unit, 0f, 0f, SEA) }
        if (hasTiles) {
            canvas.drawText(OSM_CREDIT, 20 * unit, area.bottom - 14 * unit, small)
        }
        model.appName?.let { name ->
            val brand = text(18 * unit, MUTED).apply {
                textAlign = Paint.Align.RIGHT
                typeface = MEDIUM
            }
            val inset = if (isMapOnly) 20 * unit else 58 * unit
            val bottom = if (isMapOnly) 14 * unit else 44 * unit
            canvas.drawText(name, canvas.width - inset, canvas.height - bottom, brand)
        }
    }

    private fun text(size: Float, color: Int) =
        Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            textSize = size
            this.color = color
            typeface = REGULAR
        }

    private fun Paint.fitted(content: String, maxWidth: Float): Paint = apply {
        val width = measureText(content)
        if (width > maxWidth) textSize *= maxWidth / width
    }

    // endregion

    private companion object {
        /** Sizes are written for an image this many pixels on its short side. */
        const val REFERENCE_PX = 900f

        /** One unit of those sizes. Tall images are seen on phones, so they get larger text. */
        fun unitOf(width: Int, height: Int): Float {
            val enlarge = when {
                height > width * 1.5f -> 1.2f
                height > width -> 1.08f
                else -> 1f
            }
            return min(width, height) / REFERENCE_PX * enlarge
        }

        /** The picture is dense in pixels, which would pass for a closer look than it is. */
        const val LABEL_ZOOM_MARGIN = 2.2
        const val EQUATOR_KM = 40_075.0
        const val STREET_MAP_MAX_KM = 250.0
        const val MAX_ZOOM = 16
        const val MAX_PLACES = 7
        const val FEW_ROUTES = 12
        const val MAX_LANDSCAPE_ROWS = 7
        const val TILE_CONTRAST = 0.72f
        const val TILE_BRIGHTNESS = 204f
        const val OSM_CREDIT = "© OpenStreetMap contributors"

        val REGULAR: Typeface = Typeface.create("sans-serif", Typeface.NORMAL)
        val MEDIUM: Typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)

        const val SEA = 0xFF0A0D12.toInt()
        const val LAND = 0xFF1B232C.toInt()
        const val BORDER = 0xFF2E3A47.toInt()
        const val PANEL = 0xFF111821.toInt()
        const val SHADE = 0xD90A0D12.toInt()
        const val AMBER = 0xFFF2B344.toInt()
        const val AMBER_LINE = 0xD9F2B344.toInt()
        const val AMBER_GLOW = 0x33F2B344
        const val WHITE = 0xFFF7F8FA.toInt()
        const val MUTED = 0xFF98A2AE.toInt()
        const val FAINT = 0xFF5B6673.toInt()
        const val GLOW = 0xFF3A4856.toInt()

        /** The renders are 720 px wide; stretched further than this they look soft. */
        const val MAX_CAR_SCALE = 1.7f
        const val FAINT_SHADOW_ALPHA = 40
    }
}
