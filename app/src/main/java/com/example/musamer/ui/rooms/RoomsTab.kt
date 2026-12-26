package com.example.musamer.ui.rooms

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.musamer.R
import com.example.musamer.domain.model.PendingRoomInvitations
import com.example.musamer.domain.model.ReadingRoom
import com.example.musamer.ui.components.AppCard
import com.example.musamer.ui.components.EmptyStateCard
import com.example.musamer.ui.components.SectionHeader

@Composable
internal fun RoomsTabContent(
    rooms: List<ReadingRoom>,
    innerPadding: PaddingValues,
    onRoomClick: (String) -> Unit,
    onCreateRoom: () -> Unit,
    pendingInvitations: PendingRoomInvitations = PendingRoomInvitations(),
    onRespondToInvitation: (String, Boolean) -> Unit = { _, _ -> },
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(innerPadding),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item(key = "rooms_header") {
            SectionHeader(title = "Your rooms", count = rooms.size)
        }

        if (pendingInvitations.incoming.isNotEmpty() || pendingInvitations.joinRequests.isNotEmpty()) {
            item(key = "pending_room_access") {
                AppCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            "Room invitations and requests",
                            style = MaterialTheme.typography.titleSmall
                        )
                        (pendingInvitations.incoming + pendingInvitations.joinRequests).forEach { item ->
                            val isJoinRequest = item.requestType == "code_request"
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = if (isJoinRequest) {
                                        "@${item.otherUsername} wants to join ${item.roomName}"
                                    } else {
                                        "@${item.otherUsername} invited you to ${item.roomName}"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(onClick = { onRespondToInvitation(item.id, true) }) {
                                    Text(if (isJoinRequest) "Approve" else "Accept")
                                }
                                TextButton(onClick = { onRespondToInvitation(item.id, false) }) {
                                    Text("Decline")
                                }
                            }
                        }
                    }
                }
            }
        }

        if (rooms.isEmpty()) {
            item(key = "empty_rooms") {
                EmptyStateCard(
                    title = "A good book is better shared",
                    body = "Create your first room, then add a PDF to start reading.",
                    actionLabel = "Create a room",
                    onAction = onCreateRoom
                )
            }
        } else {
            items(rooms, key = ReadingRoom::id) { room ->
                RoomCard(room, onClick = { onRoomClick(room.id) })
            }
        }
    }
}

@Composable
private fun RoomCard(room: ReadingRoom, onClick: () -> Unit) {
    val context = LocalContext.current
    AppCard(
        modifier = Modifier.fillMaxWidth(),
        onClick = onClick
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                modifier = Modifier.size(40.dp),
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = room.name.firstOrNull()?.uppercase() ?: "R",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(
                    text = room.name,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = if (room.isShared) "Shared · ${room.code}" else "On this device · ${room.code}",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = FontFamily.Monospace
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(
                onClick = { copyRoomCode(context, room.code) },
                modifier = Modifier.semantics { contentDescription = "Copy room code" }
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_copy),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                painter = painterResource(R.drawable.ic_arrow_forward),
                contentDescription = "Open ${room.name}",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(end = 6.dp)
            )
        }
    }
}
