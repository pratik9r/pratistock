package in.stocksathi.app;

import android.app.Activity;
import android.content.Context;
import android.hardware.biometrics.BiometricManager;
import android.hardware.biometrics.BiometricPrompt;
import android.hardware.fingerprint.FingerprintManager;
import android.os.Build;
import android.os.CancellationSignal;

// Fingerprint unlock with the platform biometric prompt (Android 9 and newer).
// All Android 9+ classes sit in a nested class, so older phones never load them.
final class AppLock {
    interface Callback {
        void onUnlocked();
        void onFailed(String message, boolean biometricsMissing);
    }

    private AppLock() {}

    static boolean hasBiometric(Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return false;
        try {
            return Api28.hasBiometric(context);
        } catch (Throwable ignored) {
            return false;
        }
    }

    static void authenticate(Activity activity, Callback callback) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            callback.onFailed("Fingerprint lock needs Android 9 or newer.", true);
            return;
        }
        try {
            Api28.authenticate(activity, callback);
        } catch (Throwable error) {
            callback.onFailed("Fingerprint could not start. Try again.", false);
        }
    }

    static void cancel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return;
        try {
            Api28.cancel();
        } catch (Throwable ignored) {
            // Prompt was already closed.
        }
    }

    private static final class Api28 {
        private static BiometricPrompt prompt;
        private static CancellationSignal cancelSignal;

        static boolean hasBiometric(Context context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                BiometricManager manager = context.getSystemService(BiometricManager.class);
                return manager != null
                        && manager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK)
                        == BiometricManager.BIOMETRIC_SUCCESS;
            }
            FingerprintManager fingerprint = (FingerprintManager) context.getSystemService(Context.FINGERPRINT_SERVICE);
            return fingerprint != null && fingerprint.isHardwareDetected() && fingerprint.hasEnrolledFingerprints();
        }

        static void authenticate(Activity activity, Callback callback) {
            try {
                cancelSignal = new CancellationSignal();
                prompt = new BiometricPrompt.Builder(activity)
                        .setTitle("Unlock PratiStock")
                        .setSubtitle("Use your fingerprint to open the app")
                        .setNegativeButton("Cancel", activity.getMainExecutor(), (dialog, which) -> {
                            cancel();
                            callback.onFailed("Tap Unlock to try your fingerprint again.", false);
                        })
                        .build();

                prompt.authenticate(cancelSignal, activity.getMainExecutor(), new BiometricPrompt.AuthenticationCallback() {
                    @Override
                    public void onAuthenticationSucceeded(BiometricPrompt.AuthenticationResult result) {
                        callback.onUnlocked();
                    }

                    @Override
                    public void onAuthenticationError(int errorCode, CharSequence errString) {
                        boolean missing = errorCode == BiometricPrompt.BIOMETRIC_ERROR_NO_BIOMETRICS
                                || errorCode == BiometricPrompt.BIOMETRIC_ERROR_HW_NOT_PRESENT
                                || errorCode == BiometricPrompt.BIOMETRIC_ERROR_HW_UNAVAILABLE;
                        String message = errString == null ? "Fingerprint did not work. Tap to try again."
                                : errString.toString();
                        if (errorCode == BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED
                                || errorCode == BiometricPrompt.BIOMETRIC_ERROR_CANCELED) {
                            message = "Tap Unlock to try your fingerprint again.";
                        }
                        callback.onFailed(message, missing);
                    }

                    @Override
                    public void onAuthenticationFailed() {
                        // Wrong finger. The prompt stays open for another try.
                    }
                });
            } catch (Exception error) {
                callback.onFailed("Fingerprint could not start. Try again.", false);
            }
        }

        static void cancel() {
            try {
                if (cancelSignal != null) cancelSignal.cancel();
            } catch (Exception ignored) {
                // Prompt was already closed.
            }
            cancelSignal = null;
            prompt = null;
        }
    }
}
