package io.github.maxigp0.openbook

/**
 * Compile-time release flags. Phase 0A fixed the v1 values; the `cutRelease`
 * build type (Phase 8) overrides them without a code rewrite.
 */
object FeatureFlags {
    val lassoRotation: Boolean = BuildConfig.FEATURE_LASSO_ROTATION
    val textRotation: Boolean = BuildConfig.FEATURE_TEXT_ROTATION
    val extraLayers: Boolean = BuildConfig.FEATURE_EXTRA_LAYERS
    val maxZoom: Float = BuildConfig.FEATURE_MAX_ZOOM
    val renderScale: Float = BuildConfig.FEATURE_RENDER_SCALE
    val pageCap: Int = BuildConfig.FEATURE_PAGE_CAP
}
