package io.github.maxigp0.openbook.navigation

import io.github.maxigp0.openbook.domain.model.NotebookId

sealed interface AppRoute {
    data object Library : AppRoute
    data class Editor(val notebookId: NotebookId) : AppRoute
    data class PageManager(val notebookId: NotebookId) : AppRoute
    data object Settings : AppRoute
    data object Diagnostics : AppRoute
    data object Calibration : AppRoute
    data object StylusCalibration : AppRoute
    data object About : AppRoute
    data object Recovery : AppRoute
}
