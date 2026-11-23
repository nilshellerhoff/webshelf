package de.hellerhoff.webshelf

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

@Serializable data object Shelf : NavKey

@Serializable data object AddWebApp : NavKey
