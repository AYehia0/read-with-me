package com.example.musamer.domain.model

/** What a room member may do. The room creator always has every permission. */
data class RoomPermissions(
    val canAddBooks: Boolean = false,
    val canRemoveBooks: Boolean = false,
    val canAnnotate: Boolean = false
) {
    companion object {
        val NONE = RoomPermissions()
        val ALL = RoomPermissions(canAddBooks = true, canRemoveBooks = true, canAnnotate = true)
    }
}

data class RoomMember(
    val userId: String,
    val username: String,
    val displayName: String,
    val role: String,
    val isCreator: Boolean,
    val permissions: RoomPermissions = RoomPermissions.NONE
)

data class RoomInvitation(
    val id: String,
    val roomId: String,
    val roomName: String,
    val requestType: String,
    val otherUsername: String
)

data class PendingRoomInvitations(
    val incoming: List<RoomInvitation> = emptyList(),
    val joinRequests: List<RoomInvitation> = emptyList()
)

sealed interface RoomCodeJoinResult {
    data class Joined(val room: ReadingRoom) : RoomCodeJoinResult
    data class ApprovalRequested(val roomName: String) : RoomCodeJoinResult
}
