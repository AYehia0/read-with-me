package com.example.musamer

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.musamer.domain.model.PageComment
import com.example.musamer.ui.reader.PageCommentsSheet
import com.example.musamer.ui.theme.AppearanceState
import com.example.musamer.ui.theme.MusamerTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PageCommentsSheetTest {
    @get:Rule
    val compose = createComposeRule()

    private val longText = (1..60).joinToString("\n") { "Line $it of a long comment" }
    private val comments = mutableStateListOf(
        comment(1, "Omar", "Can we talk about this part on Friday?", quote = "highlight it or leave a comment"),
        comment(2, "Nour", longText, canEdit = true)
    )

    private fun comment(
        id: Long,
        author: String,
        text: String,
        quote: String? = null,
        canEdit: Boolean = false
    ) = PageComment(
        id, "shared://b1", 0, quote, text, id, id, null,
        isShared = true, canEdit = canEdit, authorDisplayName = author, authorUsername = author.lowercase()
    )

    private fun showSheet() {
        val preferences = InstrumentationRegistry.getInstrumentation().targetContext
            .getSharedPreferences("comments_sheet_test", Context.MODE_PRIVATE)
        compose.setContent {
            var draft by remember { mutableStateOf("") }
            var editingId by remember { mutableStateOf<Long?>(null) }
            var editDraft by remember { mutableStateOf("") }
            MusamerTheme(remember { AppearanceState(preferences) }) {
                PageCommentsSheet(
                    pageNumber = 23,
                    commentsOnPage = comments,
                    isSharedRoom = true,
                    canAddComment = true,
                    currentUserDisplayName = "Nour",
                    currentUserUsername = "nour",
                    commentDraft = draft,
                    quotedText = null,
                    editingCommentId = editingId,
                    editCommentDraft = editDraft,
                    onCommentDraftChange = { draft = it },
                    onRemoveQuote = {},
                    onEditCommentDraftChange = { editDraft = it },
                    onStartEditing = {
                        editDraft = it.content
                        editingId = it.id
                    },
                    onCancelEditing = { editingId = null },
                    onSaveEdit = { _, _ -> },
                    onRequestDelete = {},
                    onAddComment = {
                        comments += comment(comments.size + 1L, "Nour", it, canEdit = true)
                        draft = ""
                    },
                    onDismiss = {}
                )
            }
        }
        compose.waitForIdle()
    }

    @Test
    fun longCommentExpandsAndTheInputStaysVisible() {
        showSheet()
        compose.onNodeWithText("“highlight it or leave a comment”").assertIsDisplayed()
        compose.onNodeWithText("Add a comment").assertIsDisplayed()
        compose.onNodeWithText("Show more").performClick()
        compose.onNodeWithText("Add a comment").assertIsDisplayed()
        compose.onNodeWithText("Show less").performScrollTo().performClick()
        compose.onNodeWithText("Show more").assertIsDisplayed()
    }

    @Test
    fun addingACommentShowsItAndClearsTheInput() {
        showSheet()
        compose.onNodeWithText("Show more").performClick()
        compose.onNode(hasSetTextAction()).performTextReplacement("See you then")
        compose.onNodeWithText("Add").performClick()
        compose.waitForIdle()
        assertEquals(3, comments.size)
        compose.onNodeWithText("See you then").assertIsDisplayed()
        compose.onNodeWithText("Add a comment").assertIsDisplayed()
    }

    @Test
    fun aLongDraftKeepsAddVisibleAndIsLimited() {
        showSheet()
        compose.onNode(hasSetTextAction()).performTextReplacement("word\n".repeat(500))
        compose.onNodeWithText("Add").assertIsDisplayed().assertIsNotEnabled()
        compose.onNodeWithText("Too long: 2499 of 2000 characters").assertIsDisplayed()
    }

    @Test
    fun editingALongCommentKeepsSaveVisible() {
        showSheet()
        compose.onNodeWithText("Edit").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Save").assertIsDisplayed()
    }
}
