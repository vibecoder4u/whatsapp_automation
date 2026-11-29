# LeadKall

**Every Call. Every Lead. Every Opportunity.**

LeadKall is a local-first Android lead-management and follow-up app for small businesses.

## Implemented in v0.3.0

- Room database for customers, append-only activity history, follow-up tasks and automation settings.
- SQLCipher database encryption. A random 256-bit database passphrase is wrapped with AES-GCM using a non-exportable Android Keystore key.
- Wrapped key material is stored in the app's noBackupFilesDir; Android app backup is disabled.
- A transactional local engine creates or updates a customer from a missed-call event, prevents duplicate customer profiles by normalized Indian phone number, records activity and schedules at most one pending follow-up per customer.
- WorkManager schedules follow-up notifications and re-enqueues pending reminders when the app is opened again.
- Dashboard metrics, customer lists, profile history and activity timeline are read from the same local database.
- Lead status changes and follow-up completion are stored as new activity events.
- Optional real missed-call capture reads only new Android call-log entries after the user grants call-log permission. It creates encrypted local lead/activity records and callback reminders.
- A foreground call-log content observer requests a sync when the system call log changes; a 15-minute WorkManager sync provides a background fallback.
- The test-event flow remains explicitly labelled and does not read call logs or contact a real number.

## Current limitations

This is the first real local-engine milestone, not yet the complete automatic missed-call product.

- Android call-log capture is optional and depends on the device/installer allowing `READ_CALL_LOG`. This is a restricted Android permission and Google Play only permits it for eligible core-use cases. Some Play-distributed installs or OEM devices may refuse it; test on each target device and confirm Play policy eligibility before publishing.
- Android background execution is best-effort. Foreground call-log changes trigger prompt sync; WorkManager's periodic fallback runs no more frequently than Android's 15-minute minimum and may be delayed by battery restrictions.
- Official WhatsApp Business Platform integration is **not connected**. LeadKall does not send WhatsApp messages automatically. The profile's WhatsApp action opens an external chat for a human-initiated message.
- SMS sending is not implemented. A missed call alone is not WhatsApp opt-in or permission for promotional SMS; business-initiated WhatsApp/SMS contact must use the applicable consent, template and TRAI/DLT requirements.
- No backend API, API base URL, access token, service credential or server listener is included in this build. The app has no INTERNET permission.
- Notification permission must be granted on Android 13 or later for reminder notifications to appear. Pending tasks remain visible in the app if notifications are denied.
- Automation settings currently use a default two-hour missed-call follow-up delay. A business settings screen is still required.
- Encrypted customer-owned backup, recovery-key flow, activation/subscription service and remote administration are not implemented.

## Security model in this build

- Customer records are stored in the app's private database directory.
- SQLCipher encrypts the Room database. The random database passphrase is encrypted with AES-GCM and protected by an Android Keystore key; the plaintext passphrase is not written to disk.
- The wrapped key file is kept out of Android backup. allowBackup is disabled.
- The manifest does not request internet access and blocks cleartext traffic.
- Only the launcher activity is exported. No local HTTP server, unauthenticated socket listener or public app API is created.
- Release builds enable code/resource shrinking and obfuscation.
- No secrets are embedded in the Android application. Future WhatsApp/API credentials must live on a controlled backend, never in the APK or public repository.

This improves the local data boundary but is not a claim of complete device security. A rooted or compromised device, malware with elevated access, unlocked-device theft, or user-exported screenshots can still expose information. The Keystore-wrapped database key is device-bound; uninstalling the app or losing the device without an encrypted recovery backup can make the database unrecoverable. Do not use production customer data until backup/recovery and device testing are completed.

## Build

Open the project in Android Studio and allow Gradle sync, then run the app configuration.

- Minimum SDK: Android 10 (API 29)
- Target SDK: Android 15 (API 35)
- Java: 17
- Room: 2.8.5
- SQLCipher for Android: 4.20.0

GitHub Actions builds a debug APK and uploads it as a short-lived artifact.

## Next engineering milestones

1. Connect a policy-compliant Android call-event source and validate missed-call detection across device manufacturers.
2. Add a permission and onboarding flow for reliable follow-up notifications.
3. Implement configurable business hours, follow-up rules, templates and booking workflows.
4. Connect each customer's WhatsApp Business account through the official WhatsApp Business Platform, with all app secrets kept server-side.
5. Add encrypted customer-owned backup with a separate recovery-key process and tested restore.
6. Add automated tests for database migrations, deduplication, rule evaluation and process recovery.

## Brand

Working product name: **LeadKall**. Check trademark, domain and app-store availability before public launch.
