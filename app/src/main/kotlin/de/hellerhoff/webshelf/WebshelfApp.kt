package de.hellerhoff.webshelf

import android.app.Application
import dagger.hilt.android.HiltAndroidApp
import okhttp3.OkHttp

@HiltAndroidApp
class WebshelfApp : Application() {
  override fun onCreate() {
    super.onCreate()
    // OkHttp reads the public suffix list (FR-24 link scope) from app assets.
    OkHttp.initialize(this)
  }
}
