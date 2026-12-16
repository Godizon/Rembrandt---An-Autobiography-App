package com.example

import com.example.domain.VisionContextExtractor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VisionContextExtractorTest {
    @Test
    fun removesStatusBarNoiseAndDuplicateOcrLines() {
        val context = VisionContextExtractor.extract(
            "2:35\n5G+\nNeo Early Alert\nNeo Early Alert\nData Engineer role"
        )
        assertEquals("Neo Early Alert", context.heading)
        assertTrue(context.cleanedText.contains("Data Engineer role"))
        assertTrue(!context.cleanedText.contains("2:35"))
        assertEquals(1, context.cleanedText.lines().count { it == "Neo Early Alert" })
    }

    @Test
    fun identifiesEmailAndExtractsContactAndDateDetails() {
        val context = VisionContextExtractor.extract(
            "Interview invitation\nInbox\nFrom: recruiter@example.com\nSubject: Data Engineer\nPlease reply by tomorrow at 10:30 AM"
        )
        assertEquals("Email", context.screenType)
        assertTrue(context.keyDetails.any { it == "recruiter@example.com" })
        assertTrue(context.keyDetails.any { it.equals("tomorrow", true) })
    }

    @Test
    fun preservesVisibleContentWithoutInventingDetails() {
        val raw = "Project update\nThe deployment is complete.\nWaiting for review."
        val context = VisionContextExtractor.extract(raw)
        assertEquals(raw, context.cleanedText)
        assertTrue(context.keyDetails.isEmpty())
    }

    @Test
    fun removesRepeatedLinesEvenWhenTheyAppearFarApart() {
        val context = VisionContextExtractor.extract(
            "Account overview\\nBalance\\n₹2,500\\nRecent activity\\nBalance\\n₹2,500"
        )
        assertEquals(1, context.cleanedText.lines().count { it == "Balance" })
        assertEquals(1, context.cleanedText.lines().count { it == "₹2,500" })
    }
}
