package de.hellerhoff.webshelf.webapp

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.webkit.ValueCallback
import android.webkit.WebChromeClient.FileChooserParams
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts

/**
 * `<input type="file">` support (FR-23) via the system document picker.
 *
 * Must be created during `onCreate` (it registers an activity result launcher).
 */
class FileChooserController(activity: ComponentActivity) {

  private var callback: ValueCallback<Array<Uri>>? = null

  private val launcher =
    activity.registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
      val data = result.data
      val uris =
        if (result.resultCode != Activity.RESULT_OK || data == null) null
        else {
          val clip = data.clipData
          if (clip != null) Array(clip.itemCount) { clip.getItemAt(it).uri }
          else data.data?.let { arrayOf(it) }
        }
      callback?.onReceiveValue(uris)
      callback = null
    }

  fun show(callback: ValueCallback<Array<Uri>>, params: FileChooserParams): Boolean {
    this.callback?.onReceiveValue(null)
    this.callback = callback
    val intent =
      params.createIntent().apply {
        putExtra(Intent.EXTRA_ALLOW_MULTIPLE, params.mode == FileChooserParams.MODE_OPEN_MULTIPLE)
      }
    return try {
      launcher.launch(intent)
      true
    } catch (_: ActivityNotFoundException) {
      this.callback = null
      false
    }
  }
}
