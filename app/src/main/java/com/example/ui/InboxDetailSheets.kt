package com.example.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.CallSplit
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.LocalOffer
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Report
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.EmailGenre
import com.example.data.local.GmailMessageEntity
import com.example.data.local.SmsCategory
import com.example.data.local.SmsRecordEntity
import com.example.data.local.TransactionDirection
import com.example.data.local.formatDayHeader
import com.example.data.local.formatTimeShort
import com.example.domain.LocalJournalSummarizer
import com.example.ui.theme.JetBrainsMonoFontFamily

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SmsReaderSheet(
    sms: SmsRecordEntity,
    onMarkCategory: (SmsCategory) -> Unit,
    onRestore: () -> Unit,
    onAddAsExpense: () -> Unit,
    onDismiss: () -> Unit
) {
    BackHandler { onDismiss() }
    val context = LocalContext.current
    val category = SmsCategory.entries.firstOrNull { it.name == sms.category } ?: SmsCategory.OTHER
    val direction = TransactionDirection.entries.firstOrNull { it.name == sms.direction } ?: TransactionDirection.UNKNOWN
    val isPromoOrSpam = category == SmsCategory.PROMOTION || category == SmsCategory.SPAM
    StudioMemoryDetailSheet(
        title = sms.merchant?.takeIf { it.isNotBlank() } ?: sms.address,
        category = "SMS · " + category.label,
        source = sms.address,
        timestamp = formatDayHeader(sms.dayKey) + " · " + formatTimeShort(sms.timestamp),
        onDismiss = onDismiss,
        content = {
            if (sms.amount != null && category == SmsCategory.TRANSACTION) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(direction.label, style = MaterialTheme.typography.labelMedium)
                            val rail = listOfNotNull(sms.paymentMode, sms.accountMask).joinToString(" • ")
                            if (rail.isNotBlank()) Text(rail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(
                            "₹" + LocalJournalSummarizer.formatMoney(sms.amount),
                            style = MaterialTheme.typography.headlineSmall,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                SelectionContainer {
                    Text(sms.body, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(16.dp))
                }
            }
            Text(
                if (isPromoOrSpam) "Currently marked as " + category.label + " and excluded from monthly expenses."
                else "Classify or exclude from monthly expenses:",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (category != SmsCategory.PROMOTION) OutlinedButton(onClick = { onMarkCategory(SmsCategory.PROMOTION) }) {
                    Icon(Icons.Rounded.LocalOffer, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp)); Text("Mark Promo")
                }
                if (category != SmsCategory.SPAM) OutlinedButton(onClick = { onMarkCategory(SmsCategory.SPAM) }) {
                    Icon(Icons.Rounded.Report, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp)); Text("Mark Spam")
                }
                if (isPromoOrSpam) OutlinedButton(onClick = onRestore) {
                    Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp)); Text("Restore")
                }
                TextButton(onClick = {
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("sms:" + sms.address))) }
                }) {
                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp)); Text("Messages App")
                }
            }
        },
        primaryAction = {
            if (category == SmsCategory.TRANSACTION && sms.amount != null && !sms.importedToExpense) {
                Button(onClick = onAddAsExpense) {
                    Icon(Icons.Rounded.CallSplit, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp)); Text("Add & Split")
                }
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EmailReaderSheet(
    email: GmailMessageEntity,
    onChangeGenre: (EmailGenre) -> Unit,
    onWatchSender: () -> Unit,
    onSaveToTimeline: () -> Unit,
    onDismiss: () -> Unit
) {
    BackHandler { onDismiss() }
    val context = LocalContext.current
    val currentGenre = EmailGenre.entries.firstOrNull { it.name == email.genre } ?: EmailGenre.SOCIAL_UPDATES
    StudioMemoryDetailSheet(
        title = email.subject.ifBlank { "Email from " + email.senderName },
        category = "EMAIL · " + currentGenre.label,
        source = email.senderName + " <" + email.senderEmail + ">",
        timestamp = formatDayHeader(email.dayKey) + " · " + formatTimeShort(email.timestamp),
        onDismiss = onDismiss,
        content = {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                SelectionContainer {
                    Text(
                        email.bodyText.ifBlank { email.snippet.ifBlank { "(Empty email body)" } },
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
            Text("Category / Genre", style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                EmailGenre.entries.forEach { genre ->
                    FilterChip(
                        selected = currentGenre == genre,
                        onClick = { onChangeGenre(genre) },
                        label = { Text(genre.label) },
                        modifier = Modifier.testTag("email_genre_chip_" + genre.name)
                    )
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (currentGenre != EmailGenre.PROMOTIONS) OutlinedButton(onClick = { onChangeGenre(EmailGenre.PROMOTIONS) }) {
                    Icon(Icons.Rounded.LocalOffer, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp)); Text("Mark Promo")
                }
                if (currentGenre != EmailGenre.SPAM) OutlinedButton(onClick = { onChangeGenre(EmailGenre.SPAM) }) {
                    Icon(Icons.Rounded.Report, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp)); Text("Mark Spam")
                }
                OutlinedButton(onClick = onWatchSender) {
                    Icon(Icons.Rounded.NotificationsActive, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp)); Text("Watch Sender")
                }
                TextButton(onClick = {
                    val launch = context.packageManager.getLaunchIntentForPackage("com.google.android.gm")
                    if (launch != null) runCatching { context.startActivity(launch) }
                }) {
                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp)); Text("Gmail App")
                }
            }
        },
        primaryAction = {
            Button(onClick = onSaveToTimeline) {
                Icon(Icons.Rounded.BookmarkAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp)); Text("Save Memory")
            }
        }
    )
}
