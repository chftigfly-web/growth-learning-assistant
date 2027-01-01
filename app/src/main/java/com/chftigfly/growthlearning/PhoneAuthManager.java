package com.chftigfly.growthlearning;

import android.app.Activity;
import androidx.annotation.NonNull;
import com.google.firebase.FirebaseException;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException;
import com.google.firebase.auth.PhoneAuthCredential;
import com.google.firebase.auth.PhoneAuthOptions;
import com.google.firebase.auth.PhoneAuthProvider;
import java.util.concurrent.TimeUnit;

/** SMS one-time-code registration/login using Firebase Phone Authentication. */
public final class PhoneAuthManager {
    public interface Listener {
        void onCodeSent(String verificationId);
        void onSignedIn(String uid, String phoneNumber);
        void onError(String message);
    }

    private final FirebaseAuth auth;
    private String verificationId;
    private PhoneAuthProvider.ForceResendingToken resendToken;
    private Listener listener;

    public PhoneAuthManager() {
        auth = FirebaseAuth.getInstance();
    }

    public void requestCode(Activity activity, String e164PhoneNumber, Listener callback) {
        listener = callback;
        PhoneAuthOptions options = PhoneAuthOptions.newBuilder(auth)
                .setPhoneNumber(e164PhoneNumber)
                .setTimeout(60L, TimeUnit.SECONDS)
                .setActivity(activity)
                .setCallbacks(new PhoneAuthProvider.OnVerificationStateChangedCallbacks() {
                    @Override public void onVerificationCompleted(@NonNull PhoneAuthCredential credential) {
                        signIn(credential);
                    }

                    @Override public void onVerificationFailed(@NonNull FirebaseException e) {
                        if (listener != null) listener.onError(friendlyMessage(e));
                    }

                    @Override public void onCodeSent(@NonNull String id,
                            @NonNull PhoneAuthProvider.ForceResendingToken token) {
                        verificationId = id;
                        resendToken = token;
                        if (listener != null) listener.onCodeSent(id);
                    }
                }).build();
        PhoneAuthProvider.verifyPhoneNumber(options);
    }

    public void verifyCode(String smsCode) {
        if (verificationId == null || verificationId.isEmpty()) {
            if (listener != null) listener.onError("请先获取短信验证码");
            return;
        }
        signIn(PhoneAuthProvider.getCredential(verificationId, smsCode));
    }

    public void resendCode(Activity activity, String e164PhoneNumber) {
        if (resendToken == null) {
            requestCode(activity, e164PhoneNumber, listener);
            return;
        }
        PhoneAuthOptions options = PhoneAuthOptions.newBuilder(auth)
                .setPhoneNumber(e164PhoneNumber)
                .setTimeout(60L, TimeUnit.SECONDS)
                .setActivity(activity)
                .setForceResendingToken(resendToken)
                .setCallbacks(new PhoneAuthProvider.OnVerificationStateChangedCallbacks() {
                    @Override public void onVerificationCompleted(@NonNull PhoneAuthCredential credential) {
                        signIn(credential);
                    }
                    @Override public void onVerificationFailed(@NonNull FirebaseException e) {
                        if (listener != null) listener.onError(friendlyMessage(e));
                    }
                    @Override public void onCodeSent(@NonNull String id,
                            @NonNull PhoneAuthProvider.ForceResendingToken token) {
                        verificationId = id;
                        resendToken = token;
                        if (listener != null) listener.onCodeSent(id);
                    }
                }).build();
        PhoneAuthProvider.verifyPhoneNumber(options);
    }

    private void signIn(PhoneAuthCredential credential) {
        auth.signInWithCredential(credential).addOnCompleteListener(task -> {
            if (task.isSuccessful() && auth.getCurrentUser() != null) {
                if (listener != null) listener.onSignedIn(
                        auth.getCurrentUser().getUid(), auth.getCurrentUser().getPhoneNumber());
            } else if (listener != null) {
                Exception error = task.getException();
                listener.onError(error instanceof FirebaseAuthInvalidCredentialsException
                        ? "验证码不正确或已过期" : friendlyMessage(error));
            }
        });
    }

    private String friendlyMessage(Exception error) {
        if (error == null) return "验证失败，请稍后重试";
        String message = error.getMessage();
        return message == null ? "验证失败，请检查网络和手机号" : message;
    }

    public void signOut() { auth.signOut(); }
    public String currentUid() {
        return auth.getCurrentUser() == null ? null : auth.getCurrentUser().getUid();
    }
}
