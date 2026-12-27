package com.example.musamer.ui.rooms

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.musamer.domain.model.BookWithProgress
import com.example.musamer.domain.model.ReadingBook
import com.example.musamer.domain.repository.RoomRepository
import com.example.musamer.ui.components.EmptyStateCard
import com.example.musamer.ui.components.SectionHeader
import com.example.musamer.ui.reader.BookCoverImage
import android.widget.Toast
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    repository: RoomRepository,
    innerPadding: PaddingValues = PaddingValues(0.dp),
    onOpenBook: (ReadingBook) -> Unit
) {
    val allBooks by remember(repository) { repository.observeAllBooksWithProgress() }
        .collectAsState(initial = emptyList())

    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var searchQuery by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(repository) {
        try {
            // Load this list only when the tab opens.
            repository.refreshLibrary()
        } catch (error: Exception) {
            if (error is CancellationException) throw error
            Toast.makeText(
                context,
                error.message ?: "Your books could not be loaded.",
                Toast.LENGTH_LONG
            ).show()
        }
    }
    val query = searchQuery.trim()
    val matchingBooks = allBooks.filter { book ->
        book.bookTitle.contains(query, ignoreCase = true) ||
            book.roomName.contains(query, ignoreCase = true)
    }

    Box(
        modifier = Modifier.fillMaxSize().padding(innerPadding)
    ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 16.dp, end = 28.dp, top = 8.dp, bottom = 16.dp
                ),
                verticalArrangement = Arrangement.spacedBy(0.dp)
            ) {
                item(key = "library_header") {
                    Box(Modifier.padding(bottom = 12.dp)) {
                        SectionHeader(title = "Your books", count = matchingBooks.size)
                    }
                }

                item(key = "library_search") {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 12.dp),
                        label = { Text("Search by title or room") },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                TextButton(onClick = { searchQuery = "" }) {
                                    Text("Clear")
                                }
                            }
                        }
                    )
                }

                if (allBooks.isEmpty()) {
                    item(key = "empty_library") {
                        EmptyStateCard(
                            title = "Your library is empty",
                            body = "Create a room and add PDFs — they appear here.",
                            modifier = Modifier.padding(top = 8.dp)
                        )
                    }
                } else if (matchingBooks.isEmpty()) {
                    item(key = "no_matching_books") {
                        EmptyStateCard(
                            title = "No matching books",
                            body = "Try another title or room name.",
                            modifier = Modifier.padding(top = 8.dp)
                        )
                    }
                } else {
                    items(matchingBooks, key = { it.bookId }) { book ->
                        LibraryBookCard(
                            book = book,
                            onClick = {
                                onOpenBook(
                                    ReadingBook(
                                        id = book.bookId,
                                        roomId = "",
                                        title = book.bookTitle,
                                        documentUri = book.documentUri,
                                        addedAt = book.addedAt,
                                        isShared = book.documentUri.startsWith("shared://")
                                    )
                                )
                            }
                        )
                    }
                }
            }

            // Draggable scrollbar on the right edge
            if (allBooks.size > 3) {
                LibraryScrollbar(
                    listState = listState,
                    totalItems = allBooks.size + 1, // +1 for header item
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .fillMaxHeight()
                        .padding(end = 2.dp, top = 56.dp) // below header
                )
            }
    }
}

@Composable
private fun LibraryScrollbar(
    listState: LazyListState,
    totalItems: Int,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    var trackHeightPx by remember { mutableFloatStateOf(0f) }
    val thumbHeightDp = 48.dp

    // Fraction of the way through the list (0..1), reactive to scroll state
    val thumbFraction by remember(listState) {
        derivedStateOf {
            if (totalItems <= 1) 0f
            else listState.firstVisibleItemIndex.toFloat() / (totalItems - 1).toFloat()
        }
    }

    val animatedFraction by animateFloatAsState(
        targetValue = thumbFraction,
        animationSpec = tween(80),
        label = "scrollbar"
    )

    Box(
        modifier = modifier
            .width(12.dp)
            .onGloballyPositioned { trackHeightPx = it.size.height.toFloat() }
    ) {
        // Track
        Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight()
                .width(4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
        )

        // Thumb
        val thumbHeightPx = with(density) { thumbHeightDp.toPx() }
        val maxOffsetPx = (trackHeightPx - thumbHeightPx).coerceAtLeast(0f)
        val thumbOffsetDp = with(density) { (animatedFraction * maxOffsetPx).toDp() }

        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .width(8.dp)
                .height(thumbHeightDp)
                .offset(y = thumbOffsetDp)
                .clip(RoundedCornerShape(4.dp))
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.55f))
                .draggable(
                    orientation = Orientation.Vertical,
                    state = rememberDraggableState { deltaPx ->
                        if (maxOffsetPx > 0f && totalItems > 1) {
                            val currentOffsetPx = thumbFraction * maxOffsetPx
                            val newFraction = ((currentOffsetPx + deltaPx) / maxOffsetPx)
                                .coerceIn(0f, 1f)
                            val targetIndex = (newFraction * (totalItems - 1))
                                .roundToInt()
                                .coerceIn(0, totalItems - 1)
                            scope.launch { listState.scrollToItem(targetIndex) }
                        }
                    }
                )
        )
    }
}

@Composable
private fun LibraryBookCard(
    book: BookWithProgress,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BookCoverImage(
                    documentUri = book.documentUri,
                    fallbackLetter = book.bookTitle.firstOrNull()?.uppercase() ?: "B",
                    modifier = Modifier.size(width = 56.dp, height = 72.dp),
                    shape = RoundedCornerShape(8.dp)
                )

                Spacer(Modifier.width(14.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = book.bookTitle,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = book.roomName,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(Modifier.height(6.dp))

                    val pageLabel = when {
                        book.currentPage == null -> "Not started"
                        book.pageCount != null && book.pageCount > 0 ->
                            "Page ${book.currentPage + 1} of ${book.pageCount}"
                        else -> "Page ${book.currentPage + 1}"
                    }
                    Text(
                        text = pageLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(Modifier.height(4.dp))

                    LinearProgressIndicator(
                        progress = { book.progressFraction },
                        modifier = Modifier.fillMaxWidth().height(4.dp),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                    )

                    Spacer(Modifier.height(4.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "completed ${book.progressPercent}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.weight(1f))
                        if (book.currentPage != null && book.currentPage > 0) {
                            TextButton(
                                onClick = onClick,
                                contentPadding = PaddingValues(horizontal = 0.dp, vertical = 0.dp)
                            ) {
                                Text(
                                    text = "→ Continue reading",
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        }
                    }
                }
            }

            // Divider
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp)
                    .height(0.5.dp),
                color = MaterialTheme.colorScheme.outlineVariant
            ) {}
        }
    }
}
