# PAABET Android

Native Android client for PAABET, built with Kotlin, Jetpack Compose, Retrofit and OkHttp.

## Current implementation
- Native Compose interface with game, wallet, history and account sections.
- Sign-in and registration screens.
- Retrofit API declarations for the existing PAABET PHP JSON API.
- Persistent PHP session-cookie storage using AndroidX Security Crypto.
- CSRF token support for authenticated POST requests.
- GitHub Actions workflow for a debug APK build.

Backend base URL: https://www.paabet.co.ke

## Build locally
Open the project in Android Studio with JDK 17, sync Gradle, then run the app configuration.
The CI workflow builds a debug APK; a release AAB must be built with a properly configured
release signing key. Never commit signing keys or passwords.

## Important remaining work
This is an initial development scaffold, not a tested production app or Play Store-ready release.
Before any wagering/payment launch, complete API response mapping and error handling, full live
round updates and cash-out/cancel UX, verify M-Pesa status reconciliation, implement native account
security and responsible-play controls, test on devices, and complete privacy/security review.

Real-money gambling distribution requires Google Play approval and compliance with the applicable
licensing, age verification and geographic requirements. No approval is implied by this code.
