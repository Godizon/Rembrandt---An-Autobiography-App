package com.example

import com.example.data.local.AppFilter
import com.example.data.local.CapturedNotificationEntity
import com.example.data.local.ContactWatchRuleEntity
import com.example.data.local.EmailGenre
import com.example.data.local.ExpenseSplitEntity
import com.example.data.local.KnownPersonEntity
import com.example.data.local.MemoryEntryEntity
import com.example.data.local.MemoryType
import com.example.data.local.NotificationCategory
import com.example.data.local.PlaceTaskEntity
import com.example.data.local.SmsCategory
import com.example.data.local.TransactionDirection
import com.example.domain.DeviceContact
import com.example.domain.EmailCategorizer
import com.example.domain.LocalJournalSummarizer
import com.example.domain.NameResolution
import com.example.domain.NotificationParsers
import com.example.domain.PeopleResolver
import com.example.domain.PetrichorMemoryContext
import com.example.domain.SmsCategorizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RembrandtDomainTest {

    @Test
    fun parsesUpiNotificationCorrectly() {
        val parsed = NotificationParsers.parse(
            packageName = "com.google.android.apps.nbu.paisa.user",
            title = "Paid ₹480.50 to Blue Tokai",
            body = "You paid ₹480.50 to Blue Tokai via UPI",
            monitorWhatsApp = true,
            monitorGmail = true,
            monitorMessages = true,
            monitorUpi = true
        )
        assertNotNull(parsed)
        assertEquals(NotificationCategory.UPI, parsed!!.category)
        assertEquals(480.50, parsed.amount!!, 0.01)
        assertTrue(parsed.merchantOrPayee!!.contains("Blue Tokai"))
    }

    @Test
    fun parsesGmailAndMatchesWatchRule() {
        val parsed = NotificationParsers.parse(
            packageName = "com.google.android.gm",
            title = "Dr. Meera Nair",
            body = "Appointment invoice attached for tomorrow",
            monitorWhatsApp = true,
            monitorGmail = true,
            monitorMessages = true,
            monitorUpi = true
        )
        assertNotNull(parsed)
        assertEquals(NotificationCategory.EMAIL, parsed!!.category)

        val rule = ContactWatchRuleEntity(
            contactName = "invoice",
            appFilter = AppFilter.GMAIL.name,
            delayMinutes = 10
        )
        assertTrue(
            NotificationParsers.matchesWatchRule(
                rule = rule,
                packageName = "com.google.android.gm",
                senderOrTitle = parsed.senderOrTitle,
                contentText = parsed.contentText
            )
        )
    }

    @Test
    fun filtersOtpNoiseWhenEnabled() {
        assertTrue(
            NotificationParsers.isOtpOrNoise(
                title = "Bank Alert",
                body = "Your verification code is 492011. Do not share OTP.",
                filterOtps = true
            )
        )
        assertFalse(
            NotificationParsers.isOtpOrNoise(
                title = "Rohan",
                body = "Dinner at 8?",
                filterOtps = true
            )
        )
    }

    @Test
    fun textRankSummarizerClustersDayEvents() {
        val day = "2026-12-13"
        val notifs = listOf(
            CapturedNotificationEntity(
                packageName = "com.whatsapp",
                appLabel = "WhatsApp",
                category = NotificationCategory.MESSAGE.name,
                senderOrTitle = "Rohan",
                contentText = "Meet me at Indiranagar metro at 6pm",
                dayKey = day
            ),
            CapturedNotificationEntity(
                packageName = "com.google.android.gm",
                appLabel = "Gmail",
                category = NotificationCategory.EMAIL.name,
                senderOrTitle = "Clinic Desk",
                contentText = "Invoice for blood test ready",
                dayKey = day
            )
        )
        val memories = listOf(
            MemoryEntryEntity(
                type = MemoryType.NOTE.name,
                title = "Book recommendation",
                body = "Rohan suggested reading Meditations",
                placeName = "Indiranagar",
                dayKey = day
            )
        )
        val expenses = listOf(
            ExpenseSplitEntity(
                memoryId = "m1",
                merchant = "Blue Tokai",
                upiApp = "Google Pay",
                totalAmount = 600.0,
                splitMode = "EQUAL",
                peopleCount = 2,
                perPersonAmount = 300.0,
                dayKey = day
            )
        )

        val digest = LocalJournalSummarizer.summarizeDay(day, notifs, memories, expenses)
        assertTrue(digest.headline.contains("600"))
        assertTrue(digest.conversationsSummary.contains("Rohan"))
        assertTrue(digest.gmailSummary.contains("Clinic Desk"))
        assertTrue(digest.spendingSummary.contains("Blue Tokai"))
        assertTrue(digest.placesNotesSummary.contains("Indiranagar"))
        assertTrue(digest.keyTakeaways.isNotBlank())
    }

    @Test
    fun smsCategorizerDetectsTransactionsPromosAndOtps() {
        val debit = SmsCategorizer.classify(
            address = "VM-HDFCBK-S",
            body = "Rs.1,249.50 debited from A/c XX4821 on 13-12-26 to Swiggy via UPI Ref 982311.",
            timestamp = 1700000000000L
        )
        assertEquals(SmsCategory.TRANSACTION.name, debit.category)
        assertEquals(TransactionDirection.DEBIT.name, debit.direction)
        assertEquals(1249.50, debit.amount!!, 0.01)
        assertEquals("UPI", debit.paymentMode)
        assertEquals("XX4821", debit.accountMask)
        assertTrue(debit.merchant!!.contains("Swiggy"))

        val credit = SmsCategorizer.classify(
            address = "AD-ICICIB-S",
            body = "INR 5,000.00 credited to your A/c XX9012 via IMPS from Rohan.",
            timestamp = 1700000001000L
        )
        assertEquals(SmsCategory.TRANSACTION.name, credit.category)
        assertEquals(TransactionDirection.CREDIT.name, credit.direction)
        assertEquals(5000.0, credit.amount!!, 0.01)

        val promo = SmsCategorizer.classify(
            address = "AD-MYNTRA-P",
            body = "Mega Sale! Flat 40% OFF on winter styles. Use code WARM40 & shop now!",
            timestamp = 1700000002000L
        )
        assertEquals(SmsCategory.PROMOTION.name, promo.category)
        assertTrue(promo.promoTag!!.contains("40%"))

        val otp = SmsCategorizer.classify(
            address = "VK-SBIOTP-S",
            body = "Your OTP is 839201 for Rs 450 transaction. Never share one time password.",
            timestamp = 1700000003000L
        )
        assertEquals(SmsCategory.OTP.name, otp.category)
    }

    @Test
    fun emailCategorizerParsesSenderAndGenres() {
        val finance = EmailCategorizer.classify(
            id = "e1",
            rawFrom = "\"HDFC Bank Alerts\" <alerts@hdfcbank.net>",
            subject = "Monthly Credit Card Statement & Payment Due",
            snippet = "Your statement for December is ready.",
            labelIds = listOf("INBOX")
        )
        assertEquals("HDFC Bank Alerts", finance.senderName)
        assertEquals("hdfcbank.net", finance.senderDomain)
        assertEquals(EmailGenre.FINANCE_BILLS.name, finance.genre)

        val travel = EmailCategorizer.classify(
            id = "e2",
            rawFrom = "IndiGo Airlines <reservations@goindigo.in>",
            subject = "Your Flight Itinerary & Boarding Pass PNR X9K2L",
            snippet = "Check-in is open for Bengaluru to Mumbai.",
            labelIds = listOf("INBOX")
        )
        assertEquals(EmailGenre.TRAVEL_BOOKINGS.name, travel.genre)

        val newsletter = EmailCategorizer.classify(
            id = "e3",
            rawFrom = "Morning Brew <crew@morningbrew.com>",
            subject = "Daily Brief: Markets & AI",
            snippet = "Top stories curated for today.",
            hasListUnsubscribe = true
        )
        assertEquals(EmailGenre.NEWSLETTERS.name, newsletter.genre)

        val promo = EmailCategorizer.classify(
            id = "e4",
            rawFrom = "Flipkart Offers <offers@flipkart.com>",
            subject = "Flash Deal: Save 50% on Electronics",
            snippet = "Limited offer ends tonight. Shop now!",
            labelIds = listOf("CATEGORY_PROMOTIONS")
        )
        assertEquals(EmailGenre.PROMOTIONS.name, promo.genre)
    }

    @Test
    fun peopleResolverMatchesContactsNicknamesAndUnknowns() {
        val contacts = listOf(
            DeviceContact(lookupKey = "k1", displayName = "Rohan Sharma", phoneOrHandle = "+91 9876543210"),
            DeviceContact(lookupKey = "k2", displayName = "Maya Menon", phoneOrHandle = "+91 9123456789")
        )
        val known = listOf(
            KnownPersonEntity(
                displayName = "Rohan Sharma",
                nicknamesJson = KnownPersonEntity.stringListToJson(listOf("Ro", "Bunty")),
                relationshipOrNote = "College friend"
            )
        )

        val splitNames = PeopleResolver.extractParticipantNames("Bunty, May & Kabir")
        assertEquals(listOf("Bunty", "May", "Kabir"), splitNames)

        val buntyRes = PeopleResolver.resolveName("Bunty", contacts, known)
        assertTrue(buntyRes is NameResolution.Known)
        assertEquals("Rohan Sharma", (buntyRes as NameResolution.Known).person.displayName)
        assertTrue(buntyRes.matchedViaNickname)

        val mayRes = PeopleResolver.resolveName("May", contacts, known)
        assertTrue(mayRes is NameResolution.ContactCandidates)
        assertEquals("Maya Menon", (mayRes as NameResolution.ContactCandidates).candidates.first().displayName)

        val kabirRes = PeopleResolver.resolveName("Kabir", contacts, known)
        assertTrue(kabirRes is NameResolution.Unknown)

        val mentioned = PeopleResolver.extractMentionedNames(
            text = "Had coffee with bunty and @Kabir near Indiranagar",
            knownPeople = known,
            contacts = contacts
        )
        assertTrue(mentioned.any { it.equals("bunty", ignoreCase = true) })
        assertTrue(mentioned.any { it.equals("Kabir", ignoreCase = true) })
    }

    @Test
    fun watchRuleMatchesNicknamesAndMonthlyExpenseExcludesSpam() {
        val known = listOf(
            KnownPersonEntity(
                displayName = "Rohan Sharma",
                nicknamesJson = KnownPersonEntity.stringListToJson(listOf("Ro", "Bunty"))
            )
        )
        val rule = ContactWatchRuleEntity(
            contactName = "Rohan Sharma",
            appFilter = AppFilter.WHATSAPP.name,
            delayMinutes = 10
        )
        assertTrue(
            NotificationParsers.matchesWatchRule(
                rule = rule,
                packageName = "com.whatsapp",
                senderOrTitle = "Bunty (2 messages)",
                contentText = "Are you free?",
                knownPeople = known
            )
        )
        assertFalse(
            NotificationParsers.matchesWatchRule(
                rule = ContactWatchRuleEntity(contactName = "Ro", appFilter = AppFilter.WHATSAPP.name),
                packageName = "com.whatsapp",
                senderOrTitle = "Robert",
                contentText = "Hello",
                knownPeople = emptyList()
            )
        )

        val month = "2026-12"
        val realDebit = SmsCategorizer.classify(
            address = "VM-HDFCBK-S",
            body = "Rs.500 debited from A/c XX1234 to Blue Tokai via UPI.",
            timestamp = 1797150000000L
        ).copy(dayKey = "2026-12-13")
        val spamDebit = SmsCategorizer.classify(
            address = "AD-SCAM-P",
            body = "Rs.9999 debited alert! Click link to claim refund.",
            timestamp = 1797150001000L
        ).copy(dayKey = "2026-12-13")
        val loggedExpense = ExpenseSplitEntity(
            memoryId = "m1",
            merchant = "Uber",
            upiApp = "GPay",
            totalAmount = 250.0,
            dayKey = "2026-12-13"
        )

        val beforeSpamMark = LocalJournalSummarizer.calculateMonthlyExpenseTotal(
            monthPrefix = month,
            smsRecords = listOf(realDebit, spamDebit),
            expenses = listOf(loggedExpense)
        )
        assertEquals(250.0 + 500.0 + 9999.0, beforeSpamMark, 0.01)

        val afterSpamMark = LocalJournalSummarizer.calculateMonthlyExpenseTotal(
            monthPrefix = month,
            smsRecords = listOf(realDebit, spamDebit.copy(category = SmsCategory.SPAM.name)),
            expenses = listOf(loggedExpense)
        )
        assertEquals(750.0, afterSpamMark, 0.01)
    }

    @Test
    fun whatsappGroupsAndPhoneNumbersMatchWatchRules() {
        val groupParsed = NotificationParsers.parse(
            packageName = "com.whatsapp",
            title = "Family Group (3 messages)",
            body = "Mom: Don't forget groceries",
            monitorWhatsApp = true,
            monitorGmail = true,
            monitorMessages = true,
            monitorUpi = true,
            conversationTitle = "Family Group (3 messages)",
            isGroupConversation = true,
            styleSenders = listOf("Mom")
        )
        assertNotNull(groupParsed)
        assertTrue(groupParsed!!.isGroup)
        assertEquals("Family Group", groupParsed.groupName)
        assertEquals("Mom · Family Group", groupParsed.senderOrTitle)

        // Watching a specific contact catches them inside a group
        val momRule = ContactWatchRuleEntity(
            contactName = "Mom",
            appFilter = AppFilter.WHATSAPP.name
        )
        assertTrue(
            NotificationParsers.matchesWatchRule(
                rule = momRule,
                packageName = "com.whatsapp",
                senderOrTitle = groupParsed.senderOrTitle,
                contentText = groupParsed.contentText,
                groupName = groupParsed.groupName,
                extraSenders = groupParsed.memberSenders
            )
        )

        // Watching the group name catches any message in that group
        val groupRule = ContactWatchRuleEntity(
            contactName = "Family Group",
            appFilter = AppFilter.WHATSAPP.name
        )
        assertTrue(
            NotificationParsers.matchesWatchRule(
                rule = groupRule,
                packageName = "com.whatsapp",
                senderOrTitle = groupParsed.senderOrTitle,
                contentText = groupParsed.contentText,
                groupName = groupParsed.groupName,
                extraSenders = groupParsed.memberSenders
            )
        )

        // Phone number normalization catches contact even if WhatsApp shows formatted phone number
        val known = listOf(
            KnownPersonEntity(
                displayName = "Rohan Sharma",
                phoneOrHandle = "+91 98765 43210"
            )
        )
        val rohanRule = ContactWatchRuleEntity(
            contactName = "Rohan Sharma",
            appFilter = AppFilter.WHATSAPP.name
        )
        assertTrue(
            NotificationParsers.matchesWatchRule(
                rule = rohanRule,
                packageName = "com.whatsapp",
                senderOrTitle = "9876543210 · Flatmates",
                contentText = "Keys are on the table",
                knownPeople = known,
                groupName = "Flatmates",
                extraSenders = listOf("9876543210")
            )
        )
    }

    @Test
    fun summaryLinesAndOneToOneMessagingStyleMatchRules() {
        // 1:1 MessagingStyle where styleSenders matches the title should NOT falsely mark isGroup = true
        val oneToOne = NotificationParsers.parse(
            packageName = "com.whatsapp",
            title = "Lakshmi SR",
            body = "Lakshmi SR: Hey there",
            monitorWhatsApp = true,
            monitorGmail = true,
            monitorMessages = true,
            monitorUpi = true,
            conversationTitle = "",
            isGroupConversation = false,
            styleSenders = listOf("Lakshmi SR")
        )
        assertNotNull(oneToOne)
        assertFalse(oneToOne!!.isGroup)
        assertEquals("Lakshmi SR", oneToOne.senderOrTitle)

        val lakshmiRule = ContactWatchRuleEntity(
            contactName = "Lakshmi SR",
            appFilter = AppFilter.WHATSAPP.name,
            delayMinutes = 5
        )
        assertTrue(
            NotificationParsers.matchesWatchRule(
                rule = lakshmiRule,
                packageName = "com.whatsapp",
                senderOrTitle = oneToOne.senderOrTitle,
                contentText = oneToOne.contentText
            )
        )

        // Bundled summary fallback lines
        val summaryLines = NotificationParsers.parseSummaryLines(
            listOf(
                "Study on Mangosteen: Notes uploaded",
                "Lakshmi SR: Call me when free",
                "+7 more messages"
            )
        )
        assertEquals(2, summaryLines.size)
        assertEquals("Study on Mangosteen", summaryLines[0].sender)
        assertEquals("Lakshmi SR", summaryLines[1].sender)
        assertEquals("Call me when free", summaryLines[1].message)
    }

    @Test
    fun petrichorMemoryContextAnswersAndBuildsContext() {
        val day = "2026-12-13"
        val memories = listOf(
            MemoryEntryEntity(
                type = MemoryType.NOTE.name,
                title = "Passport renewal docs",
                body = "Need Aadhaar + old passport copy at Koramangala PSK",
                placeName = "Koramangala",
                dayKey = day
            )
        )
        val expenses = listOf(
            ExpenseSplitEntity(
                memoryId = "e1",
                merchant = "Blue Tokai",
                upiApp = "GPay",
                totalAmount = 600.0,
                splitMode = "EQUAL",
                peopleCount = 2,
                participants = "Rohan Sharma",
                perPersonAmount = 300.0,
                isSettled = false,
                dayKey = day
            )
        )
        val unreplied = listOf(
            CapturedNotificationEntity(
                packageName = "com.whatsapp",
                appLabel = "WhatsApp",
                category = NotificationCategory.MESSAGE.name,
                senderOrTitle = "Lakshmi SR",
                contentText = "I want to kiss you 💋",
                dayKey = day
            )
        )
        val placeTasks = listOf(
            PlaceTaskEntity(
                placeName = "Supermarket",
                latitude = 12.9,
                longitude = 77.6,
                title = "Buy coffee beans & oat milk",
                isActive = true
            )
        )

        val brief = PetrichorMemoryContext.buildContextBrief(
            query = "Where did I note passport docs and what did I spend?",
            memories = memories,
            expenses = expenses,
            unreplied = unreplied,
            smsRecords = emptyList(),
            gmailMessages = emptyList(),
            placeTasks = placeTasks,
            knownPeople = emptyList(),
            dayKey = day
        )
        assertTrue(brief.contains("600"))
        assertTrue(brief.contains("Blue Tokai"))
        assertTrue(brief.contains("Passport renewal docs"))
        assertTrue(brief.contains("Lakshmi SR"))

        val spendAnswer = PetrichorMemoryContext.answerLocallyWithoutLlm(
            query = "How much did I spend and who owes me on splits?",
            memories = memories,
            expenses = expenses,
            unreplied = unreplied,
            smsRecords = emptyList(),
            gmailMessages = emptyList(),
            placeTasks = placeTasks,
            knownPeople = emptyList(),
            dayKey = day
        )
        assertTrue(spendAnswer.contains("600"))
        assertTrue(spendAnswer.contains("Rohan Sharma"))

        val replyAnswer = PetrichorMemoryContext.answerLocallyWithoutLlm(
            query = "Who haven't I replied to on WhatsApp?",
            memories = memories,
            expenses = expenses,
            unreplied = unreplied,
            smsRecords = emptyList(),
            gmailMessages = emptyList(),
            placeTasks = placeTasks,
            knownPeople = emptyList(),
            dayKey = day
        )
        assertTrue(replyAnswer.contains("Lakshmi SR"))
        assertTrue(replyAnswer.contains("I want to kiss you 💋"))
    }
}
