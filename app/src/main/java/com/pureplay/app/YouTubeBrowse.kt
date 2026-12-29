package com.pureplay.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.pureplay.player.guestHost
fun Context.officialYouTube(url: String): Boolean {
    val uri = Uri.parse(url)
    if (uri.scheme != "https" || !guestHost(uri.host)) return false
    val intent = Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    return runCatching {
        startActivity(intent.setPackage("com.google.android.youtube"))
        true
    }.getOrElse {
        runCatching { startActivity(intent.setPackage(null)); true }.getOrDefault(false)
    }
}
