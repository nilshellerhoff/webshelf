package de.hellerhoff.webshelf

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

@Serializable data object Shelf : NavKey

/** @param initialUrl pre-filled URL, e.g. from a share intent (FR-6). */
@Serializable data class AddWebApp(val initialUrl: String = "") : NavKey

@Serializable data class EditWebApp(val webAppId: Long) : NavKey

@Serializable data object Containers : NavKey

@Serializable data object Settings : NavKey
