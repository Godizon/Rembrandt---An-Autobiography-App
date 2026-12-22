package com.example.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Eco
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

private data class OnboardingCard(
    val eyebrow: String,
    val title: String,
    val body: String,
    val icon: ImageVector,
    val note: String
)

private val onboardingCards = listOf(
    OnboardingCard(
        eyebrow = "01 · TODAY & JOURNAL",
        title = "A calm record of your days",
        body = "Rembrandt gathers notes, voice memos, photos, and everyday signals into a quiet morning briefing and an evening digest.",
        icon = Icons.Rounded.Eco,
        note = "No manual journaling required."
    ),
    OnboardingCard(
        eyebrow = "02 · INBOX & LIFE",
        title = "Never miss what matters",
        body = "Triage messages across WhatsApp, Gmail, SMS, and calls, track UPI splits, set reminders, and pin errands to real places.",
        icon = Icons.Rounded.Forum,
        note = "Swipe or tap to stay on top of replies."
    ),
    OnboardingCard(
        eyebrow = "03 · ON-DEVICE PRIVACY",
        title = "Yours alone, on this phone",
        body = "Your archive stays local with zero cloud accounts. Ask Petrichor anything offline and grant permissions only for features you use.",
        icon = Icons.Rounded.Shield,
        note = "You can adjust every source in Settings."
    )
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RembrandtOnboardingSheet(
    onFinish: () -> Unit,
    onOpenSettings: () -> Unit
) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    val isLast = step == onboardingCards.lastIndex

    ModalBottomSheet(
        onDismissRequest = onFinish,
        modifier = Modifier.testTag("onboarding_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 24.dp, end = 24.dp, bottom = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            AnimatedContent(
                targetState = step,
                transitionSpec = {
                    (fadeIn() + slideInHorizontally { it / 6 }) togetherWith
                        (fadeOut() + slideOutHorizontally { -it / 6 })
                },
                label = "onboarding-step"
            ) { index ->
                val card = onboardingCards[index]
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(24.dp)
                    ) {
                        Icon(
                            imageVector = card.icon,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(20.dp).size(36.dp)
                        )
                    }
                    Text(
                        card.eyebrow,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                    Text(
                        card.title,
                        style = MaterialTheme.typography.headlineMedium,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        card.body,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(card.note, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                onboardingCards.indices.forEach { idx ->
                    val active = idx == step
                    Box(
                        modifier = Modifier
                            .height(6.dp)
                            .width(if (active) 22.dp else 6.dp)
                            .clip(CircleShape)
                            .background(
                                if (active) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.outlineVariant
                            )
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = {
                        if (isLast) {
                            onFinish()
                            onOpenSettings()
                        } else {
                            onFinish()
                        }
                    },
                    modifier = Modifier.testTag("onboarding_secondary_button")
                ) {
                    Text(if (isLast) "Review privacy" else "Skip")
                }
                Button(
                    onClick = {
                        if (isLast) onFinish() else step += 1
                    },
                    modifier = Modifier.testTag("onboarding_next_button")
                ) {
                    Text(if (isLast) "Enter Rembrandt" else "Next")
                }
            }
        }
    }
}
