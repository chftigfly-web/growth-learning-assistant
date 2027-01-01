package com.chftigfly.growthlearning;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.media.MediaRecorder;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import androidx.activity.ComponentActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import com.google.firebase.auth.FirebaseAuth;
import java.io.File;
import java.io.FileOutputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Set;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/** Native Java home screen. HTML/WebView is no longer used by the main activity. */
public class MainActivity extends ComponentActivity {
    private static final int MIC_PERMISSION = 701;
    private static final int CAMERA_REQUEST = 702;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private LocalRecordStore localStore;
    private CloudRecordRepository cloud;
    private EditText noteInput;
    private TextView statusView, historyView;
    private SpeechRecognizer speechRecognizer;
    private boolean practiceMode = false;
    private MediaRecorder mediaRecorder;
    private File activeAudioFile;
    private boolean recording = false;
    private final Set<String> syncingIds = new HashSet<>();

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (FirebaseBackend.initialize(this)
                && FirebaseAuth.getInstance().getCurrentUser() == null) {
            startActivity(new Intent(this, AccountActivity.class));
            finish();
            return;
        }
        localStore = new LocalRecordStore(this);
        if (FirebaseBackend.isConfigured()) cloud = new CloudRecordRepository();
        buildNativeScreen();
        refreshHistory();
        restoreCloudRecords();
        syncPendingRecords();
    }

    private void buildNativeScreen() {
        ScrollView scroll = new ScrollView(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(24), dp(20), dp(24));
        root.setBackgroundColor(0xFFF5F7FB);
        scroll.addView(root);

        TextView title = new TextView(this);
        title.setText("成长学习助手");
        title.setTextSize(27);
        title.setTextColor(0xFF18243A);
        title.setGravity(Gravity.CENTER);
        root.addView(title, matchWrap());

        TextView subtitle = new TextView(this);
        subtitle.setText("原生 Java · 本地保存 · 云端同步");
        subtitle.setTextSize(13);
        subtitle.setTextColor(0xFF64748B);
        subtitle.setGravity(Gravity.CENTER);
        addTop(root, subtitle, 8);

        noteInput = new EditText(this);
        noteInput.setMinLines(5);
        noteInput.setGravity(Gravity.TOP);
        noteInput.setHint("在这里输入学习笔记，或使用语音听记…");
        noteInput.setTextSize(16);
        noteInput.setPadding(dp(14), dp(12), dp(14), dp(12));
        noteInput.setBackgroundColor(0xFFFFFFFF);
        addTop(root, noteInput, 24);

        addButton(root, "语音听记", v -> startSpeech(false));
        addButton(root, "开始跟练（朗读练习）", v -> startSpeech(true));
        addButton(root, "停止语音听记 / 跟练", v -> {
            stopSpeech();
            updateStatus("语音识别已停止。");
        });
        addButton(root, recording ? "停止录音" : "开始录音", v -> toggleRecording());
        addButton(root, "拍照 / 选择相机", v -> openCamera());
        addButton(root, "保存学习记录", v -> saveNote());
        addButton(root, "立即同步云端", v -> syncPendingRecords());

        statusView = new TextView(this);
        statusView.setTextColor(0xFF475569);
        statusView.setTextSize(13);
        addTop(root, statusView, 14);

        TextView historyTitle = new TextView(this);
        historyTitle.setText("最近学习记录");
        historyTitle.setTextSize(19);
        historyTitle.setTextColor(0xFF18243A);
        addTop(root, historyTitle, 24);

        historyView = new TextView(this);
        historyView.setTextSize(14);
        historyView.setTextColor(0xFF334155);
        historyView.setPadding(dp(14), dp(12), dp(14), dp(12));
        historyView.setBackgroundColor(0xFFFFFFFF);
        addTop(root, historyView, 8);

        Button accountButton = new Button(this);
        accountButton.setText("退出账号");
        addTop(root, accountButton, 20);
        accountButton.setOnClickListener(v -> {
            if (FirebaseAuth.getInstance().getCurrentUser() != null) FirebaseAuth.getInstance().signOut();
            startActivity(new Intent(this, AccountActivity.class));
            finish();
        });
        setContentView(scroll);
        updateStatus(FirebaseBackend.isConfigured() ? "云端服务已配置，学习记录优先保存在本机。" : "当前为本地模式；配置云端后可同步。");
    }

    private void addButton(LinearLayout root, String label, View.OnClickListener click) {
        Button button = new Button(this);
        button.setText(label);
        LinearLayout.LayoutParams p = matchWrap();
        p.topMargin = dp(9);
        root.addView(button, p);
        button.setOnClickListener(click);
    }
    private void addTop(LinearLayout root, View view, int top) {
        LinearLayout.LayoutParams p = matchWrap();
        p.topMargin = dp(top);
        root.addView(view, p);
    }
    private LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
    }
    private int dp(int n) { return Math.round(n * getResources().getDisplayMetrics().density); }
    private void updateStatus(String message) { if (statusView != null) statusView.setText(message); }

    private boolean hasMicPermission() {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
    }
    private void requestMicPermission() {
        ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.RECORD_AUDIO}, MIC_PERMISSION);
    }

    private void startSpeech(boolean practice) {
        stopSpeech();
        practiceMode = practice;
        if (!hasMicPermission()) { requestMicPermission(); updateStatus("请允许麦克风权限后再次点击。"); return; }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            updateStatus("此手机没有可用的系统语音识别服务。可先使用下方文字输入；华为设备需安装或启用兼容的语音识别服务。");
            return;
        }
        try {
            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this);
            speechRecognizer.setRecognitionListener(new RecognitionListener() {
                @Override public void onReadyForSpeech(Bundle params) { updateStatus(practiceMode ? "跟练中：请朗读屏幕提示内容。" : "正在听写…"); }
                @Override public void onBeginningOfSpeech() {}
                @Override public void onRmsChanged(float rmsdB) {}
                @Override public void onBufferReceived(byte[] buffer) {}
                @Override public void onEndOfSpeech() {}
                @Override public void onError(int error) {
                    if (practiceMode) handler.postDelayed(() -> launchSpeech(), 500);
                    else updateStatus("语音识别结束或中断，请重新点击语音听记。");
                }
                @Override public void onResults(Bundle results) { appendSpeech(results); if (practiceMode) handler.postDelayed(() -> launchSpeech(), 450); else updateStatus("听记完成。"); }
                @Override public void onPartialResults(Bundle partialResults) {}
                @Override public void onEvent(int eventType, Bundle params) {}
            });
            updateStatus(practice ? "跟练模式：请朗读“今天我学到了新知识”。" : "语音听记已启动，请开始说话。");
            launchSpeech();
        } catch (Exception e) { updateStatus("启动语音识别失败：" + e.getMessage()); stopSpeech(); }
    }

    private void launchSpeech() {
        if (speechRecognizer == null) return;
        Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "zh-CN");
        intent.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
        intent.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1);
        try { speechRecognizer.startListening(intent); } catch (Exception e) { updateStatus("无法启动系统语音识别。"); }
    }

    private void appendSpeech(Bundle results) {
        ArrayList<String> matches = results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
        if (matches == null || matches.isEmpty()) return;
        String existing = noteInput.getText().toString();
        noteInput.setText(existing.isEmpty() ? matches.get(0) : existing + "\n" + matches.get(0));
        noteInput.setSelection(noteInput.getText().length());
    }
    private void stopSpeech() {
        practiceMode = false;
        if (speechRecognizer != null) {
            try { speechRecognizer.cancel(); speechRecognizer.destroy(); } catch (Exception ignored) {}
            speechRecognizer = null;
        }
    }

    private void toggleRecording() {
        if (recording) { stopRecording(); return; }
        if (!hasMicPermission()) { requestMicPermission(); updateStatus("请允许麦克风权限后开始录音。"); return; }
        try {
            File dir = new File(getFilesDir(), "audio");
            if (!dir.exists()) dir.mkdirs();
            activeAudioFile = new File(dir, "recording-" + System.currentTimeMillis() + ".m4a");
            mediaRecorder = Build.VERSION.SDK_INT >= 31 ? new MediaRecorder(this) : new MediaRecorder();
            mediaRecorder.setAudioSource(MediaRecorder.AudioSource.MIC);
            mediaRecorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
            mediaRecorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
            mediaRecorder.setOutputFile(activeAudioFile.getAbsolutePath());
            mediaRecorder.prepare();
            mediaRecorder.start();
            recording = true;
            updateStatus("正在录音… 再点击“停止录音”结束。");
            rebuildRecordingButtonLabel();
        } catch (Exception e) {
            releaseRecorder();
            updateStatus("录音启动失败：" + e.getMessage());
        }
    }

    private void stopRecording() {
        try {
            if (mediaRecorder != null) mediaRecorder.stop();
            recording = false;
            if (activeAudioFile != null && activeAudioFile.exists() && activeAudioFile.length() > 0) {
                String id = UUID.randomUUID().toString();
                String body = "本地录音文件：" + activeAudioFile.getName();
                localStore.save(id, "语音录音", body, System.currentTimeMillis(), activeAudioFile.getAbsolutePath());
                refreshHistory();
                updateStatus("录音已保存在手机，正在尝试同步云端：" + activeAudioFile.getName());
                syncPendingRecords();
            }
        } catch (Exception e) { updateStatus("录音未能保存，请重新录制。"); }
        finally { releaseRecorder(); rebuildRecordingButtonLabel(); }
    }

    private void releaseRecorder() {
        if (mediaRecorder != null) { try { mediaRecorder.reset(); mediaRecorder.release(); } catch (Exception ignored) {} mediaRecorder = null; }
        recording = false;
    }
    private void rebuildRecordingButtonLabel() {
        // Keep the native screen simple: refresh the action labels in-place.
        if (getWindow().getDecorView() instanceof android.view.ViewGroup) {
            android.view.ViewGroup root = (android.view.ViewGroup) getWindow().getDecorView();
            updateRecordingLabel(root);
        }
    }
    private void updateRecordingLabel(android.view.View view) {
        if (view instanceof Button) {
            Button b = (Button) view;
            if ("开始录音".contentEquals(b.getText()) || "停止录音".contentEquals(b.getText())) b.setText(recording ? "停止录音" : "开始录音");
        } else if (view instanceof android.view.ViewGroup) {
            android.view.ViewGroup group = (android.view.ViewGroup) view;
            for (int i=0;i<group.getChildCount();i++) updateRecordingLabel(group.getChildAt(i));
        }
    }

    private void openCamera() {
        Intent intent = new Intent(android.provider.MediaStore.ACTION_IMAGE_CAPTURE);
        if (intent.resolveActivity(getPackageManager()) == null) {
            updateStatus("未找到可用相机应用。"); return;
        }
        startActivityForResult(intent, CAMERA_REQUEST);
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == CAMERA_REQUEST && resultCode == Activity.RESULT_OK && data != null) {
            Object extra = data.getExtras() == null ? null : data.getExtras().get("data");
            if (extra instanceof Bitmap) savePhoto((Bitmap) extra);
        }
    }

    private void savePhoto(Bitmap bitmap) {
        try {
            File dir = new File(getFilesDir(), "photos");
            if (!dir.exists()) dir.mkdirs();
            File photo = new File(dir, "photo-" + System.currentTimeMillis() + ".jpg");
            try (FileOutputStream out = new FileOutputStream(photo)) {
                bitmap.compress(Bitmap.CompressFormat.JPEG, 88, out);
            }
            String id = UUID.randomUUID().toString();
            localStore.save(id, "学习照片", "本地照片：" + photo.getName(),
                    System.currentTimeMillis(), photo.getAbsolutePath());
            refreshHistory();
            updateStatus("照片已保存在手机，正在尝试同步云端。");
            syncPendingRecords();
        } catch (Exception e) { updateStatus("保存照片失败：" + e.getMessage()); }
    }

    private void saveNote() {
        String body = noteInput.getText().toString().trim();
        if (body.isEmpty()) { updateStatus("请先输入或听写学习内容。"); return; }
        String id = UUID.randomUUID().toString();
        long now = System.currentTimeMillis();
        localStore.save(id, "学习笔记", body, now);
        noteInput.setText("");
        refreshHistory();
        updateStatus("已保存到本机。正在尝试同步云端…");
        syncOne(id, "学习笔记", body, now);
    }

    private void restoreCloudRecords() {
        if (cloud == null || FirebaseAuth.getInstance().getCurrentUser() == null) return;
        cloud.loadRecords(new CloudRecordRepository.RecordsCallback() {
            @Override public void onLoaded(java.util.List<Map<String, Object>> records) {
                for (Map<String, Object> item : records) {
                    Object idValue = item.get("recordId");
                    Object titleValue = item.get("title");
                    Object bodyValue = item.get("body");
                    if (idValue == null || titleValue == null) continue;
                    String id = String.valueOf(idValue);
                    String title = String.valueOf(titleValue);
                    String body = bodyValue == null ? "" : String.valueOf(bodyValue);
                    Object mediaUrl = item.get("mediaUrl");
                    if (mediaUrl != null) body += "\\n云端附件：" + mediaUrl;
                    Object created = item.get("createdAt");
                    long createdAt = created instanceof Number
                            ? ((Number) created).longValue() : System.currentTimeMillis();
                    localStore.save(id, title, body, createdAt);
                    localStore.markSynced(id);
                }
                refreshHistory();
                updateStatus("已从云端恢复 " + records.size() + " 条学习记录。");
            }
            @Override public void onError(Exception error) {
                updateStatus("暂时无法读取云端历史记录，本机记录仍可使用。");
            }
        });
    }

    private void syncPendingRecords() {
        if (cloud == null || FirebaseAuth.getInstance().getCurrentUser() == null) {
            updateStatus("学习记录已保存在本机；登录并配置云端后可同步。");
            return;
        }
        for (LocalRecordStore.Record record : localStore.pending()) syncRecord(record);
    }

    private void syncRecord(LocalRecordStore.Record record) {
        if (syncingIds.contains(record.id)) return;
        if (record.mediaPath == null || record.mediaPath.isEmpty()) {
            syncOne(record.id, record.title, record.body, record.createdAt);
            return;
        }
        File media = new File(record.mediaPath);
        if (!media.exists()) {
            updateStatus("本地媒体文件不存在，无法同步：" + media.getName());
            return;
        }
        syncingIds.add(record.id);
        CloudRecordRepository.PhotoCallback callback = new CloudRecordRepository.PhotoCallback() {
            @Override public void onUploaded(String url) {
                Map<String,Object> values = new HashMap<>();
                values.put("title", record.title);
                values.put("body", record.body);
                values.put("createdAt", record.createdAt);
                values.put("mediaUrl", url);
                values.put("mediaType", record.title.equals("学习照片") ? "image" : "audio");
                cloud.saveRecord(record.id, values, new CloudRecordRepository.Completion() {
                    @Override public void onSuccess() {
                        syncingIds.remove(record.id);
                        localStore.markSynced(record.id);
                        refreshHistory();
                        updateStatus("媒体和学习记录已同步到云端。");
                    }
                    @Override public void onError(Exception error) {
                        syncingIds.remove(record.id);
                        updateStatus("媒体已上传，记录同步失败；再次点击同步可重试。");
                    }
                });
            }
            @Override public void onError(Exception error) {
                syncingIds.remove(record.id);
                updateStatus("媒体已保存在本机，云端上传失败：" + error.getMessage());
            }
        };
        if (record.title.equals("学习照片")) cloud.uploadPhoto(Uri.fromFile(media), callback);
        else cloud.uploadAudio(Uri.fromFile(media), callback);
    }

    private void syncOne(String id, String title, String body, long createdAt) {
        if (cloud == null || FirebaseAuth.getInstance().getCurrentUser() == null || syncingIds.contains(id)) return;
        syncingIds.add(id);
        Map<String,Object> values = new HashMap<>();
        values.put("title", title);
        values.put("body", body);
        values.put("createdAt", createdAt);
        cloud.saveRecord(id, values, new CloudRecordRepository.Completion() {
            @Override public void onSuccess() {
                syncingIds.remove(id);
                localStore.markSynced(id);
                refreshHistory();
                updateStatus("云端同步成功。");
            }
            @Override public void onError(Exception error) {
                syncingIds.remove(id);
                updateStatus("本机保存成功，云端同步暂不可用：" + error.getMessage());
            }
        });
    }

    private void refreshHistory() {
        if (historyView == null || localStore == null) return;
        StringBuilder text = new StringBuilder();
        SimpleDateFormat fmt = new SimpleDateFormat("MM-dd HH:mm", Locale.getDefault());
        for (LocalRecordStore.Record row : localStore.all()) {
            text.append(row.synced ? "☁ " : "● ")
                .append(fmt.format(new Date(row.createdAt))).append("  ")
                .append(row.title).append("\n")
                .append(row.body).append("\n\n");
        }
        if (text.length() == 0) text.append("还没有学习记录。");
        historyView.setText(text.toString());
    }

    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == MIC_PERMISSION) {
            boolean granted = grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED;
            updateStatus(granted ? "麦克风权限已开启，请再次点击所需功能。" : "麦克风权限未开启。请到系统设置中允许麦克风权限。");
        }
    }

    @Override protected void onDestroy() {
        stopSpeech();
        if (recording) { try { if (mediaRecorder != null) mediaRecorder.stop(); } catch (Exception ignored) {} }
        releaseRecorder();
        if (localStore != null) localStore.close();
        super.onDestroy();
    }
}
