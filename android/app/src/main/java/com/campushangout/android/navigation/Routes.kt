package com.campushangout.android.navigation

import kotlinx.serialization.Serializable

// Type-safe navigation routes. Screens that need arguments are data classes.

// Bottom tabs.
@Serializable
data object HomeRoute

@Serializable
data object ChatsRoute

@Serializable
data object FriendsRoute

@Serializable
data object MyRoute

// Full-screen pages on top of the tabs (no bottom bar).
@Serializable
data object SearchRoute

@Serializable
data object CreateRoomRoute

@Serializable
data class EditRoomRoute(val roomId: Long)

@Serializable
data class RoomDetailRoute(val roomId: Long)

@Serializable
data class RoomCreatedRoute(val roomId: Long)

@Serializable
data class JoinedRoute(val roomId: Long)

@Serializable
data class ParticipantsRoute(val roomId: Long)

@Serializable
data object MyRoomsRoute

@Serializable
data object HelpRoute

@Serializable
data object EditProfileRoute

@Serializable
data class ChatRoomRoute(val roomId: Long)

@Serializable
data object BlockedUsersRoute

@Serializable
data object DeleteAccountRoute

/** [document] is a LegalDocument name (terms or privacy). */
@Serializable
data class LegalRoute(val document: String)
