package com.example

import com.example.data.local.CapturedNotificationEntity
import com.example.domain.ContextualActionKind
import com.example.domain.ContextualActionRouter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ContextualActionRouterTest {
    @Test
    fun suggestsDraftForDirectQuestionWithoutSending() {
        val suggestion = ContextualActionRouter.suggest(
            CapturedNotificationEntity(
                senderOrTitle = "Maya",
                contentText = "Could you send me the updated document?"
            )
        )
        assertNotNull(suggestion)
        assertEquals(ContextualActionKind.DRAFT_REPLY, suggestion!!.kind)
        assertTrue(suggestion.prompt.contains("do not send", ignoreCase = true))
    }

    @Test
    fun suggestsTrackingForExplicitCommitment() {
        val suggestion = ContextualActionRouter.suggest(
            CapturedNotificationEntity(
                senderOrTitle = "Rohan",
                contentText = "I'll send the revised deck by tomorrow."
            )
        )
        assertNotNull(suggestion)
        assertEquals(ContextualActionKind.TRACK_COMMITMENT, suggestion!!.kind)
        assertTrue(suggestion.prompt.contains("Do not create a reminder"))
    }

    @Test
    fun suggestsReviewForTimeSensitiveTask() {
        val suggestion = ContextualActionRouter.suggest(
            CapturedNotificationEntity(
                senderOrTitle = "Project Desk",
                contentText = "Please submit the report by Friday."
            )
        )
        assertNotNull(suggestion)
        assertEquals(ContextualActionKind.REVIEW_FOLLOW_UP, suggestion!!.kind)
    }

    @Test
    fun ignoresInformationalMessagesWithoutActionCues() {
        assertNull(
            ContextualActionRouter.suggest(
                CapturedNotificationEntity(
                    senderOrTitle = "News",
                    contentText = "The office cafeteria has a new menu today."
                )
            )
        )
    }
}
