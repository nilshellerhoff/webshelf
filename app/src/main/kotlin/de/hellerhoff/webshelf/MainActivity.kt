package de.hellerhoff.webshelf

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import dagger.hilt.android.AndroidEntryPoint
import de.hellerhoff.webshelf.ui.WebViewUnsupportedScreen
import de.hellerhoff.webshelf.ui.theme.WebshelfTheme
import de.hellerhoff.webshelf.web.ContainerProfiles
import de.hellerhoff.webshelf.web.SharedText
import de.hellerhoff.webshelf.webapp.WebAppActivity
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
  @Inject lateinit var containerProfiles: ContainerProfiles

  override fun onCreate(savedInstanceState: Bundle?) {
    enableEdgeToEdge()
    super.onCreate(savedInstanceState)

    val supported = containerProfiles.isSupported()
    val sharedUrl =
      if (intent?.action == Intent.ACTION_SEND) {
        SharedText.extractUrl(intent.getStringExtra(Intent.EXTRA_TEXT)) ?: ""
      } else {
        null
      }
    setContent {
      WebshelfTheme {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
          if (supported) {
            MainNavigation(
              sharedUrl = sharedUrl,
              onOpenWebApp = { id -> startActivity(WebAppActivity.intent(this, id)) },
              onFinish = ::finish,
            )
          } else {
            WebViewUnsupportedScreen()
          }
        }
      }
    }
  }
}
