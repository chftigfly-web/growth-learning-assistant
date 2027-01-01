# Firebase cloud setup (required before phone sign-in and cloud sync work)

The Android source now contains Firebase phone-authentication, Firestore record storage,
and photo-upload foundations. A Firebase project is owned and configured by the app owner;
this repository does not contain project credentials.

## 1. Create and configure the Firebase project

1. Create a project in the Firebase Console: https://console.firebase.google.com/
2. Add an Android app with package name `com.chftigfly.growthlearning`.
3. Register the SHA-256 certificate fingerprint for the APK signing certificate. For the
   current GitHub Actions debug build, obtain the debug keystore fingerprint from the
   build environment; add the release signing fingerprint separately before release.
4. In Authentication > Sign-in method, enable **Phone**.
5. In Authentication settings, configure the SMS region policy for the countries where
   the app will be used. SMS delivery and verification quotas/costs are controlled by
   Firebase and its current billing plan.
6. Create a Cloud Firestore database in production/locked mode.
7. Create a Cloud Storage bucket.
8. Publish the repository's `firestore.rules` and `storage.rules` in the Firebase Console.

## 2. Supply Android Firebase configuration

From the Firebase Android app configuration, copy these values from `google-services.json`:

- `api_key[0].current_key` -> `FIREBASE_API_KEY`
- `client[0].client_info.mobilesdk_app_id` -> `FIREBASE_APP_ID`
- `project_info.project_id` -> `FIREBASE_PROJECT_ID`
- `project_info.storage_bucket` -> `FIREBASE_STORAGE_BUCKET`
- `project_info.project_number` -> `FIREBASE_MESSAGING_SENDER_ID`

For local builds, place the values in the user's untracked `~/.gradle/gradle.properties`
(or the project-local untracked `gradle.properties`). Do not commit credentials.

For GitHub Actions, add repository Actions secrets with the same five names, then pass
them to Gradle as `-PFIREBASE_API_KEY=${{ secrets.FIREBASE_API_KEY }}` etc. Do not put
service-account private keys or admin credentials in the Android app.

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

This commit adds the cloud SDKs, configuration injection, phone-auth manager, Firestore
repository, Storage upload helper, and restrictive security rules. The existing app UI
is still the previous WebView shell at this stage. The next migration stage must replace
that shell with native Java screens and connect login, local offline storage, audio,
camera, and cloud-sync flows. Cloud features remain disabled until the Firebase project
values and Firebase Console configuration are supplied.
