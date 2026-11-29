package de.hellerhoff.webshelf

import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import de.hellerhoff.webshelf.ui.add.AddWebAppScreen
import de.hellerhoff.webshelf.ui.containers.ContainersScreen
import de.hellerhoff.webshelf.ui.edit.EditWebAppScreen
import de.hellerhoff.webshelf.ui.settings.SettingsScreen
import de.hellerhoff.webshelf.ui.shelf.ShelfScreen

/**
 * @param sharedUrl if set, Webshelf was opened via "Share" and starts directly in the add flow;
 *   finishing that flow closes the activity and returns to the sharing app (FR-6).
 */
@Composable
fun MainNavigation(sharedUrl: String?, onOpenWebApp: (Long) -> Unit, onFinish: () -> Unit) {
  val backStack = if (sharedUrl != null) rememberNavBackStack(AddWebApp(sharedUrl)) else rememberNavBackStack(Shelf)

  fun pop() {
    if (backStack.size <= 1) onFinish() else backStack.removeLastOrNull()
  }

  NavDisplay(
    backStack = backStack,
    onBack = { pop() },
    entryDecorators =
      listOf(rememberSaveableStateHolderNavEntryDecorator(), rememberViewModelStoreNavEntryDecorator()),
    entryProvider =
      entryProvider {
        entry<Shelf> {
          ShelfScreen(
            onOpenWebApp = onOpenWebApp,
            onAddWebApp = { backStack.add(AddWebApp()) },
            onEditWebApp = { id -> backStack.add(EditWebApp(id)) },
            onOpenContainers = { backStack.add(Containers) },
            onOpenSettings = { backStack.add(Settings) },
          )
        }
        entry<AddWebApp> { key -> AddWebAppScreen(initialUrl = key.initialUrl, onDone = { pop() }) }
        entry<EditWebApp> { key -> EditWebAppScreen(webAppId = key.webAppId, onDone = { pop() }) }
        entry<Containers> { ContainersScreen(onBack = { pop() }) }
        entry<Settings> { SettingsScreen(onBack = { pop() }) }
      },
  )
}
