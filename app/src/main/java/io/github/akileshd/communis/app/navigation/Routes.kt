package io.github.akileshd.communis.app.navigation

import kotlinx.serialization.Serializable

// Type-safe Navigation Compose routes (DECISIONS.md #26).

@Serializable
data object HomeRoute

@Serializable
data object SearchRoute

/** Create a new entry ([entryId] null) or edit an existing one. */
@Serializable
data class EditorRoute(val entryId: String? = null)

@Serializable
data class EntryRoute(val entryId: String)

@Serializable
data object ProfileRoute
