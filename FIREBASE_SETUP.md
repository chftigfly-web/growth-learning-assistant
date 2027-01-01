# Firebase cloud setup (required before phone sign-in and cloud sync work)

The Android source now contains Firebase phone-authentication, Firestore record storage,
and photo-upload foundations. A Firebase project is owned and configured by the app owner;
the Android client configuration is stored at `app/google-services.json`. It contains client-side identifiers, not an admin/service-account key.

## 1. Create and configure the Firebase project

1. Create a project in the Firebase Console: https://console.firebase.google.com/
2. Add an Android app with package name `com.chftigfly.growthlearning`.
3. Register the SHA-1 and SHA-256 certificate fingerprints for the Android app. The GitHub Actions workflow prints the debug signing fingerprints in the step named `Show debug signing fingerprints for Firebase Phone Auth`; copy both values from the successful run's logs into Firebase Project settings > Your apps. Add the release signing fingerprints separately before release.
4. In Authentication > Sign-in method, enable **Phone**.
5. In Authentication settings, configure the SMS region policy for the countries where
   the app will be used. SMS delivery and verification quotas/costs are controlled by
   Firebase and its current billing plan.
6. Create a Cloud Firestore database in production/locked mode.
7. Create a Cloud Storage bucket.
8. Create the Firestore database and enable the Storage bucket in the Firebase Console.
9. Publish the repository's `firestore.rules` and `storage.rules`. This repository now includes `firebase.json` and `.firebaserc`; from a trusted computer with Node.js installed, run:
   ```sh
   npm install -g firebase-tools
   firebase login
   firebase deploy --only firestore:rules,storage
   ```
   Review the target project before deploying rules.

## 2. Android Firebase configuration

The uploaded Android config has been added as `app/google-services.json`; Gradle reads it automatically and verifies the package name. If you rotate or replace the Firebase Android app, replace that file with the new downloaded config. The Firebase API key is visible in a client app by design; restrict it in Google Cloud Console to this Android package and its signing-certificate SHA fingerprints.

The config maps these fields:

- `api_key[0].current_key` -> `FIREBASE_API_KEY`
- `client[0].client_info.mobilesdk_app_id` -> `FIREBASE_APP_ID`
- `project_info.project_id` -> `FIREBASE_PROJECT_ID`
- `project_info.storage_bucket` -> `FIREBASE_STORAGE_BUCKET`
- `project_info.project_number` -> `FIREBASE_MESSAGING_SENDER_ID`

No GitHub Actions secrets are required for the current client configuration. Optional Gradle properties with the same names can override the checked-in values. Never put service-account private keys or admin credentials in the Android app.

## 3. Phone-auth compatibility notes

Firebase Phone Auth verifies the Android app using Play Integrity where available and
may use a reCAPTCHA fallback. Huawei devices without Google Play services must be tested
on the actual device; the fallback browser/custom-tab flow can depend on installed
browser components and network access. Do not assume SMS verification works until a real
phone-number test succeeds.

## 4. Cloud data model

- `users/{uid}`: user profile metadata.
- `users/{uid}/records/{recordId}`: that user's learning records.
- `users/{uid}/photos/{file}`: photo objects in Cloud Storage.

The security rules bind all data access to the authenticated Firebase UID. Never use an
admin/service-account key in the APK.

## 5. Current migration status

The Android app currently targets API 24+ because the Firebase Authentication SDK requires it.

The main screen is now a native Java workspace and MainActivity no longer loads the WebView. It currently includes phone sign-in UI, Android SpeechRecognizer entry points for dictation/practice, MediaRecorder local audio capture, camera-intent photo capture, SQLite offline notes, Firestore record sync, and Storage photo upload. The old HTML assets remain in the repository as migration source material but are no longer loaded by MainActivity. Photo and audio files are kept in the app's private storage with pending-upload metadata in SQLite, so the app can retry uploads when the user taps sync after connectivity returns. Cloud history is loaded after sign-in. Further work is still required to migrate the old app's full feature set, add richer media playback/download views, and test device-specific speech services.

Cloud phone sign-in remains unavailable until Phone Authentication is enabled in the Firebase Console; cloud record/photo operations also require Firestore and Storage to be created and the included rules to be published.
