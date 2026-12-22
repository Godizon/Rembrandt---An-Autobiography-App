package com.example

import com.example.data.local.CapturedNotificationEntity
import com.example.data.local.SmartInboxCategory
import com.example.domain.SmartInboxAnalyzer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class SmartInboxAnalyzerTest {
    @Test
    fun detectsWaitingOnSomeoneCommitment() {
        val source = CapturedNotificationEntity(
            packageName = "com.whatsapp",
            appLabel = "WhatsApp",
            senderOrTitle = "Maya",
            contentText = "I'll send the revised document by tomorrow.",
            timestamp = System.currentTimeMillis()
        )
        val insight = SmartInboxAnalyzer.analyze(source)
        assertEquals(SmartInboxCategory.WAITING_FOR_SOMEONE.name, insight.category)
        assertNotNull(insight.commitmentText)
    }

    @Test
    fun classifiesDirectRequestAsActionRequired() {
        val source = CapturedNotificationEntity(
            packageName = "com.whatsapp",
            appLabel = "WhatsApp",
            senderOrTitle = "Asha",
            contentText = "Could you please review the draft?",
            timestamp = System.currentTimeMillis()
        )
        val insight = SmartInboxAnalyzer.analyze(source)
        assertEquals(SmartInboxCategory.ACTION_REQUIRED.name, insight.category)
    }
}
