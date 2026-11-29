# BlackSea Robotics — Production Deployment & Operations Guide

## 1. Firebase & Android Project Identifiers

- **Android Application ID:** `com.aistudio.blacksearobotics.kxnqpv`
- **Firebase Project ID:** `gen-lang-client-0922417463`
- **Firestore Named Database ID:** `ai-studio-android-blacksea-27125b24-558f-4010-a33d-dc3c32b154ad`
- **Firebase Storage Bucket:** `gs://gen-lang-client-0922417463.firebasestorage.app`
- **Cloud Functions Runtime:** Node.js 20 (`functions/package.json`), Firebase Functions v2 (`firebase-functions ^6.1.0`, `firebase-admin ^13.0.0`)

---

## 2. Release Signing & SHA-256 Configuration

Google Sign-In (`CredentialManager`), Firebase App Check, and in-app APK self-update integrity require matching release keystore fingerprints in Firebase Console.

1. Locate your release keystore (`my-upload-key.jks` or CI `KEYSTORE_PATH`) and print the SHA-1 and SHA-256 fingerprints:
   ```bash
   keytool -list -v \
     -keystore my-upload-key.jks \
     -alias upload
   ```
2. If using Google Play App Signing, also copy the **App signing key certificate** SHA-1 and SHA-256 from Play Console (`Setup > App signing`).
3. Add both SHA-1 and SHA-256 certificates in **Firebase Console > Project Settings > Your apps > `com.aistudio.blacksearobotics.kxnqpv`**.
4. Re-download `google-services.json` if OAuth clients change, and never commit `.jks`, `.keystore`, or `.env` secrets to Git (`CI` uses `KEYSTORE_PATH`, `STORE_PASSWORD`, `KEY_PASSWORD`).

---

## 3. Firebase App Check Configuration

`AppCheckInitializer.kt` configures Firebase App Check in `MainActivity.onCreate()` before Firebase SDK calls:

- **Debug builds (`BuildConfig.DEBUG == true`):** Installs `DebugAppCheckProviderFactory` (supports `FIREBASE_APPCHECK_DEBUG_TOKEN` intent extra for automated/QA devices). Register debug tokens in **Firebase Console > App Check > Apps > Manage debug tokens**.
- **Release builds (`BuildConfig.DEBUG == false`):** Reads the string resource `R.string.recaptcha_site_key` and installs `RecaptchaAppCheckProviderFactory.getInstance(siteKey)`.
  - Ensure `recaptcha_site_key` is populated (either in resource overlay / build config resource) before enforcing App Check on release APKs; otherwise `AppCheckInitializer` logs an error and App Check tokens will not attach in release.
  - **Optional Play Integrity Upgrade:** For Play Store distribution, you may switch the release branch in `AppCheckInitializer.kt` to `PlayIntegrityAppCheckProviderFactory` (after enabling the Play Integrity API in Google Cloud Console and linking the app in Firebase App Check).
- Before flipping **Enforce** on Firestore, Storage, and Firebase AI Logic in Firebase Console, monitor unverified request metrics for at least 48 hours to avoid locking out older client installs.

---

## 4. Cloud Functions & Scheduled Reminders (Blaze Plan Required)

The `functions/` backend sends real FCM HTTP v1 push notifications for team notifications (`onTeamNotificationCreated`) and periodic task/competition reminders (`onScheduledTeamReminders`).

- **Billing Requirement:** Deploying Cloud Functions v2 and Cloud Scheduler (`onSchedule`) requires the **Firebase Blaze (Pay-as-you-go)** plan.
- **Database Targeting:** Both Firestore triggers and scheduled jobs target the named Firestore database `ai-studio-android-blacksea-27125b24-558f-4010-a33d-dc3c32b154ad` via `getFirestore("ai-studio-android-blacksea-27125b24-558f-4010-a33d-dc3c32b154ad")`.
- **FCM Token Lifecycle:**
  - Android `BlackseaFirebaseMessagingService` and `MainActivity` register device tokens under `users/{uid}/fcm_tokens/{dev_<sha256_prefix>}`.
  - Tokens are removed on explicit sign-out and account deletion.
  - Cloud Functions automatically delete stale tokens when FCM returns `messaging/registration-token-not-registered` or `messaging/invalid-registration-token`.

---

## 5. Manual Build, Verification & Deployment Commands

### A. Build & Test Cloud Functions
```bash
npm --prefix functions ci
npm --prefix functions run build
npm --prefix functions test
```

### B. Verify Firestore & Storage Rules Locally (Firebase Emulators)
```bash
NODE_PATH=/usr/local/lib/node_modules firebase emulators:exec \
  --project gen-lang-client-0922417463 \
  --only firestore \
  "node --test firestore.test.js"

NODE_PATH=/usr/local/lib/node_modules firebase emulators:exec \
  --project gen-lang-client-0922417463 \
  --only firestore,storage \
  "node --test storage.test.js"
```

### C. Android Unit & Robolectric Tests
```bash
gradle :app:testDebugUnitTest
```

### D. Deploy Rules, Indexes, Storage Rules & Functions
```bash
firebase deploy \
  --only firestore:rules,firestore:indexes,storage,functions \
  --project gen-lang-client-0922417463
```

To deploy only specific targets:
```bash
firebase deploy --only firestore:rules,firestore:indexes --project gen-lang-client-0922417463
firebase deploy --only storage --project gen-lang-client-0922417463
firebase deploy --only functions --project gen-lang-client-0922417463
```
