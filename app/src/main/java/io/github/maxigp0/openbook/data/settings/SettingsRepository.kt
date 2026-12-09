package io.github.maxigp0.openbook.data.settings

import io.github.maxigp0.openbook.data.db.SettingsDao
import io.github.maxigp0.openbook.domain.model.PageId

enum class ThemeMode { SYSTEM, LIGHT, DARK }

enum class AppLanguage { SYSTEM, SPANISH, ENGLISH }

data class AppSettings(
    val handednessLeft: Boolean = false,
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val language: AppLanguage = AppLanguage.SYSTEM,
    val lastPageId: PageId? = null
)

class SettingsRepository(private val dao: SettingsDao) {
    suspend fun load(): AppSettings = AppSettings(
        handednessLeft = dao.get(KEY_HANDEDNESS)?.toBooleanStrictOrNull() ?: false,
        theme = enum(dao.get(KEY_THEME), ThemeMode.SYSTEM),
        language = enum(dao.get(KEY_LANGUAGE), AppLanguage.SYSTEM),
        lastPageId = dao.get(KEY_LAST_PAGE)?.takeIf { it.isNotBlank() }?.let(::PageId)
    )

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

    private inline fun <reified T : Enum<T>> enum(value: String?, default: T): T =
        value?.let { runCatching { enumValueOf<T>(it.uppercase()) }.getOrNull() } ?: default

    private companion object {
        const val KEY_HANDEDNESS = "handedness_left"
        const val KEY_THEME = "theme"
        const val KEY_LANGUAGE = "language"
        const val KEY_LAST_PAGE = "last_page_id"
    }
}
