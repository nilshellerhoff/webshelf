package de.hellerhoff.webshelf.webapp

import android.content.ClipData
import android.content.ClipboardManager
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.ViewGroup
import android.view.Window
import android.webkit.WebView
import android.widget.LinearLayout
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.ComponentDialog
import androidx.activity.addCallback
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import de.hellerhoff.webshelf.R
import de.hellerhoff.webshelf.ui.theme.WebshelfTheme

/**
 * Bottom-sheet-like overlay that shows an external link or a popup window (`window.open`) in the
 * web app's own container (FR-24), with Close, Open in browser and Copy link.
 *
 * The dialog owns [webView] and destroys it when dismissed.
 */
class PopoverDialog(
  activity: ComponentActivity,
  val webView: WebView,
  private val onOpenInBrowser: (String) -> Unit,
  private val onDismissed: (PopoverDialog) -> Unit,
) : ComponentDialog(activity) {

  private var title by mutableStateOf("")
  private var url by mutableStateOf("")
  private var progress by mutableFloatStateOf(0f)

  init {
    requestWindowFeature(Window.FEATURE_NO_TITLE)

    val bar =
      ComposeView(context).apply {
        setContent {
          WebshelfTheme {
            PopoverBar(
              title = title,
              url = url,
              progress = progress,
              onClose = ::dismiss,
              onOpenInBrowser = {
                currentUrl()?.let(onOpenInBrowser)
                dismiss()
              },
              onCopyLink = ::copyLink,
            )
          }
        }
      }

    val root =
      LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        clipToOutline = true
        background =
          GradientDrawable().apply {
            setColor(Color.WHITE)
            val r = 24 * resources.displayMetrics.density
            cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f)
          }
        addView(bar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        addView(webView, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
      }
    setContentView(root)

    window?.apply {
      setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
      setGravity(Gravity.BOTTOM)
      val height = (context.resources.displayMetrics.heightPixels * 0.92f).toInt()
      setLayout(ViewGroup.LayoutParams.MATCH_PARENT, height)
    }

    onBackPressedDispatcher.addCallback(this) { if (webView.canGoBack()) webView.goBack() else dismiss() }

    setOnDismissListener {
      webView.stopLoading()
      (webView.parent as? ViewGroup)?.removeView(webView)
      webView.destroy()
      onDismissed(this)
    }
  }

  /** Called by the popover's WebView clients to keep the bar up to date. */
  fun update(title: String? = null, url: String? = null, progress: Int? = null) {
    title?.let { this.title = it }
    url?.let { this.url = it }
    progress?.let { this.progress = it / 100f }
  }

  private fun currentUrl(): String? = webView.url ?: url.ifEmpty { null }

  private fun copyLink() {
    val link = currentUrl() ?: return
    context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(link, link))
    Toast.makeText(context, R.string.link_copied, Toast.LENGTH_SHORT).show()
  }
}

@androidx.compose.runtime.Composable
private fun PopoverBar(
  title: String,
  url: String,
  progress: Float,
  onClose: () -> Unit,
  onOpenInBrowser: () -> Unit,
  onCopyLink: () -> Unit,
) {
  var menuOpen by remember { mutableStateOf(false) }
  Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
    Column {
      Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(4.dp)) {
        IconButton(onClick = onClose) {
          Icon(Icons.Default.Close, contentDescription = stringResource(R.string.popover_close))
        }
        Column(Modifier.weight(1f).padding(horizontal = 4.dp)) {
          Text(
            title.ifEmpty { url },
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            url.toUri().host.orEmpty(),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        Box {
          IconButton(onClick = { menuOpen = true }) {
            Icon(Icons.Default.MoreVert, contentDescription = stringResource(R.string.more_options))
          }
          DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            DropdownMenuItem(
              text = { Text(stringResource(R.string.popover_open_in_browser)) },
              onClick = {
                menuOpen = false
                onOpenInBrowser()
              },
            )
            DropdownMenuItem(
              text = { Text(stringResource(R.string.popover_copy_link)) },
              onClick = {
                menuOpen = false
                onCopyLink()
              },
            )
          }
        }
      }
      if (progress in 0.01f..0.99f) {
        LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
      }
    }
  }
}
