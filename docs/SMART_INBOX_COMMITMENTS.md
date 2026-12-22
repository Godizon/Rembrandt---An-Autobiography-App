# Smart Inbox commitments

Rembrandt stores deterministic first-pass message insights in the local Room database.

- Message and email notifications are analyzed when captured.
- Each insight is keyed to its source notification and conversation.
- Categories distinguish reply-needed, action-required, informational, waiting-for-someone and important-later items.
- Commitment extraction is heuristic and produces suggestions, not verified facts.
- The Smart Inbox shows open commitments and lets the user mark them done.
- Morning briefings summarize confirmed events, open commitments, local reminders, recent messages and expected recurring payments.

The analyzer does not send messages, schedule meetings, or perform external actions. Users remain in control of status changes and any follow-up.

CI validation branch: verifies the integrated main snapshot before merging outstanding feature work.
