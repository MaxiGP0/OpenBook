package io.github.maxigp0.openbook.render.tools

import io.github.maxigp0.openbook.domain.model.ElementId
import io.github.maxigp0.openbook.domain.model.Transform

data class LassoSession(
    val ids: Set<ElementId>,
    val transform: Transform = Transform.IDENTITY
)

object TransformTools {
    fun move(session: LassoSession, dx: Float, dy: Float): LassoSession =
        session.copy(transform = Transform.translation(dx, dy).compose(session.transform))

    fun scale(session: LassoSession, sx: Float, sy: Float, center: io.github.maxigp0.openbook.domain.model.Point): LassoSession =
        session.copy(transform = Transform.scaleAround(sx, sy, center).compose(session.transform))

    fun rotate(session: LassoSession, degrees: Float, center: io.github.maxigp0.openbook.domain.model.Point): LassoSession =
        session.copy(transform = Transform.rotationAround(degrees, center).compose(session.transform))
}
