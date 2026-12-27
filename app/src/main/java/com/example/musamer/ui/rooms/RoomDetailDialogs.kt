package com.example.musamer.ui.rooms

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.musamer.domain.model.ReadingBook
import com.example.musamer.domain.model.RoomMember
import com.example.musamer.domain.model.RoomPermissions

@Composable
internal fun RenameRoomDialog(
    roomName: String,
    onRoomNameChange: (String) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Rename room") },
        text = {
            OutlinedTextField(
                value = roomName,
                onValueChange = onRoomNameChange,
                label = { Text("Room name") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp)
            )
        },
        confirmButton = {
            TextButton(enabled = roomName.isNotBlank(), onClick = onConfirm) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
internal fun InviteMemberDialog(
    roomName: String,
    username: String,
    permissions: RoomPermissions,
    error: String?,
    onUsernameChange: (String) -> Unit,
    onPermissionsChange: (RoomPermissions) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Invite to $roomName") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = username,
                    onValueChange = {
                        onUsernameChange(
                            it.lowercase()
                                .filter { char -> char.isLetterOrDigit() || char == '_' }
                                .take(24)
                        )
                    },
                    label = { Text("Username") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp)
                )
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                PermissionChoices(permissions, onPermissionsChange)
                Text(
                    "They must accept the invitation before joining.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            TextButton(enabled = username.length >= 3, onClick = onConfirm) {
                Text("Invite")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
internal fun DeleteRoomDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Delete room?") },
        text = {
            Text(
                "This removes the room and its saved progress. Shared PDFs are deleted for all members; original files on your device remain."
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text("Delete") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
internal fun EditMemberPermissionsDialog(
    member: RoomMember,
    onSave: (RoomPermissions) -> Unit,
    onDismiss: () -> Unit
) {
    var draft by remember(member.userId) { mutableStateOf(member.permissions) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Permissions for @${member.username}") },
        text = { PermissionChoices(draft) { draft = it } },
        confirmButton = {
            TextButton(onClick = { onSave(draft) }) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
internal fun RemoveBookDialog(
    book: ReadingBook,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Remove book?") },
        text = {
            Text(
                if (book.isShared) {
                    "Remove ${book.title} from this room? Its shared PDF will be deleted for all members; the original local file remains."
                } else {
                    "Remove ${book.title} from this room? The PDF file on your device will remain."
                }
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text("Remove") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun PermissionChoices(
    permissions: RoomPermissions,
    onChange: (RoomPermissions) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            "What can this member do?",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface
        )
        PermissionChoice("Add PDFs", permissions.canAddBooks) {
            onChange(permissions.copy(canAddBooks = it))
        }
        PermissionChoice("Delete PDFs", permissions.canRemoveBooks) {
            onChange(permissions.copy(canRemoveBooks = it))
        }
        PermissionChoice("Comment and highlight", permissions.canAnnotate) {
            onChange(permissions.copy(canAnnotate = it))
        }
    }
}

@Composable
private fun PermissionChoice(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable { onCheckedChange(!checked) },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(checked = checked, onCheckedChange = onCheckedChange)
        Text(label, style = MaterialTheme.typography.bodyMedium)
    }
}

internal fun copyRoomCode(context: Context, roomCode: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText("Room code", roomCode))
    Toast.makeText(context, "Room code copied", Toast.LENGTH_SHORT).show()
}

internal fun showRoomError(context: Context, message: String) {
    Toast.makeText(context, message, Toast.LENGTH_LONG).show()
}
