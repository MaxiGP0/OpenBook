package io.github.maxigp0.openbook.diag

import kotlinx.serialization.Serializable

@Serializable
data class SupportManifest(
    val app: String,
    val build: String,
    val device: String,
    val android: String,
    val schemaVersion: Int,
    val generatedAt: Long,
    val folders: Int,
    val notebooks: Int,
    val pages: Int,
    val elements: Int,
    val assets: Int,
    val uncleanExit: Boolean,
    val acceptThreshold: Float?,
    val rejectThreshold: Float?
)

/**
 * Written definition used in diagnostics and docs: a lost stroke is a finished
 * stroke that exists neither as a confirmed element nor as a promotable draft.
 */
const val LOST_STROKE_DEFINITION =
    "Trazo perdido: trazo terminado que no puede recuperarse ni como elemento " +
        "confirmado ni como draft promovible. Un draft recuperable no es pérdida."
