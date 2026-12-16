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

### First integration delivered in this branch

- A dedicated Route Intelligence screen.
- Origin and destination entry.
- Driving, walking, cycling and transit mode selection.
- Google Maps directions URL handoff.
- Shareable directions link.
- Blank origin means Google Maps uses the device's current location where supported.

This first slice deliberately delegates route calculation, live traffic and alternative-route ranking to Google Maps. It does not claim to calculate independent route ETAs.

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

## Delivery sequence

1. Route handoff and share link (this branch).
2. Saved places and provider abstraction.
3. Vision consent/session foundation and floating controls.
4. Screen understanding and Assist mode.
5. Bounded Autopilot workflows with confirmation and verification.
6. Cross-feature workflows connecting confirmed meetings, inbox items, memory and routes.

## Configuration

Do not commit API keys, OAuth tokens, user screen captures, or personal location history. Keep provider keys in local build configuration or a secure backend and document any billing or quota requirements.
