/**
 * PixelBoard - Gboard Enhancement Mod
 *
 * Maintained and customized by Akshay Kadam (@Akshayykadam)
 * Repository: https://github.com/Akshayykadam/PixelBoard
 * Licensed under the GNU General Public License v3.0 (GPLv3)
 */
package com.akshaykadam.pixelboard.extension.settings;

import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.AlertDialog;
import android.annotation.SuppressLint;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Insets;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.RecognitionSupport;
import android.speech.RecognitionSupportCallback;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.provider.Settings;
import android.provider.OpenableColumns;
import android.text.TextUtils;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityManager;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.animation.LinearInterpolator;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckedTextView;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListAdapter;
import android.widget.ListView;
import android.widget.RadioButton;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.VideoView;
import com.akshaykadam.pixelboard.extension.advancedvoice.GboardAdvancedVoiceSettings;
import com.akshaykadam.pixelboard.extension.ocr.GboardOcrSettingsFeature;
import com.akshaykadam.pixelboard.extension.rambler.GboardRamblerSettings;
import com.akshaykadam.pixelboard.extension.translate.GboardTranslateClipboardRuntime;
import com.akshaykadam.pixelboard.extension.writingtools.GboardAiWritingToolsSettings;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import android.widget.Toast;
import java.io.ByteArrayOutputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.Set;
import java.lang.reflect.Proxy;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;

import com.akshaykadam.pixelboard.extension.R;
import com.akshaykadam.pixelboard.extension.BuildConfig;
import com.akshaykadam.pixelboard.extension.settings.keyboardpreview.GboardKeyboardPreviewController;
import com.akshaykadam.pixelboard.extension.updater.PixelBoardUpdateFeature;
import com.akshaykadam.pixelboard.extension.updater.PixelBoardUpdateManager;

public final class GboardPatchesSettingsActivity extends Activity
        implements GboardPatchesSettingsContract.Host {
    private static final String TAG = "GboardPatches";
    public static final String EXTRA_NAVIGATION_PATH =
            "com.akshaykadam.pixelboard.extension.extra.PATCHES_NAVIGATION_PATH";
    private static final String ENTER_PREF_HEADER_EXTRA = "ENTER_PREF_HEADER";
    private static final String GBOARD_SETTINGS_ACTIVITY_CLASS =
            "com.google.android.apps.inputmethod.latin.preference.SettingsActivity";
    private static final String SUPPORTED_DEVELOPER_OPTIONS_TARGET_VERSION =
            "18.0.3.954559732-release-arm64-v8a";
    private static final String GBOARD_PACKAGE_STABLE =
            "com.google.android.inputmethod.latin";
    private static final String GBOARD_PACKAGE_REVERSED_DEV =
            "com.akshaykadam.pixelboard";
    private static final String LIVE_TRANSCRIBE_PACKAGE_NAME =
            "com.google.audio.hearing.visualization.accessibility.scribe";
    private static final String SPEECH_SERVICES_PACKAGE_NAME =
            "com.google.android.tts";
    private static final String SPEECH_SERVICES_RECOGNITION_SERVICE_CLASS_NAME =
            "com.google.android.apps.speech.tts.googletts.service."
                    + "GoogleTTSRecognitionService";
    private static final String SPEECH_SERVICES_PLAY_STORE_URL =
            "https://play.google.com/store/apps/details?id=com.google.android.tts";
    private static final String LIVE_TRANSCRIBE_PLAY_STORE_URL =
            "https://play.google.com/store/apps/details?id=com.google.audio.hearing.visualization.accessibility.scribe";
    private static final String PLAY_STORE_PACKAGE_NAME = "com.android.vending";
    private static final long OFFLINE_SPEECH_LANGUAGE_QUERY_TIMEOUT_MS = 10_000L;
    private static final long RESTART_ICON_ROTATION_DURATION_MS = 700L;
    private static final long RESTART_DELAY_MS = 500L;
    private static final long RESTART_CRASH_RECOVERY_RESTORE_DELAY_MS = 2000L;
    private static final int REQUEST_CREATE_TEXT_DOCUMENT = 0x4742;
    private static final int REQUEST_OPEN_TEXT_DOCUMENT = 0x4743;
    private static final int REQUEST_OPEN_DOCUMENT_TREE = 0x4746;
    private static final int REQUEST_RUNTIME_PERMISSION = 0x4747;
    private static final int REQUEST_CREATE_BINARY_DOCUMENT = 0x4748;
    private static final int REQUEST_OPEN_BINARY_DOCUMENT = 0x4749;
    private static final int TOOLBAR_HEIGHT_DP = 56;
    private static final int NO_SCROLL_POSITION_REQUESTED = -1;
    private static final String TOOLBAR_TITLE_PATCHES = "Patches";
    private static final String ABOUT_AUTHOR_URL = "https://github.com/Akshayykadam";
    private static final String ABOUT_PATCH_REPOSITORY_URL =
            "https://github.com/Akshayykadam/PixelBoard";
    private static final String DOCUMENT_TYPE_FALLBACK = "text/plain";
    private static final String DOCUMENT_PICKER_FAILED = "Unable to open file picker.";
    private static final String DOCUMENT_WRITE_FAILED = "Failed to export file.";
    private static final String DOCUMENT_READ_FAILED = "Failed to import file.";
    public static final String ACTION_UPDATES =
            "com.akshaykadam.pixelboard.action.UPDATES";
    public static final String ACTION_SHARE =
            "com.akshaykadam.pixelboard.action.SHARE";
    private boolean standaloneFeatureMode;
    private Palette palette;
    private FrameLayout toolbarView;
    private TextView toolbarTitleView;
    private View restartButton;
    private ObjectAnimator restartButtonAnimator;
    private TextView headerBadgeView;
    private TextView headerTitleView;
    private TextView headerSummaryView;
    private LinearLayout panelContainer;
    private ScrollView contentScrollView;
    private LinearLayout contentColumn;
    private LinearLayout screenActionContainer;
    private TextView footerVersionView;
    private GboardKeyboardPreviewController keyboardPreviewController;
    private List<GboardPatchesSettingsContract.Feature> features;
    private final GboardPatchesSettingsOrchestrator<GboardPatchesSettingsContract.Feature,
            GboardPatchesSettingsContract.Intent>
            settingsOrchestrator =
            new GboardPatchesSettingsOrchestrator<GboardPatchesSettingsContract.Feature,
                    GboardPatchesSettingsContract.Intent>();
    private final GboardPatchesSettingsScrollState scrollState =
            new GboardPatchesSettingsScrollState();
    // Every screen apply rebuilds all rows, which drops TalkBack's focus. Rows report when
    // TalkBack focuses them, so the same row (by title) can get focus back after the rebuild,
    // and after returning from a sub-page.
    private final Map<String, View> rowViewsByAccessibilityKey = new HashMap<String, View>();
    private final Map<Integer, String> accessibilityFocusKeyByDepth = new HashMap<Integer, String>();
    private final Map<View, ObjectAnimator> rowIconAnimators = new WeakHashMap<>();
    private String accessibilityFocusedRowKey;
    private int appliedScreenDepth = -1;
    private boolean featuresInitialized;
    private Object backInvokedCallback;
    private final Handler screenRefreshHandler = new Handler(Looper.getMainLooper());
    private final Runnable screenRefreshRunnable = this::refresh;
    private final Runnable deferredRenderRunnable = this::initializeFeaturesAndRenderSafely;
    private final ExecutorService screenBuildExecutor =
            Executors.newSingleThreadExecutor(runnable -> {
                Thread thread = new Thread(runnable, "GboardPatchesScreenBuild");
                thread.setDaemon(true);
                return thread;
            });
    private final ExecutorService backgroundStateExecutor =
            Executors.newSingleThreadExecutor(runnable -> {
                Thread thread = new Thread(runnable, "GboardPatchesBackgroundState");
                thread.setDaemon(true);
                return thread;
            });
    private final Object screenBuildLock = new Object();
    private int requestedScrollYOnNextScreenApply = 0;
    private boolean initialFeatureFromIntentHandled;
    private PendingTextDocumentWrite pendingTextDocumentWrite;
    private GboardPatchesSettingsContract.StringValueConsumer pendingTextDocumentReader;
    private PendingBinaryDocumentWrite pendingBinaryDocumentWrite;
    private GboardPatchesSettingsContract.BinaryDocumentConsumer pendingBinaryDocumentReader;
    private GboardPatchesSettingsContract.StringValueConsumer pendingDocumentTreeConsumer;
    private GboardPatchesSettingsContract.Feature lifecycleVisibleFeature;
    private boolean featureLifecycleEnabled;
    private GboardPatchesSettingsContract.BooleanValueConsumer pendingPermissionConsumer;
    private volatile GboardPatchesSettingsContract.OfflineSpeechLanguages offlineSpeechLanguages =
            GboardPatchesSettingsContract.OfflineSpeechLanguages.loading();
    private SpeechRecognizer offlineSpeechRecognizer;
    private int offlineSpeechLanguageQueryGeneration;
    private Runnable offlineSpeechLanguageQueryTimeoutRunnable;

    @Override
    protected void attachBaseContext(Context newBase) {
        super.attachBaseContext(GboardSettingsLocaleManager.wrapContext(newBase));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        String targetVersion = targetPackageVersionName(getPackageName());
        boolean useLegacyThemeResources = !"18.8.3.1022711984-release-arm64-v8a".equals(targetVersion)
                && !"18.8.4.1022711984-release-arm64-v8a".equals(targetVersion);
        setTheme(resolveActivityTheme(useLegacyThemeResources));
        try {
            int dynamicAttr = getResources().getIdentifier("dynamicColorThemeOverlay", "attr", getPackageName());
            if (dynamicAttr != 0) {
                TypedValue tv = new TypedValue();
                if (getTheme().resolveAttribute(dynamicAttr, tv, true) && tv.data != 0) {
                    getTheme().applyStyle(tv.data, true);
                }
            }
        } catch (Throwable ignored) {
        }
        if (useLegacyThemeResources) {
            try {
                int settingsOverlay = getResources().getIdentifier("style_0x7f1504f7", "style", getPackageName());
                if (settingsOverlay != 0) {
                    getTheme().applyStyle(settingsOverlay, true);
                }
            } catch (Throwable ignored) {
            }
        }
        super.onCreate(savedInstanceState);
        try {
            scheduleRestartCrashRecoveryGuardRestore();
            palette = Palette.forContext(this, getResources().getConfiguration());
            features = Collections.emptyList();
            featuresInitialized = false;
            configureWindow();
            View contentView = buildContentView();
            setContentView(contentView);
            installWindowInsetsHandling(contentView);
            registerBackCallback();
        } catch (Throwable throwable) {
            showFatalFallbackScreen("Failed to initialize patches settings activity", throwable);
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        setRestartButtonPending(false);
        initialFeatureFromIntentHandled = false;
        scheduleDeferredRender();
    }

    @Override
    protected void onResume() {
        super.onResume();
        featureLifecycleEnabled = true;
        applyOrchestration(settingsOrchestrator.accept(
                GboardPatchesSettingsOrchestrator.Event.resume()));
    }

    @Override
    protected void onPause() {
        featureLifecycleEnabled = false;
        applyOrchestration(settingsOrchestrator.accept(
                GboardPatchesSettingsOrchestrator.Event.pause()));
        cancelDeferredRender();
        cancelOfflineSpeechLanguageQuery();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        featureLifecycleEnabled = false;
        applyOrchestration(settingsOrchestrator.accept(
                GboardPatchesSettingsOrchestrator.Event.pause()));
        setRestartButtonPending(false);
        stopRowIconAnimations();
        cancelDeferredRender();
        cancelOfflineSpeechLanguageQuery();
        unregisterBackCallback();
        detachKeyboardPreviewSafely();
        screenBuildExecutor.shutdownNow();
        backgroundStateExecutor.shutdownNow();
        super.onDestroy();
    }

    @Override
    @SuppressLint("GestureBackNavigation")
    public void onBackPressed() {
        if (!navigateBack()) {
            return;
        }
        super.onBackPressed();
    }

    @Override
    public Context getContext() {
        return this;
    }

    @Override
    public void submit(GboardPatchesSettingsContract.Intent intent) {
        applyOrchestration(settingsOrchestrator.accept(
                GboardPatchesSettingsOrchestrator.Event.featureIntent(intent)));
    }

    @Override
    public GboardPatchesSettingsContract.OfflineSpeechLanguages getOfflineSpeechLanguages() {
        return offlineSpeechLanguages;
    }

    @Override
    public void refresh() {
        initializeFeaturesAndRenderSafely();
    }

    public void onManagedDialogShown() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            runOnUiThread(this::onManagedDialogShown);
            return;
        }
        applyOrchestration(settingsOrchestrator.accept(
                GboardPatchesSettingsOrchestrator.Event.modalShown()));
    }

    public void onManagedDialogDismissed() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            runOnUiThread(this::onManagedDialogDismissed);
            return;
        }
        applyOrchestration(settingsOrchestrator.accept(
                GboardPatchesSettingsOrchestrator.Event.modalDismissed()));
    }

    @Override
    public void openFeature(GboardPatchesSettingsContract.Feature feature) {
        if (feature == null) {
            return;
        }
        GboardPatchesSettingsOrchestrator.State<GboardPatchesSettingsContract.Feature> state =
                settingsOrchestrator.snapshot();
        scrollState.enterFeature(state.getCurrent() == null, currentScrollY());
        requestScrollPositionOnNextScreenApply(0);
        applyOrchestration(settingsOrchestrator.accept(
                GboardPatchesSettingsOrchestrator.Event.open(feature)));
    }

    @Override
    public void openTargetSettingsHeader(int headerKeyResourceId) {
        if (headerKeyResourceId == 0) {
            return;
        }
        String currentPackage = getPackageName();
        if (!isSupportedTargetPackage(currentPackage)) {
            showUnsupportedDeveloperOptionsPackageDialog(currentPackage, headerKeyResourceId);
            return;
        }
        if (tryLaunchTargetSettingsHeader(currentPackage, headerKeyResourceId, false)) {
            return;
        }
        throw new ActivityNotFoundException(
                "No supported Gboard Developer options entry is available");
    }

    private boolean tryLaunchTargetSettingsHeader(String packageName, int headerKeyResourceId) {
        return tryLaunchTargetSettingsHeader(packageName, headerKeyResourceId, false);
    }

    private boolean tryLaunchTargetSettingsHeader(String packageName, int headerKeyResourceId,
            boolean allowUnknownVersion) {
        String targetVersionName = targetPackageVersionName(packageName);
        if (!allowUnknownVersion
                && !isSupportedDeveloperOptionsTargetVersion(targetVersionName)) {
            return false;
        }

        Intent intent = new Intent();
        intent.setComponent(new ComponentName(packageName, GBOARD_SETTINGS_ACTIVITY_CLASS));
        intent.putExtra(ENTER_PREF_HEADER_EXTRA, headerKeyResourceId);
        try {
            startActivity(intent);
            return true;
        } catch (ActivityNotFoundException | SecurityException exception) {
            return false;
        }
    }

    private void showUnsupportedDeveloperOptionsPackageDialog(String packageName,
            int headerKeyResourceId) {
        String safePackageName = packageName == null ? "" : packageName;
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(R.string.gboard_patches_developer_options_package_warning_title)
                .setMessage(GboardSettingsText.format(
                        this,
                        R.string.gboard_patches_developer_options_package_warning_message,
                        safePackageName))
                .setNegativeButton(R.string.gboard_patches_dialog_close, null)
                .setPositiveButton(R.string.gboard_patches_developer_options_try_anyway,
                        (ignored, which) -> tryLaunchUnverifiedDeveloperOptions(
                                safePackageName,
                                headerKeyResourceId))
                .create();
        dialog.setOnDismissListener(ignored -> onManagedDialogDismissed());
        try {
            dialog.show();
            onManagedDialogShown();
            tintDialogButtons(dialog);
        } catch (Throwable throwable) {
            Log.w(TAG, "Unable to show unsupported Gboard package warning", throwable);
            showDeveloperOptionsLaunchFailure(safePackageName);
        }
    }

    private void tryLaunchUnverifiedDeveloperOptions(String packageName,
            int headerKeyResourceId) {
        try {
            if (!tryLaunchTargetSettingsHeader(packageName, headerKeyResourceId, true)) {
                showDeveloperOptionsLaunchFailure(packageName);
            }
        } catch (Throwable throwable) {
            Log.w(TAG, "Unable to open Developer options for " + packageName, throwable);
            showDeveloperOptionsLaunchFailure(packageName);
        }
    }

    private void showDeveloperOptionsLaunchFailure(String packageName) {
        Toast.makeText(
                this,
                GboardSettingsText.format(
                        this,
                        R.string.gboard_patches_developer_options_launch_failed,
                        packageName),
                Toast.LENGTH_LONG)
                .show();
    }

    private String targetPackageVersionName(String packageName) {
        try {
            PackageInfo packageInfo = getPackageManager().getPackageInfo(packageName, 0);
            return packageInfo.versionName;
        } catch (PackageManager.NameNotFoundException | SecurityException exception) {
            return null;
        }
    }

    private List<String> targetSettingsPackages() {
        Set<String> packageNames = new LinkedHashSet<String>();
        String currentPackage = getPackageName();
        if (currentPackage != null && !currentPackage.isEmpty()) {
            packageNames.add(currentPackage);
        }
        packageNames.add(GBOARD_PACKAGE_STABLE);
        packageNames.add(GBOARD_PACKAGE_REVERSED_DEV);
        return new ArrayList<String>(packageNames);
    }

    static boolean isSupportedDeveloperOptionsTargetVersion(String versionName) {
        return SUPPORTED_DEVELOPER_OPTIONS_TARGET_VERSION.equals(versionName)
                || "18.3.1.977415014-release-arm64-v8a".equals(versionName)
                || "18.4.1.985164140-release-arm64-v8a".equals(versionName)
                || "18.5.3.993608717-release-arm64-v8a".equals(versionName);
    }

    private static boolean isSupportedTargetPackage(String packageName) {
        return GBOARD_PACKAGE_STABLE.equals(packageName)
                || GBOARD_PACKAGE_REVERSED_DEV.equals(packageName)
                || (packageName != null && packageName.startsWith(GBOARD_PACKAGE_REVERSED_DEV));
    }

    @Override
    public void showChoiceDialog(String title, String[] labels, String[] values,
            String currentValue, String customValue, Runnable customAction,
            GboardPatchesSettingsContract.StringValueConsumer valueConsumer) {
        int checkedIndex = resolveCheckedIndex(values, currentValue);
        final Runnable[] pendingSelectionAction = new Runnable[1];
        ListAdapter adapter = new ArrayAdapter<String>(this, 0, labels) {
            @Override
            public View getView(int position, View convertView, ViewGroup parent) {
                AccessibleRow row;
                RadioButton radio;
                TextView label;
                if (convertView instanceof AccessibleRow) {
                    row = (AccessibleRow) convertView;
                    radio = (RadioButton) row.getChildAt(0);
                    label = (TextView) row.getChildAt(1);
                } else {
                    row = new AccessibleRow(getContext());
                    row.setOrientation(LinearLayout.HORIZONTAL);
                    row.setGravity(Gravity.CENTER_VERTICAL);
                    row.setPadding(dp(20), dp(12), dp(20), dp(12));
                    row.setMinimumHeight(dp(48));

                    radio = new RadioButton(getContext());
                    radio.setClickable(false);
                    radio.setFocusable(false);
                    row.describeAs(radio, RadioButton.class);
                    ColorStateList radioTint = new ColorStateList(
                            new int[][] {
                                    new int[] { android.R.attr.state_checked },
                                    new int[] { -android.R.attr.state_checked }
                            },
                            new int[] {
                                    palette.accent,
                                    blendAlpha(palette.textSecondary, 0.6f)
                            });
                    radio.setButtonTintList(radioTint);
                    row.addView(radio, new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT));

                    label = new TextView(getContext());
                    label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f);
                    label.setTextColor(palette.textPrimary);
                    label.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR1) {
                        label.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
                    }
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                            0,
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            1f);
                    lp.leftMargin = dp(16);
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR1) {
                        lp.setMarginStart(dp(16));
                    }
                    label.setLayoutParams(lp);
                    row.addView(label);
                }
                label.setText(getItem(position));
                radio.setChecked(position == checkedIndex);
                return row;
            }
        };
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(title)
                .setSingleChoiceItems(adapter, checkedIndex, (dialogInterface, which) -> {
                    if (which < 0 || which >= values.length) {
                        return;
                    }
                    String selectedValue = values[which];
                    pendingSelectionAction[0] = () -> runSafely(
                            "handle choice dialog selection",
                            () -> {
                                if (customValue != null
                                        && customAction != null
                                        && customValue.equals(selectedValue)) {
                                    customAction.run();
                                } else {
                                    valueConsumer.accept(selectedValue);
                                    renderCurrentScreenSafely();
                                }
                            });
                    dialogInterface.dismiss();
                })
                .setNegativeButton(text(R.string.gboard_patches_dialog_cancel), null)
                .create();
        dialog.setOnDismissListener(ignored -> {
            Runnable action = pendingSelectionAction[0];
            pendingSelectionAction[0] = null;
            onManagedDialogDismissed();
            if (action == null) {
                return;
            }
            postToDecorView(action);
        });
        try {
            dialog.show();
            onManagedDialogShown();
            tintDialogButtons(dialog);
        } catch (Throwable throwable) {
            Log.w(TAG, "Failed to show choice dialog", throwable);
        }
    }

    @Override
    public void showMultiChoiceDialog(String title, String[] labels, String[] values,
            boolean[] initiallySelected,
            String positiveLabel,
            GboardPatchesSettingsContract.StringListConsumer valueConsumer) {
        if (labels == null || values == null || initiallySelected == null
                || labels.length != values.length
                || labels.length != initiallySelected.length
                || valueConsumer == null) {
            return;
        }
        boolean[] selected = initiallySelected.clone();
        final Runnable[] pendingAction = new Runnable[1];
        AlertDialog.Builder builder = new AlertDialog.Builder(this)
                .setTitle(title)
                .setMultiChoiceItems(labels, selected,
                        (ignored, which, checked) -> {
                            if (which >= 0 && which < selected.length) {
                                selected[which] = checked;
                            }
                        })
                .setPositiveButton(positiveLabel, null)
                .setNegativeButton(text(R.string.gboard_patches_dialog_cancel), null);
        AlertDialog dialog = builder.create();
        dialog.setOnShowListener(ignored -> {
            tintDialogButtons(dialog);
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
                List<String> chosen = new ArrayList<String>();
                for (int index = 0; index < values.length; index++) {
                    if (selected[index]) {
                        chosen.add(values[index]);
                    }
                }
                if (chosen.isEmpty()) {
                    return;
                }
                pendingAction[0] = () -> runSafely(
                        "handle multi-choice dialog selection",
                        () -> valueConsumer.accept(chosen));
                dialog.dismiss();
            });
        });
        dialog.setOnDismissListener(ignored -> {
            Runnable action = pendingAction[0];
            pendingAction[0] = null;
            onManagedDialogDismissed();
            if (action != null) {
                postToDecorView(action);
            }
        });
        try {
            dialog.show();
            onManagedDialogShown();
        } catch (Throwable throwable) {
            Log.w(TAG, "Failed to show multi-choice dialog", throwable);
        }
    }

    @Override
    public void showPositiveIntegerDialog(String title, String hint, int initialValue,
            GboardPatchesSettingsContract.PositiveIntegerConsumer consumer) {
        EditText input = new EditText(this);
        input.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        input.setHint(hint);
        input.setText(Integer.toString(initialValue));
        input.setSelectAllOnFocus(true);

        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(dp(24), dp(8), dp(24), 0);
        container.addView(input, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(title)
                .setView(container)
                .setPositiveButton(text(R.string.gboard_patches_dialog_save), null)
                .setNegativeButton(
                        text(R.string.gboard_patches_dialog_cancel),
                        null)
                .create();
        dialog.setOnShowListener(ignored -> {
            tintDialogButtons(dialog);
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
                int value = parsePositiveInteger(input.getText().toString());
                if (value <= 0) {
                    input.setError(text(R.string.gboard_patches_dialog_error_positive));
                    return;
                }
                try {
                    consumer.accept(value);
                    dialog.dismiss();
                    renderCurrentScreenSafely();
                } catch (IllegalArgumentException exception) {
                    input.setError(exception.getMessage());
                } catch (Throwable throwable) {
                    Log.w(TAG, "Failed to persist positive integer setting", throwable);
                    input.setError(text(R.string.gboard_patches_dialog_error_save_failed));
                }
            });
        });
        dialog.setOnDismissListener(ignored -> onManagedDialogDismissed());
        try {
            dialog.show();
            onManagedDialogShown();
            input.requestFocus();
            input.setSelection(input.getText().length());
        } catch (Throwable throwable) {
            Log.w(TAG, "Failed to show positive integer dialog", throwable);
        }
    }

    @Override
    public void showTextInputDialog(String title, String hint, String initialValue,
            GboardPatchesSettingsContract.TextValueConsumer consumer) {
        EditText input = new EditText(this);
        input.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        input.setHint(hint);
        input.setText(initialValue == null ? "" : initialValue);
        input.setSelectAllOnFocus(true);

        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(dp(24), dp(8), dp(24), 0);
        container.addView(input, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(title)
                .setView(container)
                .setPositiveButton(text(R.string.gboard_patches_dialog_save), null)
                .setNegativeButton(
                        text(R.string.gboard_patches_dialog_cancel),
                        null)
                .create();
        dialog.setOnShowListener(ignored -> {
            tintDialogButtons(dialog);
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
                try {
                    consumer.accept(input.getText() == null ? "" : input.getText().toString());
                    dialog.dismiss();
                    renderCurrentScreenSafely();
                } catch (IllegalArgumentException exception) {
                    input.setError(exception.getMessage());
                } catch (Throwable throwable) {
                    Log.w(TAG, "Failed to persist text setting", throwable);
                    input.setError(text(R.string.gboard_patches_dialog_error_save_failed));
                }
            });
        });
        dialog.setOnDismissListener(ignored -> onManagedDialogDismissed());
        try {
            dialog.show();
            onManagedDialogShown();
            input.requestFocus();
            input.setSelection(input.getText().length());
        } catch (Throwable throwable) {
            Log.w(TAG, "Failed to show text input dialog", throwable);
        }
    }

    @Override
    public void showPreviewDialog(GboardPatchesSettingsContract.PreviewSpec previewSpec) {
        ScrollView scrollView = new ScrollView(this);
        scrollView.setFillViewport(true);

        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(dp(24), dp(8), dp(24), 0);
        container.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        String message = previewSpec.getMessage();
        if (message != null && !message.isEmpty()) {
            TextView messageView = new TextView(this);
            messageView.setText(message);
            messageView.setTextColor(palette.textSecondary);
            messageView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
            messageView.setLineSpacing(0f, 1.1f);
            messageView.setGravity(Gravity.START);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR1) {
                messageView.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
            }
            container.addView(messageView);
        }

        List<GboardPatchesSettingsContract.PreviewMedia> previewMedia =
                previewSpec.getMediaItems();
        List<VideoView> previewVideoViews = new ArrayList<VideoView>();
        boolean sideBySide = previewSpec.getLayout()
                == GboardPatchesSettingsContract.PreviewLayout.SIDE_BY_SIDE;
        if (!sideBySide || previewMedia.size() <= 1) {
            boolean firstImage = true;
            for (GboardPatchesSettingsContract.PreviewMedia previewItem : previewMedia) {
                View imageCard = buildPreviewMediaCard(
                        previewSpec.getTitle(),
                        previewItem,
                        false,
                        previewVideoViews);
                LinearLayout.LayoutParams imageCardParams = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
                imageCardParams.topMargin = firstImage ? dp(16) : dp(12);
                imageCard.setLayoutParams(imageCardParams);
                container.addView(imageCard);
                firstImage = false;
            }
        } else {
            for (int index = 0; index < previewMedia.size(); index += 2) {
                LinearLayout previewRow = new LinearLayout(this);
                previewRow.setOrientation(LinearLayout.HORIZONTAL);
                previewRow.setBaselineAligned(false);
                LinearLayout.LayoutParams previewRowParams = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
                previewRowParams.topMargin = index == 0 ? dp(16) : dp(12);
                previewRow.setLayoutParams(previewRowParams);

                View leftCard = buildPreviewMediaCard(
                        previewSpec.getTitle(),
                        previewMedia.get(index),
                        true,
                        previewVideoViews);
                LinearLayout.LayoutParams leftParams = new LinearLayout.LayoutParams(
                        0,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        1f);
                leftParams.rightMargin = dp(6);
                previewRow.addView(leftCard, leftParams);

                if (index + 1 < previewMedia.size()) {
                    View rightCard = buildPreviewMediaCard(
                            previewSpec.getTitle(),
                            previewMedia.get(index + 1),
                            true,
                            previewVideoViews);
                    LinearLayout.LayoutParams rightParams = new LinearLayout.LayoutParams(
                            0,
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            1f);
                    rightParams.leftMargin = dp(6);
                    previewRow.addView(rightCard, rightParams);
                } else {
                    View spacer = new View(this);
                    previewRow.addView(spacer, new LinearLayout.LayoutParams(
                            0,
                            0,
                            1f));
                }

                container.addView(previewRow);
            }
        }
        scrollView.addView(container);

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(previewSpec.getTitle())
                .setView(scrollView)
                .setPositiveButton(text(R.string.gboard_patches_dialog_close), null)
                .create();
        dialog.setOnDismissListener(ignored -> {
            for (VideoView previewVideoView : previewVideoViews) {
                try {
                    previewVideoView.stopPlayback();
                } catch (Throwable throwable) {
                    Log.w(TAG, "Failed to stop preview video playback", throwable);
                }
            }
            onManagedDialogDismissed();
        });
        try {
            dialog.show();
            onManagedDialogShown();
            tintDialogButtons(dialog);
        } catch (Throwable throwable) {
            Log.w(TAG, "Failed to show preview dialog", throwable);
        }
    }

    @Override
    public void showManagedDialog(GboardPatchesSettingsContract.ManagedDialogAction action) {
        if (action == null) {
            return;
        }
        if (Looper.myLooper() != Looper.getMainLooper()) {
            runOnUiThread(() -> showManagedDialog(action));
            return;
        }
        Throwable throwable = GboardManagedDialogRunner.run(
                action,
                this::onManagedDialogShown,
                this::onManagedDialogDismissed);
        if (throwable != null) {
            Log.w(TAG, "Failed to show managed settings dialog", throwable);
        }
    }

    @Override
    @SuppressWarnings("deprecation")
    public void createTextDocument(String fileName, String mimeType, String text,
            Runnable completionAction) {
        pendingTextDocumentWrite = new PendingTextDocumentWrite(
                text != null ? text : "",
                completionAction);
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        intent.setType(normalizeMimeType(mimeType));
        if (fileName != null && !fileName.trim().isEmpty()) {
            intent.putExtra(Intent.EXTRA_TITLE, fileName.trim());
        }
        try {
            startActivityForResult(intent, REQUEST_CREATE_TEXT_DOCUMENT);
        } catch (ActivityNotFoundException ignored) {
            pendingTextDocumentWrite = null;
            Toast.makeText(this, DOCUMENT_PICKER_FAILED, Toast.LENGTH_SHORT).show();
        } catch (Throwable throwable) {
            pendingTextDocumentWrite = null;
            Log.w(TAG, "Failed to launch document create picker", throwable);
            Toast.makeText(this, DOCUMENT_PICKER_FAILED, Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    @SuppressWarnings("deprecation")
    public void openTextDocument(String[] mimeTypes,
            GboardPatchesSettingsContract.StringValueConsumer valueConsumer) {
        if (valueConsumer == null) {
            return;
        }
        pendingTextDocumentReader = valueConsumer;
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, false);
        String[] normalizedMimeTypes = normalizeMimeTypes(mimeTypes);
        intent.setType(normalizedMimeTypes.length == 1
                ? normalizedMimeTypes[0]
                : "*/*");
        if (normalizedMimeTypes.length > 1) {
            intent.putExtra(Intent.EXTRA_MIME_TYPES, normalizedMimeTypes);
        }
        try {
            startActivityForResult(intent, REQUEST_OPEN_TEXT_DOCUMENT);
        } catch (ActivityNotFoundException ignored) {
            pendingTextDocumentReader = null;
            Toast.makeText(this, DOCUMENT_PICKER_FAILED, Toast.LENGTH_SHORT).show();
        } catch (Throwable throwable) {
            pendingTextDocumentReader = null;
            Log.w(TAG, "Failed to launch document open picker", throwable);
            Toast.makeText(this, DOCUMENT_PICKER_FAILED, Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    @SuppressWarnings("deprecation")
    public void createBinaryDocument(String fileName, String mimeType, byte[] data,
            Runnable completionAction) {
        pendingBinaryDocumentWrite = new PendingBinaryDocumentWrite(
                data == null ? new byte[0] : data.clone(), completionAction);
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
                .setType(normalizeMimeType(mimeType));
        if (fileName != null && !fileName.isBlank()) {
            intent.putExtra(Intent.EXTRA_TITLE, fileName.trim());
        }
        try {
            startActivityForResult(intent, REQUEST_CREATE_BINARY_DOCUMENT);
        } catch (Throwable throwable) {
            pendingBinaryDocumentWrite = null;
            Log.w(TAG, "Failed to launch binary document create picker", throwable);
            Toast.makeText(this, DOCUMENT_PICKER_FAILED, Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    @SuppressWarnings("deprecation")
    public void openBinaryDocument(String[] mimeTypes,
            GboardPatchesSettingsContract.BinaryDocumentConsumer documentConsumer) {
        if (documentConsumer == null) {
            return;
        }
        pendingBinaryDocumentReader = documentConsumer;
        String[] normalizedMimeTypes = normalizeMimeTypes(mimeTypes);
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                .putExtra(Intent.EXTRA_ALLOW_MULTIPLE, false)
                .setType(normalizedMimeTypes.length == 1 ? normalizedMimeTypes[0] : "*/*");
        if (normalizedMimeTypes.length > 1) {
            intent.putExtra(Intent.EXTRA_MIME_TYPES, normalizedMimeTypes);
        }
        try {
            startActivityForResult(intent, REQUEST_OPEN_BINARY_DOCUMENT);
        } catch (Throwable throwable) {
            pendingBinaryDocumentReader = null;
            Log.w(TAG, "Failed to launch binary document open picker", throwable);
            Toast.makeText(this, DOCUMENT_PICKER_FAILED, Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    public void requestTargetRestart() {
        requestGboardRestart();
    }

    @Override
    @SuppressWarnings("deprecation")
    public void openDocumentTree(String initialTreeUri,
            GboardPatchesSettingsContract.StringValueConsumer valueConsumer) {
        if (valueConsumer == null) {
            return;
        }
        pendingDocumentTreeConsumer = valueConsumer;
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                | Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
                | Intent.FLAG_GRANT_PREFIX_URI_PERMISSION);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                && initialTreeUri != null && initialTreeUri.startsWith("content://")) {
            try {
                intent.putExtra("android.provider.extra.INITIAL_URI", Uri.parse(initialTreeUri));
            } catch (Throwable ignored) {
                // The picker can still open without an initial location.
            }
        }
        try {
            startActivityForResult(intent, REQUEST_OPEN_DOCUMENT_TREE);
        } catch (ActivityNotFoundException ignored) {
            pendingDocumentTreeConsumer = null;
            Toast.makeText(this, DOCUMENT_PICKER_FAILED, Toast.LENGTH_SHORT).show();
        } catch (Throwable throwable) {
            pendingDocumentTreeConsumer = null;
            Log.w(TAG, "Failed to launch document tree picker", throwable);
            Toast.makeText(this, DOCUMENT_PICKER_FAILED, Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    public void requestRuntimePermission(String permission,
            GboardPatchesSettingsContract.BooleanValueConsumer resultConsumer) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            runOnUiThread(() -> requestRuntimePermission(permission, resultConsumer));
            return;
        }
        if (permission == null || permission.isBlank() || resultConsumer == null) {
            return;
        }
        if (checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED) {
            resultConsumer.accept(true);
            return;
        }
        if (pendingPermissionConsumer != null) {
            resultConsumer.accept(false);
            return;
        }
        pendingPermissionConsumer = resultConsumer;
        try {
            requestPermissions(new String[]{permission}, REQUEST_RUNTIME_PERMISSION);
        } catch (Throwable throwable) {
            pendingPermissionConsumer = null;
            Log.w(TAG, "Failed to request runtime permission " + permission, throwable);
            resultConsumer.accept(false);
        }
    }

    @Override
    public void openAllFilesAccessSettings(String unavailableMessage) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            runOnUiThread(() -> openAllFilesAccessSettings(unavailableMessage));
            return;
        }
        Intent appIntent = new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION)
                .setData(Uri.parse("package:" + getPackageName()));
        try {
            startActivity(appIntent);
        } catch (ActivityNotFoundException ignored) {
            try {
                startActivity(new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION));
            } catch (Throwable throwable) {
                Log.w(TAG, "Failed to launch all files access settings", throwable);
                Toast.makeText(this, unavailableMessage == null ? "" : unavailableMessage,
                        Toast.LENGTH_LONG).show();
            }
        } catch (Throwable throwable) {
            Log.w(TAG, "Failed to launch app all files access settings", throwable);
            Toast.makeText(this, unavailableMessage == null ? "" : unavailableMessage,
                    Toast.LENGTH_LONG).show();
        }
    }

    @Override
    public void openBatteryOptimizationSettings(String unavailableMessage) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            runOnUiThread(() -> openBatteryOptimizationSettings(unavailableMessage));
            return;
        }
        Intent appIntent = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)
                .setData(Uri.parse("package:" + getPackageName()));
        try {
            startActivity(appIntent);
        } catch (ActivityNotFoundException ignored) {
            openBatteryOptimizationSettingsFallback(unavailableMessage);
        } catch (Throwable throwable) {
            Log.w(TAG, "Failed to launch app battery optimization settings", throwable);
            openBatteryOptimizationSettingsFallback(unavailableMessage);
        }
    }

    private void openBatteryOptimizationSettingsFallback(String unavailableMessage) {
        try {
            startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
        } catch (Throwable throwable) {
            Log.w(TAG, "Failed to launch battery optimization settings", throwable);
            Toast.makeText(this, unavailableMessage == null ? "" : unavailableMessage,
                    Toast.LENGTH_LONG).show();
        }
    }

    @Override
    public void showMessage(String message) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            runOnUiThread(() -> showMessage(message));
            return;
        }
        Toast.makeText(this, message == null ? "" : message, Toast.LENGTH_LONG).show();
    }

    @Override
    @SuppressWarnings("deprecation")
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_CREATE_TEXT_DOCUMENT) {
            handleCreateTextDocumentResult(resultCode, data);
            return;
        }
        if (requestCode == REQUEST_OPEN_TEXT_DOCUMENT) {
            handleOpenTextDocumentResult(resultCode, data);
            return;
        }
        if (requestCode == REQUEST_OPEN_DOCUMENT_TREE) {
            handleOpenDocumentTreeResult(resultCode, data);
            return;
        }
        if (requestCode == REQUEST_CREATE_BINARY_DOCUMENT) {
            handleCreateBinaryDocumentResult(resultCode, data);
            return;
        }
        if (requestCode == REQUEST_OPEN_BINARY_DOCUMENT) {
            handleOpenBinaryDocumentResult(resultCode, data);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions,
            int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode != REQUEST_RUNTIME_PERMISSION) {
            return;
        }
        GboardPatchesSettingsContract.BooleanValueConsumer consumer = pendingPermissionConsumer;
        pendingPermissionConsumer = null;
        if (consumer != null) {
            consumer.accept(grantResults != null
                    && grantResults.length > 0
                    && grantResults[0] == PackageManager.PERMISSION_GRANTED);
        }
    }

    private View buildPreviewMediaCard(String dialogTitle,
            GboardPatchesSettingsContract.PreviewMedia previewMedia, boolean compact,
            List<VideoView> previewVideoViews) {
        LinearLayout imageCard = new LinearLayout(this);
        imageCard.setOrientation(LinearLayout.VERTICAL);
        imageCard.setGravity(Gravity.CENTER_HORIZONTAL);
        imageCard.setBackground(buildCardDrawable(
                palette.surfaceAlt,
                palette.surfaceStroke,
                dp(24)));
        imageCard.setPadding(
                compact ? dp(10) : dp(16),
                compact ? dp(12) : dp(16),
                compact ? dp(10) : dp(16),
                compact ? dp(12) : dp(16));

        View previewContent = null;
        if (previewMedia instanceof GboardPatchesSettingsContract.PreviewImage previewImage) {
            previewContent = buildPreviewImageView(dialogTitle, previewImage, compact);
        } else if (previewMedia instanceof GboardPatchesSettingsContract.PreviewVideo previewVideo) {
            previewContent = buildPreviewVideoView(
                    dialogTitle,
                    previewVideo,
                    compact,
                    previewVideoViews);
        }

        if (previewContent != null) {
            ViewGroup.LayoutParams previewLayoutParams = previewContent.getLayoutParams();
            if (previewLayoutParams != null) {
                imageCard.addView(previewContent, previewLayoutParams);
            } else {
                imageCard.addView(previewContent, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT));
            }
        } else {
            TextView errorView = new TextView(this);
            errorView.setText(text(R.string.gboard_patches_preview_load_failed));
            errorView.setTextColor(palette.textSecondary);
            errorView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
            imageCard.addView(errorView);
        }

        String caption = previewMedia.getCaption();
        if (caption != null && !caption.isEmpty()) {
            TextView captionView = new TextView(this);
            captionView.setText(caption);
            captionView.setTextColor(palette.textPrimary);
            captionView.setTextSize(TypedValue.COMPLEX_UNIT_SP, compact ? 12f : 13f);
            captionView.setTypeface(Typeface.DEFAULT_BOLD);
            LinearLayout.LayoutParams captionParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            captionParams.topMargin = compact ? dp(8) : dp(12);
            captionView.setLayoutParams(captionParams);
            captionView.setGravity(Gravity.CENTER_HORIZONTAL);
            imageCard.addView(captionView);
        }

        return imageCard;
    }

    private View buildPreviewImageView(String dialogTitle,
            GboardPatchesSettingsContract.PreviewImage previewImage, boolean compact) {
        Bitmap bitmap = decodePreviewBitmap(previewImage.getAssetPath());
        if (bitmap == null) {
            return null;
        }
        ImageView imageView = new ImageView(this);
        imageView.setAdjustViewBounds(true);
        imageView.setScaleType(ImageView.ScaleType.FIT_CENTER);
        imageView.setMaxHeight(compact ? dp(220) : dp(420));
        imageView.setImageBitmap(bitmap);
        imageView.setContentDescription(dialogTitle);
        return imageView;
    }

    private View buildPreviewVideoView(String dialogTitle,
            GboardPatchesSettingsContract.PreviewVideo previewVideo, boolean compact,
            List<VideoView> previewVideoViews) {
        Uri videoUri = resolvePreviewVideoUri(previewVideo);
        if (videoUri == null) {
            return null;
        }
        FrameLayout videoContainer = new FrameLayout(this);
        videoContainer.setForegroundGravity(Gravity.CENTER);
        videoContainer.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                compact ? dp(220) : dp(420)));

        VideoView videoView = new VideoView(this);
        videoView.setVideoURI(videoUri);
        videoView.setContentDescription(dialogTitle);
        videoView.setOnPreparedListener(mediaPlayer ->
                preparePreviewVideo(mediaPlayer, videoView, videoContainer, compact));
        videoView.setOnErrorListener((mediaPlayer, what, extra) -> {
            Log.w(TAG, "Failed to prepare preview video asset: " + previewVideo.getAssetPath()
                    + ", what=" + what + ", extra=" + extra);
            videoContainer.post(() -> showPreviewVideoLoadError(videoContainer));
            return true;
        });
        videoContainer.addView(videoView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        previewVideoViews.add(videoView);
        return videoContainer;
    }

    private void preparePreviewVideo(MediaPlayer mediaPlayer, VideoView videoView,
            FrameLayout videoContainer, boolean compact) {
        try {
            mediaPlayer.setVolume(0f, 0f);
            mediaPlayer.setLooping(true);
            updatePreviewVideoContainerHeight(
                    videoContainer,
                    mediaPlayer.getVideoWidth(),
                    mediaPlayer.getVideoHeight(),
                    compact);
        } catch (Throwable throwable) {
            Log.w(TAG, "Failed to configure preview video playback", throwable);
        }
        try {
            videoView.start();
        } catch (Throwable throwable) {
            Log.w(TAG, "Failed to start preview video playback", throwable);
        }
    }

    private void updatePreviewVideoContainerHeight(FrameLayout videoContainer, int videoWidth,
            int videoHeight, boolean compact) {
        if (videoContainer == null || videoWidth <= 0 || videoHeight <= 0) {
            return;
        }
        int maxHeight = compact ? dp(220) : dp(420);
        int minHeight = compact ? dp(96) : dp(140);
        videoContainer.post(() -> {
            int containerWidth = videoContainer.getWidth();
            if (containerWidth <= 0) {
                return;
            }
            int targetHeight = Math.round(
                    (float) containerWidth * ((float) videoHeight / (float) videoWidth));
            targetHeight = Math.max(minHeight, Math.min(maxHeight, targetHeight));
            ViewGroup.LayoutParams layoutParams = videoContainer.getLayoutParams();
            if (layoutParams == null || layoutParams.height == targetHeight) {
                return;
            }
            layoutParams.height = targetHeight;
            videoContainer.setLayoutParams(layoutParams);
        });
    }

    private Bitmap decodePreviewBitmap(String assetPath) {
        try (InputStream inputStream = getAssets().open(assetPath)) {
            return BitmapFactory.decodeStream(inputStream);
        } catch (Throwable throwable) {
            Log.w(TAG, "Failed to load preview asset: " + assetPath, throwable);
            return null;
        }
    }

    private Uri resolvePreviewVideoUri(GboardPatchesSettingsContract.PreviewVideo previewVideo) {
        if (previewVideo == null) {
            return null;
        }
        return resolvePreviewVideoAssetUri(previewVideo.getAssetPath());
    }

    private Uri resolvePreviewVideoAssetUri(String assetPath) {
        if (assetPath == null || assetPath.isEmpty()) {
            return null;
        }
        File cacheFile = materializePreviewVideoAsset(assetPath);
        if (cacheFile == null) {
            return null;
        }
        return Uri.fromFile(cacheFile);
    }

    private File materializePreviewVideoAsset(String assetPath) {
        try (InputStream inputStream = getAssets().open(assetPath)) {
            File cacheDirectory = new File(getCacheDir(), "preview-videos");
            if (!cacheDirectory.exists() && !cacheDirectory.mkdirs()) {
                Log.w(TAG, "Failed to create preview video cache directory: "
                        + cacheDirectory.getAbsolutePath());
                return null;
            }
            File outputFile = new File(cacheDirectory, sanitizePreviewAssetFileName(assetPath));
            try (FileOutputStream outputStream = new FileOutputStream(outputFile, false)) {
                byte[] buffer = new byte[8192];
                while (true) {
                    int read = inputStream.read(buffer);
                    if (read < 0) {
                        break;
                    }
                    outputStream.write(buffer, 0, read);
                }
                outputStream.flush();
            }
            return outputFile;
        } catch (Throwable throwable) {
            Log.w(TAG, "Failed to materialize preview video asset: " + assetPath, throwable);
            return null;
        }
    }

    private static String sanitizePreviewAssetFileName(String assetPath) {
        String normalized = assetPath.replace('\\', '/');
        int lastSlash = normalized.lastIndexOf('/');
        String fileName = lastSlash >= 0 ? normalized.substring(lastSlash + 1) : normalized;
        if (fileName.isEmpty()) {
            return "preview-video.mp4";
        }
        return fileName;
    }

    private void showPreviewVideoLoadError(FrameLayout videoContainer) {
        if (videoContainer == null) {
            return;
        }
        videoContainer.removeAllViews();

        TextView errorView = new TextView(this);
        errorView.setText(text(R.string.gboard_patches_preview_load_failed));
        errorView.setTextColor(palette.textSecondary);
        errorView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        errorView.setGravity(Gravity.CENTER);

        videoContainer.addView(errorView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER));
    }

    private void handleCreateTextDocumentResult(int resultCode, Intent data) {
        PendingTextDocumentWrite pendingWrite = pendingTextDocumentWrite;
        pendingTextDocumentWrite = null;
        if (resultCode != RESULT_OK || data == null || data.getData() == null
                || pendingWrite == null) {
            return;
        }
        try {
            writeTextDocument(data.getData(), pendingWrite.text);
            if (pendingWrite.completionAction != null) {
                pendingWrite.completionAction.run();
            }
        } catch (Throwable throwable) {
            Log.w(TAG, "Failed to write selected document", throwable);
            Toast.makeText(this, DOCUMENT_WRITE_FAILED, Toast.LENGTH_SHORT).show();
        }
    }

    private void handleOpenTextDocumentResult(int resultCode, Intent data) {
        GboardPatchesSettingsContract.StringValueConsumer reader = pendingTextDocumentReader;
        pendingTextDocumentReader = null;
        Uri uri = selectedDocumentUri(data);
        if (resultCode != RESULT_OK || uri == null || reader == null) {
            return;
        }
        try {
            reader.accept(readTextDocument(uri));
        } catch (Throwable throwable) {
            Log.w(TAG, "Failed to read selected document", throwable);
            Toast.makeText(this, DOCUMENT_READ_FAILED, Toast.LENGTH_SHORT).show();
        }
    }

    private void handleCreateBinaryDocumentResult(int resultCode, Intent data) {
        PendingBinaryDocumentWrite pendingWrite = pendingBinaryDocumentWrite;
        pendingBinaryDocumentWrite = null;
        if (resultCode != RESULT_OK || data == null || data.getData() == null
                || pendingWrite == null) {
            return;
        }
        try (OutputStream output = getContentResolver().openOutputStream(data.getData(), "wt")) {
            if (output == null) {
                throw new java.io.IOException("Content resolver returned null output stream");
            }
            output.write(pendingWrite.data);
            output.flush();
            if (pendingWrite.completionAction != null) {
                pendingWrite.completionAction.run();
            }
        } catch (Throwable throwable) {
            Log.w(TAG, "Failed to write selected binary document", throwable);
            Toast.makeText(this, DOCUMENT_WRITE_FAILED, Toast.LENGTH_SHORT).show();
        }
    }

    private void handleOpenBinaryDocumentResult(int resultCode, Intent data) {
        GboardPatchesSettingsContract.BinaryDocumentConsumer reader =
                pendingBinaryDocumentReader;
        pendingBinaryDocumentReader = null;
        Uri uri = selectedDocumentUri(data);
        if (resultCode != RESULT_OK || uri == null || reader == null) {
            return;
        }
        try {
            reader.accept(new GboardPatchesSettingsContract.BinaryDocument(
                    queryDisplayName(uri), getContentResolver().getType(uri),
                    readBinaryDocument(uri)));
        } catch (Throwable throwable) {
            Log.w(TAG, "Failed to read selected binary document", throwable);
            Toast.makeText(this, DOCUMENT_READ_FAILED, Toast.LENGTH_SHORT).show();
        }
    }

    private static Uri selectedDocumentUri(Intent data) {
        if (data == null) {
            return null;
        }
        Uri direct = data.getData();
        if (direct != null) {
            return direct;
        }
        ClipData clipData = data.getClipData();
        if (clipData == null || clipData.getItemCount() == 0) {
            return null;
        }
        ClipData.Item first = clipData.getItemAt(0);
        return first == null ? null : first.getUri();
    }

    private String queryDisplayName(Uri uri) {
        try (Cursor cursor = getContentResolver().query(uri,
                new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                int index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (index >= 0) {
                    return cursor.getString(index);
                }
            }
        } catch (Throwable ignored) {
            // Fall back to the URI path below.
        }
        return uri.getLastPathSegment();
    }

    private byte[] readBinaryDocument(Uri uri) throws java.io.IOException {
        try (InputStream input = getContentResolver().openInputStream(uri)) {
            if (input == null) {
                throw new java.io.IOException("Content resolver returned null input stream");
            }
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int read;
            while ((read = input.read(buffer)) != -1) {
                output.write(buffer, 0, read);
            }
            return output.toByteArray();
        }
    }

    private void handleOpenDocumentTreeResult(int resultCode, Intent data) {
        GboardPatchesSettingsContract.StringValueConsumer consumer = pendingDocumentTreeConsumer;
        pendingDocumentTreeConsumer = null;
        if (resultCode != RESULT_OK || data == null || data.getData() == null
                || consumer == null) {
            return;
        }
        Uri treeUri = data.getData();
        int grantFlags = data.getFlags()
                & (Intent.FLAG_GRANT_READ_URI_PERMISSION
                | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        if ((grantFlags & Intent.FLAG_GRANT_READ_URI_PERMISSION) == 0) {
            return;
        }
        try {
            getContentResolver().takePersistableUriPermission(treeUri, grantFlags);
            consumer.accept(treeUri.toString());
        } catch (Throwable throwable) {
            Log.w(TAG, "Failed to persist selected document tree", throwable);
            Toast.makeText(this, DOCUMENT_PICKER_FAILED, Toast.LENGTH_SHORT).show();
        }
    }

    private void writeTextDocument(Uri uri, String text) throws java.io.IOException {
        try (OutputStream outputStream = getContentResolver().openOutputStream(uri, "wt")) {
            if (outputStream == null) {
                throw new java.io.IOException("Content resolver returned null output stream.");
            }
            outputStream.write((text != null ? text : "").getBytes(StandardCharsets.UTF_8));
            outputStream.flush();
        }
    }

    private String readTextDocument(Uri uri) throws java.io.IOException {
        try (InputStream inputStream = getContentResolver().openInputStream(uri)) {
            if (inputStream == null) {
                throw new java.io.IOException("Content resolver returned null input stream.");
            }
            ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            int read;
            while ((read = inputStream.read(buffer)) >= 0) {
                outputStream.write(buffer, 0, read);
            }
            return outputStream.toString(StandardCharsets.UTF_8.name());
        }
    }

    private static String normalizeMimeType(String mimeType) {
        return mimeType != null && !mimeType.trim().isEmpty()
                ? mimeType.trim()
                : DOCUMENT_TYPE_FALLBACK;
    }

    private static String[] normalizeMimeTypes(String[] mimeTypes) {
        if (mimeTypes == null || mimeTypes.length == 0) {
            return new String[] { DOCUMENT_TYPE_FALLBACK };
        }
        List<String> normalized = new ArrayList<String>();
        for (String mimeType : mimeTypes) {
            if (mimeType != null && !mimeType.trim().isEmpty()) {
                normalized.add(mimeType.trim());
            }
        }
        if (normalized.isEmpty()) {
            normalized.add(DOCUMENT_TYPE_FALLBACK);
        }
        return normalized.toArray(new String[0]);
    }

    private void configureWindow() {
        if (getActionBar() != null) {
            getActionBar().hide();
        }
        Window window = getWindow();
        window.setBackgroundDrawable(new ColorDrawable(palette.windowBackground));
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.setDecorFitsSystemWindows(false);
            WindowInsetsController controller = window.getInsetsController();
            if (controller != null) {
                boolean nightMode = (getResources().getConfiguration().uiMode
                        & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
                controller.setSystemBarsAppearance(
                        nightMode ? 0 : WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS,
                        WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS);
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            window.setStatusBarColor(palette.windowBackground);
            window.setNavigationBarColor(palette.windowBackground);
        }
    }

    private int resolveActivityTheme(boolean useLegacyThemeResources) {
        if (useLegacyThemeResources) {
            try {
                int expressiveTheme = getResources().getIdentifier(
                        Build.VERSION.SDK_INT >= 36 ? "style_0x7f150337" : "style_0x7f150336",
                        "style", getPackageName());
                if (expressiveTheme == 0) {
                    expressiveTheme = getResources().getIdentifier("style_0x7f150336", "style", getPackageName());
                }
                if (expressiveTheme == 0) {
                    expressiveTheme = getResources().getIdentifier("style_0x7f150337", "style", getPackageName());
                }
                if (expressiveTheme != 0) {
                    return expressiveTheme;
                }
            } catch (Throwable ignored) {
            }
        }
        try {
            ActivityInfo info = getPackageManager().getActivityInfo(
                    new ComponentName(this, "com.google.android.apps.inputmethod.latin.preference.SettingsActivity"),
                    0);
            if (info.theme != 0) {
                return info.theme;
            }
        } catch (Throwable ignored) {
        }
        try {
            ActivityInfo myInfo = getPackageManager().getActivityInfo(getComponentName(), 0);
            if (myInfo.theme != 0) {
                return myInfo.theme;
            }
        } catch (Throwable ignored) {
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            return android.R.style.Theme_DeviceDefault_DayNight;
        }
        boolean nightMode = (getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        return nightMode
                ? android.R.style.Theme_DeviceDefault_NoActionBar
                : android.R.style.Theme_DeviceDefault_Light_NoActionBar;
    }

    private View buildContentView() {
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(palette.windowBackground);
        root.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout shell = new LinearLayout(this);
        shell.setOrientation(LinearLayout.VERTICAL);
        shell.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        root.addView(shell);

        shell.addView(buildToolbar());

        contentScrollView = new ScrollView(this);
        contentScrollView.setClipToPadding(false);
        contentScrollView.setFillViewport(true);
        contentScrollView.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);
        contentScrollView.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f));

        contentColumn = new LinearLayout(this);
        contentColumn.setOrientation(LinearLayout.VERTICAL);
        contentColumn.setGravity(Gravity.START);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR1) {
            contentColumn.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        }
        contentColumn.setPadding(0, 0, 0, dp(16));
        contentColumn.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        contentColumn.addView(buildHeaderCard());
        contentColumn.addView(buildPanelCard());

        contentScrollView.addView(contentColumn);
        shell.addView(contentScrollView);

        screenActionContainer = new LinearLayout(this);
        screenActionContainer.setOrientation(LinearLayout.VERTICAL);
        screenActionContainer.setPadding(dp(16), dp(8), dp(16), dp(16));
        screenActionContainer.setVisibility(View.GONE);
        shell.addView(screenActionContainer, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        footerVersionView = new TextView(this);
        footerVersionView.setText("PixelBoard " + resolvePatchVersion());
        footerVersionView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        footerVersionView.setTextColor(palette.textSecondary);
        footerVersionView.setGravity(Gravity.CENTER);
        footerVersionView.setPadding(0, dp(12), 0, dp(24));
        shell.addView(footerVersionView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        keyboardPreviewController = new GboardKeyboardPreviewController(
                this,
                this::targetSettingsPackages,
                this::onManagedDialogShown,
                this::onManagedDialogDismissed,
                palette.accent,
                palette.windowBackground);
        keyboardPreviewController.attachTo(root);
        return root;
    }

    private String resolvePatchVersion() {
        try {
            if (BuildConfig.PATCH_VERSION != null && !BuildConfig.PATCH_VERSION.trim().isEmpty()) {
                return BuildConfig.PATCH_VERSION.trim();
            }
        } catch (Throwable ignored) {
        }
        try {
            PackageInfo packageInfo = getPackageManager().getPackageInfo(getPackageName(), 0);
            if (packageInfo != null && packageInfo.versionName != null) {
                return packageInfo.versionName;
            }
        } catch (Throwable ignored) {
        }
        return "1.3.4";
    }

    private View buildToolbar() {
        toolbarView = new FrameLayout(this);
        toolbarView.setBackgroundColor(palette.windowBackground);
        toolbarView.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(TOOLBAR_HEIGHT_DP)));

        View backButton = buildBackButton();
        FrameLayout.LayoutParams backParams = new FrameLayout.LayoutParams(
                dp(48),
                dp(48),
                Gravity.START | Gravity.CENTER_VERTICAL);
        backParams.leftMargin = dp(4);
        backParams.setMarginStart(dp(4));

        toolbarTitleView = new TextView(this);
        toolbarTitleView.setTextColor(palette.textPrimary);
        toolbarTitleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f);
        toolbarTitleView.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        toolbarTitleView.setSingleLine(true);
        toolbarTitleView.setEllipsize(TextUtils.TruncateAt.END);
        toolbarTitleView.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR1) {
            toolbarTitleView.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            toolbarTitleView.setAccessibilityHeading(true);
        }
        FrameLayout.LayoutParams titleParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.START | Gravity.CENTER_VERTICAL);
        titleParams.leftMargin = dp(56);
        titleParams.rightMargin = dp(56);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR1) {
            titleParams.setMarginStart(dp(56));
            titleParams.setMarginEnd(dp(56));
        }
        toolbarTitleView.setLayoutParams(titleParams);

        View restart = buildRestartButton();
        FrameLayout.LayoutParams restartParams = new FrameLayout.LayoutParams(
                dp(48),
                dp(48),
                Gravity.END | Gravity.CENTER_VERTICAL);
        restartParams.rightMargin = dp(4);
        restartParams.setMarginEnd(dp(4));

        toolbarView.addView(toolbarTitleView);
        toolbarView.addView(backButton, backParams);
        toolbarView.addView(restart, restartParams);
        return toolbarView;
    }

    private View buildRestartButton() {
        String restartLabel = text(R.string.gboard_patches_restart_action);
        restartButton = new View(this) {
            private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final Path path = new Path();

            {
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeCap(Paint.Cap.ROUND);
                paint.setStrokeJoin(Paint.Join.ROUND);
                paint.setStrokeWidth(getResources().getDisplayMetrics().density * 1.8f);
            }

            @Override
            protected void onDraw(Canvas canvas) {
                super.onDraw(canvas);
                float density = getResources().getDisplayMetrics().density;
                float iconSize = density * 24f;
                float left = (getWidth() - iconSize) / 2f;
                float top = (getHeight() - iconSize) / 2f;
                float scale = iconSize / 24f;

                paint.setColor(palette.accent);
                path.reset();
                path.moveTo(left + (4.48f * scale), top + (14.5f * scale));
                path.cubicTo(
                        left + (5.6f * scale), top + (17.7f * scale),
                        left + (8.65f * scale), top + (20f * scale),
                        left + (12.25f * scale), top + (20f * scale));
                path.cubicTo(
                        left + (16.8f * scale), top + (20f * scale),
                        left + (20.5f * scale), top + (16.3f * scale),
                        left + (20.5f * scale), top + (11.75f * scale));
                path.cubicTo(
                        left + (20.5f * scale), top + (7.2f * scale),
                        left + (16.8f * scale), top + (3.5f * scale),
                        left + (12.25f * scale), top + (3.5f * scale));
                path.cubicTo(
                        left + (8.55f * scale), top + (3.5f * scale),
                        left + (5.55f * scale), top + (5.95f * scale),
                        left + (4.5f * scale), top + (9.5f * scale));
                canvas.drawPath(path, paint);

                path.reset();
                path.moveTo(left + (4.5f * scale), top + (4.5f * scale));
                path.lineTo(left + (4.5f * scale), top + (9.5f * scale));
                path.lineTo(left + (9.5f * scale), top + (9.5f * scale));
                canvas.drawPath(path, paint);
            }

            @Override
            public CharSequence getAccessibilityClassName() {
                return Button.class.getName();
            }
        };
        restartButton.setContentDescription(restartLabel);
        restartButton.setLayoutParams(new LinearLayout.LayoutParams(dp(48), dp(48)));
        restartButton.setBackground(buildRippleDrawable(dp(24)));
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            restartButton.setTooltipText(restartLabel);
        } else {
            restartButton.setOnLongClickListener(view -> {
                showSafeToast(R.string.gboard_patches_restart_action);
                return true;
            });
        }
        restartButton.setOnClickListener(view -> requestGboardRestart());
        return restartButton;
    }

    private void scheduleRestartCrashRecoveryGuardRestore() {
        try {
            Context applicationContext = getApplicationContext();
            Context restoreContext = applicationContext != null ? applicationContext : this;
            boolean scheduled = screenRefreshHandler.postDelayed(
                    () -> restoreRestartCrashRecoveryGuard(restoreContext),
                    RESTART_CRASH_RECOVERY_RESTORE_DELAY_MS);
            if (!scheduled) {
                Log.w(TAG, "Failed to schedule Gboard crash recovery cleanup restoration");
            }
        } catch (Throwable throwable) {
            try {
                Log.w(TAG, "Failed to defer Gboard crash recovery cleanup restoration", throwable);
            } catch (Throwable ignored) {
                // The restart guard must never escape into the host app.
            }
        }
    }

    private void restoreRestartCrashRecoveryGuard(Context context) {
        try {
            if (!GboardRestartCrashRecoveryGuard.restoreIfPending(context)) {
                Log.w(TAG, "Failed to restore Gboard crash recovery cleanup setting");
            }
        } catch (Throwable throwable) {
            try {
                Log.w(TAG, "Failed to run Gboard crash recovery cleanup restoration", throwable);
            } catch (Throwable ignored) {
                // The restart guard must never escape into the host app.
            }
        }
    }

    private void requestGboardRestart() {
        try {
            GboardPatchesSettingsOrchestrator.State<GboardPatchesSettingsContract.Feature> state =
                    settingsOrchestrator.snapshot();
            ArrayList<String> navigationPath = GboardPatchesNavigationPath.capture(
                    state.getBackStack(), state.getCurrent());

            Context applicationContext = getApplicationContext();
            Context restartContext = applicationContext != null ? applicationContext : this;
            if (!GboardRestartCrashRecoveryGuard.prepare(restartContext)) {
                handleRestartFailure("Failed to prepare safe Gboard restart", null);
                return;
            }
            setRestartButtonPending(true);
            boolean scheduled = screenRefreshHandler.postDelayed(
                    () -> coldRestartGboard(restartContext, navigationPath),
                    RESTART_DELAY_MS);
            if (!scheduled) {
                handleRestartFailure("Failed to schedule Gboard restart", null);
            }
        } catch (Throwable throwable) {
            handleRestartFailure("Failed to request Gboard restart", throwable);
        }
    }

    private void coldRestartGboard(Context context, ArrayList<String> navigationPath) {
        try {
            ComponentName patchesComponent =
                    new ComponentName(context, GboardPatchesSettingsActivity.class);
            Intent restartIntent = Intent.makeRestartActivityTask(patchesComponent);
            restartIntent.putStringArrayListExtra(EXTRA_NAVIGATION_PATH, navigationPath);
            restartIntent.setPackage(context.getPackageName());
            context.startActivity(restartIntent);
            System.exit(0);
        } catch (Throwable throwable) {
            handleRestartFailure("Failed to cold restart Gboard", throwable);
        }
    }

    private void setRestartButtonPending(boolean pending) {
        try {
            if (!pending) {
                stopRestartButtonAnimation();
            }
            if (restartButton == null) {
                return;
            }
            restartButton.setEnabled(!pending);
            restartButton.setAlpha(1f);
            String restartingLabel = pending ? text(R.string.gboard_patches_restarting) : null;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                restartButton.setStateDescription(restartingLabel);
            } else if (pending) {
                restartButton.announceForAccessibility(restartingLabel);
            }
            if (pending) {
                startRestartButtonAnimation();
            }
        } catch (Throwable throwable) {
            try {
                Log.w(TAG, "Failed to update Gboard restart action", throwable);
            } catch (Throwable ignored) {
                // A restart failure must never escape into the host app.
            }
        }
    }

    private void startRestartButtonAnimation() {
        stopRestartButtonAnimation();
        if (restartButton == null) {
            return;
        }
        restartButtonAnimator = ObjectAnimator.ofFloat(
                restartButton,
                View.ROTATION,
                0f,
                -360f);
        restartButtonAnimator.setDuration(RESTART_ICON_ROTATION_DURATION_MS);
        restartButtonAnimator.setInterpolator(new LinearInterpolator());
        restartButtonAnimator.setRepeatCount(ValueAnimator.INFINITE);
        restartButtonAnimator.start();
    }

    private void stopRestartButtonAnimation() {
        if (restartButtonAnimator != null) {
            restartButtonAnimator.cancel();
            restartButtonAnimator = null;
        }
        if (restartButton != null) {
            restartButton.setRotation(0f);
        }
    }

    private void handleRestartFailure(String message, Throwable throwable) {
        try {
            if (!GboardRestartCrashRecoveryGuard.restoreIfPending(this)) {
                Log.w(TAG, "Failed to roll back Gboard restart guard");
            }
        } catch (Throwable ignored) {
            // A restart failure must never escape into the host app.
        }
        try {
            Log.w(TAG, message, throwable);
        } catch (Throwable ignored) {
            // A restart failure must never escape into the host app.
        }
        setRestartButtonPending(false);
        try {
            showRestartFailure();
        } catch (Throwable notificationThrowable) {
            try {
                Log.w(TAG, "Failed to show Gboard restart error", notificationThrowable);
            } catch (Throwable ignored) {
                // A restart failure must never escape into the host app.
            }
        }
    }

    private void showRestartFailure() {
        Toast.makeText(
                this,
                text(R.string.gboard_patches_restart_failed),
                Toast.LENGTH_LONG)
                .show();
    }

    private View buildBackButton() {
        View backButton = new View(this) {
            private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final Path path = new Path();

            {
                bgPaint.setStyle(Paint.Style.FILL);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeCap(Paint.Cap.ROUND);
                paint.setStrokeJoin(Paint.Join.ROUND);
                paint.setStrokeWidth(getResources().getDisplayMetrics().density * 2.15f);
            }

            @Override
            protected void onDraw(Canvas canvas) {
                float density = getResources().getDisplayMetrics().density;
                float cx = getWidth() / 2f;
                float cy = getHeight() / 2f;
                float bgRadius = density * 20f;
                bgPaint.setColor(palette.backButtonBackground);
                canvas.drawCircle(cx, cy, bgRadius, bgPaint);

                super.onDraw(canvas);
                float iconSize = density * 24f;
                float left = (getWidth() - iconSize) / 2f;
                float top = (getHeight() - iconSize) / 2f;
                float scale = iconSize / 24f;

                paint.setColor(palette.textPrimary);
                path.reset();
                path.moveTo(left + (19.5f * scale), top + (12f * scale));
                path.lineTo(left + (7.8f * scale), top + (12f * scale));
                path.moveTo(left + (12.9f * scale), top + (7f * scale));
                path.lineTo(left + (7.8f * scale), top + (12f * scale));
                path.lineTo(left + (12.9f * scale), top + (17f * scale));
                boolean isRtl = Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR1
                        && getResources().getConfiguration().getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
                if (isRtl) {
                    canvas.save();
                    canvas.scale(-1f, 1f, cx, cy);
                }
                canvas.drawPath(path, paint);
                if (isRtl) {
                    canvas.restore();
                }
            }

            @Override
            public CharSequence getAccessibilityClassName() {
                return Button.class.getName();
            }
        };
        backButton.setContentDescription(text(R.string.gboard_patches_navigate_up));
        backButton.setLayoutParams(new LinearLayout.LayoutParams(dp(48), dp(48)));
        backButton.setBackground(buildRippleDrawable(dp(20)));
        backButton.setOnClickListener(view -> goBackOrFinish());
        return backButton;
    }

    private View buildHeaderCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.START);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR1) {
            card.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        }
        card.setBackground(buildCardDrawable(palette.surfaceAlt, palette.surfaceStroke, dp(24)));
        card.setPadding(dp(20), dp(20), dp(20), dp(20));
        card.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        card.setVisibility(View.GONE);

        headerBadgeView = new TextView(this);
        headerBadgeView.setAllCaps(true);
        headerBadgeView.setTextColor(palette.accent);
        headerBadgeView.setTypeface(Typeface.DEFAULT_BOLD);
        headerBadgeView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        headerBadgeView.setGravity(Gravity.START);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR1) {
            headerBadgeView.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        }

        headerTitleView = new TextView(this);
        headerTitleView.setTextColor(palette.textPrimary);
        headerTitleView.setTypeface(Typeface.DEFAULT_BOLD);
        headerTitleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f);
        headerTitleView.setGravity(Gravity.START);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR1) {
            headerTitleView.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        }
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        titleParams.topMargin = dp(8);
        headerTitleView.setLayoutParams(titleParams);

        headerSummaryView = new TextView(this);
        headerSummaryView.setTextColor(palette.textSecondary);
        headerSummaryView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        headerSummaryView.setLineSpacing(0f, 1.1f);
        headerSummaryView.setGravity(Gravity.START);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR1) {
            headerSummaryView.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        }
        LinearLayout.LayoutParams summaryParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        summaryParams.topMargin = dp(6);
        headerSummaryView.setLayoutParams(summaryParams);

        card.addView(headerBadgeView);
        card.addView(headerTitleView);
        card.addView(headerSummaryView);
        return card;
    }

    private View buildPanelCard() {
        panelContainer = new LinearLayout(this);
        panelContainer.setOrientation(LinearLayout.VERTICAL);
        panelContainer.setBackground(null);
        LinearLayout.LayoutParams panelParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        panelParams.topMargin = 0;
        panelContainer.setLayoutParams(panelParams);
        panelContainer.setPadding(0, 0, 0, 0);
        return panelContainer;
    }

    private void goBackOrFinish() {
        if (navigateBack()) {
            finish();
        }
    }

    @Override
    public void openExternalUrl(String url) {
        Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP);
        try {
            startActivity(intent);
        } catch (ActivityNotFoundException ignored) {
            // Ignore devices without a visible browser handler.
        } catch (Throwable throwable) {
            Log.w(TAG, "Failed to open external URL: " + url, throwable);
        }
    }

    @Override
    public void openSpeechRecognitionAndSynthesisStoreListing() {
        if (openGooglePlayListing(
                SPEECH_SERVICES_PACKAGE_NAME,
                SPEECH_SERVICES_PLAY_STORE_URL)) {
            return;
        }
        showSafeToast(
                R.string.gboard_patches_advanced_voice_speech_services_open_failed);
    }

    @Override
    public void openLiveTranscribeLanguageManager() {
        Intent launchIntent = null;
        try {
            launchIntent = getPackageManager().getLaunchIntentForPackage(
                    LIVE_TRANSCRIBE_PACKAGE_NAME);
        } catch (Throwable throwable) {
            Log.w(TAG, "Failed to resolve Live Transcribe launcher", throwable);
        }
        if (tryStartActivity(launchIntent)) {
            return;
        }
        if (openGooglePlayListing(
                LIVE_TRANSCRIBE_PACKAGE_NAME,
                LIVE_TRANSCRIBE_PLAY_STORE_URL)) {
            return;
        }
        showSafeToast(
                R.string.gboard_patches_advanced_voice_live_transcribe_open_failed);
    }

    private void showSafeToast(int resourceId) {
        try {
            String message = GboardSettingsText.get(this, resourceId);
            Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
        } catch (Throwable throwable) {
            try {
                Log.w(TAG, "Failed to show navigation error message", throwable);
            } catch (Throwable ignored) {
                // A patch error must never escape into the host app.
            }
        }
    }

    private boolean openGooglePlayListing(String packageName, String webUrl) {
        Intent marketIntent = new Intent(
                Intent.ACTION_VIEW,
                Uri.parse("market://details?id=" + packageName));
        marketIntent.setPackage(PLAY_STORE_PACKAGE_NAME);
        if (tryStartActivity(marketIntent)) {
            return true;
        }
        return tryStartActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(webUrl)));
    }

    private boolean tryStartActivity(Intent intent) {
        if (intent == null) {
            return false;
        }
        try {
            startActivity(intent);
            return true;
        } catch (ActivityNotFoundException | SecurityException exception) {
            Log.w(TAG, "Activity navigation attempt failed: " + intent, exception);
            return false;
        } catch (Throwable throwable) {
            Log.w(TAG, "Unexpected activity navigation failure: " + intent, throwable);
            return false;
        }
    }

    private void refreshOfflineSpeechLanguagesForCurrentFeature() {
        GboardPatchesSettingsContract.Feature currentFeature =
                settingsOrchestrator.snapshot().getCurrent();
        if (currentFeature != null && currentFeature.requiresOfflineSpeechLanguages()) {
            queryOfflineSpeechLanguages();
            return;
        }
        offlineSpeechLanguageQueryGeneration++;
        cancelOfflineSpeechLanguageQueryTimeout();
        destroyOfflineSpeechRecognizer();
    }

    private void queryOfflineSpeechLanguages() {
        offlineSpeechLanguageQueryGeneration++;
        cancelOfflineSpeechLanguageQueryTimeout();
        destroyOfflineSpeechRecognizer();
        offlineSpeechLanguages = GboardPatchesSettingsContract.OfflineSpeechLanguages.loading();

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            offlineSpeechLanguages =
                    GboardPatchesSettingsContract.OfflineSpeechLanguages.unsupported();
            renderCurrentScreenSafely();
            return;
        }
        ComponentName recognitionService = new ComponentName(
                SPEECH_SERVICES_PACKAGE_NAME,
                SPEECH_SERVICES_RECOGNITION_SERVICE_CLASS_NAME);
        if (!isRecognitionServiceAvailable(recognitionService)) {
            offlineSpeechLanguages =
                    GboardPatchesSettingsContract.OfflineSpeechLanguages.unavailable();
            renderCurrentScreenSafely();
            return;
        }

        final int queryGeneration = offlineSpeechLanguageQueryGeneration;
        try {
            offlineSpeechRecognizer = SpeechRecognizer.createSpeechRecognizer(
                    this,
                    recognitionService);
            Intent recognitionIntent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            recognitionIntent.putExtra(
                    RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            recognitionIntent.putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true);
            offlineSpeechLanguageQueryTimeoutRunnable = () -> {
                if (queryGeneration != offlineSpeechLanguageQueryGeneration) {
                    return;
                }
                Log.w(TAG, "Speech Services recognition support query timed out");
                completeOfflineSpeechLanguageQuery(
                        queryGeneration,
                        GboardPatchesSettingsContract.OfflineSpeechLanguages.error());
            };
            screenRefreshHandler.postDelayed(
                    offlineSpeechLanguageQueryTimeoutRunnable,
                    OFFLINE_SPEECH_LANGUAGE_QUERY_TIMEOUT_MS);
            offlineSpeechRecognizer.checkRecognitionSupport(
                    recognitionIntent,
                    getMainExecutor(),
                    new RecognitionSupportCallback() {
                        @Override
                        public void onSupportResult(RecognitionSupport recognitionSupport) {
                            if (queryGeneration != offlineSpeechLanguageQueryGeneration) {
                                return;
                            }
                            List<String> installedLanguages = recognitionSupport == null
                                    ? Collections.emptyList()
                                    : recognitionSupport.getInstalledOnDeviceLanguages();
                            Log.i(TAG, "Speech Services installed offline languages from "
                                    + recognitionService.flattenToShortString()
                                    + ": " + installedLanguages);
                            completeOfflineSpeechLanguageQuery(
                                    queryGeneration,
                                    GboardPatchesSettingsContract.OfflineSpeechLanguages.available(
                                            installedLanguages));
                        }

                        @Override
                        public void onError(int error) {
                            if (queryGeneration != offlineSpeechLanguageQueryGeneration) {
                                return;
                            }
                            Log.w(TAG,
                                    "Speech Services recognition support callback reported error "
                                            + error
                                            + "; waiting for timeout or a later support result");
                        }
                    });
        } catch (Throwable throwable) {
            Log.w(TAG, "Failed to query installed on-device speech languages", throwable);
            completeOfflineSpeechLanguageQuery(
                    queryGeneration,
                    GboardPatchesSettingsContract.OfflineSpeechLanguages.error());
        }
    }

    @SuppressWarnings("deprecation")
    private boolean isRecognitionServiceAvailable(ComponentName recognitionService) {
        try {
            android.content.pm.ServiceInfo serviceInfo = getPackageManager().getServiceInfo(
                    recognitionService,
                    0);
            return serviceInfo.enabled
                    && serviceInfo.applicationInfo != null
                    && serviceInfo.applicationInfo.enabled;
        } catch (PackageManager.NameNotFoundException exception) {
            Log.w(TAG, "Speech Services recognition service is unavailable: "
                    + recognitionService.flattenToShortString());
            return false;
        } catch (Throwable throwable) {
            Log.w(TAG, "Failed to inspect Speech Services recognition service: "
                    + recognitionService.flattenToShortString(), throwable);
            return false;
        }
    }

    private void completeOfflineSpeechLanguageQuery(
            int queryGeneration,
            GboardPatchesSettingsContract.OfflineSpeechLanguages result) {
        if (queryGeneration != offlineSpeechLanguageQueryGeneration) {
            return;
        }
        offlineSpeechLanguageQueryGeneration++;
        cancelOfflineSpeechLanguageQueryTimeout();
        offlineSpeechLanguages = result;
        destroyOfflineSpeechRecognizer();
        renderCurrentScreenSafely();
    }

    private void cancelOfflineSpeechLanguageQuery() {
        offlineSpeechLanguageQueryGeneration++;
        cancelOfflineSpeechLanguageQueryTimeout();
        destroyOfflineSpeechRecognizer();
    }

    private void cancelOfflineSpeechLanguageQueryTimeout() {
        if (offlineSpeechLanguageQueryTimeoutRunnable == null) {
            return;
        }
        screenRefreshHandler.removeCallbacks(offlineSpeechLanguageQueryTimeoutRunnable);
        offlineSpeechLanguageQueryTimeoutRunnable = null;
    }

    private void destroyOfflineSpeechRecognizer() {
        if (offlineSpeechRecognizer == null) {
            return;
        }
        try {
            offlineSpeechRecognizer.destroy();
        } catch (Throwable throwable) {
            Log.w(TAG, "Failed to destroy on-device speech recognizer", throwable);
        } finally {
            offlineSpeechRecognizer = null;
        }
    }

    private boolean navigateToRootIfNeeded() {
        return !navigateBack();
    }

    private boolean navigateBack() {
        if (standaloneFeatureMode) {
            return true;
        }
        GboardPatchesSettingsOrchestrator.State<GboardPatchesSettingsContract.Feature> state =
                settingsOrchestrator.snapshot();
        if (state.getCurrent() != null) {
            boolean returningToRoot = state.getBackStack().isEmpty();
            requestScrollPositionOnNextScreenApply(
                    scrollState.leaveFeature(returningToRoot));
        }
        return applyOrchestration(settingsOrchestrator.accept(
                GboardPatchesSettingsOrchestrator.Event.back()));
    }

    private void registerBackCallback() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return;
        }
        try {
            Class<?> callbackClass = Class.forName("android.window.OnBackInvokedCallback");
            Class<?> dispatcherClass = Class.forName("android.window.OnBackInvokedDispatcher");
            Object callback = Proxy.newProxyInstance(
                    callbackClass.getClassLoader(),
                    new Class<?>[] { callbackClass },
                    (proxy, method, args) -> {
                        if (method.getDeclaringClass() == Object.class) {
                            if ("hashCode".equals(method.getName())) {
                                return Integer.valueOf(System.identityHashCode(proxy));
                            }
                            if ("equals".equals(method.getName())) {
                                Object other = args != null && args.length > 0 ? args[0] : null;
                                return Boolean.valueOf(proxy == other);
                            }
                            if ("toString".equals(method.getName())) {
                                return "GboardPatchesOnBackInvokedCallbackProxy";
                            }
                        }
                        if ("onBackInvoked".equals(method.getName())) {
                            if (!navigateToRootIfNeeded()) {
                                finish();
                            }
                        }
                        return null;
                    });
            Object dispatcher = Activity.class.getMethod("getOnBackInvokedDispatcher")
                    .invoke(this);
            if (dispatcher == null) {
                return;
            }
            int priorityDefault = dispatcherClass.getField("PRIORITY_DEFAULT").getInt(null);
            dispatcherClass.getMethod("registerOnBackInvokedCallback", int.class, callbackClass)
                    .invoke(dispatcher, priorityDefault, callback);
            backInvokedCallback = callback;
        } catch (Throwable throwable) {
            Log.w(TAG, "Failed to register platform back callback", throwable);
            backInvokedCallback = null;
        }
    }

    private void unregisterBackCallback() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || backInvokedCallback == null) {
            return;
        }
        try {
            Class<?> callbackClass = Class.forName("android.window.OnBackInvokedCallback");
            Class<?> dispatcherClass = Class.forName("android.window.OnBackInvokedDispatcher");
            Object dispatcher = Activity.class.getMethod("getOnBackInvokedDispatcher")
                    .invoke(this);
            if (dispatcher != null) {
                dispatcherClass.getMethod("unregisterOnBackInvokedCallback", callbackClass)
                        .invoke(dispatcher, backInvokedCallback);
            }
        } catch (Throwable throwable) {
            Log.w(TAG, "Failed to unregister platform back callback", throwable);
        }
        backInvokedCallback = null;
    }

    private void installWindowInsetsHandling(View root) {
        root.setOnApplyWindowInsetsListener((view, insets) -> {
            try {
                updateToolbarInsets(resolveTopInset(insets));
                int bottomInset = resolveBottomInset(insets);
                if (contentScrollView != null) {
                    int bottomPadding = keyboardPreviewController == null
                            ? bottomInset
                            : keyboardPreviewController.contentBottomPadding(bottomInset);
                    contentScrollView.setPadding(0, 0, 0, bottomPadding);
                }
                if (screenActionContainer != null) {
                    screenActionContainer.setPadding(
                            dp(16), dp(8), dp(16), dp(16) + bottomInset);
                }
                if (footerVersionView != null) {
                    footerVersionView.setPadding(0, dp(12), 0, dp(24) + bottomInset);
                }
                if (keyboardPreviewController != null) {
                    keyboardPreviewController.updateSafeAreaInsets(resolveRightInset(insets),
                            bottomInset);
                }
            } catch (Throwable throwable) {
                try {
                    Log.w(TAG, "Failed to apply patches settings insets", throwable);
                } catch (Throwable ignored) {
                    // Insets are optional UI polish and must not affect the settings host.
                }
            }
            return insets;
        });
        root.requestApplyInsets();
    }

    private void scheduleDeferredRender() {
        if (settingsOrchestrator.snapshot().isFatal()) {
            return;
        }
        View anchor = panelContainer != null ? panelContainer : getWindow().getDecorView();
        if (anchor == null) {
            initializeFeaturesAndRenderSafely();
            return;
        }
        anchor.removeCallbacks(deferredRenderRunnable);
        anchor.post(deferredRenderRunnable);
    }

    private void cancelDeferredRender() {
        View anchor = panelContainer != null ? panelContainer : getWindow().getDecorView();
        if (anchor != null) {
            anchor.removeCallbacks(deferredRenderRunnable);
        }
    }

    private void postToDecorView(Runnable action) {
        if (action == null) {
            return;
        }
        View anchor = panelContainer != null ? panelContainer : getWindow().getDecorView();
        if (anchor == null) {
            action.run();
            return;
        }
        anchor.post(action);
    }

    private void initializeFeaturesAndRenderSafely() {
        applyOrchestration(settingsOrchestrator.accept(
                GboardPatchesSettingsOrchestrator.Event.requestRender()));
    }

    private boolean applyOrchestration(
            GboardPatchesSettingsOrchestrator.Transition<
                    GboardPatchesSettingsContract.Feature,
                    GboardPatchesSettingsContract.Intent> transition) {
        boolean exitRequested = false;
        for (GboardPatchesSettingsOrchestrator.Effect<
                GboardPatchesSettingsContract.Feature,
                GboardPatchesSettingsContract.Intent> effect : transition.getEffects()) {
            switch (effect.getKind()) {
                case REQUEST_RENDER:
                    enqueueScreenBuild(effect.getGeneration());
                    break;
                case REFRESH_DEPENDENCIES:
                    refreshOfflineSpeechLanguagesForCurrentFeature();
                    break;
                case SCROLL_TO_TOP:
                    if (requestedScrollYOnNextScreenApply == NO_SCROLL_POSITION_REQUESTED) {
                        requestScrollPositionOnNextScreenApply(0);
                    }
                    break;
                case SCHEDULE_REFRESH:
                    scheduleScreenRefresh(effect.getDelayMs());
                    break;
                case CANCEL_REFRESH:
                    cancelScheduledScreenRefresh();
                    break;
                case CANCEL_PENDING_RENDER:
                    cancelDeferredRender();
                    break;
                case EXECUTE_INTENT:
                    GboardPatchesSettingsContract.Intent intent = effect.getPayload();
                    if (intent != null) {
                        intent.apply(this);
                    }
                    break;
                case EXIT:
                    exitRequested = true;
                    break;
                default:
                    break;
            }
        }
        syncVisibleFeatureLifecycle();
        return exitRequested;
    }

    private void syncVisibleFeatureLifecycle() {
        GboardPatchesSettingsContract.Feature target = featureLifecycleEnabled
                ? settingsOrchestrator.snapshot().getCurrent()
                : null;
        if (target == lifecycleVisibleFeature) {
            return;
        }
        GboardPatchesSettingsContract.Feature previous = lifecycleVisibleFeature;
        lifecycleVisibleFeature = target;
        if (previous != null) {
            try {
                previous.onHidden(this);
            } catch (Throwable throwable) {
                Log.w(TAG, "Failed to hide settings feature", throwable);
            }
        }
        if (target != null) {
            try {
                target.onVisible(this);
            } catch (Throwable throwable) {
                Log.w(TAG, "Failed to show settings feature", throwable);
            }
        }
    }

    private void enqueueScreenBuild(int buildGeneration) {
        try {
            screenBuildExecutor.execute(() -> buildAndApplyCurrentScreen(buildGeneration));
        } catch (RejectedExecutionException ignored) {
            // Activity is already tearing down.
        }
    }

    private static boolean containsEffect(
            GboardPatchesSettingsOrchestrator.Transition<?, ?> transition,
            GboardPatchesSettingsOrchestrator.EffectKind kind) {
        for (GboardPatchesSettingsOrchestrator.Effect<?, ?> effect : transition.getEffects()) {
            if (effect.getKind() == kind) {
                return true;
            }
        }
        return false;
    }

    private void ensureFeaturesInitialized() {
        if (featuresInitialized) {
            return;
        }
        synchronized (screenBuildLock) {
            if (featuresInitialized) {
                return;
            }
            try {
                features = GboardPatchesSettingsFeatureRegistry.features(this);
            } catch (Throwable throwable) {
                throw new IllegalStateException(
                        "Failed to resolve patches settings features",
                        throwable);
            }
            featuresInitialized = true;
        }
    }

    private void buildAndApplyCurrentScreen(int buildGeneration) {
        if (settingsOrchestrator.snapshot().isFatal()) {
            return;
        }

        GboardPatchesSettingsContract.Screen screen;
        GboardPatchesSettingsContract.Feature featureSnapshot =
                settingsOrchestrator.snapshot().getCurrent();
        try {
            ensureFeaturesInitialized();
            if (openInitialFeatureFromIntentIfNeeded()) {
                return;
            }
            featureSnapshot = settingsOrchestrator.snapshot().getCurrent();
            screen = featureSnapshot == null
                    ? buildRootScreen()
                    : featureSnapshot.buildScreen(this);
        } catch (IllegalStateException exception) {
            runOnUiThread(() -> {
                if (!isLatestScreenBuild(buildGeneration)
                        || settingsOrchestrator.snapshot().isFatal()
                        || isFinishing()) {
                    return;
                }
                Throwable cause = exception.getCause() == null ? exception : exception.getCause();
                showFatalFallbackScreen(exception.getMessage(), cause);
            });
            return;
        } catch (Throwable throwable) {
            Log.w(TAG, "Failed to render settings screen", throwable);
            screen = buildFeatureErrorScreen(settingsOrchestrator.snapshot().getCurrent());
        }

        GboardPatchesSettingsContract.Feature appliedFeature = featureSnapshot;
        GboardPatchesSettingsContract.Screen finalScreen = screen;
        runOnUiThread(() -> {
            if (isFinishing()
                    || (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR1
                    && isDestroyed())) {
                return;
            }
            GboardPatchesSettingsOrchestrator.Transition<
                    GboardPatchesSettingsContract.Feature,
                    GboardPatchesSettingsContract.Intent> renderTransition =
                    settingsOrchestrator.accept(
                            GboardPatchesSettingsOrchestrator.Event.renderReady(
                                    buildGeneration,
                                    finalScreen.getRefreshIntervalMs()));
            if (!containsEffect(renderTransition,
                    GboardPatchesSettingsOrchestrator.EffectKind.APPLY_RENDER)
                    || settingsOrchestrator.snapshot().isFatal()) {
                return;
            }
            try {
                applyScreen(finalScreen);
                applyOrchestration(renderTransition);
            } catch (Throwable throwable) {
                Log.w(TAG, "Failed to apply settings screen", throwable);
                try {
                    GboardPatchesSettingsOrchestrator.Transition<
                            GboardPatchesSettingsContract.Feature,
                            GboardPatchesSettingsContract.Intent> recoveryTransition =
                            settingsOrchestrator.accept(
                                    GboardPatchesSettingsOrchestrator.Event.renderFailed(
                                            buildGeneration));
                    if (!containsEffect(recoveryTransition,
                            GboardPatchesSettingsOrchestrator.EffectKind.APPLY_RECOVERY)) {
                        return;
                    }
                    GboardPatchesSettingsContract.Screen recoveryScreen =
                            buildFeatureErrorScreen(appliedFeature);
                    GboardPatchesSettingsOrchestrator.Transition<
                            GboardPatchesSettingsContract.Feature,
                            GboardPatchesSettingsContract.Intent> recoveryReady =
                            settingsOrchestrator.accept(
                                    GboardPatchesSettingsOrchestrator.Event.recoveryReady(
                                            buildGeneration,
                                            recoveryScreen.getRefreshIntervalMs()));
                    if (!containsEffect(recoveryReady,
                            GboardPatchesSettingsOrchestrator.EffectKind.APPLY_RECOVERY)) {
                        return;
                    }
                    applyScreen(recoveryScreen);
                    applyOrchestration(recoveryReady);
                } catch (Throwable fallbackThrowable) {
                    Log.w(TAG, "Failed to apply feature error screen", fallbackThrowable);
                    try {
                        fallbackThrowable.addSuppressed(throwable);
                    } catch (Throwable ignored) {
                    }
                    showFatalFallbackScreen("Failed to apply settings screen", fallbackThrowable);
                }
            }
        });
    }

    private boolean isLatestScreenBuild(int buildGeneration) {
        return buildGeneration == settingsOrchestrator.snapshot().getRenderGeneration();
    }

    private void updateToolbarInsets(int topInset) {
        if (toolbarView == null) {
            return;
        }
        ViewGroup.LayoutParams layoutParams = toolbarView.getLayoutParams();
        int targetHeight = dp(TOOLBAR_HEIGHT_DP) + topInset;
        if (layoutParams.height != targetHeight) {
            layoutParams.height = targetHeight;
            toolbarView.setLayoutParams(layoutParams);
        }
        toolbarView.setPadding(0, topInset, 0, 0);
    }

    private int resolveTopInset(WindowInsets insets) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Insets systemBarsInsets = insets.getInsets(WindowInsets.Type.systemBars());
            return systemBarsInsets.top;
        }
        return insets.getSystemWindowInsetTop();
    }

    private int resolveBottomInset(WindowInsets insets) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Insets systemBarsInsets = insets.getInsets(WindowInsets.Type.systemBars());
            return systemBarsInsets.bottom;
        }
        return insets.getSystemWindowInsetBottom();
    }

    private int resolveRightInset(WindowInsets insets) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Insets systemBarsInsets = insets.getInsets(WindowInsets.Type.systemBars());
            return systemBarsInsets.right;
        }
        return insets.getSystemWindowInsetRight();
    }

    private void renderCurrentScreenSafely() {
        initializeFeaturesAndRenderSafely();
    }

    private void applyScreen(GboardPatchesSettingsContract.Screen screen) {
        GboardPatchesSettingsOrchestrator.State<GboardPatchesSettingsContract.Feature> state =
                settingsOrchestrator.snapshot();
        int screenDepth = state.getBackStack().size() + (state.getCurrent() == null ? 0 : 1);
        if (appliedScreenDepth >= 0) {
            accessibilityFocusKeyByDepth.put(appliedScreenDepth, accessibilityFocusedRowKey);
        }
        rowViewsByAccessibilityKey.clear();
        toolbarTitleView.setText(screen.getToolbarTitle());
        if (restartButton != null) {
            restartButton.setVisibility(screen.isRestartActionVisible() ? View.VISIBLE : View.GONE);
        }
        headerBadgeView.setText(screen.getHeaderBadge());
        headerTitleView.setText(screen.getHeaderTitle());
        headerSummaryView.setText(screen.getHeaderSummary());
        headerSummaryView.setVisibility(
                TextUtils.isEmpty(screen.getHeaderSummary()) ? View.GONE : View.VISIBLE);
        applyPanelStyle(screen.getPanelStyle());
        stopRowIconAnimations();
        panelContainer.removeAllViews();
        for (GboardPatchesSettingsContract.StatusBlock statusBlock : screen.getStatusBlocks()) {
            panelContainer.addView(createStatusBlockView(statusBlock));
        }
        for (GboardPatchesSettingsContract.Section section : screen.getSections()) {
            panelContainer.addView(createSectionView(section));
        }
        screenActionContainer.removeAllViews();
        GboardPatchesSettingsContract.CommandRow primaryAction = screen.getPrimaryAction();
        if (primaryAction == null) {
            screenActionContainer.setVisibility(View.GONE);
        } else {
            screenActionContainer.addView(createSectionView(
                    new GboardPatchesSettingsContract.Section(
                            null, Collections.singletonList(primaryAction))));
            screenActionContainer.setVisibility(View.VISIBLE);
        }
        int requestedScrollY = consumeRequestedScrollPositionOnNextScreenApply();
        if (requestedScrollY >= 0) {
            scrollContentToPositionAfterLayout(requestedScrollY);
        }
        restoreAccessibilityFocus(screenDepth);
    }

    /**
     * Puts TalkBack's focus back after a rebuild: on the same row when the screen refreshed or
     * the user came back from a sub-page, and on the page title when a new page opened, so the
     * new page is announced instead of focus being lost.
     */
    private void restoreAccessibilityFocus(int screenDepth) {
        int previousDepth = appliedScreenDepth;
        appliedScreenDepth = screenDepth;
        String rowKey = screenDepth > previousDepth
                ? null
                : accessibilityFocusKeyByDepth.get(screenDepth);
        accessibilityFocusKeyByDepth.keySet().removeIf(depth -> depth >= screenDepth);
        accessibilityFocusedRowKey = rowKey;
        if (previousDepth < 0 || !isScreenReaderActive()) {
            return;
        }
        View target = rowKey == null ? null : rowViewsByAccessibilityKey.get(rowKey);
        if (target == null && screenDepth != previousDepth) {
            target = toolbarTitleView;
        }
        if (target == null) {
            return;
        }
        View focusTarget = target;
        postToDecorView(() -> focusTarget.performAccessibilityAction(
                AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null));
    }

    private boolean isScreenReaderActive() {
        AccessibilityManager manager =
                (AccessibilityManager) getSystemService(Context.ACCESSIBILITY_SERVICE);
        return manager != null && manager.isEnabled() && manager.isTouchExplorationEnabled();
    }

    private void trackAccessibilityFocus(View rowView, CharSequence title) {
        if (title == null || title.length() == 0) {
            return;
        }
        String rowKey = title.toString();
        rowViewsByAccessibilityKey.put(rowKey, rowView);
        rowView.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override
            public boolean performAccessibilityAction(View host, int action, Bundle arguments) {
                if (action == AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS) {
                    accessibilityFocusedRowKey = rowKey;
                }
                return super.performAccessibilityAction(host, action, arguments);
            }
        });
    }

    private void applyPanelStyle(GboardPatchesSettingsContract.PanelStyle panelStyle) {
        if (panelContainer == null) {
            return;
        }
        panelContainer.setBackground(null);
        panelContainer.setPadding(0, 0, 0, 0);
    }

    private void openFeaturePath(GboardPatchesSettingsContract.Feature... featurePath) {
        if (featurePath == null || featurePath.length == 0) {
            return;
        }
        List<GboardPatchesSettingsContract.Feature> sanitizedPath =
                new ArrayList<GboardPatchesSettingsContract.Feature>();
        for (GboardPatchesSettingsContract.Feature feature : featurePath) {
            if (feature != null) {
                sanitizedPath.add(feature);
            }
        }
        if (sanitizedPath.isEmpty()) {
            return;
        }
        scrollState.resetForDirectPath(sanitizedPath.size() - 1);
        requestScrollPositionOnNextScreenApply(0);
        applyOrchestration(settingsOrchestrator.accept(
                GboardPatchesSettingsOrchestrator.Event.replacePath(sanitizedPath)));
    }

    private boolean openInitialFeatureFromIntentIfNeeded() {
        if (initialFeatureFromIntentHandled) {
            return false;
        }
        initialFeatureFromIntentHandled = true;
        Intent intent = getIntent();
        if (intent == null) {
            return false;
        }
        standaloneFeatureMode = false;
        if (ACTION_SHARE.equals(intent.getAction())) {
            GboardPatchesSettingsProvider.sharePixelBoardApk(this);
            finish();
            return true;
        }
        if (ACTION_UPDATES.equals(intent.getAction())) {
            for (GboardPatchesSettingsContract.Feature feature : features) {
                if (feature instanceof PixelBoardUpdateFeature) {
                    standaloneFeatureMode = true;
                    List<GboardPatchesSettingsContract.Feature> path =
                            Collections.singletonList(feature);
                    runOnUiThread(() -> {
                        scrollState.resetForDirectPath(0);
                        requestScrollPositionOnNextScreenApply(0);
                        applyOrchestration(settingsOrchestrator.accept(
                                GboardPatchesSettingsOrchestrator.Event.replacePath(path)));
                    });
                    return true;
                }
            }
        }
        if (restoreNavigationPathFromIntent(intent)) {
            return true;
        }
        return false;
    }

    private boolean restoreNavigationPathFromIntent(Intent intent) {
        if (!intent.hasExtra(EXTRA_NAVIGATION_PATH)) {
            return false;
        }
        ArrayList<String> pathIds = intent.getStringArrayListExtra(EXTRA_NAVIGATION_PATH);
        intent.removeExtra(EXTRA_NAVIGATION_PATH);
        List<GboardPatchesSettingsContract.Feature> resolvedPath =
                GboardPatchesNavigationPath.resolve(this, features, pathIds);
        if (pathIds == null
                || pathIds.isEmpty()
                || resolvedPath.size() != pathIds.size()) {
            return false;
        }
        runOnUiThread(() -> {
            scrollState.resetForDirectPath(resolvedPath.size() - 1);
            requestScrollPositionOnNextScreenApply(0);
            applyOrchestration(settingsOrchestrator.accept(
                    GboardPatchesSettingsOrchestrator.Event.replacePath(resolvedPath)));
        });
        return true;
    }

    private int currentScrollY() {
        return contentScrollView == null ? 0 : contentScrollView.getScrollY();
    }

    private void requestScrollPositionOnNextScreenApply(int scrollY) {
        requestedScrollYOnNextScreenApply = Math.max(0, scrollY);
    }

    private int consumeRequestedScrollPositionOnNextScreenApply() {
        int requestedScrollY = requestedScrollYOnNextScreenApply;
        requestedScrollYOnNextScreenApply = NO_SCROLL_POSITION_REQUESTED;
        return requestedScrollY;
    }

    private void scrollContentToPositionAfterLayout(int scrollY) {
        if (contentScrollView == null) {
            return;
        }
        int targetScrollY = Math.max(0, scrollY);
        contentScrollView.scrollTo(0, targetScrollY);
        contentScrollView.post(() -> {
            if (contentScrollView == null) {
                return;
            }
            contentScrollView.scrollTo(0, targetScrollY);
        });
    }

    private void scheduleScreenRefresh(long refreshIntervalMs) {
        cancelScheduledScreenRefresh();
        if (refreshIntervalMs <= 0L) {
            return;
        }
        screenRefreshHandler.postDelayed(screenRefreshRunnable, refreshIntervalMs);
    }

    private void cancelScheduledScreenRefresh() {
        screenRefreshHandler.removeCallbacks(screenRefreshRunnable);
    }

    private void showFatalFallbackScreen(String reason, Throwable throwable) {
        settingsOrchestrator.accept(GboardPatchesSettingsOrchestrator.Event.fatal());
        cancelScheduledScreenRefresh();
        setRestartButtonPending(false);
        stopRowIconAnimations();
        Log.e(TAG, reason, throwable);
        detachKeyboardPreviewSafely();
        if (palette == null) {
            palette = Palette.forConfiguration(getResources().getConfiguration());
        }
        toolbarView = null;
        toolbarTitleView = null;
        restartButton = null;
        headerBadgeView = null;
        headerTitleView = null;
        headerSummaryView = null;
        panelContainer = null;
        contentScrollView = null;
        contentColumn = null;
        screenActionContainer = null;
        setContentView(buildFatalFallbackView());
    }

    private View buildFatalFallbackView() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setBackgroundColor(palette.windowBackground);
        int padding = dp(24);
        root.setPadding(padding, padding, padding, padding);
        root.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        TextView titleView = new TextView(this);
        titleView.setText(text(R.string.gboard_patches_fatal_fallback_title));
        titleView.setTextColor(palette.textPrimary);
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f);
        titleView.setTypeface(Typeface.DEFAULT_BOLD);
        titleView.setGravity(Gravity.CENTER_HORIZONTAL);

        TextView summaryView = new TextView(this);
        summaryView.setText(text(R.string.gboard_patches_fatal_fallback_summary));
        summaryView.setTextColor(palette.textSecondary);
        summaryView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        summaryView.setGravity(Gravity.CENTER_HORIZONTAL);
        summaryView.setLineSpacing(0f, 1.15f);
        LinearLayout.LayoutParams summaryParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        summaryParams.topMargin = dp(12);

        root.addView(titleView);
        root.addView(summaryView, summaryParams);
        return root;
    }

    private void detachKeyboardPreviewSafely() {
        GboardKeyboardPreviewController controller = keyboardPreviewController;
        keyboardPreviewController = null;
        if (controller == null) return;
        try {
            controller.detach();
        } catch (Throwable throwable) {
            try {
                Log.w(TAG, "Failed to detach keyboard preview", throwable);
            } catch (Throwable ignored) {
                // Activity teardown must continue even if diagnostics fail.
            }
        }
    }

    private GboardPatchesSettingsContract.Screen buildRootScreen() {
        Context context = this;
        SharedPreferences writingPrefs = GboardAiWritingToolsSettings.preferences(context);
        SharedPreferences voicePrefs = GboardAdvancedVoiceSettings.preferences(context);
        SharedPreferences patchesPrefs = GboardPatchesSettings.preferences(context);

        if (writingPrefs != null) {
            GboardAiWritingToolsSettings.ensureDefaults(writingPrefs);
            if (!writingPrefs.getBoolean("pref_defaults_migrated_v4", false)) {
                writingPrefs.edit()
                        .putBoolean(GboardAiWritingToolsSettings.PREF_KEY_ENABLED, true)
                        .putBoolean(GboardAiWritingToolsSettings.PREF_KEY_ALL_KEYBOARDS, true)
                        .putBoolean("pref_defaults_migrated_v4", true)
                        .apply();
            }
        }
        if (voicePrefs != null) {
            if (!voicePrefs.getBoolean("pref_defaults_migrated_v4", false)) {
                voicePrefs.edit()
                        .putBoolean(GboardAdvancedVoiceSettings.PREF_KEY_ENABLED, true)
                        .putBoolean("pref_defaults_migrated_v4", true)
                        .apply();
            }
        }
        if (patchesPrefs != null) {
            GboardGoogleSansSettings.ensureDefaults(context, patchesPrefs);
            GboardUndoSettings.ensureDefaults(context, patchesPrefs);
            GboardExpressiveLookSettings.ensureDefaults(patchesPrefs);
        }

        boolean aiWritingToolsEnabled = writingPrefs == null
                || GboardAiWritingToolsSettings.readEnabled(writingPrefs);
        boolean allKeyboardsEnabled = writingPrefs == null
                || GboardAiWritingToolsSettings.readAllKeyboardsEnabled(writingPrefs);
        boolean advancedVoiceEnabled = voicePrefs == null
                || GboardAdvancedVoiceSettings.readEnabled(voicePrefs);
        boolean ramblerEnabled = GboardRamblerSettings.isRamblerEnabled(context);
        boolean expressiveLookEnabled = patchesPrefs == null
                || GboardExpressiveLookSettings.readEnabled(patchesPrefs);
        boolean keyBounceEnabled = patchesPrefs == null
                || GboardExpressiveLookSettings.readKeyBounceEnabled(patchesPrefs);
        boolean frequentEmojisEnabled = patchesPrefs != null
                && GboardEmojiSettings.readFrequentEmojisEnabled(patchesPrefs);

        List<GboardPatchesSettingsContract.Row> writingToolsRows =
                new ArrayList<GboardPatchesSettingsContract.Row>();

        writingToolsRows.add(new GboardPatchesSettingsContract.ToggleRow(
                GboardSettingsText.get(context, R.string.gboard_patches_ai_writing_tools_enabled_title),
                GboardSettingsText.get(context, R.string.gboard_patches_ai_writing_tools_enabled_summary),
                true,
                aiWritingToolsEnabled,
                value -> {
                    if (writingPrefs != null) {
                        GboardAiWritingToolsSettings.writeEnabled(writingPrefs, value);
                        renderCurrentScreenSafely();
                    }
                }));

        writingToolsRows.add(new GboardPatchesSettingsContract.ToggleRow(
                GboardSettingsText.get(context, R.string.gboard_patches_ai_writing_tools_all_keyboards_title),
                GboardSettingsText.get(context, R.string.gboard_patches_ai_writing_tools_all_keyboards_summary),
                aiWritingToolsEnabled,
                allKeyboardsEnabled,
                value -> {
                    if (writingPrefs != null) {
                        GboardAiWritingToolsSettings.writeAllKeyboardsEnabled(writingPrefs, value);
                    }
                }));

        writingToolsRows.add(new GboardPatchesSettingsContract.ToggleRow(
                GboardSettingsText.get(context, R.string.gboard_patches_translate_clipboard_title),
                GboardSettingsText.get(context, R.string.gboard_patches_translate_clipboard_summary),
                patchesPrefs != null,
                GboardTranslateClipboardRuntime.isPreviewEnabled(patchesPrefs),
                enabled -> {
                    if (patchesPrefs != null) {
                        patchesPrefs.edit().putBoolean(
                                GboardTranslateClipboardRuntime.PREF_KEY_PREVIEW_ENABLED, enabled).apply();
                    }
                }));

        List<GboardPatchesSettingsContract.Row> ramblerRows =
                new ArrayList<GboardPatchesSettingsContract.Row>();

        ramblerRows.add(new GboardPatchesSettingsContract.ToggleRow(
                GboardSettingsText.get(context, R.string.gboard_patches_advanced_voice_enabled_title),
                GboardSettingsText.get(context, R.string.gboard_patches_advanced_voice_enabled_summary),
                true,
                advancedVoiceEnabled,
                value -> {
                    if (voicePrefs != null) {
                        GboardAdvancedVoiceSettings.writeEnabled(voicePrefs, value);
                        renderCurrentScreenSafely();
                    }
                }));

        ramblerRows.add(new GboardPatchesSettingsContract.ToggleRow(
                GboardSettingsText.get(context, R.string.gboard_patches_rambler_use_dictation_title),
                GboardSettingsText.get(context, R.string.gboard_patches_rambler_use_dictation_summary),
                advancedVoiceEnabled,
                ramblerEnabled,
                value -> {
                    GboardRamblerSettings.writeRamblerEnabled(context, value);
                    renderCurrentScreenSafely();
                }));

        List<GboardPatchesSettingsContract.Row> uiRows =
                new ArrayList<GboardPatchesSettingsContract.Row>();

        uiRows.add(new GboardPatchesSettingsContract.ToggleRow(
                GboardSettingsText.get(context, R.string.gboard_patches_expressive_look_title),
                GboardSettingsText.get(context, R.string.gboard_patches_expressive_look_summary),
                true,
                expressiveLookEnabled,
                value -> {
                    if (GboardExpressiveLookSettings.writeEnabled(patchesPrefs, value)) {
                        GboardRoundedKeysSettings.applyToGboardPreferences(context, value);
                        renderCurrentScreenSafely();
                    }
                }));

        uiRows.add(new GboardPatchesSettingsContract.ToggleRow(
                GboardSettingsText.get(context, R.string.gboard_patches_key_bounce_title),
                GboardSettingsText.get(context, R.string.gboard_patches_key_bounce_summary),
                expressiveLookEnabled,
                keyBounceEnabled,
                value -> {
                    if (GboardExpressiveLookSettings.writeKeyBounceEnabled(patchesPrefs, value)) {
                        renderCurrentScreenSafely();
                    }
                }));

        uiRows.add(new GboardPatchesSettingsContract.ToggleRow(
                text(R.string.gboard_patches_invert_top_corners_title),
                text(R.string.gboard_patches_invert_top_corners_summary),
                expressiveLookEnabled && patchesPrefs != null,
                patchesPrefs != null && patchesPrefs.getBoolean(
                        GboardExpressiveLookSettings.PREF_KEY_INVERT_TOP_CORNERS, false),
                value -> {
                    if (patchesPrefs != null && patchesPrefs.edit().putBoolean(
                            GboardExpressiveLookSettings.PREF_KEY_INVERT_TOP_CORNERS, value).commit()) {
                        renderCurrentScreenSafely();
                    }
                }));

        uiRows.add(new GboardPatchesSettingsContract.ToggleRow(
                GboardSettingsText.get(context, R.string.gboard_patches_frequently_used_emojis_title),
                GboardSettingsText.get(context, R.string.gboard_patches_frequently_used_emojis_summary),
                true,
                frequentEmojisEnabled,
                value -> {
                    if (patchesPrefs != null) {
                        GboardEmojiSettings.writeFrequentEmojisEnabled(patchesPrefs, value);
                        renderCurrentScreenSafely();
                    }
                }));

        List<GboardPatchesSettingsContract.Section> sections =
                new ArrayList<GboardPatchesSettingsContract.Section>();
        sections.add(new GboardPatchesSettingsContract.Section(
                GboardSettingsText.get(context, R.string.gboard_patches_section_writing_tools),
                writingToolsRows));
        sections.add(new GboardPatchesSettingsContract.Section(
                GboardSettingsText.get(context, R.string.gboard_patches_section_rambler_voice),
                ramblerRows));
        sections.add(new GboardPatchesSettingsContract.Section(
                GboardSettingsText.get(context, R.string.gboard_patches_section_ui_keyboard),
                uiRows));
        GboardPatchesSettingsContract.Feature ocrFeature = resolveOcrSettingsFeature(context);
        if (ocrFeature != null) {
            String ocrSummary = ocrFeature instanceof GboardOcrSettingsFeature
                    ? ((GboardOcrSettingsFeature) ocrFeature).buildRootSummary(context)
                    : ocrFeature.getEntrySummary();
            sections.add(new GboardPatchesSettingsContract.Section(
                    ocrFeature.getEntryTitle(),
                    Collections.singletonList(
                            new GboardPatchesSettingsContract.NavigationRow(
                                    ocrFeature.getEntryTitle(),
                                    ocrSummary,
                                    true,
                                    () -> openFeature(ocrFeature)))));
        }

        return new GboardPatchesSettingsContract.Screen(
                GboardSettingsText.get(context, R.string.gboard_patches_activity_title),
                null,
                null,
                null,
                Collections.emptyList(),
                sections,
                GboardPatchesSettingsContract.RefreshPolicy.none(),
                GboardPatchesSettingsContract.PanelStyle.FLAT);
    }

    private GboardPatchesSettingsContract.Feature resolveOcrSettingsFeature(Context context) {
        List<GboardPatchesSettingsContract.Feature> currentFeatures = features;
        if (currentFeatures != null) {
            for (GboardPatchesSettingsContract.Feature feature : currentFeatures) {
                if (feature instanceof GboardOcrSettingsFeature) {
                    return feature;
                }
            }
        }
        try {
            return new GboardOcrSettingsFeature(context);
        } catch (Throwable throwable) {
            Log.w(TAG, "Failed to initialize OCR settings feature", throwable);
            return null;
        }
    }

    static GboardPatchesSettingsContract.Screen createRootScreen(
            GboardPatchesSettingsContract.FeatureHost host,
            List<? extends GboardPatchesSettingsContract.Feature> rootFeatures,
            String aboutAuthor,
            String patchVersion,
            Runnable authorAction,
            Runnable patchRepositoryAction) {
        List<GboardPatchesSettingsContract.Row> featureRows =
                new ArrayList<GboardPatchesSettingsContract.Row>();
        Context context = host == null ? null : host.getContext();
        for (GboardPatchesSettingsContract.Feature feature : rootFeatures) {
            featureRows.add(new GboardPatchesSettingsContract.NavigationRow(
                    feature.getEntryTitle(),
                    feature.getEntrySummary(),
                    true,
                    () -> feature.openRootEntry(host)));
        }
        List<GboardPatchesSettingsContract.Row> preferenceRows =
                new ArrayList<GboardPatchesSettingsContract.Row>();
        preferenceRows.add(new GboardPatchesSettingsContract.SelectorRow(
                GboardSettingsText.get(context, R.string.gboard_patches_language_title),
                GboardSettingsText.get(context, R.string.gboard_patches_language_summary),
                currentLanguageLabel(context),
                true,
                () -> showLanguageDialog(host)));
        List<GboardPatchesSettingsContract.Row> aboutRows =
                new ArrayList<GboardPatchesSettingsContract.Row>();
        if (isReleaseApkSharingAvailable(context)) {
            aboutRows.add(new GboardPatchesSettingsContract.CommandRow(
                    GboardSettingsText.get(context, R.string.gboard_patches_share_apk_title),
                    GboardSettingsText.get(context, R.string.gboard_patches_share_apk_summary),
                    true,
                    () -> GboardPatchesSettingsProvider.sharePixelBoardApk(context)));
        }
        aboutRows.add(new GboardPatchesSettingsContract.CommandRow(
                GboardSettingsText.get(context, R.string.gboard_patches_about_author_title),
                aboutAuthor,
                true,
                authorAction));
        aboutRows.add(new GboardPatchesSettingsContract.CommandRow(
                GboardSettingsText.get(context,
                        R.string.gboard_patches_about_patch_version_title),
                patchVersion,
                true,
                patchRepositoryAction));
        return new GboardPatchesSettingsContract.Screen(
                GboardSettingsText.get(context, R.string.gboard_patches_activity_title),
                GboardSettingsText.get(context, R.string.gboard_patches_header_badge),
                GboardSettingsText.get(context, R.string.gboard_patches_header_title),
                GboardSettingsText.get(context, R.string.gboard_patches_header_summary),
                Collections.emptyList(),
                Arrays.asList(
                        new GboardPatchesSettingsContract.Section(
                                GboardSettingsText.get(context,
                                        R.string.gboard_patches_section_features),
                                featureRows),
                        new GboardPatchesSettingsContract.Section(
                                GboardSettingsText.get(context,
                                        R.string.gboard_patches_section_about),
                                aboutRows),
                        new GboardPatchesSettingsContract.Section(
                                GboardSettingsText.get(context,
                                        R.string.gboard_patches_section_preferences),
                                preferenceRows)));
    }

    private static boolean isReleaseApkSharingAvailable(Context context) {
        return context != null && context.getResources().getIdentifier(
                "pixelboard_patches_updates_title", "string", context.getPackageName()) != 0;
    }

    private static void showLanguageDialog(GboardPatchesSettingsContract.FeatureHost host) {
        if (host == null) {
            return;
        }
        Context context = host.getContext();
        GboardPatchesSettingsContract.showChoiceDialog(host,
                GboardSettingsText.get(context, R.string.gboard_patches_language_title),
                new String[] {
                        GboardSettingsText.get(context,
                                R.string.gboard_patches_language_system_label),
                        GboardSettingsText.get(context,
                                R.string.gboard_patches_language_english_label)
                },
                new String[] {
                        GboardSettingsLocaleManager.LANGUAGE_SYSTEM,
                        GboardSettingsLocaleManager.LANGUAGE_ENGLISH
                },
                context == null
                        ? GboardSettingsLocaleManager.LANGUAGE_SYSTEM
                        : GboardSettingsLocaleManager.readLanguagePreference(
                                GboardPatchesSettings.preferences(context)),
                "",
                () -> {
                },
                value -> {
                    if (context == null) {
                        return;
                    }
                    GboardSettingsLocaleManager.writeLanguagePreference(context, value);
                    if (context instanceof Activity activity) {
                        activity.recreate();
                    } else {
                        GboardPatchesSettingsContract.refresh(host);
                    }
                });
    }

    private static String currentLanguageLabel(Context context) {
        SharedPreferences preferences = context == null
                ? null
                : GboardPatchesSettings.preferences(context);
        String preference = GboardSettingsLocaleManager.readLanguagePreference(preferences);
        if (GboardSettingsLocaleManager.LANGUAGE_ENGLISH.equals(preference)) {
            return GboardSettingsText.get(context,
                    R.string.gboard_patches_language_english_label);
        }
        return GboardSettingsText.format(context,
                R.string.gboard_patches_language_system_value,
                GboardSettingsText.get(context,
                        R.string.gboard_patches_language_english_label));
    }

    private GboardPatchesSettingsContract.Screen buildFeatureErrorScreen(
            GboardPatchesSettingsContract.Feature feature) {
        String toolbarTitle = feature != null
                ? feature.getEntryTitle()
                : TOOLBAR_TITLE_PATCHES;
        List<GboardPatchesSettingsContract.StatusBlock> statusBlocks =
                new ArrayList<GboardPatchesSettingsContract.StatusBlock>();
        statusBlocks.add(new GboardPatchesSettingsContract.StatusBlock(
                text(R.string.gboard_patches_error_row_title),
                text(R.string.gboard_patches_error_row_summary),
                GboardPatchesSettingsContract.StatusTone.WARNING));
        return new GboardPatchesSettingsContract.Screen(
                toolbarTitle,
                text(R.string.gboard_patches_header_badge),
                text(R.string.gboard_patches_error_header_title),
                text(R.string.gboard_patches_error_header_summary),
                statusBlocks,
                Collections.emptyList());
    }

    private View createRowView(GboardPatchesSettingsContract.Row row) {
        View rowView = createRowContentView(row);
        GboardPatchesSettingsContract.PreviewSpec previewSpec = row.getPreviewSpec();
        if (previewSpec != null && rowView instanceof AccessibleRow accessibleRow) {
            accessibleRow.setPreviewAction(text(R.string.gboard_patches_preview_label),
                    () -> runSafely("show row preview", () -> showPreviewDialog(previewSpec)));
        }
        return rowView;
    }

    private View createRowContentView(GboardPatchesSettingsContract.Row row) {
        if (row instanceof GboardPatchesSettingsContract.ToggleRow toggleRow) {
            return createToggleRow(toggleRow);
        }
        if (row instanceof GboardPatchesSettingsContract.NavigationRow navigationRow) {
            return createNavigationRow(navigationRow);
        }
        if (row instanceof GboardPatchesSettingsContract.SelectorRow selectorRow) {
            return createSelectorRow(selectorRow);
        }
        if (row instanceof GboardPatchesSettingsContract.RadioRow radioRow) {
            return createRadioRow(radioRow);
        }
        if (row instanceof GboardPatchesSettingsContract.DetailRow detailRow) {
            return createDetailRow(detailRow);
        }
        if (row instanceof GboardPatchesSettingsContract.DangerRow dangerRow) {
            return createDangerRow(dangerRow);
        }
        if (row instanceof GboardPatchesSettingsContract.CommandRow commandRow) {
            return createCommandRow(commandRow);
        }
        if (row instanceof GboardPatchesSettingsContract.SwitchRow switchRow) {
            return createToggleRow(new GboardPatchesSettingsContract.ToggleRow(
                    switchRow.getTitle(),
                    switchRow.getSummary(),
                    switchRow.isEnabled(),
                    switchRow.isChecked(),
                    switchRow.getToggleAction(),
                    switchRow.getPreviewSpec()));
        }
        if (row instanceof GboardPatchesSettingsContract.ActionRow actionRow) {
            if (actionRow.shouldShowChevron()) {
                return createNavigationRow(new GboardPatchesSettingsContract.NavigationRow(
                        actionRow.getTitle(),
                        actionRow.getSummary(),
                        null,
                        actionRow.isEnabled(),
                        actionRow.getAction(),
                        actionRow.getPreviewSpec()));
            }
            return createCommandRow(new GboardPatchesSettingsContract.CommandRow(
                    actionRow.getTitle(),
                    actionRow.getSummary(),
                    actionRow.isEnabled(),
                    actionRow.getAction(),
                    actionRow.getPreviewSpec()));
        }
        if (row instanceof GboardPatchesSettingsContract.InfoRow infoRow) {
            return createDetailRow(new GboardPatchesSettingsContract.DetailRow(
                    infoRow.getTitle(),
                    infoRow.getSummary(),
                    infoRow.isEnabled(),
                    isLikelyMonospace(infoRow.getSummary())));
        }
        throw new IllegalArgumentException("Unsupported row type: " + row.getClass().getName());
    }

    private View createToggleRow(GboardPatchesSettingsContract.ToggleRow rowModel) {
        AccessibleRow row = buildBaseRow();
        LinearLayout textColumn = buildRowTextColumn(true);
        TextView titleView = buildRowTitle(rowModel.getTitle());
        TextView summaryView = buildRowSummary(rowModel.getSummary(), false);
        if (rowModel.getBadge() != null && !rowModel.getBadge().isEmpty()) {
            LinearLayout titleContainer = new LinearLayout(this);
            titleContainer.setOrientation(LinearLayout.HORIZONTAL);
            titleContainer.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR1) {
                titleContainer.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
            }
            titleContainer.setLayoutParams(new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT));

            titleView.setLayoutParams(new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT));
            titleContainer.addView(titleView);

            TextView badgeView = buildBetaBadge(rowModel.getBadge());
            LinearLayout.LayoutParams badgeParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            badgeParams.leftMargin = dp(8);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR1) {
                badgeParams.setMarginStart(dp(8));
            }
            titleContainer.addView(badgeView, badgeParams);

            textColumn.addView(titleContainer);
        } else {
            textColumn.addView(titleView);
        }
        textColumn.addView(summaryView);
        LinearLayout toggleSupportLine = buildToggleSupportLine(rowModel);
        if (toggleSupportLine != null) {
            textColumn.addView(toggleSupportLine);
        }

        Switch switchView = new Switch(this);
        switchView.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        switchView.setShowText(false);
        applySwitchTint(switchView);
        switchView.setChecked(rowModel.isChecked());
        switchView.setOnCheckedChangeListener((buttonView, isChecked) -> {
            try {
                backgroundStateExecutor.execute(() -> {
                    try {
                        rowModel.getToggleAction().accept(isChecked);
                    } catch (Throwable throwable) {
                        Log.w(TAG, "Failed to toggle switch row", throwable);
                    }
                    postToDecorView(this::renderCurrentScreenSafely);
                });
            } catch (RejectedExecutionException ignored) {
                // Activity is already tearing down.
            }
        });

        row.addView(textColumn);
        row.addView(switchView);
        row.describeAs(switchView, Switch.class);
        bindSwitchRowState(row, titleView, summaryView, toggleSupportLine, switchView,
                rowModel.isEnabled());
        row.setOnClickListener(view -> {
            if (row.isEnabled()) {
                runSafely("toggle switch row", switchView::toggle);
            }
        });
        return row;
    }

    private View createNavigationRow(GboardPatchesSettingsContract.NavigationRow rowModel) {
        LinearLayout row = buildBaseRow();
        LinearLayout textColumn = buildRowTextColumn(true);
        TextView titleView = buildRowTitle(rowModel.getTitle());
        TextView summaryView = buildRowSummary(rowModel.getSummary(), false);
        textColumn.addView(titleView);
        textColumn.addView(summaryView);
        row.addView(textColumn);
        if (rowModel.getTrailingText() != null && !rowModel.getTrailingText().isEmpty()) {
            row.addView(buildTrailingValue(rowModel.getTrailingText()), trailingLayoutParams(dp(10)));
        }
        View previewButton = buildPreviewButton(rowModel);
        if (previewButton != null) {
            row.addView(previewButton, trailingLayoutParams(dp(10)));
        }
        TextView chevronView = null;
        if (rowModel.shouldShowChevron()) {
            chevronView = buildChevronView();
            row.addView(chevronView);
        }
        bindActionRowState(row, titleView, summaryView, chevronView, rowModel.isEnabled());
        row.setOnClickListener(view -> {
            if (row.isEnabled()) {
                runSafely("handle navigation row", rowModel.getAction());
            }
        });
        return row;
    }

    private View createSelectorRow(GboardPatchesSettingsContract.SelectorRow rowModel) {
        LinearLayout row = buildBaseRow();
        LinearLayout textColumn = buildRowTextColumn(true);
        TextView titleView = buildRowTitle(rowModel.getTitle());
        TextView summaryView = buildRowSummary(rowModel.getSummary(), false);
        textColumn.addView(titleView);
        textColumn.addView(summaryView);
        LinearLayout selectorSupportLine = buildSelectorSupportLine(rowModel);
        if (selectorSupportLine != null) {
            textColumn.addView(selectorSupportLine);
        }
        row.addView(textColumn);
        TextView chevronView = buildChevronView();
        row.addView(chevronView);
        bindSelectorRowState(row, titleView, summaryView, selectorSupportLine, chevronView,
                rowModel.isEnabled());
        row.setOnClickListener(view -> {
            if (row.isEnabled()) {
                runSafely("handle selector row", rowModel.getAction());
            }
        });
        return row;
    }

    private View createRadioRow(GboardPatchesSettingsContract.RadioRow rowModel) {
        AccessibleRow row = buildBaseRow();

        if (rowModel.getIconDrawable() != null) {
            ImageView iconView = new ImageView(this);
            iconView.setImageDrawable(rowModel.getIconDrawable());
            LinearLayout.LayoutParams iconParams = new LinearLayout.LayoutParams(dp(24), dp(24));
            iconParams.rightMargin = dp(16);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR1) {
                iconParams.setMarginEnd(dp(16));
            }
            iconParams.gravity = Gravity.CENTER_VERTICAL;
            row.addView(iconView, iconParams);
        }

        LinearLayout textColumn = buildRowTextColumn(true);
        TextView titleView = buildRowTitle(rowModel.getTitle());
        titleView.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        TextView summaryView = buildRowSummary(rowModel.getSummary(), false);
        textColumn.addView(titleView);
        textColumn.addView(summaryView);
        row.addView(textColumn);

        TextView chevronView = buildChevronView();
        LinearLayout.LayoutParams chevronParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        chevronParams.gravity = Gravity.CENTER_VERTICAL;
        chevronParams.rightMargin = dp(12);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR1) {
            chevronParams.setMarginEnd(dp(12));
        }
        row.addView(chevronView, chevronParams);

        View verticalDivider = new View(this);
        verticalDivider.setBackgroundColor(blendAlpha(palette.textSecondary, 0.25f));
        LinearLayout.LayoutParams vDivParams = new LinearLayout.LayoutParams(dp(1), dp(28));
        vDivParams.gravity = Gravity.CENTER_VERTICAL;
        vDivParams.rightMargin = dp(16);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR1) {
            vDivParams.setMarginEnd(dp(16));
        }
        row.addView(verticalDivider, vDivParams);

        RadioButton radioButton = new RadioButton(this);
        radioButton.setClickable(false);
        radioButton.setFocusable(false);
        ColorStateList radioTint = new ColorStateList(
                new int[][] {
                        new int[] { android.R.attr.state_checked },
                        new int[] { -android.R.attr.state_checked }
                },
                new int[] {
                        palette.accent,
                        blendAlpha(palette.textSecondary, 0.5f)
                });
        radioButton.setButtonTintList(radioTint);
        radioButton.setChecked(rowModel.isChecked());
        LinearLayout.LayoutParams radioParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        radioParams.gravity = Gravity.CENTER_VERTICAL;
        row.addView(radioButton, radioParams);
        row.describeAs(radioButton, RadioButton.class);

        row.setEnabled(rowModel.isEnabled());
        row.setClickable(rowModel.isEnabled());
        titleView.setTextColor(rowModel.isEnabled() ? palette.textPrimary : palette.textDisabled);
        summaryView.setTextColor(rowModel.isEnabled() ? palette.textSecondary : palette.textDisabled);
        chevronView.setAlpha(rowModel.isEnabled() ? 1f : 0.4f);
        verticalDivider.setAlpha(rowModel.isEnabled() ? 1f : 0.4f);
        radioButton.setEnabled(rowModel.isEnabled());
        row.setAlpha(rowModel.isEnabled() ? 1f : 0.6f);

        row.setOnClickListener(view -> {
            if (row.isEnabled() && rowModel.getSelectAction() != null) {
                runSafely("select radio row", rowModel.getSelectAction());
            }
        });

        return row;
    }

    private View createDetailRow(GboardPatchesSettingsContract.DetailRow rowModel) {
        LinearLayout row = buildDetailRowContainer();
        TextView titleView = buildRowTitle(rowModel.getTitle());
        TextView summaryView = buildRowSummary(rowModel.getSummary(), rowModel.isMonospace());
        row.addView(titleView);
        row.addView(summaryView);
        titleView.setTextColor(rowModel.isEnabled() ? palette.textPrimary : palette.textDisabled);
        summaryView.setTextColor(rowModel.isEnabled() ? palette.textSecondary : palette.textDisabled);
        row.setAlpha(rowModel.isEnabled() ? 1f : 0.92f);
        return row;
    }

    private View createCommandRow(GboardPatchesSettingsContract.CommandRow rowModel) {
        AccessibleRow row = buildBaseRow();

        Drawable icon = rowModel.getIconDrawable();
        boolean trailingDownloadButton = false;
        if (icon == null && rowModel instanceof GboardPatchesSettingsContract.PrimaryCommandRow) {
            CharSequence cmdTitle = rowModel.getTitle();
            String titleStr = cmdTitle != null ? cmdTitle.toString() : "";
            if (!rowModel.isAnimating()
                    && (titleStr.startsWith("Update Available")
                            || titleStr.startsWith("Download")
                            || titleStr.startsWith("Install"))) {
                trailingDownloadButton = true;
            } else {
                icon = createSyncIcon(palette.accent);
            }
        }
        ImageView iconView = null;
        if (icon != null) {
            iconView = new ImageView(this);
            iconView.setImageDrawable(icon);
            LinearLayout.LayoutParams iconParams = new LinearLayout.LayoutParams(dp(24), dp(24));
            iconParams.rightMargin = dp(16);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR1) {
                iconParams.setMarginEnd(dp(16));
            }
            iconParams.gravity = Gravity.CENTER_VERTICAL;
            row.addView(iconView, iconParams);

            if (rowModel.isAnimating()) {
                startRowIconAnimation(iconView);
            }
        }

        LinearLayout textColumn = buildRowTextColumn(true);
        TextView titleView = buildRowTitle(rowModel.getTitle());
        TextView summaryView = buildRowSummary(rowModel.getSummary(), false);
        textColumn.addView(titleView);
        textColumn.addView(summaryView);
        row.addView(textColumn);
        View previewButton = buildPreviewButton(rowModel);
        if (previewButton != null) {
            row.addView(previewButton, trailingLayoutParams(dp(10)));
        } else if (trailingDownloadButton) {
            FrameLayout downloadBadge = new FrameLayout(this);
            downloadBadge.setBackground(buildCardDrawable(
                    blendAlpha(palette.accent, 0.12f),
                    0,
                    dp(20)));
            ImageView dlIcon = new ImageView(this);
            dlIcon.setImageDrawable(createDownloadIcon(palette.accent));
            FrameLayout.LayoutParams dlIconParams = new FrameLayout.LayoutParams(dp(22), dp(22));
            dlIconParams.gravity = Gravity.CENTER;
            downloadBadge.addView(dlIcon, dlIconParams);
            LinearLayout.LayoutParams badgeParams = trailingLayoutParams(dp(12));
            badgeParams.width = dp(40);
            badgeParams.height = dp(40);
            row.addView(downloadBadge, badgeParams);
        }
        bindActionRowState(row, titleView, summaryView, null, rowModel.isEnabled());
        if (rowModel.isAnimating()) {
            row.setAlpha(1f);
        }
        if (rowModel instanceof GboardPatchesSettingsContract.PrimaryCommandRow) {
            if (rowModel.isEnabled() || rowModel.isAnimating()) {
                titleView.setTextColor(palette.accent);
                titleView.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            }
        }
        final ImageView finalIconView = iconView;
        row.setOnClickListener(view -> {
            if (row.isEnabled()) {
                if (finalIconView != null) {
                    startRowIconAnimation(finalIconView);
                }
                runSafely("handle command row", rowModel.getAction());
            }
        });
        return row;
    }

    private void startRowIconAnimation(View iconView) {
        if (iconView == null) {
            return;
        }
        ObjectAnimator existing = rowIconAnimators.get(iconView);
        if (existing != null && existing.isRunning()) {
            return;
        }
        if (existing != null) {
            existing.cancel();
        }
        ObjectAnimator animator = ObjectAnimator.ofFloat(iconView, View.ROTATION, 0f, 360f);
        animator.setDuration(1000L);
        animator.setInterpolator(new LinearInterpolator());
        animator.setRepeatCount(ValueAnimator.INFINITE);
        animator.start();
        rowIconAnimators.put(iconView, animator);
    }

    private void stopRowIconAnimations() {
        for (Map.Entry<View, ObjectAnimator> entry : rowIconAnimators.entrySet()) {
            ObjectAnimator animator = entry.getValue();
            if (animator != null) {
                animator.cancel();
            }
            View view = entry.getKey();
            if (view != null) {
                view.setRotation(0f);
            }
        }
        rowIconAnimators.clear();
    }

    private Drawable createDownloadIcon(int color) {
        return new Drawable() {
            private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final Path path = new Path();
            {
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(color);
            }

            @Override
            public void draw(Canvas canvas) {
                Rect bounds = getBounds();
                int width = bounds.width() > 0 ? bounds.width() : dp(24);
                int height = bounds.height() > 0 ? bounds.height() : dp(24);
                canvas.save();
                canvas.translate(bounds.left, bounds.top);
                float scale = Math.min(width, height) / 24f;

                path.reset();
                // Arrow pointing down
                path.moveTo(9f * scale, 3f * scale);
                path.lineTo(15f * scale, 3f * scale);
                path.lineTo(15f * scale, 9f * scale);
                path.lineTo(19f * scale, 9f * scale);
                path.lineTo(12f * scale, 16f * scale);
                path.lineTo(5f * scale, 9f * scale);
                path.lineTo(9f * scale, 9f * scale);
                path.close();
                // Bottom tray bar
                path.moveTo(5f * scale, 18f * scale);
                path.lineTo(19f * scale, 18f * scale);
                path.lineTo(19f * scale, 20f * scale);
                path.lineTo(5f * scale, 20f * scale);
                path.close();

                canvas.drawPath(path, paint);
                canvas.restore();
            }

            @Override
            public int getIntrinsicWidth() {
                return dp(24);
            }

            @Override
            public int getIntrinsicHeight() {
                return dp(24);
            }

            @Override
            public void setAlpha(int alpha) {
                paint.setAlpha(alpha);
            }

            @Override
            public void setColorFilter(ColorFilter colorFilter) {
                paint.setColorFilter(colorFilter);
            }

            @Override
            public int getOpacity() {
                return PixelFormat.TRANSLUCENT;
            }
        };
    }

    private Drawable createSyncIcon(int color) {
        return new Drawable() {
            private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final Path path = new Path();
            {
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(color);
            }

            @Override
            public void draw(Canvas canvas) {
                Rect bounds = getBounds();
                int width = bounds.width() > 0 ? bounds.width() : dp(24);
                int height = bounds.height() > 0 ? bounds.height() : dp(24);
                canvas.save();
                canvas.translate(bounds.left, bounds.top);
                float scale = Math.min(width, height) / 24f;

                path.reset();
                path.moveTo(17.65f * scale, 6.35f * scale);
                path.cubicTo(16.2f * scale, 4.9f * scale, 14.21f * scale, 4f * scale, 12f * scale, 4f * scale);
                path.cubicTo(7.58f * scale, 4f * scale, 4.01f * scale, 7.58f * scale, 4.01f * scale, 12f * scale);
                path.cubicTo(4.01f * scale, 16.42f * scale, 7.58f * scale, 20f * scale, 12f * scale, 20f * scale);
                path.cubicTo(15.73f * scale, 20f * scale, 18.84f * scale, 17.45f * scale, 19.73f * scale, 14f * scale);
                path.lineTo(17.65f * scale, 14f * scale);
                path.cubicTo(16.83f * scale, 16.33f * scale, 14.61f * scale, 18f * scale, 12f * scale, 18f * scale);
                path.cubicTo(8.69f * scale, 18f * scale, 6f * scale, 15.31f * scale, 6f * scale, 12f * scale);
                path.cubicTo(6f * scale, 8.69f * scale, 8.69f * scale, 6f * scale, 12f * scale, 6f * scale);
                path.cubicTo(13.66f * scale, 6f * scale, 15.14f * scale, 6.69f * scale, 16.22f * scale, 7.78f * scale);
                path.lineTo(13f * scale, 11f * scale);
                path.lineTo(20f * scale, 11f * scale);
                path.lineTo(20f * scale, 4f * scale);
                path.close();

                canvas.drawPath(path, paint);
                canvas.restore();
            }

            @Override
            public int getIntrinsicWidth() {
                return dp(24);
            }

            @Override
            public int getIntrinsicHeight() {
                return dp(24);
            }

            @Override
            public void setAlpha(int alpha) {
                paint.setAlpha(alpha);
            }

            @Override
            public void setColorFilter(ColorFilter colorFilter) {
                paint.setColorFilter(colorFilter);
            }

            @Override
            public int getOpacity() {
                return PixelFormat.TRANSLUCENT;
            }
        };
    }

    private View createDangerRow(GboardPatchesSettingsContract.DangerRow rowModel) {
        View row = createCommandRow(rowModel);
        row.setOnClickListener(view -> {
            if (row.isEnabled()) {
                showConfirmDialog(
                        rowModel.getConfirmTitle(),
                        rowModel.getConfirmMessage(),
                        rowModel.getAction());
            }
        });
        return row;
    }

    private View createStatusBlockView(GboardPatchesSettingsContract.StatusBlock block) {
        LinearLayout container = buildSectionContainer(false);
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.START);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR1) {
            card.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        }
        int bgColor = block.getTone() == GboardPatchesSettingsContract.StatusTone.WARNING
                ? toneBackground(block.getTone())
                : palette.surfaceAlt;
        card.setBackground(buildCardDrawable(bgColor, 0, dp(24)));
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            card.setClipToOutline(true);
        }
        LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        cardParams.leftMargin = dp(16);
        cardParams.rightMargin = dp(16);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR1) {
            cardParams.setMarginStart(dp(16));
            cardParams.setMarginEnd(dp(16));
        }
        cardParams.topMargin = dp(8);
        cardParams.bottomMargin = dp(8);
        card.setLayoutParams(cardParams);
        card.setPadding(dp(20), dp(16), dp(20), dp(16));

        TextView titleView = new TextView(this);
        titleView.setText(block.getTitle());
        titleView.setTextColor(palette.textPrimary);
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
        titleView.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        titleView.setGravity(Gravity.START);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR1) {
            titleView.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        }
        if (block.getTone() == GboardPatchesSettingsContract.StatusTone.WARNING) {
            titleView.setContentDescription(
                    text(R.string.gboard_patches_warning_label) + ": " + block.getTitle());
        }
        card.addView(titleView);

        if (block.getSummary() != null && !block.getSummary().isEmpty()) {
            TextView summaryView = new TextView(this);
            summaryView.setText(block.getSummary());
            summaryView.setTextColor(palette.textSecondary);
            summaryView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
            summaryView.setLineSpacing(dp(2), 1.15f);
            summaryView.setGravity(Gravity.START);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR1) {
                summaryView.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
            }
            LinearLayout.LayoutParams summaryParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            summaryParams.topMargin = dp(4);
            card.addView(summaryView, summaryParams);
        }

        container.addView(card);
        return container;
    }

    private View createChangelogSectionView(GboardPatchesSettingsContract.Section section) {
        LinearLayout container = buildSectionContainer(false);

        List<GboardPatchesSettingsContract.Row> items = section.getItems();
        if (items == null || items.isEmpty()) {
            return container;
        }

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.START);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR1) {
            card.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        }
        card.setBackground(buildCardDrawable(
                palette.surfaceAlt,
                0,
                dp(24)));
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            card.setClipToOutline(true);
        }
        LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        cardParams.leftMargin = dp(16);
        cardParams.rightMargin = dp(16);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR1) {
            cardParams.setMarginStart(dp(16));
            cardParams.setMarginEnd(dp(16));
        }
        cardParams.topMargin = dp(4);
        cardParams.bottomMargin = dp(12);
        card.setLayoutParams(cardParams);
        card.setPadding(dp(20), dp(20), dp(20), dp(20));

        // --- 1. HEADER (Normal typography, no accent highlight) ---
        TextView categoryLabel = new TextView(this);
        categoryLabel.setText("WHAT'S NEW");
        categoryLabel.setTextColor(palette.accent);
        categoryLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        categoryLabel.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        categoryLabel.setGravity(Gravity.START);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR1) {
            categoryLabel.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        }
        LinearLayout.LayoutParams catParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        card.addView(categoryLabel, catParams);

        // Main Title (e.g. "PixelBoard v1.3.7")
        TextView titleView = new TextView(this);
        String displayTitle = section.getTitle();
        if (displayTitle == null || displayTitle.isEmpty()) {
            displayTitle = "PixelBoard v1.3.4";
        }
        titleView.setText(displayTitle);
        titleView.setTextColor(palette.textPrimary);
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
        titleView.setTypeface(Typeface.DEFAULT, Typeface.NORMAL);
        titleView.setGravity(Gravity.START);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR1) {
            titleView.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        }
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        titleParams.topMargin = dp(4);
        card.addView(titleView, titleParams);

        // Subtitle / Summary (e.g. "Highlights and improvements in this release")
        String subtitleText = section.getDescription();
        if (subtitleText == null || subtitleText.isEmpty()) {
            subtitleText = "Highlights and key improvements in this release";
        }
        TextView subtitleView = new TextView(this);
        subtitleView.setText(subtitleText);
        subtitleView.setTextColor(palette.textSecondary);
        subtitleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        subtitleView.setLineSpacing(dp(2), 1.15f);
        subtitleView.setGravity(Gravity.START);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR1) {
            subtitleView.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        }
        LinearLayout.LayoutParams subParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        subParams.topMargin = dp(3);
        card.addView(subtitleView, subParams);

        // Subtle Divider Line below the header
        View divider = new View(this);
        divider.setBackgroundColor(palette.windowBackground);
        LinearLayout.LayoutParams divParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(1.5f));
        divParams.topMargin = dp(16);
        divParams.bottomMargin = dp(16);
        card.addView(divider, divParams);

        // --- 2. HIGHLIGHT ITEMS (Clean bold titles and descriptions, no tags) ---
        for (int i = 0; i < items.size(); i++) {
            GboardPatchesSettingsContract.Row item = items.get(i);
            boolean isLast = (i == items.size() - 1);

            if (item instanceof GboardPatchesSettingsContract.CommandRow commandRow) {
                // Action Button at bottom of card
                LinearLayout actionButton = new LinearLayout(this);
                actionButton.setOrientation(LinearLayout.HORIZONTAL);
                actionButton.setGravity(Gravity.CENTER);
                actionButton.setBackground(buildInteractiveButtonDrawable(
                        blendAlpha(palette.accent, 0.12f),
                        0,
                        dp(20)));
                actionButton.setPadding(dp(18), dp(12), dp(18), dp(12));
                actionButton.setClickable(true);
                actionButton.setFocusable(true);
                actionButton.setOnClickListener(v -> {
                    if (commandRow.getAction() != null) {
                        commandRow.getAction().run();
                    }
                });

                TextView label = new TextView(this);
                label.setText(commandRow.getTitle());
                label.setTextColor(palette.accent);
                label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
                label.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
                actionButton.addView(label);

                LinearLayout.LayoutParams btnParams = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
                btnParams.topMargin = dp(6);
                card.addView(actionButton, btnParams);
                continue;
            }

            // Regular Highlight Row with bullet dot
            LinearLayout itemRow = new LinearLayout(this);
            itemRow.setOrientation(LinearLayout.HORIZONTAL);
            itemRow.setGravity(Gravity.START | Gravity.TOP);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR1) {
                itemRow.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
            }
            LinearLayout.LayoutParams itemParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            itemParams.bottomMargin = isLast ? 0 : dp(16);
            itemRow.setLayoutParams(itemParams);

            TextView bulletView = new TextView(this);
            bulletView.setText("•");
            bulletView.setTextColor(palette.textPrimary);
            bulletView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
            bulletView.setTypeface(Typeface.DEFAULT, Typeface.NORMAL);
            LinearLayout.LayoutParams bulletParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR1) {
                bulletParams.setMarginEnd(dp(8));
            } else {
                bulletParams.rightMargin = dp(8);
            }
            itemRow.addView(bulletView, bulletParams);

            LinearLayout itemBlock = new LinearLayout(this);
            itemBlock.setOrientation(LinearLayout.VERTICAL);
            itemBlock.setGravity(Gravity.START);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR1) {
                itemBlock.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
            }
            LinearLayout.LayoutParams blockParams = new LinearLayout.LayoutParams(
                    0,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    1f);
            itemBlock.setLayoutParams(blockParams);

            // Item Title
            String rawTitle = item.getTitle() != null ? item.getTitle().toString() : "";
            String cleanTitle = rawTitle;
            if (cleanTitle.startsWith("[")) {
                int closing = cleanTitle.indexOf(']');
                if (closing > 0) {
                    cleanTitle = cleanTitle.substring(closing + 1).trim();
                }
            }
            TextView itemTitleView = new TextView(this);
            itemTitleView.setText(cleanTitle);
            itemTitleView.setTextColor(palette.textPrimary);
            itemTitleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
            itemTitleView.setTypeface(Typeface.DEFAULT, Typeface.NORMAL);
            itemTitleView.setGravity(Gravity.START);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR1) {
                itemTitleView.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
            }
            LinearLayout.LayoutParams itemTitleParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            itemBlock.addView(itemTitleView, itemTitleParams);

            // Item Summary / Description
            String summary = item.getSummary();
            if (summary != null && !summary.isEmpty()) {
                TextView descView = new TextView(this);
                descView.setText(summary);
                descView.setTextColor(palette.textSecondary);
                descView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
                descView.setLineSpacing(dp(2), 1.15f);
                descView.setGravity(Gravity.START);
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR1) {
                    descView.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
                }
                LinearLayout.LayoutParams descParams = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
                descParams.topMargin = dp(4);
                itemBlock.addView(descView, descParams);
            }

            itemRow.addView(itemBlock);
            card.addView(itemRow);
        }

        container.addView(card);
        return container;
    }

    private View createSectionView(GboardPatchesSettingsContract.Section section) {
        if (section.getStyle() == GboardPatchesSettingsContract.SectionStyle.CHANGELOG) {
            return createChangelogSectionView(section);
        }
        LinearLayout container = buildSectionContainer(
                section.getStyle() == GboardPatchesSettingsContract.SectionStyle.ADVANCED);
        if (section.getTitle() != null && !section.getTitle().isEmpty()) {
            container.addView(buildSectionTitle(section.getTitle()));
        }
        if (section.getDescription() != null && !section.getDescription().isEmpty()) {
            container.addView(buildSectionSummary(section.getDescription(), false));
        }
        List<GboardPatchesSettingsContract.Row> items = section.getItems();
        if (items != null && !items.isEmpty()) {
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setGravity(Gravity.START);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR1) {
                card.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
            }
            card.setBackground(buildCardDrawable(palette.surfaceAlt, 0, dp(24)));
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                card.setClipToOutline(true);
            }
            LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            cardParams.leftMargin = dp(16);
            cardParams.rightMargin = dp(16);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR1) {
                cardParams.setMarginStart(dp(16));
                cardParams.setMarginEnd(dp(16));
            }
            cardParams.topMargin = dp(4);
            cardParams.bottomMargin = dp(12);
            card.setLayoutParams(cardParams);

            boolean first = true;
            for (GboardPatchesSettingsContract.Row item : items) {
                if (!first) {
                    View divider = new View(this);
                    divider.setBackgroundColor(palette.windowBackground);
                    LinearLayout.LayoutParams dividerParams = new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            dp(1.5f));
                    card.addView(divider, dividerParams);
                }
                View rowView = createRowView(item);
                trackAccessibilityFocus(rowView, item.getTitle());
                card.addView(rowView);
                first = false;
            }
            container.addView(card);
        }
        return container;
    }

    private void bindSwitchRowState(LinearLayout row, TextView titleView, TextView summaryView,
            LinearLayout supportLine, Switch switchView, boolean enabled) {
        row.setEnabled(enabled);
        row.setClickable(enabled);
        switchView.setEnabled(enabled);
        titleView.setTextColor(enabled ? palette.textPrimary : palette.textDisabled);
        summaryView.setTextColor(enabled ? palette.textSecondary : palette.textDisabled);
        if (supportLine != null) {
            for (int index = 0; index < supportLine.getChildCount(); index++) {
                View child = supportLine.getChildAt(index);
                child.setEnabled(enabled);
                child.setAlpha(enabled ? 1f : 0.9f);
            }
        }
        row.setAlpha(enabled ? 1f : 0.92f);
    }

    private void applySwitchTint(Switch switchView) {
        switchView.setThumbTintList(null);
        switchView.setTrackTintList(null);
        switchView.setTrackDrawable(new Material3SwitchTrackDrawable());
        switchView.setThumbDrawable(new Material3SwitchThumbDrawable());
        switchView.setSwitchMinWidth(dp(52));
        switchView.setThumbTextPadding(0);
        switchView.setShowText(false);
    }

    private final class Material3SwitchTrackDrawable extends Drawable {
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private boolean isChecked = false;
        private boolean isEnabled = true;

        Material3SwitchTrackDrawable() {
            fillPaint.setStyle(Paint.Style.FILL);
            strokePaint.setStyle(Paint.Style.STROKE);
            strokePaint.setStrokeWidth(dp(2));
        }

        @Override
        public boolean isStateful() {
            return true;
        }

        @Override
        protected boolean onStateChange(int[] state) {
            boolean checked = false;
            boolean enabled = false;
            for (int s : state) {
                if (s == android.R.attr.state_checked) {
                    checked = true;
                }
                if (s == android.R.attr.state_enabled) {
                    enabled = true;
                }
            }
            if (isChecked != checked || isEnabled != enabled) {
                isChecked = checked;
                isEnabled = enabled;
                invalidateSelf();
                return true;
            }
            return false;
        }

        @Override
        public void draw(Canvas canvas) {
            Rect bounds = getBounds();
            float radius = bounds.height() / 2f;
            if (isChecked) {
                fillPaint.setColor(isEnabled ? palette.accent : blendAlpha(palette.accent, 0.38f));
                canvas.drawRoundRect(bounds.left, bounds.top, bounds.right, bounds.bottom, radius, radius, fillPaint);
            } else {
                fillPaint.setColor(isEnabled ? palette.switchTrackUnchecked : blendAlpha(palette.switchTrackUnchecked, 0.38f));
                canvas.drawRoundRect(bounds.left, bounds.top, bounds.right, bounds.bottom, radius, radius, fillPaint);
            }
        }

        @Override
        public int getIntrinsicWidth() {
            return dp(52);
        }

        @Override
        public int getIntrinsicHeight() {
            return dp(32);
        }

        @Override
        public void setAlpha(int alpha) {
            fillPaint.setAlpha(alpha);
            strokePaint.setAlpha(alpha);
        }

        @Override
        public void setColorFilter(ColorFilter colorFilter) {
            fillPaint.setColorFilter(colorFilter);
            strokePaint.setColorFilter(colorFilter);
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }

    private final class Material3SwitchThumbDrawable extends Drawable {
        private final Paint thumbPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint checkPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path checkPath = new Path();
        private boolean isChecked = false;
        private boolean isEnabled = true;

        Material3SwitchThumbDrawable() {
            thumbPaint.setStyle(Paint.Style.FILL);
            checkPaint.setStyle(Paint.Style.STROKE);
            checkPaint.setStrokeCap(Paint.Cap.ROUND);
            checkPaint.setStrokeJoin(Paint.Join.ROUND);
            checkPaint.setStrokeWidth(dp(2.2f));
        }

        @Override
        public boolean isStateful() {
            return true;
        }

        @Override
        protected boolean onStateChange(int[] state) {
            boolean checked = false;
            boolean enabled = false;
            for (int s : state) {
                if (s == android.R.attr.state_checked) {
                    checked = true;
                }
                if (s == android.R.attr.state_enabled) {
                    enabled = true;
                }
            }
            if (isChecked != checked || isEnabled != enabled) {
                isChecked = checked;
                isEnabled = enabled;
                invalidateSelf();
                return true;
            }
            return false;
        }

        @Override
        public void draw(Canvas canvas) {
            Rect bounds = getBounds();
            float cx = bounds.exactCenterX();
            float cy = bounds.exactCenterY();
            float density = getResources().getDisplayMetrics().density;

            if (isChecked) {
                thumbPaint.setColor(isEnabled ? palette.onPrimary : blendAlpha(palette.onPrimary, 0.6f));
                canvas.drawCircle(cx, cy, 12f * density, thumbPaint);

                checkPaint.setColor(isEnabled ? palette.accent : blendAlpha(palette.accent, 0.6f));
                checkPath.reset();
                checkPath.moveTo(cx - (4.2f * density), cy - (0.2f * density));
                checkPath.lineTo(cx - (1.2f * density), cy + (3.0f * density));
                checkPath.lineTo(cx + (4.5f * density), cy - (3.2f * density));
                canvas.drawPath(checkPath, checkPaint);
            } else {
                thumbPaint.setColor(isEnabled ? palette.switchThumbUnchecked : blendAlpha(palette.switchThumbUnchecked, 0.38f));
                canvas.drawCircle(cx, cy, 8f * density, thumbPaint);
            }
        }

        @Override
        public int getIntrinsicWidth() {
            return dp(32);
        }

        @Override
        public int getIntrinsicHeight() {
            return dp(32);
        }

        @Override
        public void setAlpha(int alpha) {
            thumbPaint.setAlpha(alpha);
            checkPaint.setAlpha(alpha);
        }

        @Override
        public void setColorFilter(ColorFilter colorFilter) {
            thumbPaint.setColorFilter(colorFilter);
            checkPaint.setColorFilter(colorFilter);
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }

    private void runSafely(String operationName, Runnable action) {
        try {
            action.run();
        } catch (Throwable throwable) {
            Log.w(TAG, "Failed to " + operationName, throwable);
            renderCurrentScreenSafely();
        }
    }

    private void bindActionRowState(LinearLayout row, TextView titleView, TextView summaryView,
            TextView chevronView, boolean enabled) {
        row.setEnabled(enabled);
        row.setClickable(enabled);
        titleView.setTextColor(enabled ? palette.textPrimary : palette.textDisabled);
        summaryView.setTextColor(enabled ? palette.textSecondary : palette.textDisabled);
        if (chevronView != null) {
            chevronView.setTextColor(enabled ? palette.textSecondary : palette.textDisabled);
        }
        row.setAlpha(enabled ? 1f : 0.92f);
    }

    private void bindSelectorRowState(LinearLayout row, TextView titleView, TextView summaryView,
            LinearLayout supportLine, TextView chevronView, boolean enabled) {
        bindActionRowState(row, titleView, summaryView, chevronView, enabled);
        if (supportLine != null) {
            for (int index = 0; index < supportLine.getChildCount(); index++) {
                View child = supportLine.getChildAt(index);
                child.setEnabled(enabled);
                child.setAlpha(enabled ? 1f : 0.9f);
            }
        }
    }

    private AccessibleRow buildBaseRow() {
        AccessibleRow row = new AccessibleRow(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(64));
        row.setPadding(dp(16), dp(16), dp(16), dp(16));
        row.setBackground(buildRippleDrawable(0));
        row.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        return row;
    }

    private LinearLayout buildDetailRowContainer() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setGravity(Gravity.START);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR1) {
            row.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        }
        row.setPadding(dp(16), dp(16), dp(16), dp(16));
        row.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        return row;
    }

    private LinearLayout buildSectionContainer(boolean advanced) {
        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setGravity(Gravity.START);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR1) {
            container.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        }
        container.setBackground(null);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        params.topMargin = 0;
        container.setLayoutParams(params);
        container.setPadding(0, 0, 0, 0);
        return container;
    }

    private LinearLayout buildRowTextColumn(boolean trailingSpacing) {
        LinearLayout textColumn = new LinearLayout(this);
        textColumn.setOrientation(LinearLayout.VERTICAL);
        textColumn.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR1) {
            textColumn.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        }
        LinearLayout.LayoutParams textParams = new LinearLayout.LayoutParams(
                0,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                1f);
        textParams.gravity = Gravity.CENTER_VERTICAL;
        textColumn.setLayoutParams(textParams);
        int endPadding = trailingSpacing ? dp(16) : 0;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR1) {
            textColumn.setPaddingRelative(0, 0, endPadding, 0);
        } else {
            textColumn.setPadding(0, 0, endPadding, 0);
        }
        return textColumn;
    }

    private TextView buildRowTitle(CharSequence text) {
        TextView titleView = new TextView(this);
        titleView.setTextColor(palette.textPrimary);
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f);
        titleView.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        titleView.setLineSpacing(0f, 1.15f);
        titleView.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR1) {
            titleView.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        }
        titleView.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        titleView.setText(text);
        return titleView;
    }

    private TextView buildRowSummary(String text, boolean monospace) {
        TextView summaryView = new TextView(this);
        summaryView.setTextColor(palette.textSecondary);
        summaryView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        summaryView.setLineSpacing(dp(2), 1.15f);
        summaryView.setGravity(Gravity.START);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR1) {
            summaryView.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        }
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        params.topMargin = dp(4);
        summaryView.setLayoutParams(params);
        summaryView.setText(text);
        summaryView.setVisibility(TextUtils.isEmpty(text) ? View.GONE : View.VISIBLE);
        if (monospace || isLikelyMonospace(text)) {
            summaryView.setTypeface(Typeface.MONOSPACE);
            summaryView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
            summaryView.setLineSpacing(0f, 1.0f);
        }
        return summaryView;
    }

    private TextView buildSectionTitle(String text) {
        TextView titleView = new TextView(this);
        titleView.setText(text);
        titleView.setTextColor(palette.accent);
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        titleView.setTypeface(Typeface.DEFAULT_BOLD);
        titleView.setAllCaps(false);
        titleView.setGravity(Gravity.START);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR1) {
            titleView.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
            titleView.setPaddingRelative(dp(20), dp(16), dp(20), dp(6));
        } else {
            titleView.setPadding(dp(20), dp(16), dp(20), dp(6));
        }
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        titleView.setLayoutParams(params);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            titleView.setAccessibilityHeading(true);
        }
        return titleView;
    }

    private TextView buildSectionSummary(String text, boolean monospace) {
        TextView summaryView = new TextView(this);
        summaryView.setText(text);
        summaryView.setTextColor(palette.textSecondary);
        summaryView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        summaryView.setGravity(Gravity.START);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR1) {
            summaryView.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        }
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        params.leftMargin = dp(20);
        params.rightMargin = dp(20);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR1) {
            params.setMarginStart(dp(20));
            params.setMarginEnd(dp(20));
        }
        params.topMargin = dp(4);
        params.bottomMargin = dp(8);
        summaryView.setLayoutParams(params);
        summaryView.setVisibility(TextUtils.isEmpty(text) ? View.GONE : View.VISIBLE);
        if (monospace || isLikelyMonospace(text)) {
            summaryView.setTypeface(Typeface.MONOSPACE);
            summaryView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        }
        return summaryView;
    }

    private TextView buildTrailingValue(String text) {
        TextView valueView = new TextView(this);
        valueView.setText(text);
        valueView.setTextColor(palette.accent);
        valueView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        valueView.setTypeface(Typeface.DEFAULT_BOLD);
        valueView.setGravity(Gravity.CENTER_VERTICAL);
        return valueView;
    }

    private LinearLayout buildSelectorSupportLine(
            GboardPatchesSettingsContract.SelectorRow rowModel) {
        boolean hasCurrentValue =
                rowModel.getCurrentValue() != null && !rowModel.getCurrentValue().isEmpty();
        View previewButton = buildPreviewButton(rowModel);
        if (!hasCurrentValue && previewButton == null) {
            return null;
        }

        LinearLayout supportLine = new LinearLayout(this);
        supportLine.setOrientation(LinearLayout.HORIZONTAL);
        supportLine.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR1) {
            supportLine.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        }
        supportLine.setBaselineAligned(false);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        params.topMargin = dp(4);
        supportLine.setLayoutParams(params);

        if (hasCurrentValue) {
            TextView currentValueChip = buildCurrentValueChip(rowModel.getCurrentValue());
            currentValueChip.setContentDescription(
                    text(R.string.gboard_patches_current_value_label) + ": "
                            + rowModel.getCurrentValue());
            supportLine.addView(currentValueChip, supportChipLayoutParams(0));
        }
        if (previewButton != null) {
            supportLine.addView(previewButton, supportChipLayoutParams(hasCurrentValue ? dp(8) : 0));
        }
        return supportLine;
    }

    private LinearLayout buildToggleSupportLine(
            GboardPatchesSettingsContract.ToggleRow rowModel) {
        View previewButton = buildPreviewButton(rowModel);
        if (previewButton == null) {
            return null;
        }

        LinearLayout supportLine = new LinearLayout(this);
        supportLine.setOrientation(LinearLayout.HORIZONTAL);
        supportLine.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR1) {
            supportLine.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        }
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        params.topMargin = dp(10);
        supportLine.setLayoutParams(params);
        supportLine.addView(previewButton);
        return supportLine;
    }

    private TextView buildSupportLineLabel(String text) {
        TextView labelView = new TextView(this);
        labelView.setText(text);
        labelView.setTextColor(palette.textSecondary);
        labelView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        labelView.setTypeface(Typeface.DEFAULT_BOLD);
        labelView.setAllCaps(true);
        labelView.setGravity(Gravity.START);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR1) {
            labelView.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        }
        return labelView;
    }

    private TextView buildCurrentValueChip(String text) {
        TextView chipView = new TextView(this);
        chipView.setText(text);
        chipView.setTextColor(palette.accent);
        chipView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        chipView.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        chipView.setMaxLines(1);
        chipView.setEllipsize(TextUtils.TruncateAt.END);
        chipView.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR1) {
            chipView.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        }
        chipView.setPadding(0, 0, 0, 0);
        return chipView;
    }

    private TextView buildBetaBadge(String text) {
        TextView badgeView = new TextView(this);
        badgeView.setText(text);
        badgeView.setTextColor(palette.accent);
        badgeView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
        badgeView.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        badgeView.setAllCaps(true);
        badgeView.setPadding(dp(6), dp(2), dp(6), dp(2));
        badgeView.setGravity(Gravity.CENTER);
        badgeView.setBackground(buildCardDrawable(palette.infoContainer, palette.surfaceStroke, dp(4)));
        return badgeView;
    }

    private TextView buildChevronView() {
        TextView chevronView = new TextView(this);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR1
                && getResources().getConfiguration().getLayoutDirection() == View.LAYOUT_DIRECTION_RTL) {
            chevronView.setText("\u2039");
        } else {
            chevronView.setText("\u203a");
        }
        chevronView.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        chevronView.setTextColor(palette.textSecondary);
        chevronView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f);
        chevronView.setTypeface(Typeface.DEFAULT_BOLD);
        chevronView.setGravity(Gravity.CENTER_VERTICAL);
        return chevronView;
    }

    private View buildPreviewButton(GboardPatchesSettingsContract.Row rowModel) {
        GboardPatchesSettingsContract.PreviewSpec previewSpec = rowModel.getPreviewSpec();
        if (previewSpec == null) {
            return null;
        }
        TextView previewButton = new TextView(this);
        previewButton.setText(text(R.string.gboard_patches_preview_label));
        previewButton.setTextColor(palette.accent);
        previewButton.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        previewButton.setTypeface(Typeface.DEFAULT_BOLD);
        previewButton.setPadding(dp(10), dp(6), dp(10), dp(6));
        previewButton.setBackground(buildChipDrawable(palette.infoContainer, palette.surfaceStroke));
        previewButton.setOnClickListener(view ->
                runSafely("show row preview", () -> showPreviewDialog(previewSpec)));
        previewButton.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return previewButton;
    }

    private LinearLayout.LayoutParams trailingLayoutParams(int rightMargin) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        params.rightMargin = rightMargin;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR1) {
            params.setMarginEnd(rightMargin);
        }
        return params;
    }

    private LinearLayout.LayoutParams supportChipLayoutParams(int leftMargin) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        params.leftMargin = leftMargin;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR1) {
            params.setMarginStart(leftMargin);
        }
        return params;
    }

    private boolean isLikelyMonospace(String summaryText) {
        return summaryText != null
                && summaryText.contains("\n")
                && (summaryText.contains("|--")
                || summaryText.contains("`--")
                || summaryText.contains("├─")
                || summaryText.contains("└─")
                || summaryText.contains("\n  |")
                || summaryText.startsWith("[PC]")
                || summaryText.startsWith("[This device]")
                || summaryText.startsWith("http://")
                || summaryText.startsWith("https://"));
    }

    private int toneBackground(GboardPatchesSettingsContract.StatusTone tone) {
        if (tone == GboardPatchesSettingsContract.StatusTone.WARNING) {
            return palette.warningContainer;
        }
        if (tone == GboardPatchesSettingsContract.StatusTone.INFO) {
            return palette.infoContainer;
        }
        return palette.surfaceAlt;
    }

    private Drawable buildChipDrawable(int fillColor, int strokeColor) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(fillColor);
        drawable.setCornerRadius(dp(999));
        drawable.setStroke(dp(1), strokeColor);
        return drawable;
    }

    private void showConfirmDialog(String title, String message, Runnable confirmAction) {
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(title)
                .setMessage(message)
                .setPositiveButton(text(R.string.gboard_patches_confirm_action),
                        (dialogInterface, which) ->
                        runSafely("confirm settings action", confirmAction))
                .setNegativeButton(
                        text(R.string.gboard_patches_dialog_cancel),
                        null)
                .create();
        dialog.setOnDismissListener(ignored -> onManagedDialogDismissed());
        try {
            dialog.show();
            onManagedDialogShown();
            tintDialogButtons(dialog);
        } catch (Throwable throwable) {
            Log.w(TAG, "Failed to show confirmation dialog", throwable);
        }
    }

    private void tintDialogButtons(AlertDialog dialog) {
        if (dialog == null) {
            return;
        }
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(
                    buildCardDrawable(palette.surfaceAlt, palette.surfaceStroke, dp(28)));
        }
        if (dialog.getListView() != null) {
            ListView listView = dialog.getListView();
            listView.setDivider(null);
            listView.setSelector(buildRippleDrawable(dp(16)));
            listView.setOverScrollMode(View.OVER_SCROLL_NEVER);
            ColorStateList radioTint = new ColorStateList(
                    new int[][] {
                            new int[] { android.R.attr.state_checked },
                            new int[] { -android.R.attr.state_checked }
                    },
                    new int[] {
                            palette.accent,
                            blendAlpha(palette.textSecondary, 0.6f)
                    });
            listView.setOnHierarchyChangeListener(new ViewGroup.OnHierarchyChangeListener() {
                @Override
                public void onChildViewAdded(View parent, View child) {
                    if (child instanceof CheckedTextView) {
                        CheckedTextView checkedView = (CheckedTextView) child;
                        checkedView.setTextColor(palette.textPrimary);
                        checkedView.setCheckMarkTintList(radioTint);
                    }
                }

                @Override
                public void onChildViewRemoved(View parent, View child) {
                }
            });
            for (int i = 0; i < listView.getChildCount(); i++) {
                View child = listView.getChildAt(i);
                if (child instanceof CheckedTextView) {
                    CheckedTextView checkedView = (CheckedTextView) child;
                    checkedView.setTextColor(palette.textPrimary);
                    checkedView.setCheckMarkTintList(radioTint);
                }
            }
        }
        try {
            int titleId = getResources().getIdentifier("alertTitle", "id", "android");
            if (titleId != 0) {
                TextView titleView = dialog.findViewById(titleId);
                if (titleView != null) {
                    titleView.setTextColor(palette.textPrimary);
                }
            }
            TextView messageView = dialog.findViewById(android.R.id.message);
            if (messageView != null) {
                messageView.setTextColor(palette.textSecondary);
            }
        } catch (Throwable ignored) {
        }
        TextView positiveButton = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
        if (positiveButton != null) {
            positiveButton.setTextColor(palette.accent);
        }
        TextView negativeButton = dialog.getButton(AlertDialog.BUTTON_NEGATIVE);
        if (negativeButton != null) {
            negativeButton.setTextColor(palette.accent);
        }
        TextView neutralButton = dialog.getButton(AlertDialog.BUTTON_NEUTRAL);
        if (neutralButton != null) {
            neutralButton.setTextColor(palette.accent);
        }
    }

    private int parsePositiveInteger(String value) {
        if (value == null) {
            return -1;
        }
        try {
            int parsed = Integer.parseInt(value.trim());
            return parsed > 0 ? parsed : -1;
        } catch (NumberFormatException ignored) {
            return -1;
        }
    }

    private int resolveCheckedIndex(String[] values, String currentValue) {
        for (int i = 0; i < values.length; i++) {
            if (values[i].equals(currentValue)) {
                return i;
            }
        }
        return -1;
    }

    private Drawable buildCardDrawable(int fillColor, int strokeColor, int radiusDp) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(fillColor);
        drawable.setCornerRadius(radiusDp);
        if (strokeColor != 0) {
            drawable.setStroke(dp(1), strokeColor);
        }
        return drawable;
    }

    private Drawable buildRippleDrawable(int radiusDp) {
        GradientDrawable mask = new GradientDrawable();
        mask.setColor(Color.WHITE);
        mask.setCornerRadius(radiusDp);
        return new RippleDrawable(
                ColorStateList.valueOf(palette.pressedOverlay),
                null,
                mask);
    }

    private Drawable buildInteractiveButtonDrawable(int fillColor, int strokeColor, int radiusDp) {
        GradientDrawable content = new GradientDrawable();
        content.setColor(fillColor);
        content.setCornerRadius(radiusDp);
        if (strokeColor != 0) {
            content.setStroke(dp(1), strokeColor);
        }
        GradientDrawable mask = new GradientDrawable();
        mask.setColor(Color.WHITE);
        mask.setCornerRadius(radiusDp);
        return new RippleDrawable(
                ColorStateList.valueOf(palette.pressedOverlay),
                content,
                mask);
    }

    private static int blendAlpha(int color, float alphaFraction) {
        int alpha = Math.round(Color.alpha(color) * alphaFraction);
        return Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color));
    }

    private String text(int resId) {
        return GboardSettingsText.get(this, resId);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    /**
     * A settings row that TalkBack reads as a single control. When it holds a switch or radio
     * button, the row takes that control's role and checked state and the control itself is
     * hidden, so TalkBack has one stop that says "on" or "off" instead of an unlabelled second
     * stop. A row with a preview offers it in the TalkBack actions menu.
     */
    private static final class AccessibleRow extends LinearLayout {
        // Any id that is not a platform action id works for a custom action.
        private static final int ACTION_PREVIEW = 0x50420001;

        private CompoundButton stateControl;
        private CharSequence accessibilityClassName;
        private CharSequence previewLabel;
        private Runnable previewAction;

        AccessibleRow(Context context) {
            super(context);
        }

        void describeAs(CompoundButton control, Class<?> role) {
            stateControl = control;
            accessibilityClassName = role.getName();
            control.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        void setPreviewAction(CharSequence label, Runnable action) {
            previewLabel = label;
            previewAction = action;
        }

        @Override
        public CharSequence getAccessibilityClassName() {
            return accessibilityClassName != null
                    ? accessibilityClassName
                    : super.getAccessibilityClassName();
        }

        @Override
        public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
            super.onInitializeAccessibilityNodeInfo(info);
            if (stateControl != null) {
                info.setCheckable(true);
                info.setChecked(stateControl.isChecked());
            }
            if (previewAction != null && isEnabled()) {
                info.addAction(new AccessibilityNodeInfo.AccessibilityAction(
                        ACTION_PREVIEW, previewLabel));
            }
        }

        @Override
        public void onInitializeAccessibilityEvent(AccessibilityEvent event) {
            super.onInitializeAccessibilityEvent(event);
            if (stateControl != null) {
                event.setChecked(stateControl.isChecked());
            }
        }

        @Override
        public boolean performAccessibilityAction(int action, Bundle arguments) {
            if (action == ACTION_PREVIEW && previewAction != null && isEnabled()) {
                previewAction.run();
                return true;
            }
            return super.performAccessibilityAction(action, arguments);
        }
    }

    private static final class PendingTextDocumentWrite {
        final String text;
        final Runnable completionAction;

        PendingTextDocumentWrite(String text, Runnable completionAction) {
            this.text = text;
            this.completionAction = completionAction;
        }
    }

    private static final class PendingBinaryDocumentWrite {
        final byte[] data;
        final Runnable completionAction;

        PendingBinaryDocumentWrite(byte[] data, Runnable completionAction) {
            this.data = data;
            this.completionAction = completionAction;
        }
    }

    private static final class Palette {
        final int windowBackground;
        final int surface;
        final int surfaceAlt;
        final int surfaceStroke;
        final int infoContainer;
        final int warningContainer;
        final int advancedContainer;
        final int textPrimary;
        final int textSecondary;
        final int textDisabled;
        final int accent;
        final int pressedOverlay;
        final int onPrimary;
        final int switchTrackUnchecked;
        final int switchThumbUnchecked;
        final int backButtonBackground;

        Palette(int windowBackground, int surface, int surfaceAlt, int surfaceStroke,
                int infoContainer, int warningContainer, int advancedContainer, int textPrimary,
                int textSecondary, int textDisabled, int accent, int pressedOverlay,
                int onPrimary, int switchTrackUnchecked, int switchThumbUnchecked,
                int backButtonBackground) {
            this.windowBackground = windowBackground;
            this.surface = surface;
            this.surfaceAlt = surfaceAlt;
            this.surfaceStroke = surfaceStroke;
            this.infoContainer = infoContainer;
            this.warningContainer = warningContainer;
            this.advancedContainer = advancedContainer;
            this.textPrimary = textPrimary;
            this.textSecondary = textSecondary;
            this.textDisabled = textDisabled;
            this.accent = accent;
            this.pressedOverlay = pressedOverlay;
            this.onPrimary = onPrimary;
            this.switchTrackUnchecked = switchTrackUnchecked;
            this.switchThumbUnchecked = switchThumbUnchecked;
            this.backButtonBackground = backButtonBackground;
        }

        Palette(int windowBackground, int surface, int surfaceAlt, int surfaceStroke,
                int infoContainer, int warningContainer, int advancedContainer, int textPrimary,
                int textSecondary, int textDisabled, int accent, int pressedOverlay) {
            this(windowBackground, surface, surfaceAlt, surfaceStroke,
                    infoContainer, warningContainer, advancedContainer, textPrimary,
                    textSecondary, textDisabled, accent, pressedOverlay,
                    accent, surfaceAlt, textSecondary, surfaceAlt);
        }

        static Palette forConfiguration(Configuration configuration) {
            return forContext(null, configuration);
        }

        static Palette forContext(Context context, Configuration configuration) {
            boolean nightMode = (configuration.uiMode & Configuration.UI_MODE_NIGHT_MASK)
                    == Configuration.UI_MODE_NIGHT_YES;

            if (context != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                try {
                    int windowBackground;
                    int surface;
                    int surfaceAlt;
                    int surfaceStroke = 0;
                    int infoContainer;
                    int warningContainer;
                    int advancedContainer;
                    int textPrimary;
                    int textSecondary;
                    int textDisabled;
                    int accent;
                    int pressedOverlay;
                    int onPrimary;
                    int switchTrackUnchecked;
                    int switchThumbUnchecked;
                    int backButtonBackground;

                    if (nightMode) {
                        windowBackground = resolveSystemColor(context, "system_surface_container_dark",
                                resolveThemeColor(context, android.R.attr.colorBackground,
                                        resolveSystemColor(context, "system_accent1_900",
                                                context.getColor(android.R.color.system_neutral1_900))));
                        surfaceAlt = resolveSystemColor(context, "system_surface_bright_dark",
                                resolveSystemColor(context, "system_surface_container_dark",
                                        resolveSystemColor(context, "system_accent1_800",
                                                context.getColor(android.R.color.system_neutral1_800))));
                        surface = surfaceAlt;
                        accent = resolveSystemColor(context, "system_primary_dark",
                                resolveThemeColor(context, android.R.attr.colorAccent,
                                        resolveThemeColor(context, android.R.attr.colorPrimary,
                                                context.getColor(android.R.color.system_accent1_200))));
                        textPrimary = resolveThemeColor(context, android.R.attr.textColorPrimary,
                                resolveSystemColor(context, "system_on_surface_dark",
                                        context.getColor(android.R.color.system_neutral1_100)));
                        textSecondary = resolveThemeColor(context, android.R.attr.textColorSecondary,
                                resolveSystemColor(context, "system_on_surface_variant_dark",
                                        context.getColor(android.R.color.system_neutral2_200)));
                        textDisabled = blendAlpha(textSecondary, 0.45f);
                        onPrimary = resolveSystemColor(context, "system_on_primary_dark",
                                resolveAttrByName(context, "materialColorOnPrimary",
                                        Color.parseColor("#002D64")));
                        switchTrackUnchecked = resolveSystemColor(context, "system_surface_container_highest_dark",
                                resolveSystemColor(context, "system_neutral2_800",
                                        Color.parseColor("#122256")));
                        switchThumbUnchecked = resolveSystemColor(context, "system_outline_dark",
                                resolveSystemColor(context, "system_neutral2_700",
                                        Color.parseColor("#6A749D")));
                        backButtonBackground = resolveSystemColor(context, "system_surface_container_highest_dark",
                                resolveSystemColor(context, "system_accent1_800",
                                        Color.parseColor("#122256")));
                        infoContainer = resolveSystemColor(context, "system_accent1_800",
                                context.getColor(android.R.color.system_accent1_800));
                        warningContainer = Color.parseColor("#3F2D16");
                        advancedContainer = surfaceAlt;
                        pressedOverlay = blendAlpha(accent, 0.15f);
                    } else {
                        windowBackground = resolveSystemColor(context, "system_surface_container_light",
                                resolveThemeColor(context, android.R.attr.colorBackground,
                                        context.getColor(android.R.color.system_neutral1_50)));
                        surfaceAlt = resolveSystemColor(context, "system_surface_bright_light",
                                resolveSystemColor(context, "system_surface_container_lowest_light",
                                        Color.WHITE));
                        surface = Color.WHITE;
                        accent = resolveSystemColor(context, "system_primary_light",
                                resolveThemeColor(context, android.R.attr.colorAccent,
                                        resolveThemeColor(context, android.R.attr.colorPrimary,
                                                context.getColor(android.R.color.system_accent1_600))));
                        textPrimary = resolveThemeColor(context, android.R.attr.textColorPrimary,
                                resolveSystemColor(context, "system_on_surface_light",
                                        context.getColor(android.R.color.system_neutral1_900)));
                        textSecondary = resolveThemeColor(context, android.R.attr.textColorSecondary,
                                resolveSystemColor(context, "system_on_surface_variant_light",
                                        context.getColor(android.R.color.system_neutral2_700)));
                        textDisabled = blendAlpha(textSecondary, 0.45f);
                        onPrimary = resolveSystemColor(context, "system_on_primary_light",
                                resolveAttrByName(context, "materialColorOnPrimary",
                                        Color.WHITE));
                        switchTrackUnchecked = resolveSystemColor(context, "system_surface_container_highest_light",
                                resolveSystemColor(context, "system_neutral2_200",
                                        Color.parseColor("#D5DBFF")));
                        switchThumbUnchecked = resolveSystemColor(context, "system_outline_light",
                                resolveSystemColor(context, "system_neutral2_500",
                                        Color.parseColor("#717B9B")));
                        backButtonBackground = resolveSystemColor(context, "system_surface_container_high_light",
                                resolveSystemColor(context, "system_neutral1_100",
                                        Color.parseColor("#DCE1FF")));
                        infoContainer = resolveSystemColor(context, "system_accent1_100",
                                context.getColor(android.R.color.system_accent1_100));
                        warningContainer = Color.parseColor("#FEF3C7");
                        advancedContainer = Color.WHITE;
                        pressedOverlay = blendAlpha(accent, 0.15f);
                    }

                    return new Palette(
                            windowBackground, surface, surfaceAlt, surfaceStroke,
                            infoContainer, warningContainer, advancedContainer,
                            textPrimary, textSecondary, textDisabled, accent, pressedOverlay,
                            onPrimary, switchTrackUnchecked, switchThumbUnchecked, backButtonBackground);
                } catch (Throwable ignored) {
                }
            }

            if (context != null) {
                try {
                    int themeBg = resolveThemeColor(context, android.R.attr.colorBackground,
                            nightMode ? Color.parseColor("#081642") : Color.parseColor("#FEF7FF"));
                    int themePrimary = resolveThemeColor(context, android.R.attr.colorAccent,
                            resolveThemeColor(context, android.R.attr.colorPrimary,
                                    nightMode ? Color.parseColor("#83AEFF") : Color.parseColor("#0058B9")));
                    int themeTextPri = resolveThemeColor(context, android.R.attr.textColorPrimary,
                            nightMode ? Color.parseColor("#E0E4FF") : Color.parseColor("#1D1B20"));
                    int themeTextSec = resolveThemeColor(context, android.R.attr.textColorSecondary,
                            nightMode ? Color.parseColor("#A0A9D5") : Color.parseColor("#505A81"));

                    return new Palette(
                            themeBg,
                            nightMode ? themeBg : Color.WHITE,
                            nightMode ? Color.parseColor("#172860") : Color.WHITE,
                            0,
                            nightMode ? Color.parseColor("#1B2F59") : Color.parseColor("#D9E2FF"),
                            nightMode ? Color.parseColor("#3F2D16") : Color.parseColor("#FEF3C7"),
                            nightMode ? Color.parseColor("#172860") : Color.WHITE,
                            themeTextPri,
                            themeTextSec,
                            blendAlpha(themeTextSec, 0.45f),
                            themePrimary,
                            blendAlpha(themePrimary, 0.15f),
                            nightMode ? Color.parseColor("#002D64") : Color.WHITE,
                            nightMode ? Color.parseColor("#122256") : Color.parseColor("#D5DBFF"),
                            nightMode ? Color.parseColor("#6A749D") : Color.parseColor("#717B9B"),
                            nightMode ? Color.parseColor("#122256") : Color.parseColor("#DCE1FF"));
                } catch (Throwable ignored) {
                }
            }

            if (nightMode) {
                return new Palette(
                        Color.parseColor("#081642"),
                        Color.parseColor("#081642"),
                        Color.parseColor("#172860"),
                        0,
                        Color.parseColor("#1B2F59"),
                        Color.parseColor("#3F2D16"),
                        Color.parseColor("#172860"),
                        Color.parseColor("#E0E4FF"),
                        Color.parseColor("#A0A9D5"),
                        Color.parseColor("#546190"),
                        Color.parseColor("#83AEFF"),
                        Color.parseColor("#3383AEFF"),
                        Color.parseColor("#002D64"),
                        Color.parseColor("#122256"),
                        Color.parseColor("#6A749D"),
                        Color.parseColor("#122256"));
            }
            return new Palette(
                    Color.parseColor("#E4E7FF"),
                    Color.WHITE,
                    Color.WHITE,
                    0,
                    Color.parseColor("#D9E2FF"),
                    Color.parseColor("#FEF3C7"),
                    Color.WHITE,
                    Color.parseColor("#232D51"),
                    Color.parseColor("#505A81"),
                    Color.parseColor("#717B9B"),
                    Color.parseColor("#0058B9"),
                    Color.parseColor("#1F0058B9"),
                    Color.WHITE,
                    Color.parseColor("#D5DBFF"),
                    Color.parseColor("#717B9B"),
                    Color.parseColor("#DCE1FF"));
        }

        private static int resolveSystemColor(Context context, String name, int fallback) {
            if (context == null) {
                return fallback;
            }
            try {
                int id = context.getResources().getIdentifier(name, "color", "android");
                if (id != 0) {
                    return context.getColor(id);
                }
            } catch (Throwable ignored) {
            }
            return fallback;
        }

        private static int resolveAttrByName(Context context, String name, int fallback) {
            if (context == null) {
                return fallback;
            }
            try {
                int id = context.getResources().getIdentifier(name, "attr", context.getPackageName());
                if (id == 0) {
                    id = context.getResources().getIdentifier(name, "attr", "android");
                }
                if (id != 0) {
                    return resolveThemeColor(context, id, fallback);
                }
            } catch (Throwable ignored) {
            }
            return fallback;
        }

        private static int resolveThemeColor(Context context, int attrId, int fallback) {
            if (context == null) {
                return fallback;
            }
            TypedValue typedValue = new TypedValue();
            if (context.getTheme().resolveAttribute(attrId, typedValue, true)) {
                if (typedValue.type >= TypedValue.TYPE_FIRST_COLOR_INT
                        && typedValue.type <= TypedValue.TYPE_LAST_COLOR_INT) {
                    return typedValue.data;
                }
                if (typedValue.resourceId != 0) {
                    try {
                        return context.getColor(typedValue.resourceId);
                    } catch (Throwable ignored) {
                    }
                }
            }
            return fallback;
        }
    }
}

