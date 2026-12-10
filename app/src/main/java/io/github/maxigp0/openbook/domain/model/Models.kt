package io.github.maxigp0.openbook.domain.model

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

@JvmInline
value class FolderId(val value: String)

@JvmInline
value class NotebookId(val value: String)

@JvmInline
value class PageId(val value: String)

@JvmInline
value class LayerId(val value: String)

@JvmInline
value class ElementId(val value: String)

@JvmInline
value class AssetHash(val value: String)

enum class Orientation { PORTRAIT, LANDSCAPE }

enum class PaperTemplate { PLAIN, RULED, GRID }

enum class Tool { PEN, HIGHLIGHTER, ERASER, LASSO, SHAPE, TEXT, IMAGE, HAND }

enum class Blend { SRC_OVER, MULTIPLY }

enum class TextAlign { LEFT, CENTER, RIGHT }

enum class ShapeType { LINE, RECTANGLE, ELLIPSE, TRIANGLE, ARROW }

enum class ElementType { STROKE, TEXT, IMAGE, PDF_CROP, SHAPE }

enum class ContactClass { PEN_TIP, FINGER, PALM, PALM_EDGE }

enum class DraftState { DURABLE, PROMOTED, FAILED }

data class Point(val x: Float, val y: Float) {
    operator fun plus(other: Point) = Point(x + other.x, y + other.y)

    operator fun minus(other: Point) = Point(x - other.x, y - other.y)

    fun distanceTo(other: Point): Float = hypot(x - other.x, y - other.y)
}

data class Rect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    init {
        require(left <= right) { "left must be <= right" }
        require(top <= bottom) { "top must be <= bottom" }
    }

    val width: Float get() = right - left
    val height: Float get() = bottom - top
    val center: Point get() = Point((left + right) / 2f, (top + bottom) / 2f)
    val isDegenerate: Boolean get() = width <= 0f || height <= 0f

    fun contains(point: Point, epsilon: Float = 0f): Boolean =
        point.x >= left - epsilon && point.x <= right + epsilon &&
            point.y >= top - epsilon && point.y <= bottom + epsilon

    fun contains(other: Rect): Boolean =
        other.left >= left && other.right <= right && other.top >= top && other.bottom <= bottom

    fun intersects(other: Rect): Boolean =
        left <= other.right && right >= other.left && top <= other.bottom && bottom >= other.top

    fun intersection(other: Rect): Rect? {
        val l = maxOf(left, other.left)
        val t = maxOf(top, other.top)
        val r = minOf(right, other.right)
        val b = minOf(bottom, other.bottom)
        return if (l <= r && t <= b) Rect(l, t, r, b) else null
    }

    fun union(other: Rect): Rect = Rect(
        minOf(left, other.left),
        minOf(top, other.top),
        maxOf(right, other.right),
        maxOf(bottom, other.bottom)
    )

    fun inset(dx: Float, dy: Float): Rect {
        val newLeft = minOf(left + dx, center.x)
        val newRight = maxOf(right - dx, center.x)
        val newTop = minOf(top + dy, center.y)
        val newBottom = maxOf(bottom - dy, center.y)
        return Rect(newLeft, newTop, newRight, newBottom)
    }

    fun translated(dx: Float, dy: Float): Rect = Rect(left + dx, top + dy, right + dx, bottom + dy)

    fun expanded(margin: Float): Rect = Rect(left - margin, top - margin, right + margin, bottom + margin)

    companion object {
        val EMPTY = Rect(0f, 0f, 0f, 0f)

        fun fromPoints(points: List<Point>): Rect {
            require(points.isNotEmpty()) { "points must not be empty" }
            var minX = points.first().x
            var minY = points.first().y
            var maxX = minX
            var maxY = minY
            for (point in points) {
                if (point.x < minX) minX = point.x
                if (point.y < minY) minY = point.y
                if (point.x > maxX) maxX = point.x
                if (point.y > maxY) maxY = point.y
            }
            return Rect(minX, minY, maxX, maxY)
        }
    }
}

/**
 * 2D affine matrix [a c tx; b d ty; 0 0 1]. Coordinates are page points.
 * [compose] returns this ∘ other: other is applied first, then this.
 */
data class Transform(
    val a: Float,
    val b: Float,
    val c: Float,
    val d: Float,
    val tx: Float,
    val ty: Float
) {
    fun map(point: Point): Point = Point(
        a * point.x + c * point.y + tx,
        b * point.x + d * point.y + ty
    )

    fun map(rect: Rect): Rect {
        val p1 = map(Point(rect.left, rect.top))
        val p2 = map(Point(rect.right, rect.top))
        val p3 = map(Point(rect.right, rect.bottom))
        val p4 = map(Point(rect.left, rect.bottom))
        return Rect.fromPoints(listOf(p1, p2, p3, p4))
    }

    fun compose(other: Transform): Transform = Transform(
        a = a * other.a + c * other.b,
        b = b * other.a + d * other.b,
        c = a * other.c + c * other.d,
        d = b * other.c + d * other.d,
        tx = a * other.tx + c * other.ty + tx,
        ty = b * other.tx + d * other.ty + ty
    )

    fun inverse(): Transform {
        val det = a * d - b * c
        require(abs(det) > 1e-6f) { "transform is not invertible" }
        val invA = d / det
        val invB = -b / det
        val invC = -c / det
        val invD = a / det
        val invTx = -(invA * tx + invC * ty)
        val invTy = -(invB * tx + invD * ty)
        return Transform(invA, invB, invC, invD, invTx, invTy)
    }

    fun hitTest(point: Point, localBounds: Rect): Boolean =
        localBounds.contains(inverse().map(point))

    val isIdentity: Boolean
        get() = this == IDENTITY

    fun approxEquals(other: Transform, epsilon: Float = 1e-4f): Boolean =
        abs(a - other.a) <= epsilon && abs(b - other.b) <= epsilon &&
            abs(c - other.c) <= epsilon && abs(d - other.d) <= epsilon &&
            abs(tx - other.tx) <= epsilon && abs(ty - other.ty) <= epsilon

    companion object {
        val IDENTITY = Transform(1f, 0f, 0f, 1f, 0f, 0f)

        fun translation(dx: Float, dy: Float) = Transform(1f, 0f, 0f, 1f, dx, dy)

        fun scale(sx: Float, sy: Float) = Transform(sx, 0f, 0f, sy, 0f, 0f)

        fun rotation(degrees: Float): Transform {
            val radians = Math.toRadians(degrees.toDouble())
            val cosValue = cos(radians).toFloat()
            val sinValue = sin(radians).toFloat()
            return Transform(cosValue, sinValue, -sinValue, cosValue, 0f, 0f)
        }

        fun rotationAround(degrees: Float, center: Point): Transform =
            translation(center.x, center.y)
                .compose(rotation(degrees))
                .compose(translation(-center.x, -center.y))

        fun scaleAround(sx: Float, sy: Float, center: Point): Transform =
            translation(center.x, center.y)
                .compose(scale(sx, sy))
                .compose(translation(-center.x, -center.y))
    }
}

data class PageSize(
    val widthMm: Float,
    val heightMm: Float,
    val dpi: Int = 72,
    val orientation: Orientation = Orientation.PORTRAIT
) {
    init {
        require(widthMm > 0f) { "widthMm must be positive" }
        require(heightMm > 0f) { "heightMm must be positive" }
        require(dpi > 0) { "dpi must be positive" }
    }

    val widthPt: Float
        get() = (if (orientation == Orientation.PORTRAIT) widthMm else heightMm) * PT_PER_MM

    val heightPt: Float
        get() = (if (orientation == Orientation.PORTRAIT) heightMm else widthMm) * PT_PER_MM

    val widthPx: Int get() = (widthPt * dpi / 72f).roundToInt()

    val heightPx: Int get() = (heightPt * dpi / 72f).roundToInt()

    companion object {
        const val PT_PER_MM = 72f / 25.4f
        val A4 = PageSize(210f, 297f, 72, Orientation.PORTRAIT)
        val A4_LANDSCAPE = PageSize(210f, 297f, 72, Orientation.LANDSCAPE)
        val LETTER = PageSize(215.9f, 279.4f, 72, Orientation.PORTRAIT)
    }
}

data class Folder(
    val id: FolderId,
    val name: String,
    val color: Int,
    val position: Int,
    val createdAt: Long,
    val updatedAt: Long
)

data class Notebook(
    val id: NotebookId,
    val folderId: FolderId?,
    val title: String,
    val color: Int,
    val cover: String?,
    val position: Int,
    val defaultTemplate: PaperTemplate,
    val pageSize: PageSize,
    val createdAt: Long,
    val updatedAt: Long,
    val deletedAt: Long? = null
)

data class PageBackground(
    val assetHash: AssetHash,
    val pageIndex: Int,
    val crop: PdfCrop?
)

data class Page(
    val id: PageId,
    val notebookId: NotebookId,
    val position: Int,
    val template: PaperTemplate,
    val paperColor: Int,
    val background: PageBackground?,
    val createdAt: Long,
    val updatedAt: Long
)

data class Layer(
    val id: LayerId,
    val pageId: PageId,
    val position: Int,
    val name: String,
    val visible: Boolean,
    val opacity: Float,
    val createdAt: Long,
    val updatedAt: Long
) {
    init {
        require(opacity in 0f..1f) { "opacity must be in [0,1]" }
    }
}

data class StrokeStyle(
    val color: Int,
    val widthPt: Float,
    val alpha: Int = 255,
    val blend: Blend = Blend.SRC_OVER
) {
    init {
        require(widthPt > 0f) { "widthPt must be positive" }
        require(alpha in 0..255) { "alpha must be in [0,255]" }
    }

    val isHighlighter: Boolean get() = blend == Blend.MULTIPLY

    companion object {
        fun highlighter(color: Int = 0x66F7D154, widthPt: Float = 14f): StrokeStyle =
            StrokeStyle(color, widthPt, alpha = 128, blend = Blend.MULTIPLY)
    }
}

data class TextStyle(
    val font: String = "NotoSans-Regular",
    val sizePt: Float = 11f,
    val color: Int = 0xFF000000.toInt(),
    val align: TextAlign = TextAlign.LEFT
) {
    init {
        require(sizePt > 0f) { "sizePt must be positive" }
    }
}

data class ImageStyle(val alpha: Int = 255) {
    init {
        require(alpha in 0..255) { "alpha must be in [0,255]" }
    }
}

data class ShapeStyle(
    val color: Int,
    val widthPt: Float,
    val fillColor: Int? = null
) {
    init {
        require(widthPt > 0f) { "widthPt must be positive" }
    }
}

sealed interface Element {
    val id: ElementId
    val pageId: PageId
    val layerId: LayerId
    val position: Int
    val transform: Transform
    val createdAt: Long
    val updatedAt: Long
    val type: ElementType

    val bounds: Rect

    val localBounds: Rect
}

data class StrokeElement(
    override val id: ElementId,
    override val pageId: PageId,
    override val layerId: LayerId,
    override val position: Int,
    val style: StrokeStyle,
    override val transform: Transform,
    val points: List<Point>,
    override val createdAt: Long,
    override val updatedAt: Long
) : Element {
    override val type: ElementType get() = ElementType.STROKE
    override val localBounds: Rect get() = Rect.fromPoints(points)
    override val bounds: Rect get() = transform.map(localBounds)
}

data class TextElement(
    override val id: ElementId,
    override val pageId: PageId,
    override val layerId: LayerId,
    override val position: Int,
    val text: String,
    val style: TextStyle,
    val box: Rect,
    override val transform: Transform,
    override val createdAt: Long,
    override val updatedAt: Long
) : Element {
    override val type: ElementType get() = ElementType.TEXT
    override val localBounds: Rect get() = box
    override val bounds: Rect get() = transform.map(box)
}

data class ImageElement(
    override val id: ElementId,
    override val pageId: PageId,
    override val layerId: LayerId,
    override val position: Int,
    val assetHash: AssetHash,
    val crop: Rect?,
    val style: ImageStyle,
    val frame: Rect,
    override val transform: Transform,
    override val createdAt: Long,
    override val updatedAt: Long
) : Element {
    override val type: ElementType get() = ElementType.IMAGE
    override val localBounds: Rect get() = frame
    override val bounds: Rect get() = transform.map(frame)
}

data class PdfCropElement(
    override val id: ElementId,
    override val pageId: PageId,
    override val layerId: LayerId,
    override val position: Int,
    val assetHash: AssetHash,
    val pageIndex: Int,
    val crop: PdfCrop,
    val style: ImageStyle,
    val frame: Rect,
    override val transform: Transform,
    override val createdAt: Long,
    override val updatedAt: Long
) : Element {
    override val type: ElementType get() = ElementType.PDF_CROP
    override val localBounds: Rect get() = frame
    override val bounds: Rect get() = transform.map(frame)
}

data class ShapeElement(
    override val id: ElementId,
    override val pageId: PageId,
    override val layerId: LayerId,
    override val position: Int,
    val shape: ShapeType,
    val rect: Rect,
    val style: ShapeStyle,
    override val transform: Transform,
    override val createdAt: Long,
    override val updatedAt: Long
) : Element {
    override val type: ElementType get() = ElementType.SHAPE
    override val localBounds: Rect get() = rect
    override val bounds: Rect get() = transform.map(rect)
}

data class PageAnchor(val pageId: PageId, val offsetPx: Float)

data class ClassStats(
    val count: Int,
    val min: Float,
    val median: Float,
    val p95: Float,
    val max: Float
) {
    init {
        require(count > 0) { "count must be positive" }
        require(min <= median) { "min must be <= median" }
        require(median <= p95) { "median must be <= p95" }
        require(p95 <= max) { "p95 must be <= max" }
    }

    companion object {
        fun of(values: List<Float>): ClassStats? {
            if (values.isEmpty()) return null
            val sorted = values.sorted()
            val middle = sorted.size / 2
            val median = if (sorted.size % 2 == 0) {
                (sorted[middle - 1] + sorted[middle]) / 2f
            } else {
                sorted[middle]
            }
            val p95Index = (ceil(sorted.size * 0.95).toInt() - 1).coerceIn(0, sorted.size - 1)
            return ClassStats(
                count = sorted.size,
                min = sorted.first(),
                median = median,
                p95 = sorted[p95Index],
                max = sorted.last()
            )
        }
    }
}

data class ClassProtector(val contactClass: ContactClass, val protector: Boolean)

data class CalibrationRecord(
    val id: Long,
    val sessionId: String,
    val createdAt: Long,
    val deviceModel: String,
    val penDesc: String,
    val sampleCount: Int,
    val classStats: Map<ClassProtector, ClassStats>,
    val acceptThreshold: Float,
    val rejectThreshold: Float,
    val gap: Float,
    val gloveMode: Boolean,
    val appBuild: String
) {
    init {
        require(acceptThreshold in 0f..1f) { "acceptThreshold must be in [0,1]" }
        require(rejectThreshold in 0f..1f) { "rejectThreshold must be in [0,1]" }
        require(gap >= 0f) { "gap must be non-negative" }
    }
}

data class CalibrationSample(
    val id: Long,
    val sessionId: String,
    val contactClass: ContactClass,
    val size: Float,
    val major: Float?,
    val minor: Float?,
    val protector: Boolean,
    val timestamp: Long
) {
    init {
        require(size in 0f..1f) { "size must be in [0,1]" }
    }
}

data class DraftStroke(
    val id: String,
    val pageId: PageId,
    val layerId: LayerId,
    val sequence: Long,
    val position: Int,
    val transform: Transform,
    val points: List<Point>,
    val style: StrokeStyle,
    val createdAt: Long,
    val updatedAt: Long
)

data class PendingStroke(
    val id: String,
    val pageId: PageId,
    val layerId: LayerId,
    val sequence: Long,
    val points: List<Point>,
    val style: StrokeStyle,
    val state: DraftState
)
