package com.example.musamer.data.remote

import com.example.musamer.domain.model.BookReadingProgress
import com.example.musamer.domain.model.BookWithProgress
import com.example.musamer.domain.model.ReadingBook
import com.example.musamer.domain.model.ReadingRoom
import com.example.musamer.domain.model.RoomCodeJoinResult
import com.example.musamer.domain.model.PendingRoomInvitations
import com.example.musamer.domain.model.RoomMember
import com.example.musamer.domain.model.RoomPermissions
import com.example.musamer.domain.repository.CloudLibraryProvider
import com.example.musamer.domain.repository.ReadingProgressRepository
import com.example.musamer.domain.repository.RoomRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

/**
 * Shows device-only data in local mode and cloud data while the cloud provider is active.
 * The cloud implementation is injected so replacing providers does not change UI code.
 */
class CombinedRoomRepository(
    private val local: RoomRepository,
    private val cloud: CloudLibraryProvider?,
    private val readingProgress: ReadingProgressRepository? = null
) : RoomRepository {
    override suspend fun refresh() {
        if (cloud == null) local.refresh() else cloud.refresh()
    }

    override fun observeRooms(): Flow<List<ReadingRoom>> =
        cloud?.observeRooms() ?: local.observeRooms()

    override suspend fun createRoom(name: String): ReadingRoom =
        cloud?.createRoom(name) ?: local.createRoom(name)

    override suspend fun joinRoomByCode(code: String): RoomCodeJoinResult =
        if (cloud != null) cloud.joinRoomByCode(code) else local.joinRoomByCode(code)

    override suspend fun renameRoom(roomId: String, newName: String) {
        repoForId(roomId).renameRoom(roomId, newName)
    }

    override suspend fun deleteRoom(roomId: String) {
        repoForId(roomId).deleteRoom(roomId)
    }

    override fun observeBooks(roomId: String): Flow<List<ReadingBook>> =
        repoForId(roomId).observeBooks(roomId)

    override suspend fun refreshRoomBooks(roomId: String) {
        repoForId(roomId).refreshRoomBooks(roomId)
    }

    override suspend fun refreshLibrary() {
        if (cloud == null) local.refreshLibrary() else cloud.refreshLibrary()
    }

    override suspend fun addBook(
        roomId: String,
        title: String,
        documentUri: String,
        onProgress: (Float) -> Unit
    ): ReadingBook =
        repoForId(roomId).addBook(roomId, title, documentUri, onProgress)

    override suspend fun removeBook(bookId: String) {
        repoForId(bookId).removeBook(bookId)
    }

    override suspend fun inviteRoomUser(
        roomId: String,
        username: String,
        permissions: RoomPermissions
    ) {
        requireCloud("Room invitations are unavailable.")
            .inviteRoomUser(roomId, username, permissions)
    }

    override suspend fun listRoomMembers(roomId: String): List<RoomMember> =
        requireCloud("Shared room members are unavailable.")
            .listRoomMembers(roomId)

    override suspend fun listPendingRoomInvitations(): PendingRoomInvitations =
        cloud?.listPendingRoomInvitations() ?: PendingRoomInvitations()

    override suspend fun respondToRoomInvitation(invitationId: String, accept: Boolean) {
        requireCloud("Room invitations are unavailable.")
            .respondToRoomInvitation(invitationId, accept)
    }

    override suspend fun updateRoomMemberPermissions(
        roomId: String,
        userId: String,
        permissions: RoomPermissions
    ) {
        requireCloud("Room member management is unavailable.")
            .updateRoomMemberPermissions(roomId, userId, permissions)
    }

    override suspend fun removeRoomMember(roomId: String, userId: String) {
        requireCloud("Room member management is unavailable.")
            .removeRoomMember(roomId, userId)
    }

    override suspend fun deleteAccount() {
        requireCloud("Account deletion is unavailable in guest mode.").deleteAccount()
    }

    override suspend fun resolveDocumentUri(documentUri: String): String =
        if (documentUri.startsWith(SHARED_DOCUMENT_PREFIX)) {
            requireCloud("Shared PDF storage is unavailable.")
                .resolveDocumentUri(documentUri)
        } else {
            documentUri
        }

    override fun observeAllBooksWithProgress(): Flow<List<BookWithProgress>> =
        when {
            cloud == null -> local.observeAllBooksWithProgress()
            readingProgress == null -> cloud.observeAllBooksWithProgress()
            else -> combine(
                cloud.observeAllBooksWithProgress(),
                readingProgress.observeAllBookReadingProgress()
            ) { books, progressList ->
                val progressByBook = progressList.associateBy(BookReadingProgress::bookId)
                books.map { book ->
                    val progress = progressByBook[book.bookId]
                    if (progress == null) {
                        book
                    } else {
                        book.copy(
                            currentPage = progress.currentPage,
                            pageCount = progress.pageCount.takeIf { it > 0 }
                        )
                    }
                }
            }
        }

    private fun repoForId(id: String): RoomRepository =
        if (id.startsWith(SHARED_ID_PREFIX)) requireCloud() else local

    private fun requireCloud(
        message: String = "Shared rooms are unavailable."
    ): CloudLibraryProvider = requireNotNull(cloud) { message }

    companion object {
        const val SHARED_ID_PREFIX = "cloud:"
        const val SHARED_DOCUMENT_PREFIX = "shared://"
    }
}
