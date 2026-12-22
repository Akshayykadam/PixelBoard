package com.akshaykadam.pixelboard.extension.ocr;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * SharedPreferences store for PixelBoard multilingual Scan Text OCR mode, script, and cloud keys.
 */
public final class GboardOcrSettings {
    public static final String PREF_FILE = "pixelboard_ocr_prefs";
    public static final String PREF_KEY_MODE = "ocr_mode";
    public static final String PREF_KEY_OFFLINE_SCRIPT = "ocr_offline_script";
    public static final String PREF_KEY_CAMERA_SWITCHER_ENABLED = "ocr_camera_switcher_enabled";
    public static final String PREF_KEY_GOOGLE_VISION_API_KEY = "ocr_google_vision_api_key";
    public static final String PREF_KEY_OPENAI_BASE_URL = "ocr_openai_base_url";
    public static final String PREF_KEY_OPENAI_API_KEY = "ocr_openai_api_key";
    public static final String PREF_KEY_OPENAI_MODEL = "ocr_openai_model";

    public static final OcrMode DEFAULT_MODE = OcrMode.OFFLINE_PPOCR;
    public static final OcrScript DEFAULT_OFFLINE_SCRIPT = OcrScript.AUTO;
    public static final boolean DEFAULT_CAMERA_SWITCHER_ENABLED = true;
    public static final String DEFAULT_OPENAI_BASE_URL = "https://api.openai.com/v1";
    public static final String DEFAULT_OPENAI_MODEL = "gpt-4o-mini";

    private GboardOcrSettings() {
    }

    public static SharedPreferences preferences(Context context) {
        if (context == null) {
            return null;
        }
        Context applicationContext = context.getApplicationContext();
        Context lookupContext = applicationContext != null ? applicationContext : context;
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.N) {
            try {
                if (!lookupContext.isDeviceProtectedStorage()) {
                    Context deContext = lookupContext.createDeviceProtectedStorageContext();
                    if (deContext != null) {
                        try {
                            deContext.moveSharedPreferencesFrom(lookupContext, PREF_FILE);
                        } catch (Throwable ignored) {
                        }
                        lookupContext = deContext;
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        return lookupContext.getSharedPreferences(PREF_FILE, Context.MODE_PRIVATE);
    }

    public static OcrMode readMode(Context context) {
        return readMode(preferences(context));
    }

    public static OcrMode readMode(SharedPreferences preferences) {
        if (preferences == null) {
            return DEFAULT_MODE;
        }
        try {
            return OcrMode.fromWireValue(preferences.getString(PREF_KEY_MODE, DEFAULT_MODE.wireValue()));
        } catch (ClassCastException ignored) {
            return DEFAULT_MODE;
        }
    }

    public static boolean writeMode(Context context, OcrMode mode) {
        return writeMode(preferences(context), mode);
    }

    public static boolean writeMode(SharedPreferences preferences, OcrMode mode) {
        OcrMode effective = mode != null ? mode : DEFAULT_MODE;
        return writeString(preferences, PREF_KEY_MODE, effective.wireValue());
    }

    public static OcrScript readOfflineScript(Context context) {
        return readOfflineScript(preferences(context));
    }

    public static OcrScript readOfflineScript(SharedPreferences preferences) {
        if (preferences == null) {
            return DEFAULT_OFFLINE_SCRIPT;
        }
        try {
            return OcrScript.fromWireValue(
                    preferences.getString(PREF_KEY_OFFLINE_SCRIPT, DEFAULT_OFFLINE_SCRIPT.wireValue()));
        } catch (ClassCastException ignored) {
            return DEFAULT_OFFLINE_SCRIPT;
        }
    }

    public static boolean writeOfflineScript(Context context, OcrScript script) {
        return writeOfflineScript(preferences(context), script);
    }

    public static boolean writeOfflineScript(SharedPreferences preferences, OcrScript script) {
        OcrScript effective = script != null ? script : DEFAULT_OFFLINE_SCRIPT;
        return writeString(preferences, PREF_KEY_OFFLINE_SCRIPT, effective.wireValue());
    }

    public static boolean isCameraSwitcherEnabled(Context context) {
        return isCameraSwitcherEnabled(preferences(context));
    }

    public static boolean isCameraSwitcherEnabled(SharedPreferences preferences) {
        if (preferences == null) {
            return DEFAULT_CAMERA_SWITCHER_ENABLED;
        }
        try {
            return preferences.getBoolean(
                    PREF_KEY_CAMERA_SWITCHER_ENABLED,
                    DEFAULT_CAMERA_SWITCHER_ENABLED);
        } catch (ClassCastException ignored) {
            return DEFAULT_CAMERA_SWITCHER_ENABLED;
        }
    }

    public static boolean writeCameraSwitcherEnabled(Context context, boolean enabled) {
        return writeCameraSwitcherEnabled(preferences(context), enabled);
    }

    public static boolean writeCameraSwitcherEnabled(SharedPreferences preferences, boolean enabled) {
        if (preferences == null) {
            return false;
        }
        try {
            return preferences.edit()
                    .putBoolean(PREF_KEY_CAMERA_SWITCHER_ENABLED, enabled)
                    .commit();
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static String readGoogleVisionApiKey(Context context) {
        return readGoogleVisionApiKey(preferences(context));
    }

    public static String readGoogleVisionApiKey(SharedPreferences preferences) {
        return readNonBlankString(preferences, PREF_KEY_GOOGLE_VISION_API_KEY, "");
    }

    public static boolean writeGoogleVisionApiKey(Context context, String apiKey) {
        return writeGoogleVisionApiKey(preferences(context), apiKey);
    }

    public static boolean writeGoogleVisionApiKey(SharedPreferences preferences, String apiKey) {
        String normalized = apiKey == null ? "" : apiKey.trim();
        return writeString(preferences, PREF_KEY_GOOGLE_VISION_API_KEY, normalized);
    }

    public static String readOpenAiBaseUrl(Context context) {
        return readOpenAiBaseUrl(preferences(context));
    }

    public static String readOpenAiBaseUrl(SharedPreferences preferences) {
        return readNonBlankString(preferences, PREF_KEY_OPENAI_BASE_URL, DEFAULT_OPENAI_BASE_URL);
    }

    public static boolean writeOpenAiBaseUrl(Context context, String baseUrl) {
        return writeOpenAiBaseUrl(preferences(context), baseUrl);
    }

    public static boolean writeOpenAiBaseUrl(SharedPreferences preferences, String baseUrl) {
        String trimmed = baseUrl == null ? "" : baseUrl.trim();
        String effective = trimmed.isEmpty() ? DEFAULT_OPENAI_BASE_URL : trimmed;
        return writeString(preferences, PREF_KEY_OPENAI_BASE_URL, effective);
    }

    public static String readOpenAiApiKey(Context context) {
        return readOpenAiApiKey(preferences(context));
    }

    public static String readOpenAiApiKey(SharedPreferences preferences) {
        return readNonBlankString(preferences, PREF_KEY_OPENAI_API_KEY, "");
    }

    public static boolean writeOpenAiApiKey(Context context, String apiKey) {
        return writeOpenAiApiKey(preferences(context), apiKey);
    }

    public static boolean writeOpenAiApiKey(SharedPreferences preferences, String apiKey) {
        String normalized = apiKey == null ? "" : apiKey.trim();
        return writeString(preferences, PREF_KEY_OPENAI_API_KEY, normalized);
    }

    public static String readOpenAiModel(Context context) {
        return readOpenAiModel(preferences(context));
    }

    public static String readOpenAiModel(SharedPreferences preferences) {
        return readNonBlankString(preferences, PREF_KEY_OPENAI_MODEL, DEFAULT_OPENAI_MODEL);
    }

    public static boolean writeOpenAiModel(Context context, String model) {
        return writeOpenAiModel(preferences(context), model);
    }

    public static boolean writeOpenAiModel(SharedPreferences preferences, String model) {
        String trimmed = model == null ? "" : model.trim();
        String effective = trimmed.isEmpty() ? DEFAULT_OPENAI_MODEL : trimmed;
        return writeString(preferences, PREF_KEY_OPENAI_MODEL, effective);
    }

    public static String maskApiKey(String key) {
        if (key == null) {
            return "";
        }
        String trimmed = key.trim();
        if (trimmed.isEmpty()) {
            return "";
        }
        if (trimmed.length() <= 4) {
            return "\u2022\u2022\u2022\u2022";
        }
        return "\u2022\u2022\u2022\u2022" + trimmed.substring(trimmed.length() - 4);
    }

    private static String readNonBlankString(
            SharedPreferences preferences,
            String key,
            String defaultValue) {
        if (preferences == null) {
            return defaultValue;
        }
        try {
            String value = preferences.getString(key, defaultValue);
            if (value == null) {
                return defaultValue;
            }
            String trimmed = value.trim();
            return trimmed.isEmpty() ? defaultValue : trimmed;
        } catch (ClassCastException ignored) {
            return defaultValue;
        }
    }

    private static boolean writeString(
            SharedPreferences preferences,
            String key,
            String value) {
        if (preferences == null) {
            return false;
        }
        try {
            return preferences.edit()
                    .putString(key, value)
                    .commit();
        } catch (Throwable ignored) {
            return false;
        }
    }
}
