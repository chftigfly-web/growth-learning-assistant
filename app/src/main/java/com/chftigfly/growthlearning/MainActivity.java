package com.chftigfly.growthlearning;

import android.Manifest;
import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.webkit.JavascriptInterface;
import android.webkit.PermissionRequest;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import androidx.activity.ComponentActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.webkit.WebViewAssetLoader;
import org.json.JSONObject;
import java.util.Calendar;

public class MainActivity extends ComponentActivity {
    private WebView webView;
    private PermissionRequest pendingRequest;
    private SpeechRecognizer speechRecognizer;
    private android.webkit.ValueCallback<android.net.Uri[]> filePathCallback;
    private static final int FILE_CHOOSER = 52;
    private boolean speechActive = false;
    private static final int AUDIO_PERMISSION = 41;
    private static final int NOTIFICATION_PERMISSION = 43;
    private static final String INJECT_FIXES = "(function(){try{" +
        "window.onNativeSpeechResult=function(t,f){var e=window.__glaSpeechMode==='note'?document.getElementById('noteBody'):document.getElementById('voiceText');if(e&&f)e.value+=(e.value?' ':'')+t;};" +
        "window.onNativeSpeechError=function(m){var t=document.getElementById('toast');if(t){t.textContent='语音识别：'+m;t.classList.add('show');}};" +
        "window.startNoteSpeech=function(){window.__glaSpeechMode='note';AndroidBridge.startSpeech('note');};" +
        "window.stopNoteSpeech=function(){AndroidBridge.stopSpeech();};" +
        "window.startSpeech=function(){window.__glaSpeechMode='record';AndroidBridge.startSpeech('record');};" +
        "window.stopSpeech=function(){AndroidBridge.stopSpeech();};" +
        "window.enableNotifications=function(){var ok=AndroidBridge.requestNotifications();if(window.toast)toast(ok?'已开启系统复习提醒':'请允许系统通知权限后再次点击');if(window.scheduleNativeReviews)scheduleNativeReviews();};" +
        "window.scheduleNativeReviews=function(){try{(reviews||[]).forEach(function(v){if(v.done)AndroidBridge.cancelReview(v.id);else AndroidBridge.scheduleReview(v.id,v.date,subjectName(v.subject)+'复习提醒','今天记得复习：'+v.topic);});}catch(e){}};" +
        "if(typeof window.persist==='function'&&!window.__glaPersistWrapped){var oldPersist=window.persist;window.persist=function(){oldPersist();scheduleNativeReviews();};window.__glaPersistWrapped=true;}" +
        "function compress(file){return new Promise(function(resolve,reject){var r=new FileReader();r.onload=function(){var im=new Image();im.onload=function(){var sc=Math.min(1,1280/Math.max(im.width,im.height));var c=document.createElement('canvas');c.width=Math.max(1,Math.round(im.width*sc));c.height=Math.max(1,Math.round(im.height*sc));c.getContext('2d',{alpha:false}).drawImage(im,0,0,c.width,c.height);resolve(c.toDataURL('image/jpeg',0.72));};im.onerror=reject;im.src=r.result;};r.onerror=reject;r.readAsDataURL(file);});}" +
        "[['photo','photoPreview'],['hwPhoto','hwPreview']].forEach(function(pair){var el=document.getElementById(pair[0]);if(!el)return;el.addEventListener('change',function(ev){if(el.__glaCompressed){el.__glaCompressed=false;return;}ev.stopImmediatePropagation();var f=el.files&&el.files[0];if(!f)return;compress(f).then(function(data){var im=document.getElementById(pair[1]);im.src=data;im.style.display='block';return fetch(data).then(function(x){return x.blob();}).then(function(blob){var file=new File([blob],(f.name||'photo').replace(/\\.[^.]+$/,'')+'.jpg',{type:'image/jpeg'});var dt=new DataTransfer();dt.items.add(file);el.files=dt.files;el.__glaCompressed=true;el.dispatchEvent(new Event('change',{bubbles:true}));if(window.toast)toast('照片已压缩并交给保存流程');});}).catch(function(){if(window.toast)toast('图片处理失败，请重新选择');});},true);});" +
        "scheduleNativeReviews();" +
        "}catch(e){}})();";

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        if (FirebaseBackend.initialize(this)
                && com.google.firebase.auth.FirebaseAuth.getInstance().getCurrentUser() == null) {
            startActivity(new Intent(this, AccountActivity.class));
            finish();
            return;
        }
        webView = new WebView(this);
        setContentView(webView);
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setMediaPlaybackRequiresUserGesture(false);
        webView.addJavascriptInterface(new NativeBridge(), "AndroidBridge");
        WebViewAssetLoader loader = new WebViewAssetLoader.Builder()
            .addPathHandler("/assets/", new WebViewAssetLoader.AssetsPathHandler(this)).build();
        webView.setWebViewClient(new androidx.webkit.WebViewClientCompat() {
            @Override public android.webkit.WebResourceResponse shouldInterceptRequest(WebView view, android.webkit.WebResourceRequest request) {
                return loader.shouldInterceptRequest(request.getUrl());
            }
            @Override public void onPageFinished(WebView view, String url) {
                super.onPageFinished(view, url);
                view.evaluateJavascript(INJECT_FIXES, null);
            }
        });
        WebView.setWebContentsDebuggingEnabled(BuildConfig.DEBUG);
        webView.setWebChromeClient(new WebChromeClient() {
            @Override public boolean onShowFileChooser(WebView view, android.webkit.ValueCallback<android.net.Uri[]> callback, FileChooserParams params) {
                if (filePathCallback != null) filePathCallback.onReceiveValue(null);
                filePathCallback = callback;
                Intent pick = new Intent(Intent.ACTION_GET_CONTENT);
                pick.addCategory(Intent.CATEGORY_OPENABLE);
                pick.setType("image/*");
                try {
                    startActivityForResult(Intent.createChooser(pick, "选择照片或拍照"), FILE_CHOOSER);
                    return true;
                } catch (Exception e) {
                    filePathCallback = null;
                    return false;
                }
            }
            @Override public void onPermissionRequest(PermissionRequest request) {
                boolean wantsAudio = false;
                for (String resource : request.getResources()) if (PermissionRequest.RESOURCE_AUDIO_CAPTURE.equals(resource)) wantsAudio = true;
                if (!wantsAudio) { request.deny(); return; }
                if (ContextCompat.checkSelfPermission(MainActivity.this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                    request.grant(new String[]{PermissionRequest.RESOURCE_AUDIO_CAPTURE});
                } else {
                    pendingRequest = request;
                    ActivityCompat.requestPermissions(MainActivity.this, new String[]{Manifest.permission.RECORD_AUDIO}, AUDIO_PERMISSION);
                }
            }
            @Override public boolean onConsoleMessage(android.webkit.ConsoleMessage message) {
                android.util.Log.e("GrowthLearningWeb", message.message() + " (" + message.sourceId() + ":" + message.lineNumber() + ")");
                return true;
            }
        });
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.RECORD_AUDIO}, AUDIO_PERMISSION);
        }
        webView.loadUrl("https://appassets.androidplatform.net/assets/index.html");
    }

    private void js(String script) { runOnUiThread(() -> { if (webView != null) webView.evaluateJavascript(script, null); }); }
    private void startNativeSpeech() {
        runOnUiThread(() -> {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                js("window.onNativeSpeechError('请先允许麦克风权限')"); return;
            }
            if (!SpeechRecognizer.isRecognitionAvailable(this)) { js("window.onNativeSpeechError('系统没有可用的语音识别服务')"); return; }
            stopNativeSpeech(); speechActive = true;
            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this);
            speechRecognizer.setRecognitionListener(new RecognitionListener() {
                public void onReadyForSpeech(Bundle p) {}
                public void onBeginningOfSpeech() {}
                public void onRmsChanged(float r) {}
                public void onBufferReceived(byte[] b) {}
                public void onEndOfSpeech() {}
                public void onError(int error) { if (speechActive) { js("window.onNativeSpeechError('识别暂时中断，请重新点击开始')"); stopNativeSpeech(); } }
                public void onResults(Bundle results) { deliver(results, true); restartSpeech(); }
                public void onPartialResults(Bundle results) { deliver(results, false); }
                public void onEvent(int type, Bundle params) {}
                private void deliver(Bundle b, boolean fin) {
                    if (b == null) return;
                    java.util.ArrayList<String> list = b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                    if (list != null && !list.isEmpty()) { String q = JSONObject.quote(list.get(0)); js("window.onNativeSpeechResult(" + q + "," + fin + ")"); }
                }
            });
            launchRecognizer();
        });
    }
    private void launchRecognizer() {
        if (!speechActive || speechRecognizer == null) return;
        Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "zh-CN");
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "zh-CN");
        intent.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
        intent.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1);
        try { speechRecognizer.startListening(intent); } catch (Exception e) { js("window.onNativeSpeechError('无法启动语音识别')"); stopNativeSpeech(); }
    }
    private void restartSpeech() { if (speechActive && webView != null) webView.postDelayed(this::launchRecognizer, 350); }
    private void stopNativeSpeech() {
        speechActive = false;
        if (speechRecognizer != null) { try { speechRecognizer.cancel(); speechRecognizer.destroy(); } catch (Exception ignored) {} speechRecognizer = null; }
    }

    private class NativeBridge {
        @JavascriptInterface public void startSpeech(String mode) { startNativeSpeech(); }
        @JavascriptInterface public void stopSpeech() { runOnUiThread(() -> stopNativeSpeech()); }
        @JavascriptInterface public boolean requestNotifications() {
            if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(MainActivity.this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                runOnUiThread(() -> ActivityCompat.requestPermissions(MainActivity.this, new String[]{Manifest.permission.POST_NOTIFICATIONS}, NOTIFICATION_PERMISSION)); return false;
            }
            return true;
        }
        @JavascriptInterface public void scheduleReview(String id, String date, String title, String body) {
            try {
                String[] parts = date.split("-");
                Calendar c = Calendar.getInstance();
                c.set(Calendar.YEAR, Integer.parseInt(parts[0])); c.set(Calendar.MONTH, Integer.parseInt(parts[1])-1); c.set(Calendar.DAY_OF_MONTH, Integer.parseInt(parts[2]));
                c.set(Calendar.HOUR_OF_DAY, 9); c.set(Calendar.MINUTE, 0); c.set(Calendar.SECOND, 0);
                if (c.getTimeInMillis() <= System.currentTimeMillis()) return;
                Intent i = new Intent(MainActivity.this, ReminderReceiver.class);
                i.setAction("com.chftigfly.growthlearning.REMINDER"); i.putExtra("title", title); i.putExtra("body", body); i.putExtra("id", id);
                PendingIntent pi = PendingIntent.getBroadcast(MainActivity.this, id.hashCode(), i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
                AlarmManager am = (AlarmManager)getSystemService(Context.ALARM_SERVICE);
                if (am != null) am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, c.getTimeInMillis(), pi);
            } catch (Exception ignored) {}
        }
        @JavascriptInterface public void cancelReview(String id) {
            Intent i = new Intent(MainActivity.this, ReminderReceiver.class); i.setAction("com.chftigfly.growthlearning.REMINDER");
            PendingIntent pi = PendingIntent.getBroadcast(MainActivity.this, id.hashCode(), i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            AlarmManager am = (AlarmManager)getSystemService(Context.ALARM_SERVICE); if (am != null) am.cancel(pi); pi.cancel();
        }
    }
    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == FILE_CHOOSER && filePathCallback != null) {
            android.net.Uri[] results = null;
            if (resultCode == RESULT_OK && data != null && data.getData() != null) results = new android.net.Uri[]{data.getData()};
            filePathCallback.onReceiveValue(results);
            filePathCallback = null;
        }
    }
    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == AUDIO_PERMISSION && pendingRequest != null) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) pendingRequest.grant(new String[]{PermissionRequest.RESOURCE_AUDIO_CAPTURE}); else pendingRequest.deny();
            pendingRequest = null;
        }
        if (requestCode == NOTIFICATION_PERMISSION && grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) js("if(window.scheduleNativeReviews)scheduleNativeReviews()");
    }
    @Override public void onDestroy() { stopNativeSpeech(); if (filePathCallback != null) { filePathCallback.onReceiveValue(null); filePathCallback = null; } if (webView != null) { webView.destroy(); webView = null; } super.onDestroy(); }
    @Override public void onBackPressed() { if (webView != null && webView.canGoBack()) webView.goBack(); else super.onBackPressed(); }
}