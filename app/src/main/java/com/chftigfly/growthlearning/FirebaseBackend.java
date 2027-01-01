package com.chftigfly.growthlearning;

import android.content.Context;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;

/** Initializes Firebase only when the owner has supplied real project settings. */
public final class FirebaseBackend {
    private FirebaseBackend() {}

    public static boolean initialize(Context context) {
        if (!FirebaseApp.getApps(context).isEmpty()) return true;
        if (BuildConfig.FIREBASE_API_KEY.isEmpty()
                || BuildConfig.FIREBASE_APP_ID.isEmpty()
                || BuildConfig.FIREBASE_PROJECT_ID.isEmpty()
                || BuildConfig.FIREBASE_MESSAGING_SENDER_ID.isEmpty()) {
            return false;
        }
        FirebaseOptions.Builder options = new FirebaseOptions.Builder()
                .setApiKey(BuildConfig.FIREBASE_API_KEY)
                .setApplicationId(BuildConfig.FIREBASE_APP_ID)
                .setProjectId(BuildConfig.FIREBASE_PROJECT_ID)
                .setGcmSenderId(BuildConfig.FIREBASE_MESSAGING_SENDER_ID);
        if (!BuildConfig.FIREBASE_STORAGE_BUCKET.isEmpty()) {
            options.setStorageBucket(BuildConfig.FIREBASE_STORAGE_BUCKET);
        }
        FirebaseApp.initializeApp(context.getApplicationContext(), options.build());
        return true;
    }

    public static boolean isConfigured() {
        return !BuildConfig.FIREBASE_API_KEY.isEmpty()
                && !BuildConfig.FIREBASE_APP_ID.isEmpty()
                && !BuildConfig.FIREBASE_PROJECT_ID.isEmpty()
                && !BuildConfig.FIREBASE_MESSAGING_SENDER_ID.isEmpty();
    }
}
