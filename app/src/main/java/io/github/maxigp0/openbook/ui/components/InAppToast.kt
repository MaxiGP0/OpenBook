package io.github.maxigp0.openbook.ui.components

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * App-level feedback messages. They are rendered inside the rotated content by
 * OpenBookApp, so system toasts (which follow the landscape display) do not
 * appear sideways.
 */
object InAppToasts {
    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages = _messages.asSharedFlow()

    fun show(message: String?) {
        if (message.isNullOrBlank()) return
        _messages.tryEmit(message)
    }
}
