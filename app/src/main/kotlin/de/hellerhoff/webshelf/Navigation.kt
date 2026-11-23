package de.hellerhoff.webshelf

import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import de.hellerhoff.webshelf.ui.add.AddWebAppScreen
import de.hellerhoff.webshelf.ui.shelf.ShelfScreen

@Composable
fun MainNavigation(onOpenWebApp: (Long) -> Unit) {
  val backStack = rememberNavBackStack(Shelf)

  NavDisplay(
    backStack = backStack,
    onBack = { backStack.removeLastOrNull() },
    entryDecorators =
      listOf(rememberSaveableStateHolderNavEntryDecorator(), rememberViewModelStoreNavEntryDecorator()),
    entryProvider =
      entryProvider {
        entry<Shelf> {
          ShelfScreen(onOpenWebApp = onOpenWebApp, onAddWebApp = { backStack.add(AddWebApp) })
        }
        entry<AddWebApp> { AddWebAppScreen(onDone = { backStack.removeLastOrNull() }) }
      },
  )
}
