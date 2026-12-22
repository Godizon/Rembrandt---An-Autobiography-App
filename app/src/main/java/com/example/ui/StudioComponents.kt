package com.example.ui

import android.animation.ValueAnimator
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.MailOutline
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Shared M3 Expressive motion tokens with reduced-motion awareness. */
object RembrandtMotion {
    fun <T> heroSpring() = spring<T>(dampingRatio = 0.78f, stiffness = 380f)
    fun <T> calmSettle() = spring<T>(dampingRatio = 0.92f, stiffness = 420f)
}

@Composable
fun rememberReducedMotion(): Boolean {
    return remember {
        runCatching { !ValueAnimator.areAnimatorsEnabled() }.getOrDefault(false)
    }
}

/**
 * Shared editorial header used across Today, Inbox, Journal, Life, Settings and Petrichor.
 * The small eyebrow establishes context; the title and description stay calm and readable.
 */
@Composable
fun StudioScreenHeader(
    title: String,
    description: String,
    eyebrow: String = "REMBRANDT · MEMORY STUDIO",
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                eyebrow,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.tertiary
            )
            Text(title, style = MaterialTheme.typography.headlineMedium)
            Text(
                description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        trailing?.invoke()
    }
}

/** A consistent, source-aware detail surface with adaptive wrapping action footer. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun StudioMemoryDetailSheet(
    title: String,
    category: String,
    source: String,
    timestamp: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
    tertiaryAction: (@Composable () -> Unit)? = null,
    secondaryAction: (@Composable () -> Unit)? = null,
    primaryAction: (@Composable () -> Unit)? = null
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                "MEMORY DETAIL",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.tertiary
            )
            Text(title, style = MaterialTheme.typography.headlineSmall)
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer,
                shape = RoundedCornerShape(14.dp)
            ) {
                Column(
                    Modifier.fillMaxWidth().padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        category,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                    Text(
                        "$source · $timestamp",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
            }
            content()
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                tertiaryAction?.invoke()
                secondaryAction?.invoke()
                primaryAction?.invoke()
                if (tertiaryAction == null && secondaryAction == null && primaryAction == null) {
                    TextButton(onClick = onDismiss) { Text("Close") }
                }
            }
        }
    }
}

/** A compact, warm source stamp. Unknown apps get a legible monogram rather than a raw package name. */
@Composable
fun StudioAppMark(source: String, modifier: Modifier = Modifier, size: Dp = 36.dp) {
    val label = source.toStudioSourceLabel()
    val normalized = label.lowercase()
    val icon: ImageVector? = when {
        "whatsapp" in normalized || "telegram" in normalized || "chat" in normalized -> Icons.Rounded.Forum
        "gmail" in normalized || "mail" in normalized || "email" in normalized -> Icons.Rounded.MailOutline
        "message" in normalized || "sms" in normalized -> Icons.Rounded.Sms
        "notification" in normalized -> Icons.Rounded.NotificationsActive
        else -> null
    }
    val palette = listOf(
        MaterialTheme.colorScheme.primaryContainer,
        MaterialTheme.colorScheme.secondaryContainer,
        MaterialTheme.colorScheme.tertiaryContainer
    )
    val tintPalette = listOf(
        MaterialTheme.colorScheme.onPrimaryContainer,
        MaterialTheme.colorScheme.onSecondaryContainer,
        MaterialTheme.colorScheme.onTertiaryContainer
    )
    val index = (label.lowercase().hashCode().toUInt().toLong() % palette.size).toInt()
    Surface(
        modifier = modifier,
        color = palette[index],
        contentColor = tintPalette[index],
        shape = RoundedCornerShape(11.dp)
    ) {
        Box(
            modifier = Modifier.size(size),
            contentAlignment = Alignment.Center
        ) {
            if (icon != null) {
                Icon(icon, contentDescription = label, modifier = Modifier.size(size * 0.52f))
            } else {
                Text(
                    label.split(Regex("\\s+")).take(2).mapNotNull { it.firstOrNull()?.toString() }.joinToString("").uppercase(),
                    style = MaterialTheme.typography.labelMedium
                )
            }
        }
    }
}

fun String.toStudioSourceLabel(): String {
    val raw = trim()
    val normalized = raw.lowercase()
    return when {
        raw.isBlank() -> "Other app"
        "com.whatsapp" in normalized || normalized == "whatsapp" -> "WhatsApp"
        "org.telegram" in normalized || normalized == "telegram" -> "Telegram"
        "com.google.android.gm" in normalized || normalized == "gmail" -> "Gmail"
        "com.google.android.apps.messaging" in normalized || normalized.contains("messaging") -> "Messages"
        "com.instagram" in normalized || normalized == "instagram" -> "Instagram"
        "com.facebook" in normalized || normalized == "facebook" -> "Facebook"
        "com.microsoft.teams" in normalized || normalized.contains("teams") -> "Teams"
        "com.slack" in normalized || normalized == "slack" -> "Slack"
        "com.android.systemui" in normalized || normalized == "android system" -> "System"
        raw.contains('.') && raw.substringBefore('.').length < 5 -> raw.substringAfterLast('.').replaceFirstChar { it.uppercase() }
        else -> raw
    }
}
