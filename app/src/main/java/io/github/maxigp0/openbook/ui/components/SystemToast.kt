package io.github.maxigp0.openbook.ui.components

import android.content.Context
import android.widget.Toast

fun showToast(context: Context, message: String?) {
    if (message.isNullOrBlank()) return
    Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
}
