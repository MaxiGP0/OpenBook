package io.github.maxigp0.openbook.data.settings

import android.content.Context
import android.content.res.Configuration
import io.github.maxigp0.openbook.data.db.SettingsDao
import io.github.maxigp0.openbook.domain.model.PageId
import io.github.maxigp0.openbook.domain.model.StylusCalibration
import io.github.maxigp0.openbook.util.AppJson
import kotlin.math.min
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString

enum class ThemeMode { SYSTEM, LIGHT, DARK }

enum class AppLanguage { SYSTEM, SPANISH, ENGLISH }

data class AppSettings(
    val handednessLeft: Boolean = false,
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val language: AppLanguage = AppLanguage.SYSTEM,
    val lastPageId: PageId? = null,
    val stylusCalibration: StylusCalibration? = null,
    val palmFilterEnabled: Boolean = true
)

class SettingsRepository(private val dao: SettingsDao, private val context: Context) {
    suspend fun load(): AppSettings = AppSettings(
        handednessLeft = dao.get(KEY_HANDEDNESS)?.toBooleanStrictOrNull() ?: false,
        theme = enum(dao.get(KEY_THEME), ThemeMode.SYSTEM),
        language = enum(dao.get(KEY_LANGUAGE), AppLanguage.SYSTEM),
        lastPageId = dao.get(KEY_LAST_PAGE)?.takeIf { it.isNotBlank() }?.let(::PageId),
        stylusCalibration = loadCalibration(),
        palmFilterEnabled = dao.get(KEY_PALM_FILTER)?.toBooleanStrictOrNull() ?: true
    )

    private suspend fun loadCalibration(): StylusCalibration? {
        val raw = dao.get(KEY_STYLUS_CALIBRATION)?.takeIf { it.isNotBlank() } ?: return null
        val calibration = runCatching {
            AppJson.instance.decodeFromString<StylusCalibration>(raw)
        }.getOrNull() ?: return null
        if (calibration.coordinateSpace == StylusCalibration.CONTENT_SPACE) return calibration
        if (calibration.orientation != Configuration.ORIENTATION_LANDSCAPE) return calibration
        val metrics = context.resources.displayMetrics
        val contentHeight = min(metrics.widthPixels, metrics.heightPixels).toFloat()
        val migrated = calibration.migratedToContentSpace(contentHeight) ?: return calibration
        dao.put(KEY_STYLUS_CALIBRATION, AppJson.instance.encodeToString(migrated))
        return migrated
    }

    suspend fun setHandednessLeft(left: Boolean) {
        dao.put(KEY_HANDEDNESS, left.toString())
    }

    suspend fun setTheme(theme: ThemeMode) {
        dao.put(KEY_THEME, theme.name.lowercase())
    }

    suspend fun setLanguage(language: AppLanguage) {
        dao.put(KEY_LANGUAGE, language.name.lowercase())
    }

    suspend fun setLastPage(pageId: PageId?) {
        if (pageId == null) {
            dao.put(KEY_LAST_PAGE, "")
        } else {
            dao.put(KEY_LAST_PAGE, pageId.value)
        }
    }

    suspend fun setStylusCalibration(calibration: StylusCalibration?) {
        dao.put(
            KEY_STYLUS_CALIBRATION,
            if (calibration == null || calibration.isIdentity) ""
            else AppJson.instance.encodeToString(calibration)
        )
    }

    suspend fun setPalmFilterEnabled(enabled: Boolean) {
        dao.put(KEY_PALM_FILTER, enabled.toString())
    }

    private inline fun <reified T : Enum<T>> enum(value: String?, default: T): T =
        value?.let { runCatching { enumValueOf<T>(it.uppercase()) }.getOrNull() } ?: default

    private companion object {
        const val KEY_HANDEDNESS = "handedness_left"
        const val KEY_THEME = "theme"
        const val KEY_LANGUAGE = "language"
        const val KEY_LAST_PAGE = "last_page_id"
        const val KEY_STYLUS_CALIBRATION = "stylus_calibration"
        const val KEY_PALM_FILTER = "palm_filter_enabled"
    }
}
