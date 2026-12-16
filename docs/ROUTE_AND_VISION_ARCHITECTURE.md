# Rembrandt Route Intelligence and Vision Architecture

## Product direction

Rembrandt is an Android-native personal assistant distributed directly to users (sideload-first). Route Intelligence and Vision are capabilities of the existing app, not separate applications.

## Existing foundations verified in the repository

- Kotlin Android application with Jetpack Compose navigation.
- Fused Location Provider and foreground/background location permission helpers.
- Place search using Android Geocoder with an OpenStreetMap Nominatim fallback.
- Existing overlay service and notification listener.
- Existing local Room database, voice interaction and on-device LiteRT-LM integration.

## Route Intelligence

### Implemented in this branch

- Dedicated Route Intelligence screen with origin/destination entry.
- Runtime foreground-location permission request and current-place lookup using the existing Fused Location Provider.
- Saved place-task shortcuts for destination selection.
- Driving, walking, cycling and transit mode selection.
- Google Maps directions handoff and shareable directions link.
- Recent routes stored locally with one-tap reuse.

Route calculation, live traffic and alternative-route ranking are delegated to Google Maps. Rembrandt does not claim independent route ETAs in this slice. In-app route comparison requires a configured route provider and its credentials.

### Next engineering steps

1. Add saved places backed by a Room entity and DAO, reusing the existing place and memory concepts without overloading geofence tasks.
2. Add a route provider abstraction.
3. Implement Google Routes API support with a user-supplied API key stored outside source control; request alternatives and traffic-aware durations for driving.
4. Add route comparison UI with distance, duration, traffic condition and selected-route handoff.
5. Add natural-language origin/destination extraction through the existing Petrichor intent layer.
6. Add meeting-to-route preparation only after an event has been confirmed and the user has granted location access.

## Rembrandt Vision

### Modes

- **Assist:** User starts a visible session. Rembrandt interprets the current screen and suggests next steps; user performs actions.
- **Autopilot:** Rembrandt plans a bounded workflow and executes supported actions with confirmation gates and post-action verification.

### Android components

- MediaProjection: screen capture only after the system consent flow; show a persistent foreground-service notification while capture is active.
- ML Kit Text Recognition or an on-device OCR implementation: extract text from permitted screen frames.
- AccessibilityService: structured UI inspection and gestures only for a user-enabled, clearly disclosed service and permitted use cases. Do not rely on it as an unrestricted general-purpose autonomous agent.
- TYPE_APPLICATION_OVERLAY: floating control surface after the user explicitly grants overlay permission.
- Foreground service: visible, user-started Vision session with explicit stop control.
- Intent/App Links: prefer official app handoffs and supported APIs over UI automation.
- Existing LiteRT-LM: on-device planning where model capability and device resources permit; remote models must be opt-in and clearly disclosed.

### Safety and reliability

- Never capture or transmit screen frames outside an active, user-consented session.
- Stop capture when the session ends, the user taps Stop, or the service is revoked.
- Treat secure windows, password fields, payment screens and authentication flows as excluded from capture and automation.
- Require explicit confirmation before sending messages, making purchases, deleting data, submitting forms, changing account/security settings or committing to bookings.
- Verify every action from the resulting UI state; never report success merely because a gesture was issued.
- Keep an auditable, local session history with controls to clear it.

## Additional implemented work in this branch

- The meeting/reminder overlay now launches an Activity-backed date/time picker rather than trying to display picker dialogs from an application context.
- Selecting a date/time schedules the local reminder and persists the corresponding event as confirmed in Room.
- Smart Inbox combines recent captured notifications, Gmail and SMS into sender-grouped conversations.
- Smart Inbox adds heuristic categories: Needs my reply, Action required, Informational, Waiting for someone, and Important, not urgent.
- A heuristic commitment extractor surfaces possible promises with their message evidence.
- Existing recurring-payment detection and confirmation UI remain available in the command centre.
- Unit tests cover the Smart Inbox categories, grouping and commitment extraction.

## Remaining engineering work

1. In-app traffic-aware route comparison and ETA ranking (requires a configured route provider/API credentials).
2. Saved route history and event-to-route preparation.
3. Expand screen context summarisation and explicit Assist suggestions beyond the current user-triggered text handoff.
4. Bounded Autopilot with a user-enabled accessibility service, visible action plan, confirmation gates and verification.
5. Device-level QA for MediaProjection, overlay-to-picker transitions, alarm delivery, and location permissions.

## Configuration

Do not commit API keys, OAuth tokens, user screen captures, or personal location history. Keep provider keys in local build configuration or a secure backend and document any billing or quota requirements.
