package io.github.maxigp0.openbook.data.db

import android.content.ContentValues
import android.database.Cursor
import io.github.maxigp0.openbook.data.backup.Checksums
import io.github.maxigp0.openbook.domain.model.AssetHash
import io.github.maxigp0.openbook.domain.model.Blend
import io.github.maxigp0.openbook.domain.model.CalibrationRecord
import io.github.maxigp0.openbook.domain.model.CalibrationSample
import io.github.maxigp0.openbook.domain.model.ClassProtector
import io.github.maxigp0.openbook.domain.model.ClassStats
import io.github.maxigp0.openbook.domain.model.ContactClass
import io.github.maxigp0.openbook.domain.model.DraftStroke
import io.github.maxigp0.openbook.domain.model.Element
import io.github.maxigp0.openbook.domain.model.ElementId
import io.github.maxigp0.openbook.domain.model.ElementType
import io.github.maxigp0.openbook.domain.model.Folder
import io.github.maxigp0.openbook.domain.model.FolderId
import io.github.maxigp0.openbook.domain.model.ImageElement
import io.github.maxigp0.openbook.domain.model.ImageStyle
import io.github.maxigp0.openbook.domain.model.Layer
import io.github.maxigp0.openbook.domain.model.LayerId
import io.github.maxigp0.openbook.domain.model.Notebook
import io.github.maxigp0.openbook.domain.model.NotebookId
import io.github.maxigp0.openbook.domain.model.Orientation
import io.github.maxigp0.openbook.domain.model.Page
import io.github.maxigp0.openbook.domain.model.PageBackground
import io.github.maxigp0.openbook.domain.model.PageId
import io.github.maxigp0.openbook.domain.model.PageSize
import io.github.maxigp0.openbook.domain.model.PaperTemplate
import io.github.maxigp0.openbook.domain.model.PdfCrop
import io.github.maxigp0.openbook.domain.model.PdfCropElement
import io.github.maxigp0.openbook.domain.model.Point
import io.github.maxigp0.openbook.domain.model.Rect
import io.github.maxigp0.openbook.domain.model.ShapeElement
import io.github.maxigp0.openbook.domain.model.ShapeStyle
import io.github.maxigp0.openbook.domain.model.ShapeType
import io.github.maxigp0.openbook.domain.model.StrokeElement
import io.github.maxigp0.openbook.domain.model.StrokeStyle
import io.github.maxigp0.openbook.domain.model.TextAlign
import io.github.maxigp0.openbook.domain.model.TextElement
import io.github.maxigp0.openbook.domain.model.TextStyle
import io.github.maxigp0.openbook.domain.model.Transform
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.float
import kotlinx.serialization.json.int
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets

data class AssetRecord(
    val hash: AssetHash,
    val mime: String,
    val byteSize: Long,
    val createdAt: Long
)

class ElementCorruptionException(
    val elementId: String,
    val expectedCrc: Long,
    val actualCrc: Long
) : IllegalStateException("CRC mismatch for element $elementId: expected $expectedCrc, got $actualCrc")

/**
 * Converts domain models to/from SQLite rows. Style/transform/payload formats
 * are centralized here (Appendix A.3). A CRC mismatch is surfaced, never
 * silently ignored.
 */
object EntityMappers {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    fun folderToValues(folder: Folder): ContentValues = ContentValues().apply {
        put("id", folder.id.value)
        put("name", folder.name)
        put("color", folder.color)
        put("position", folder.position)
        put("created_at", folder.createdAt)
        put("updated_at", folder.updatedAt)
    }

    fun folderFromCursor(cursor: Cursor): Folder = Folder(
        id = FolderId(cursor.string("id")),
        name = cursor.string("name"),
        color = cursor.int("color"),
        position = cursor.int("position"),
        createdAt = cursor.long("created_at"),
        updatedAt = cursor.long("updated_at")
    )

    fun notebookToValues(notebook: Notebook): ContentValues = ContentValues().apply {
        put("id", notebook.id.value)
        if (notebook.folderId == null) putNull("folder_id") else put("folder_id", notebook.folderId.value)
        put("title", notebook.title)
        put("color", notebook.color)
        if (notebook.cover == null) putNull("cover") else put("cover", notebook.cover)
        put("position", notebook.position)
        put("default_template", notebook.defaultTemplate.name.lowercase())
        put("page_width_mm", notebook.pageSize.widthMm)
        put("page_height_mm", notebook.pageSize.heightMm)
        put("page_dpi", notebook.pageSize.dpi)
        put("orientation", notebook.pageSize.orientation.name.lowercase())
        put("created_at", notebook.createdAt)
        put("updated_at", notebook.updatedAt)
        if (notebook.deletedAt == null) putNull("deleted_at") else put("deleted_at", notebook.deletedAt)
    }

    fun notebookFromCursor(cursor: Cursor): Notebook = Notebook(
        id = NotebookId(cursor.string("id")),
        folderId = cursor.stringOrNull("folder_id")?.let { FolderId(it) },
        title = cursor.string("title"),
        color = cursor.int("color"),
        cover = cursor.stringOrNull("cover"),
        position = cursor.int("position"),
        defaultTemplate = enum(cursor.string("default_template"), PaperTemplate.RULED),
        pageSize = PageSize(
            widthMm = cursor.float("page_width_mm"),
            heightMm = cursor.float("page_height_mm"),
            dpi = cursor.int("page_dpi"),
            orientation = enum(cursor.string("orientation"), Orientation.PORTRAIT)
        ),
        createdAt = cursor.long("created_at"),
        updatedAt = cursor.long("updated_at"),
        deletedAt = cursor.longOrNull("deleted_at")
    )

    fun pageToValues(page: Page): ContentValues = ContentValues().apply {
        put("id", page.id.value)
        put("notebook_id", page.notebookId.value)
        put("position", page.position)
        put("template", page.template.name.lowercase())
        put("paper_color", page.paperColor)
        val background = page.background
        if (background == null) {
            putNull("background_asset_id")
            putNull("background_page_index")
            putNull("background_crop")
            put("background_rotation", 0)
        } else {
            put("background_asset_id", background.assetHash.value)
            put("background_page_index", background.pageIndex)
            put("background_crop", background.crop?.let { encodeRect(it.left, it.top, it.right, it.bottom) })
            put("background_rotation", background.crop?.rotation ?: 0)
        }
        put("created_at", page.createdAt)
        put("updated_at", page.updatedAt)
    }

    fun pageFromCursor(cursor: Cursor): Page {
        val asset = cursor.stringOrNull("background_asset_id")
        val background = if (asset == null) {
            null
        } else {
            val cropJson = cursor.stringOrNull("background_crop")
            val rotation = cursor.int("background_rotation")
            val crop = cropJson?.let {
                val rect = decodeRect(it)
                PdfCrop(rect.left, rect.top, rect.right, rect.bottom, rotation)
            }
            PageBackground(
                assetHash = AssetHash(asset),
                pageIndex = cursor.intOrNull("background_page_index") ?: 0,
                crop = crop
            )
        }
        return Page(
            id = PageId(cursor.string("id")),
            notebookId = NotebookId(cursor.string("notebook_id")),
            position = cursor.int("position"),
            template = enum(cursor.string("template"), PaperTemplate.PLAIN),
            paperColor = cursor.int("paper_color"),
            background = background,
            createdAt = cursor.long("created_at"),
            updatedAt = cursor.long("updated_at")
        )
    }

    fun layerToValues(layer: Layer): ContentValues = ContentValues().apply {
        put("id", layer.id.value)
        put("page_id", layer.pageId.value)
        put("position", layer.position)
        put("name", layer.name)
        put("visible", if (layer.visible) 1 else 0)
        put("opacity", layer.opacity)
        put("created_at", layer.createdAt)
        put("updated_at", layer.updatedAt)
    }

    fun layerFromCursor(cursor: Cursor): Layer = Layer(
        id = LayerId(cursor.string("id")),
        pageId = PageId(cursor.string("page_id")),
        position = cursor.int("position"),
        name = cursor.string("name"),
        visible = cursor.int("visible") != 0,
        opacity = cursor.float("opacity"),
        createdAt = cursor.long("created_at"),
        updatedAt = cursor.long("updated_at")
    )

    fun elementToValues(element: Element): ContentValues {
        val type = dbType(element)
        val style = encodeStyle(element)
        val transform = encodeTransform(element.transform)
        val payload = encodePayload(element)
        val crc = Checksums.crc32(
            type.toByteArray(StandardCharsets.UTF_8),
            style.toByteArray(StandardCharsets.UTF_8),
            transform.toByteArray(StandardCharsets.UTF_8),
            payload
        )
        return ContentValues().apply {
            put("id", element.id.value)
            put("page_id", element.pageId.value)
            put("layer_id", element.layerId.value)
            put("position", element.position)
            put("type", type)
            put("style", style)
            put("transform", transform)
            put("payload", payload)
            put("payload_crc32", crc)
            put("created_at", element.createdAt)
            put("updated_at", element.updatedAt)
        }
    }

    fun elementFromCursor(cursor: Cursor, verifyCrc: Boolean = true): Element {
        val id = cursor.string("id")
        val pageId = PageId(cursor.string("page_id"))
        val layerId = LayerId(cursor.string("layer_id"))
        val position = cursor.int("position")
        val type = cursor.string("type")
        val styleJson = cursor.string("style")
        val transformJson = cursor.string("transform")
        val payload = cursor.blob("payload")
        val expectedCrc = cursor.long("payload_crc32")
        val actualCrc = Checksums.crc32(
            type.toByteArray(StandardCharsets.UTF_8),
            styleJson.toByteArray(StandardCharsets.UTF_8),
            transformJson.toByteArray(StandardCharsets.UTF_8),
            payload
        )
        if (verifyCrc && actualCrc != expectedCrc) {
            throw ElementCorruptionException(id, expectedCrc, actualCrc)
        }
        val transform = decodeTransform(transformJson)
        val createdAt = cursor.long("created_at")
        val updatedAt = cursor.long("updated_at")
        val elementId = ElementId(id)

        return when (type) {
            "stroke" -> StrokeElement(
                id = elementId,
                pageId = pageId,
                layerId = layerId,
                position = position,
                style = decodeStrokeStyle(styleJson),
                transform = transform,
                points = decodePoints(payload),
                createdAt = createdAt,
                updatedAt = updatedAt
            )

            "text" -> {
                val payloadJson = parseObject(payload)
                TextElement(
                    id = elementId,
                    pageId = pageId,
                    layerId = layerId,
                    position = position,
                    text = payloadJson["text"]?.jsonPrimitive?.content.orEmpty(),
                    style = decodeTextStyle(styleJson),
                    box = decodeRect(payloadJson["box"]?.jsonPrimitive?.content ?: "[]"),
                    transform = transform,
                    createdAt = createdAt,
                    updatedAt = updatedAt
                )
            }

            "image" -> {
                val payloadJson = parseObject(payload)
                ImageElement(
                    id = elementId,
                    pageId = pageId,
                    layerId = layerId,
                    position = position,
                    assetHash = AssetHash(payloadJson["assetHash"]!!.jsonPrimitive.content),
                    crop = payloadJson["crop"]?.jsonPrimitive?.content?.let(::decodeRect),
                    style = decodeImageStyle(styleJson),
                    frame = decodeRect(payloadJson["frame"]!!.jsonPrimitive.content),
                    transform = transform,
                    createdAt = createdAt,
                    updatedAt = updatedAt
                )
            }

            "pdf_crop" -> {
                val payloadJson = parseObject(payload)
                val cropRect = decodeRect(payloadJson["crop"]!!.jsonPrimitive.content)
                PdfCropElement(
                    id = elementId,
                    pageId = pageId,
                    layerId = layerId,
                    position = position,
                    assetHash = AssetHash(payloadJson["assetHash"]!!.jsonPrimitive.content),
                    pageIndex = payloadJson["pageIndex"]!!.jsonPrimitive.int,
                    crop = PdfCrop(
                        cropRect.left,
                        cropRect.top,
                        cropRect.right,
                        cropRect.bottom,
                        payloadJson["rotation"]?.jsonPrimitive?.int ?: 0
                    ),
                    style = decodeImageStyle(styleJson),
                    frame = decodeRect(payloadJson["frame"]!!.jsonPrimitive.content),
                    transform = transform,
                    createdAt = createdAt,
                    updatedAt = updatedAt
                )
            }

            "shape" -> {
                val payloadJson = parseObject(payload)
                ShapeElement(
                    id = elementId,
                    pageId = pageId,
                    layerId = layerId,
                    position = position,
                    shape = ShapeType.valueOf(
                        payloadJson["shape"]!!.jsonPrimitive.content.uppercase()
                    ),
                    rect = decodeRect(payloadJson["rect"]!!.jsonPrimitive.content),
                    style = decodeShapeStyle(styleJson),
                    transform = transform,
                    createdAt = createdAt,
                    updatedAt = updatedAt
                )
            }

            else -> throw IllegalArgumentException("Unknown element type $type")
        }
    }

    fun draftToValues(draft: DraftStroke): ContentValues = ContentValues().apply {
        put("id", draft.id)
        put("page_id", draft.pageId.value)
        put("layer_id", draft.layerId.value)
        put("sequence", draft.sequence)
        put("position", draft.position)
        put("transform", encodeTransform(draft.transform))
        put("points", encodePoints(draft.points))
        put("style", encodeStrokeStyle(draft.style))
        put("created_at", draft.createdAt)
        put("updated_at", draft.updatedAt)
    }

    fun draftFromCursor(cursor: Cursor): DraftStroke = DraftStroke(
        id = cursor.string("id"),
        pageId = PageId(cursor.string("page_id")),
        layerId = LayerId(cursor.string("layer_id")),
        sequence = cursor.long("sequence"),
        position = cursor.int("position"),
        transform = decodeTransform(cursor.string("transform")),
        points = decodePoints(cursor.blob("points")),
        style = decodeStrokeStyle(cursor.string("style")),
        createdAt = cursor.long("created_at"),
        updatedAt = cursor.long("updated_at")
    )

    fun assetToValues(asset: AssetRecord): ContentValues = ContentValues().apply {
        put("hash", asset.hash.value)
        put("mime", asset.mime)
        put("byte_size", asset.byteSize)
        put("created_at", asset.createdAt)
    }

    fun assetFromCursor(cursor: Cursor): AssetRecord = AssetRecord(
        hash = AssetHash(cursor.string("hash")),
        mime = cursor.string("mime"),
        byteSize = cursor.long("byte_size"),
        createdAt = cursor.long("created_at")
    )

    fun calibrationToValues(record: CalibrationRecord): ContentValues = ContentValues().apply {
        put("session_id", record.sessionId)
        put("created_at", record.createdAt)
        put("device_model", record.deviceModel)
        put("pen_desc", record.penDesc)
        put("sample_count", record.sampleCount)
        put("class_stats", encodeClassStats(record.classStats))
        put("accept_threshold", record.acceptThreshold)
        put("reject_threshold", record.rejectThreshold)
        put("gap", record.gap)
        put("glove_mode", if (record.gloveMode) 1 else 0)
        put("app_build", record.appBuild)
    }

    fun calibrationFromCursor(cursor: Cursor): CalibrationRecord = CalibrationRecord(
        id = cursor.long("id"),
        sessionId = cursor.string("session_id"),
        createdAt = cursor.long("created_at"),
        deviceModel = cursor.string("device_model"),
        penDesc = cursor.string("pen_desc"),
        sampleCount = cursor.int("sample_count"),
        classStats = decodeClassStats(cursor.string("class_stats")),
        acceptThreshold = cursor.float("accept_threshold"),
        rejectThreshold = cursor.float("reject_threshold"),
        gap = cursor.float("gap"),
        gloveMode = cursor.int("glove_mode") != 0,
        appBuild = cursor.string("app_build")
    )

    fun calibrationSampleToValues(sample: CalibrationSample): ContentValues = ContentValues().apply {
        put("session_id", sample.sessionId)
        put("contact_class", sample.contactClass.name.lowercase())
        put("size", sample.size)
        if (sample.major == null) putNull("major") else put("major", sample.major)
        if (sample.minor == null) putNull("minor") else put("minor", sample.minor)
        put("protector", if (sample.protector) 1 else 0)
        put("timestamp", sample.timestamp)
    }

    fun calibrationSampleFromCursor(cursor: Cursor): CalibrationSample = CalibrationSample(
        id = cursor.long("id"),
        sessionId = cursor.string("session_id"),
        contactClass = enum(cursor.string("contact_class"), ContactClass.PEN_TIP),
        size = cursor.float("size"),
        major = cursor.floatOrNull("major"),
        minor = cursor.floatOrNull("minor"),
        protector = cursor.int("protector") != 0,
        timestamp = cursor.long("timestamp")
    )

    fun encodeRect(rect: Rect): String = encodeRect(rect.left, rect.top, rect.right, rect.bottom)

    fun encodeRect(left: Float, top: Float, right: Float, bottom: Float): String =
        buildJsonArray {
            add(JsonPrimitive(left))
            add(JsonPrimitive(top))
            add(JsonPrimitive(right))
            add(JsonPrimitive(bottom))
        }.toString()

    fun decodeRect(value: String): Rect {
        val array = json.parseToJsonElement(value).jsonArray
        require(array.size == 4) { "rect must have 4 values" }
        return Rect(
            array[0].jsonPrimitive.float,
            array[1].jsonPrimitive.float,
            array[2].jsonPrimitive.float,
            array[3].jsonPrimitive.float
        )
    }

    fun encodeTransform(transform: Transform): String = buildJsonArray {
        add(JsonPrimitive(transform.a))
        add(JsonPrimitive(transform.b))
        add(JsonPrimitive(transform.c))
        add(JsonPrimitive(transform.d))
        add(JsonPrimitive(transform.tx))
        add(JsonPrimitive(transform.ty))
    }.toString()

    fun decodeTransform(value: String): Transform {
        val array = json.parseToJsonElement(value).jsonArray
        require(array.size == 6) { "transform must have 6 values" }
        return Transform(
            a = array[0].jsonPrimitive.float,
            b = array[1].jsonPrimitive.float,
            c = array[2].jsonPrimitive.float,
            d = array[3].jsonPrimitive.float,
            tx = array[4].jsonPrimitive.float,
            ty = array[5].jsonPrimitive.float
        )
    }

    fun encodePoints(points: List<Point>): ByteArray {
        val buffer = ByteBuffer.allocate(5 + points.size * 8).order(ByteOrder.LITTLE_ENDIAN)
        buffer.put(1)
        buffer.putInt(points.size)
        points.forEach {
            buffer.putFloat(it.x)
            buffer.putFloat(it.y)
        }
        return buffer.array()
    }

    fun decodePoints(payload: ByteArray): List<Point> {
        val buffer = ByteBuffer.wrap(payload).order(ByteOrder.LITTLE_ENDIAN)
        require(buffer.remaining() >= 5) { "stroke payload too short" }
        val version = buffer.get().toInt()
        require(version == 1) { "unsupported stroke payload version $version" }
        val count = buffer.int
        require(count in 0..100_000) { "invalid point count $count" }
        require(buffer.remaining() >= count * 8) { "stroke payload truncated" }
        return List(count) { Point(buffer.float, buffer.float) }
    }

    private fun encodeStyle(element: Element): String = when (element) {
        is StrokeElement -> encodeStrokeStyle(element.style)
        is TextElement -> encodeTextStyle(element.style)
        is ImageElement -> encodeImageStyle(element.style)
        is PdfCropElement -> encodeImageStyle(element.style)
        is ShapeElement -> encodeShapeStyle(element.style)
    }

    private fun encodeStrokeStyle(style: StrokeStyle): String = buildJsonObject {
        put("color", JsonPrimitive(style.color))
        put("width", JsonPrimitive(style.widthPt))
        put("alpha", JsonPrimitive(style.alpha))
        put("blend", JsonPrimitive(if (style.blend == Blend.MULTIPLY) "multiply" else "src_over"))
    }.toString()

    private fun decodeStrokeStyle(value: String): StrokeStyle {
        val obj = parseObject(value)
        return StrokeStyle(
            color = obj["color"]!!.jsonPrimitive.int,
            widthPt = obj["width"]!!.jsonPrimitive.float,
            alpha = obj["alpha"]?.jsonPrimitive?.int ?: 255,
            blend = if (obj["blend"]?.jsonPrimitive?.content == "multiply") Blend.MULTIPLY else Blend.SRC_OVER
        )
    }

    private fun encodeTextStyle(style: TextStyle): String = buildJsonObject {
        put("font", JsonPrimitive(style.font))
        put("sizePt", JsonPrimitive(style.sizePt))
        put("color", JsonPrimitive(style.color))
        put("align", JsonPrimitive(style.align.name.lowercase()))
    }.toString()

    private fun decodeTextStyle(value: String): TextStyle {
        val obj = parseObject(value)
        return TextStyle(
            font = obj["font"]?.jsonPrimitive?.content ?: "NotoSans-Regular",
            sizePt = obj["sizePt"]?.jsonPrimitive?.float ?: 11f,
            color = obj["color"]?.jsonPrimitive?.int ?: 0xFF000000.toInt(),
            align = enum(obj["align"]?.jsonPrimitive?.content ?: "left", TextAlign.LEFT)
        )
    }

    private fun encodeImageStyle(style: ImageStyle): String = buildJsonObject {
        put("alpha", JsonPrimitive(style.alpha))
    }.toString()

    private fun decodeImageStyle(value: String): ImageStyle =
        ImageStyle(parseObject(value)["alpha"]?.jsonPrimitive?.int ?: 255)

    private fun encodeShapeStyle(style: ShapeStyle): String = buildJsonObject {
        put("color", JsonPrimitive(style.color))
        put("width", JsonPrimitive(style.widthPt))
        put("fill", style.fillColor?.let { JsonPrimitive(it) } ?: JsonNull)
    }.toString()

    private fun decodeShapeStyle(value: String): ShapeStyle {
        val obj = parseObject(value)
        val fill = obj["fill"]?.jsonPrimitive
        return ShapeStyle(
            color = obj["color"]!!.jsonPrimitive.int,
            widthPt = obj["width"]!!.jsonPrimitive.float,
            fillColor = if (fill == null || fill.content == "null") null else fill.int
        )
    }

    private fun encodePayload(element: Element): ByteArray = when (element) {
        is StrokeElement -> encodePoints(element.points)
        is TextElement -> buildJsonObject {
            put("text", JsonPrimitive(element.text))
            put("box", JsonPrimitive(encodeRect(element.box)))
        }.toString().toByteArray(StandardCharsets.UTF_8)

        is ImageElement -> buildJsonObject {
            put("assetHash", JsonPrimitive(element.assetHash.value))
            put("frame", JsonPrimitive(encodeRect(element.frame)))
            element.crop?.let { put("crop", JsonPrimitive(encodeRect(it))) }
        }.toString().toByteArray(StandardCharsets.UTF_8)

        is PdfCropElement -> buildJsonObject {
            put("assetHash", JsonPrimitive(element.assetHash.value))
            put("pageIndex", JsonPrimitive(element.pageIndex))
            put("crop", JsonPrimitive(encodeRect(
                element.crop.left,
                element.crop.top,
                element.crop.right,
                element.crop.bottom
            )))
            put("rotation", JsonPrimitive(element.crop.rotation))
            put("frame", JsonPrimitive(encodeRect(element.frame)))
        }.toString().toByteArray(StandardCharsets.UTF_8)

        is ShapeElement -> buildJsonObject {
            put("shape", JsonPrimitive(element.shape.name.lowercase()))
            put("rect", JsonPrimitive(encodeRect(element.rect)))
        }.toString().toByteArray(StandardCharsets.UTF_8)
    }

    private fun encodeClassStats(stats: Map<ClassProtector, ClassStats>): String = buildJsonObject {
        stats.forEach { (key, value) ->
            put(
                "${key.contactClass.name}|${key.protector}",
                buildJsonObject {
                    put("count", JsonPrimitive(value.count))
                    put("min", JsonPrimitive(value.min))
                    put("median", JsonPrimitive(value.median))
                    put("p95", JsonPrimitive(value.p95))
                    put("max", JsonPrimitive(value.max))
                }
            )
        }
    }.toString()

    private fun decodeClassStats(value: String): Map<ClassProtector, ClassStats> {
        val obj = parseObject(value)
        return obj.mapValues { (_, item) ->
            val stats = item.jsonObject
            ClassStats(
                count = stats["count"]!!.jsonPrimitive.int,
                min = stats["min"]!!.jsonPrimitive.float,
                median = stats["median"]!!.jsonPrimitive.float,
                p95 = stats["p95"]!!.jsonPrimitive.float,
                max = stats["max"]!!.jsonPrimitive.float
            )
        }.mapKeys { (key, _) ->
            val parts = key.split('|')
            ClassProtector(
                contactClass = enum(parts[0], ContactClass.PEN_TIP),
                protector = parts.getOrNull(1)?.toBooleanStrictOrNull() ?: false
            )
        }
    }

    private fun dbType(element: Element): String = when (element) {
        is StrokeElement -> "stroke"
        is TextElement -> "text"
        is ImageElement -> "image"
        is PdfCropElement -> "pdf_crop"
        is ShapeElement -> "shape"
    }

    private fun parseObject(payload: ByteArray): JsonObject =
        json.parseToJsonElement(payload.toString(StandardCharsets.UTF_8)).jsonObject

    private fun parseObject(value: String): JsonObject =
        json.parseToJsonElement(value).jsonObject

    private inline fun <reified T : Enum<T>> enum(value: String, default: T): T {
        return runCatching { enumValueOf<T>(value.uppercase()) }.getOrDefault(default)
    }

    private fun Cursor.index(name: String): Int = getColumnIndexOrThrow(name)

    private fun Cursor.string(name: String): String = getString(index(name))

    private fun Cursor.stringOrNull(name: String): String? {
        val index = index(name)
        return if (isNull(index)) null else getString(index)
    }

    private fun Cursor.int(name: String): Int = getInt(index(name))

    private fun Cursor.intOrNull(name: String): Int? {
        val index = index(name)
        return if (isNull(index)) null else getInt(index)
    }

    private fun Cursor.long(name: String): Long = getLong(index(name))

    private fun Cursor.longOrNull(name: String): Long? {
        val index = index(name)
        return if (isNull(index)) null else getLong(index)
    }

    private fun Cursor.float(name: String): Float = getFloat(index(name))

    private fun Cursor.floatOrNull(name: String): Float? {
        val index = index(name)
        return if (isNull(index)) null else getFloat(index)
    }

    private fun Cursor.blob(name: String): ByteArray = getBlob(index(name))
}
