# PAABET Android

Native Android client for PAABET using Kotlin, Jetpack Compose, Retrofit and OkHttp.

## Implemented in the Android branch
- Native game, wallet, history and account screens.
- Live public round polling and client-side multiplier display using server-provided growth settings.
- Two bet slots with place, cancel and cash-out requests sent to the existing backend.
- Phone / optional email registration with an explicit 18+ confirmation.
- Phone or verified-email login and SMS OTP challenge verification.
- Encrypted persistence of the backend's `__Host-PaaPlayer` session cookie.
- CSRF header support for authenticated POST requests.
- Wallet balance, M-Pesa deposit / withdrawal requests, transaction history and pending deposit status refresh.
- Deposit limit and self-exclusion controls.
- Server-configured payment availability respected by the wallet UI.
- GitHub Actions debug APK build and artifact upload.

Backend base URL: https://www.paabet.co.ke

## Build locally
Open the project in Android Studio with JDK 17, sync Gradle and run the app.
The GitHub Actions workflow builds a debug APK. A Play Store release AAB requires a separately
configured release signing key. Never commit signing keys or passwords.

## Not yet release-ready
- Complete device and end-to-end testing against a PAABET staging environment.
- Validate all game states, round transitions, cash-out timing and failure recovery.
- Validate Daraja sandbox payment flows, reconciliation and withdrawal edge cases.
- Finish native account security / recovery screens and accessibility review.
- Add final app icon, store listing, privacy policy and Data safety disclosures.
- Complete security review and Play Console testing tracks.
- Confirm current Google Play eligibility, gambling licence coverage, age checks and geolocation
  requirements for every target market before enabling real-money play.

This repository does not imply licensing, regulatory clearance or Google Play approval.
Never enable real-money wagering in an unapproved market.
