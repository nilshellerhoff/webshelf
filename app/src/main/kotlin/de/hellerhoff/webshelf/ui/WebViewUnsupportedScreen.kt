package de.hellerhoff.webshelf.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import de.hellerhoff.webshelf.R

/** Blocking screen shown when WebView lacks multi-profile support (NFR-2). */
@Composable
fun WebViewUnsupportedScreen() {
  val context = LocalContext.current
  Column(
    modifier = Modifier.fillMaxSize().safeDrawingPadding().padding(32.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Text(stringResource(R.string.unsupported_title), style = MaterialTheme.typography.headlineSmall)
    Text(stringResource(R.string.unsupported_message), textAlign = TextAlign.Center)
    Button(
      onClick = {
        val pkg = "com.google.android.webview"
        try {
          context.startActivity(Intent(Intent.ACTION_VIEW, "market://details?id=$pkg".toUri()))
        } catch (_: ActivityNotFoundException) {
          context.startActivity(
            Intent(Intent.ACTION_VIEW, "https://play.google.com/store/apps/details?id=$pkg".toUri())
          )
        }
      }
    ) {
      Text(stringResource(R.string.unsupported_update))
    }
  }
}
