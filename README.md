# Project Nova AI

An Android-first local/offline AI app prototype, initially targeting the Samsung Galaxy A55 (8 GB RAM, 128 GB storage).

## Current status: 0.1.0 foundation

This repository contains a native Android application shell:
- Local conversation text storage.
- Chat deletion removes generated assets stored under that chat ID.
- Model storage is separate and is not deleted when a conversation is removed.
- No background service, worker, boot receiver, or network permission is declared.
- The UI is a scaffold; no LLM or image-generation runtime is integrated yet.

## Build

Open this repository in Android Studio (JDK 17; Android SDK 35), sync Gradle, then run the app configuration on an Android device or emulator.

## Device and lifecycle policy

Nova AI is designed to perform AI computation only while its Activity is foreground-visible. Future inference and downloads must be tied to the Activity lifecycle and cancelled in onStop(). Do not add a foreground service, WorkManager job, alarm, or boot receiver for AI tasks without changing this product requirement.

Android may retain an app process after it leaves the screen; the requirement is that Nova performs no AI work in the background.

## Storage policy

- files/nova/chats/: local chat text.
- files/nova/generated/<chat-id>/: generated files belonging to a chat.
- files/nova/models/: downloaded model files; preserved when chats are deleted.

Generated images must be saved inside their owning chat directory so cleanup is deterministic. Model files are not included in Git.

## Planned milestones

1. Android app shell and lifecycle/storage rules.
2. Chat list, robust structured persistence, and export/import.
3. Benchmark local quantized LLM runtimes on the Galaxy A55.
4. Evaluate a compatible on-device image-generation runtime and benchmark low resolutions.
5. Add model manager, storage quotas, cancellation, and thermal-aware safeguards.

No claim of working offline AI inference is made until a model runtime is integrated and tested on the target device.

## Build

Android debug APK builds run through GitHub Actions on pushes to `feature/android-foundation`. Dependencies use Google's Maven Central mirror as a fallback for rate-limited Maven Central requests.
