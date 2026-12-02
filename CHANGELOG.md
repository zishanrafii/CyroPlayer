# Changes in this update

## English-first and easier UI
- Converted app-facing Bengali copy to English, including player controls, dialogs, settings, network tools, recorder messages, and widget description.
- Renamed the primary Music destination and grouped Settings into Personalization, Library, Privacy & Security, and Tools & Backup.
- Made Settings and Backup screens scrollable and simplified the backup explanation.

## Stability and privacy
- Removed notification permission from the mandatory media-library gate; notification permission is not required to browse local media.
- Added Android 14 selected-media permission support for video access.
- Hardened MediaStore exports: incomplete writes are discarded, pending items are cleaned up on failure, and cache sources are deleted only after a successful publish.
- Made screen-recorder finalization idempotent and added cleanup for recorder/display startup failures.
- Upgraded new PIN hashes to PBKDF2-HMAC-SHA256 while retaining transparent verification and upgrade of legacy salted-SHA-256 PINs.
- Removed embedded URL credentials from stored network history and backup files; credential-protected history entries ask the user to re-enter the full URL when reopened.
- Made Room backup restoration transactional.
- Removed destructive Room migration fallback so schema upgrades cannot silently wipe user data.
- Added Android backup exclusions for the Room database, which contains App Lock and Folder Lock hashes.

## Verification notes
- Standalone PIN hashing checks passed for correct PIN, incorrect PIN, and legacy-hash compatibility.
- XML resources parse successfully and no Bengali-script text remains in app source/resources.
- A complete Android Gradle build and device QA were not run in this environment. The archive's original Gradle wrapper JAR was missing; the Gradle 8.7 wrapper properties are now included, but the standard wrapper JAR must be regenerated with a local Gradle 8.7 installation before using `./gradlew` from a clean checkout.
