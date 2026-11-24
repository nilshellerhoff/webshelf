package de.hellerhoff.webshelf.webapp

import android.Manifest
import android.app.AlertDialog
import android.content.pm.PackageManager
import android.net.Uri
import android.webkit.GeolocationPermissions
import android.webkit.PermissionRequest
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import de.hellerhoff.webshelf.R
import de.hellerhoff.webshelf.data.db.SitePermission
import de.hellerhoff.webshelf.data.db.SitePermissionDao
import de.hellerhoff.webshelf.data.db.SitePermissionEntity
import kotlin.coroutines.resume
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine

/**
 * Maps web permission prompts (camera, microphone, location) to a Webshelf dialog plus Android
 * runtime permissions. Decisions are remembered per web app and origin (FR-23).
 *
 * Must be created during `onCreate` (it registers an activity result launcher).
 */
class SitePermissionController(
  private val activity: ComponentActivity,
  private val webAppId: Long,
  private val dao: SitePermissionDao,
) {
  private var runtimeCallback: ((Map<String, Boolean>) -> Unit)? = null
  private val runtimeLauncher =
    activity.registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
      runtimeCallback?.invoke(result)
      runtimeCallback = null
    }

  fun onPermissionRequest(request: PermissionRequest) {
    val origin = originOf(request.origin)
    val kinds =
      request.resources.mapNotNull {
        when (it) {
          PermissionRequest.RESOURCE_VIDEO_CAPTURE -> SitePermission.CAMERA
          PermissionRequest.RESOURCE_AUDIO_CAPTURE -> SitePermission.MICROPHONE
          else -> null
        }
      }
    // DRM playback (e.g. streaming sites) is granted without asking; MIDI sysex is denied.
    val autoGranted = request.resources.filter { it == PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID }
    if (kinds.isEmpty()) {
      if (autoGranted.isEmpty()) request.deny() else request.grant(autoGranted.toTypedArray())
      return
    }
    activity.lifecycleScope.launch {
      val granted = decide(origin, kinds)
      val resources =
        granted.map {
          when (it) {
            SitePermission.CAMERA -> PermissionRequest.RESOURCE_VIDEO_CAPTURE
            SitePermission.MICROPHONE -> PermissionRequest.RESOURCE_AUDIO_CAPTURE
            SitePermission.LOCATION -> error("not a media resource")
          }
        } + autoGranted
      if (resources.isEmpty()) request.deny() else request.grant(resources.toTypedArray())
    }
  }

  fun onGeolocationPrompt(origin: String, callback: GeolocationPermissions.Callback) {
    activity.lifecycleScope.launch {
      val allowed = SitePermission.LOCATION in decide(originOf(Uri.parse(origin)), listOf(SitePermission.LOCATION))
      callback.invoke(origin, allowed, false)
    }
  }

  /** Returns the subset of [kinds] that is allowed by the user and by Android. */
  private suspend fun decide(origin: String, kinds: List<SitePermission>): Set<SitePermission> {
    val stored = kinds.associateWith { dao.get(webAppId, origin, it) }
    val undecided = kinds.filter { stored[it] == null }
    val allowedBySite = kinds.filter { stored[it] == true }.toMutableSet()
    if (undecided.isNotEmpty()) {
      val answer = askUser(origin, undecided)
      if (answer != null) {
        undecided.forEach { dao.put(SitePermissionEntity(webAppId, origin, it, answer)) }
        if (answer) allowedBySite += undecided
      }
    }
    if (allowedBySite.isEmpty()) return emptySet()

    val missing =
      allowedBySite.flatMap { androidPermissions(it) }.filter {
        ContextCompat.checkSelfPermission(activity, it) != PackageManager.PERMISSION_GRANTED
      }
    val result = if (missing.isEmpty()) emptyMap() else requestRuntime(missing)
    fun granted(p: String) =
      result[p] == true || ContextCompat.checkSelfPermission(activity, p) == PackageManager.PERMISSION_GRANTED
    return allowedBySite.filter { kind ->
      val perms = androidPermissions(kind)
      if (kind == SitePermission.LOCATION) perms.any(::granted) else perms.all(::granted)
    }.toSet()
  }

  private suspend fun askUser(origin: String, kinds: List<SitePermission>): Boolean? =
    suspendCancellableCoroutine { cont ->
      val what =
        kinds.joinToString(" + ") {
          activity.getString(
            when (it) {
              SitePermission.CAMERA -> R.string.permission_camera
              SitePermission.MICROPHONE -> R.string.permission_microphone
              SitePermission.LOCATION -> R.string.permission_location
            }
          )
        }
      val dialog =
        AlertDialog.Builder(activity)
          .setTitle(activity.getString(R.string.permission_title, Uri.parse(origin).host ?: origin))
          .setMessage(activity.getString(R.string.permission_message, what))
          .setPositiveButton(R.string.permission_allow) { _, _ -> if (cont.isActive) cont.resume(true) }
          .setNegativeButton(R.string.permission_block) { _, _ -> if (cont.isActive) cont.resume(false) }
          .setOnCancelListener { if (cont.isActive) cont.resume(null) }
          .show()
      cont.invokeOnCancellation { dialog.dismiss() }
    }

  private suspend fun requestRuntime(permissions: List<String>): Map<String, Boolean> =
    suspendCancellableCoroutine { cont ->
      runtimeCallback = { if (cont.isActive) cont.resume(it) }
      runtimeLauncher.launch(permissions.distinct().toTypedArray())
    }

  private fun androidPermissions(kind: SitePermission): List<String> =
    when (kind) {
      SitePermission.CAMERA -> listOf(Manifest.permission.CAMERA)
      SitePermission.MICROPHONE -> listOf(Manifest.permission.RECORD_AUDIO)
      SitePermission.LOCATION ->
        listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
    }

  private fun originOf(uri: Uri): String {
    val port = if (uri.port == -1) "" else ":${uri.port}"
    return "${uri.scheme}://${uri.host}$port"
  }
}
