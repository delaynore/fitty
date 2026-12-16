package com.delaynore.fitty.ui

import android.content.Context
import android.widget.Toast
import com.delaynore.fitty.platform.openWebLink

internal fun Context.openWebLinkOrShowError(url: String) {
    if (!openWebLink(this, url)) {
        Toast.makeText(this, "Не удалось открыть ссылку", Toast.LENGTH_SHORT).show()
    }
}
