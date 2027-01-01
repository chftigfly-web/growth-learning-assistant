package com.chftigfly.growthlearning;

import android.net.Uri;
import androidx.annotation.NonNull;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.storage.FirebaseStorage;
import com.google.firebase.storage.StorageMetadata;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** User-scoped cloud persistence. Firestore rules enforce the same UID boundary. */
public final class CloudRecordRepository {
    public interface Completion {
        void onSuccess();
        void onError(Exception error);
    }
    public interface RecordsCallback {
        void onLoaded(List<Map<String, Object>> records);
        void onError(Exception error);
    }
    public interface PhotoCallback {
        void onUploaded(String downloadUrl);
        void onError(Exception error);
    }

    private final FirebaseFirestore db = FirebaseFirestore.getInstance();
    private final FirebaseStorage storage = FirebaseStorage.getInstance();

    private String uid() {
        return FirebaseAuth.getInstance().getCurrentUser() == null
                ? null : FirebaseAuth.getInstance().getCurrentUser().getUid();
    }

    public void saveRecord(@NonNull String recordId, @NonNull Map<String, Object> values,
            @NonNull Completion callback) {
        String userId = uid();
        if (userId == null) { callback.onError(new IllegalStateException("请先登录")); return; }
        Map<String, Object> data = new HashMap<>(values);
        data.put("ownerUid", userId);
        data.put("updatedAt", FieldValue.serverTimestamp());
        db.collection("users").document(userId).collection("records")
                .document(recordId).set(data)
                .addOnSuccessListener(unused -> callback.onSuccess())
                .addOnFailureListener(callback::onError);
    }

    public void loadRecords(@NonNull RecordsCallback callback) {
        String userId = uid();
        if (userId == null) { callback.onError(new IllegalStateException("请先登录")); return; }
        db.collection("users").document(userId).collection("records")
                .orderBy("updatedAt", com.google.firebase.firestore.Query.Direction.DESCENDING)
                .get()
                .addOnSuccessListener(snapshot -> {
                    List<Map<String, Object>> result = new ArrayList<>();
                    for (DocumentSnapshot doc : snapshot.getDocuments()) {
                        Map<String, Object> row = new HashMap<>(doc.getData() == null
                                ? new HashMap<>() : doc.getData());
                        row.put("recordId", doc.getId());
                        result.add(row);
                    }
                    callback.onLoaded(result);
                }).addOnFailureListener(callback::onError);
    }

    public void uploadAudio(@NonNull Uri audioUri, @NonNull PhotoCallback callback) {
        String userId = uid();
        if (userId == null) { callback.onError(new IllegalStateException("请先登录")); return; }
        String objectName = UUID.randomUUID().toString() + ".m4a";
        StorageMetadata metadata = new StorageMetadata.Builder()
                .setContentType("audio/mp4")
                .build();
        storage.getReference().child("users/" + userId + "/audio/" + objectName)
                .putFile(audioUri, metadata)
                .continueWithTask(task -> {
                    if (!task.isSuccessful()) throw task.getException();
                    return task.getResult().getStorage().getDownloadUrl();
                })
                .addOnSuccessListener(uri -> callback.onUploaded(uri.toString()))
                .addOnFailureListener(callback::onError);
    }

    public void uploadPhoto(@NonNull Uri photoUri, @NonNull PhotoCallback callback) {
        String userId = uid();
        if (userId == null) { callback.onError(new IllegalStateException("请先登录")); return; }
        String objectName = UUID.randomUUID().toString() + ".jpg";
        StorageMetadata metadata = new StorageMetadata.Builder()
                .setContentType("image/jpeg")
                .build();
        storage.getReference().child("users/" + userId + "/photos/" + objectName)
                .putFile(photoUri, metadata)
                .continueWithTask(task -> {
                    if (!task.isSuccessful()) throw task.getException();
                    return task.getResult().getStorage().getDownloadUrl();
                })
                .addOnSuccessListener(uri -> callback.onUploaded(uri.toString()))
                .addOnFailureListener(callback::onError);
    }
}
