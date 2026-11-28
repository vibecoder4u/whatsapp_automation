# LeadKall

**Every Call. Every Lead. Every Opportunity.**

LeadKall is a local-first Android business lead-management and follow-up app for small businesses.

## Product direction

- Capture and organise customer enquiries.
- Keep a complete activity history for every customer.
- Track follow-ups, appointments and lead outcomes.
- Provide a clear dashboard showing the value created by the app.
- Keep operational data on the business owner's device by default.
- Add official WhatsApp Business Platform integration and reliable Android call-event detection as separately testable modules.

## Current status

The repository is being bootstrapped as a native Android application using Kotlin, Jetpack Compose and Material 3. The first milestone is the app shell and lead-management UI. The current screen uses in-memory sample records; persistent encrypted storage and production data flows are the next implementation milestone. WhatsApp delivery, call detection, backup and subscription services are not represented as working until their integrations are implemented and tested.

## Build

Open this project in the latest stable Android Studio, allow Gradle sync, then run the `app` configuration on an Android device or emulator.

- Minimum SDK: Android 10 (API 29)
- Target SDK: Android 15 (API 35)

## Security principles

- Never place WhatsApp access tokens, backend credentials or signing keys in the Android client.
- Keep customer data private to the app and encrypt persisted data before production release.
- Use official WhatsApp Business Platform APIs; do not automate the consumer WhatsApp UI.
- Treat call detection and background execution as OS-constrained capabilities, not guaranteed services.

## Brand

Working product name: **LeadKall**. Check trademark, domain and app-store availability before public launch.
