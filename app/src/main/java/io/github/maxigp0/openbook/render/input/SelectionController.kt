package io.github.maxigp0.openbook.render.input

import io.github.maxigp0.openbook.domain.model.ElementId
import io.github.maxigp0.openbook.domain.model.Transform

class SelectionController {
    var selection: io.github.maxigp0.openbook.domain.model.Selection =
        io.github.maxigp0.openbook.domain.model.Selection()
        private set

    fun toggle(id: ElementId) {
        selection = selection.toggle(id)
    }

    fun beginTransform(transform: Transform) {
        selection = selection.beginTransform(transform)
    }

    fun endTransform() {
        selection = selection.commitTransform()
    }

    fun clear() {
        selection = selection.clear()
    }
}
