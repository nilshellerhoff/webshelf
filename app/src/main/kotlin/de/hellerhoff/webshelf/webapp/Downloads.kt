package de.hellerhoff.webshelf.webapp

import android.app.DownloadManager
import android.content.Context
import android.os.Environment
import android.webkit.URLUtil
import android.widget.Toast
import androidx.core.net.toUri
import androidx.webkit.Profile
import de.hellerhoff.webshelf.R

/**
 * File downloads (FR-23) via the system DownloadManager into the public Downloads folder, sent with
 * the container's cookies and the web app's user agent. blob:/data: URLs are not supported.
 */
object Downloads {

  fun enqueue(
    context: Context,
    profile: Profile,
    url: String,
    userAgent: String,
    contentDisposition: String?,
    mimeType: String?,
  ) {
    if (!url.startsWith("https://", ignoreCase = true) && !url.startsWith("http://", ignoreCase = true)) {
      Toast.makeText(context, R.string.download_unsupported, Toast.LENGTH_LONG).show()
      return
    }
    val fileName = URLUtil.guessFileName(url, contentDisposition, mimeType)
    val request =
      DownloadManager.Request(url.toUri())
        .setTitle(fileName)
        .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
        .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)
        .addRequestHeader("User-Agent", userAgent)
    mimeType?.takeIf { it.isNotBlank() }?.let { request.setMimeType(it) }
    profile.cookieManager.getCookie(url)?.let { request.addRequestHeader("Cookie", it) }
    try {
      context.getSystemService(DownloadManager::class.java).enqueue(request)
      Toast.makeText(context, context.getString(R.string.download_started, fileName), Toast.LENGTH_SHORT).show()
    } catch (e: Exception) {
      Toast.makeText(context, R.string.download_failed, Toast.LENGTH_LONG).show()
    }
  }
}
