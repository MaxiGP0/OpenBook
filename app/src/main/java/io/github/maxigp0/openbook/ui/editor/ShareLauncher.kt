package io.github.maxigp0.openbook.ui.editor

import android.content.Intent
import android.net.Uri

object ShareLauncher {
    fun shareIntent(uri: Uri, mime: String): Intent = Intent(Intent.ACTION_SEND).apply {
        type = mime
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
}
