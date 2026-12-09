package io.github.maxigp0.openbook.export

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File

object ShareFileProvider {
    fun uri(context: Context, file: File): Uri =
        FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
}
