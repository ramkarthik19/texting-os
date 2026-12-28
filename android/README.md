# Texting Android client

This is the first Android client scaffold for Texting.

## Current status

- Native Android app using Kotlin and Jetpack Compose.
- Initial phone-number entry screen.
- Local-only conversation-list preview.
- GitHub Actions workflow builds a debug APK.

## Not implemented yet

- OTP registration or login.
- Backend API integration.
- Contacts and real conversations.
- Message sending, delivery acknowledgements or offline queue.
- End-to-end encryption.
- Production signing and Play Store release.

The current screens are a UI prototype. They do not create an account or send messages.

## Build

Run from the repository root:

`gradle assembleDebug`

APK output:

`app/build/outputs/apk/debug/app-debug.apk`

A GitHub Actions run also uploads the debug APK as an artifact.
