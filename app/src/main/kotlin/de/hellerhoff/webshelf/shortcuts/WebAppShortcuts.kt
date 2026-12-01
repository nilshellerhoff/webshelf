package de.hellerhoff.webshelf.shortcuts

import android.content.Context
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import de.hellerhoff.webshelf.R
import de.hellerhoff.webshelf.data.db.WebAppEntity
import de.hellerhoff.webshelf.icons.IconRenderer
import de.hellerhoff.webshelf.icons.IconStore
import de.hellerhoff.webshelf.webapp.WebAppActivity
import javax.inject.Inject
import javax.inject.Singleton

/** Pinned home-screen shortcuts for web apps (FR-30 – FR-32). */
@Singleton
class WebAppShortcuts
@Inject
constructor(@ApplicationContext private val context: Context, private val iconStore: IconStore) {

  fun isPinSupported(): Boolean = ShortcutManagerCompat.isRequestPinShortcutSupported(context)

  /** Asks the launcher to pin a shortcut; the system shows its own confirmation. */
  suspend fun requestPin(app: WebAppEntity): Boolean =
    isPinSupported() && ShortcutManagerCompat.requestPinShortcut(context, build(app), null)

  /** Updates label/icon of an already pinned shortcut (FR-32). */
  suspend fun update(app: WebAppEntity) {
    ShortcutManagerCompat.updateShortcuts(context, listOf(build(app)))
  }

  /** Disables the shortcut of a deleted web app; the launcher greys it out (FR-32). */
  fun disable(webAppId: Long) {
    ShortcutManagerCompat.disableShortcuts(
      context,
      listOf(shortcutId(webAppId)),
      context.getString(R.string.shortcut_disabled),
    )
  }

  private suspend fun build(app: WebAppEntity): ShortcutInfoCompat {
    val bitmap = app.iconPath?.let { iconStore.load(it) }
    return ShortcutInfoCompat.Builder(context, shortcutId(app.id))
      .setShortLabel(app.title)
      .setLongLabel(app.title)
      .setIcon(IconCompat.createWithAdaptiveBitmap(IconRenderer.adaptiveBitmap(bitmap, app.iconMaskable, app.title, app.themeColor)))
      .setIntent(WebAppActivity.intent(context, app.id))
      .build()
  }

  private fun shortcutId(webAppId: Long) = "webapp-$webAppId"
}
