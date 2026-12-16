package com.example

import com.example.data.local.CapturedNotificationEntity
import com.example.data.local.GmailMessageEntity
import com.example.data.local.NotificationCategory
import com.example.data.local.SmsRecordEntity
import com.example.domain.SmartInboxCategory
import com.example.domain.SmartInboxClassifier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SmartInboxClassifierTest {
    @Test
    fun classifiesDirectQuestionsAsNeedingMyReply() {
        val message = CapturedNotificationEntity(
            senderOrTitle = "Maya",
            contentText = "Could you send me the updated document?"
        )
        assertEquals(SmartInboxCategory.NEEDS_MY_REPLY, SmartInboxClassifier.classify(message))
    }

    @Test
    fun classifiesRepliedThreadsAsWaitingForSomeone() {
        val message = CapturedNotificationEntity(
            senderOrTitle = "Rohan",
            contentText = "Thanks, I will check.",
            isReplied = true
        )
        assertEquals(SmartInboxCategory.WAITING_FOR_SOMEONE, SmartInboxClassifier.classify(message))
    }

    @Test
    fun classifiesActionAndImportantMessagesSeparately() {
        val action = CapturedNotificationEntity(contentText = "Please submit the form by Friday.")
        val important = CapturedNotificationEntity(contentText = "Important: don't forget the project review.")
        assertEquals(SmartInboxCategory.ACTION_REQUIRED, SmartInboxClassifier.classify(action))
        assertEquals(SmartInboxCategory.IMPORTANT_NOT_URGENT, SmartInboxClassifier.classify(important))
    }

    @Test
    fun groupsNotificationUpdatesAndExtractsCommitments() {
        val notifications = listOf(
            CapturedNotificationEntity(
                notificationKey = "thread-1",
                category = NotificationCategory.MESSAGE.name,
                senderOrTitle = "Maya Menon",
                appLabel = "WhatsApp",
                contentText = "I'll send the revised deck by tomorrow.",
                timestamp = 200L
            ),
            CapturedNotificationEntity(
                notificationKey = "thread-1",
                category = NotificationCategory.MESSAGE.name,
                senderOrTitle = "Maya Menon",
                appLabel = "WhatsApp",
                contentText = "Can you review it when I send it?",
                timestamp = 300L
            )
        )
        val conversations = SmartInboxClassifier.conversations(notifications, emptyList())
        assertEquals(1, conversations.size)
        assertEquals(2, conversations.single().messageCount)
        assertEquals("Maya Menon", conversations.single().sender)
        assertTrue(conversations.single().commitments.any { it.contains("send the revised deck", true) })
    }

    @Test
    fun classifiesWorkEmailAsActionRequired() {
        val email = GmailMessageEntity(
            id = "email-1",
            senderName = "Project Desk",
            senderEmail = "desk@example.com",
            senderDomain = "example.com",
            subject = "Review requested",
            snippet = "Please approve the draft before the deadline.",
            genre = "WORK_ACTION",
            priorityLabel = "Actionable"
        )
        assertEquals(SmartInboxCategory.ACTION_REQUIRED, SmartInboxClassifier.classify(email))
    }

    @Test
    fun groupsGmailByThreadRatherThanSender() {
        fun email(id: String, thread: String, subject: String) = GmailMessageEntity(
            id = id,
            senderName = "Alex",
            senderEmail = "alex@example.com",
            senderDomain = "example.com",
            subject = subject,
            snippet = "Project update",
            genre = "WORK_ACTION",
            threadId = thread
        )

        val conversations = SmartInboxClassifier.conversations(
            notifications = emptyList(),
            emails = listOf(
                email("m1", "thread-a", "First topic"),
                email("m2", "thread-a", "Follow-up"),
                email("m3", "thread-b", "Different topic")
            )
        )

        assertEquals(2, conversations.size)
        assertEquals(2, conversations.first { it.key == "gmail-thread:thread-a" }.messageCount)
        assertEquals(1, conversations.first { it.key == "gmail-thread:thread-b" }.messageCount)
    }

}
