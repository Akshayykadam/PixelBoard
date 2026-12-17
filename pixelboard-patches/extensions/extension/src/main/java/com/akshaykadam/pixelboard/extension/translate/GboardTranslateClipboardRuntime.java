package com.akshaykadam.pixelboard.extension.translate;

import android.content.ClipData;
import android.content.ClipDescription;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.PersistableBundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.PopupWindow;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.akshaykadam.pixelboard.extension.R;
import com.akshaykadam.pixelboard.extension.settings.GboardSettingsText;

import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.WeakHashMap;

/** Keeps translations of copied text in the keyboard until the user inserts the result. */
public final class GboardTranslateClipboardRuntime {
    private static final String SENSITIVE_COMPAT = "android.content.extra.IS_SENSITIVE";
    private static final WeakHashMap<Object, Boolean> clipboardAllowed = new WeakHashMap<>();
    private static final WeakHashMap<Object, Session> sessions = new WeakHashMap<>();
    private static final WeakHashMap<Object, Session> keyboardSessions = new WeakHashMap<>();

    private static final String PREFS = "pixelboard_translate_clipboard";
    private static final String PREF_LAST_CLIP = "last_auto_loaded";
    private static String lastClipId;

    private GboardTranslateClipboardRuntime() {}

    public static void setEditorInfo(Object keyboard, EditorInfo editorInfo) {
        boolean allowed = editorInfo != null && allowsClipboard(editorInfo.inputType);
        clipboardAllowed.put(keyboard, allowed);
        if (!allowed) {
            onClose(keyboard);
        }
    }

    static boolean allowsClipboard(int inputType) {
        int type = inputType & InputType.TYPE_MASK_CLASS;
        int variation = inputType & InputType.TYPE_MASK_VARIATION;
        if (type == InputType.TYPE_CLASS_TEXT) {
            return variation != InputType.TYPE_TEXT_VARIATION_PASSWORD
                    && variation != InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                    && variation != InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD;
        }
        return false;
    }

    public static void onOpen(Object extension, Object keyboard, String commitMethod) {
        try {
            EditText editor = getTranslationEditor(keyboard);
            Session previous = sessions.get(extension);
            if (previous != null && !previous.closed && previous.editor.get() == editor) {
                return;
            }
            if (previous != null) {
                sessions.remove(extension);
                previous.close();
            }
            if (editor == null || !Boolean.TRUE.equals(clipboardAllowed.get(keyboard))) {
                return;
            }
            Method commit = extension.getClass().getDeclaredMethod(commitMethod, CharSequence.class);
            commit.setAccessible(true);
            Session session = new Session(extension, editor, commit);
            sessions.put(extension, session);
            keyboardSessions.put(keyboard, session);
            editor.post(() -> {
                if (session.closed || sessions.get(extension) != session || !editor.isAttachedToWindow()
                        || !editor.isActivated() || editor.length() != 0) {
                    return;
                }
                Context context = editor.getContext();
                ClipData data = primaryClip(context);
                String clip = plainText(data);
                if (clip == null) {
                    return;
                }
                String id = clipId(data, clip);
                if (!id.equals(lastAutoLoaded(context)) && session.begin(editor, clip)) {
                    rememberAutoLoaded(context, id);
                }
            });
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            // A mismatched native binding leaves manual translation available.
        }
    }

    public static void onClose(Object keyboard) {
        Session session = keyboardSessions.remove(keyboard);
        if (session != null) {
            // Keep suppressing late native callbacks until Translate is opened again.
            session.close();
        }
    }

    private static EditText getTranslationEditor(Object keyboard) throws IllegalAccessException {
        for (Field field : keyboard.getClass().getDeclaredFields()) {
            if (EditText.class.isAssignableFrom(field.getType())) {
                field.setAccessible(true);
                return (EditText) field.get(keyboard);
            }
        }
        return null;
    }

    private static String clipboardText(Context context) {
        return plainText(primaryClip(context));
    }

    private static ClipData primaryClip(Context context) {
        try {
            ClipboardManager manager = context.getSystemService(ClipboardManager.class);
            return manager == null ? null : manager.getPrimaryClip();
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    /** Identifies one copy action; copying the same text again gives a new timestamp. */
    private static String clipId(ClipData clip, String text) {
        long copiedAt = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? clip.getDescription().getTimestamp() : 0;
        return copiedAt > 0 ? "t" + copiedAt : "h" + text.hashCode();
    }

    private static String lastAutoLoaded(Context context) {
        try {
            return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                    .getString(PREF_LAST_CLIP, lastClipId);
        } catch (RuntimeException ignored) {
            return lastClipId; // Storage is locked before the first unlock.
        }
    }

    private static void rememberAutoLoaded(Context context, String id) {
        lastClipId = id;
        try {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                    .edit().putString(PREF_LAST_CLIP, id).apply();
        } catch (RuntimeException ignored) {
            // The in-memory value still covers this keyboard process.
        }
    }

    static String plainText(ClipData clip) {
        if (clip == null || clip.getItemCount() == 0) {
            return null;
        }
        ClipDescription description = clip.getDescription();
        PersistableBundle extras = description.getExtras();
        if ((!description.hasMimeType(ClipDescription.MIMETYPE_TEXT_PLAIN)
                && !description.hasMimeType(ClipDescription.MIMETYPE_TEXT_HTML))
                || (extras != null && extras.getBoolean(SENSITIVE_COMPAT))) {
            return null;
        }
        CharSequence text = clip.getItemAt(0).getText();
        String value = text == null ? null : text.toString();
        return value == null || value.trim().isEmpty() ? null : value;
    }

    public static Object previewReceiver(Object extension, CharSequence result) {
        Session session = sessions.get(extension);
        if (session == null || !session.clipboardMode) {
            return extension;
        }
        session.showResult(result);
        return null;
    }

    public static Object commitReceiver(Object extension) {
        Session session = sessions.get(extension);
        return session == null || !session.clipboardMode || session.inserting ? extension : null;
    }

    private static final class Session implements TextWatcher, View.OnAttachStateChangeListener {
        private final WeakReference<Object> extension;
        private final WeakReference<EditText> editor;
        private final Method commit;
        private final Runnable timeout = this::showUnavailable;
        private PopupWindow popup;
        private TextView resultLabel;
        private Button insertButton;
        private String result;
        private boolean clipboardMode;
        private boolean inserting;
        private boolean closed;

        Session(Object extension, EditText editor, Method commit) {
            this.extension = new WeakReference<>(extension);
            this.editor = new WeakReference<>(editor);
            this.commit = commit;
        }

        boolean begin(EditText field, String clip) {
            if (!createPopup(field)) {
                return false;
            }
            clipboardMode = true;
            field.addTextChangedListener(this);
            field.addOnAttachStateChangeListener(this);
            loadText(field, clip);
            return true;
        }

        void loadText(EditText field, String text) {
            if (!text.contentEquals(field.getText())) {
                field.setText(text);
                field.setSelection(field.length());
            }
        }

        void showResult(CharSequence text) {
            EditText field = editor.get();
            if (closed || field == null || !field.isAttachedToWindow() || !field.isActivated()
                    || field.length() == 0 || text == null || text.length() == 0) {
                return;
            }
            field.removeCallbacks(timeout);
            result = text.toString();
            render(field, result, true);
        }

        @Override
        public void afterTextChanged(Editable text) {
            EditText field = editor.get();
            if (field == null) {
                return;
            }
            field.removeCallbacks(timeout);
            result = null;
            if (!field.isActivated()) {
                dismiss();
                return;
            }
            if (inserting) {
                return;
            }
            if (text.length() == 0) {
                render(field, message(field, R.string.gboard_patches_translate_clipboard_ready), false);
                return;
            }
            render(field, message(field, R.string.gboard_patches_translate_clipboard_waiting), false);
            field.postDelayed(timeout, 12000);
        }

        @Override public void beforeTextChanged(CharSequence text, int start, int count, int after) {}
        @Override public void onTextChanged(CharSequence text, int start, int before, int count) {}
        @Override public void onViewAttachedToWindow(View view) {}
        @Override public void onViewDetachedFromWindow(View view) { close(); }

        private void showUnavailable() {
            EditText field = editor.get();
            if (field != null && field.isAttachedToWindow() && field.isActivated() && result == null) {
                render(field, message(field, R.string.gboard_patches_translate_clipboard_no_result), false);
            }
        }

        private void render(EditText field, String text, boolean canInsert) {
            if (!field.isAttachedToWindow()) {
                return;
            }
            if (popup == null && !createPopup(field)) {
                return;
            }
            resultLabel.setText(text);
            insertButton.setEnabled(canInsert);
        }

        private boolean createPopup(EditText field) {
            Context context = field.getContext();
            View anchor = field;
            for (ViewParent parent = field.getParent(); parent instanceof View; parent = parent.getParent()) {
                View view = (View) parent;
                if (view.getClass().getSimpleName().equals("SoftKeyboardView")) {
                    anchor = view;
                    break;
                }
            }
            boolean dark = (context.getResources().getConfiguration().uiMode
                    & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
            int foreground = dark ? Color.WHITE : 0xff202124;
            GradientDrawable background = new GradientDrawable();
            background.setColor(dark ? 0xff303134 : 0xfff8f9ff);
            background.setCornerRadius(dp(context, 14));

            LinearLayout panel = new LinearLayout(context);
            panel.setOrientation(LinearLayout.VERTICAL);
            panel.setPadding(dp(context, 12), dp(context, 9), dp(context, 8), 0);
            resultLabel = new TextView(context);
            resultLabel.setTextSize(15);
            resultLabel.setTextColor(foreground);
            resultLabel.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
            ScrollView resultArea = new ScrollView(context);
            resultArea.addView(resultLabel, new ScrollView.LayoutParams(-1, -2));
            panel.addView(resultArea, new LinearLayout.LayoutParams(-1, 0, 1f));

            LinearLayout actions = new LinearLayout(context);
            actions.setGravity(Gravity.END);
            Button clipboard = button(field, R.string.gboard_patches_translate_clipboard_use_latest, foreground);
            clipboard.setOnClickListener(view -> {
                String latest = clipboardText(context);
                if (latest != null) {
                    loadText(field, latest);
                } else {
                    Toast.makeText(context,
                            message(field, R.string.gboard_patches_translate_clipboard_empty),
                            Toast.LENGTH_SHORT).show();
                }
            });
            insertButton = button(field, R.string.gboard_patches_translate_clipboard_insert, foreground);
            insertButton.setOnClickListener(view -> insert(field));
            actions.addView(clipboard);
            actions.addView(insertButton);
            panel.addView(actions, new LinearLayout.LayoutParams(-1, -2));

            int inset = dp(context, 8);
            int height = dp(context, 116);
            int width = Math.max(dp(context, 180), anchor.getWidth() - inset * 2);
            popup = new PopupWindow(panel, width, height, false);
            popup.setBackgroundDrawable(background);
            popup.setElevation(dp(context, 6));
            popup.setInputMethodMode(PopupWindow.INPUT_METHOD_NOT_NEEDED);
            popup.setClippingEnabled(false);
            try {
                popup.showAsDropDown(anchor, inset, -anchor.getHeight() - height - inset, Gravity.START);
                return true;
            } catch (WindowManager.BadTokenException ignored) {
                dismiss();
                return false;
            }
        }

        private void insert(EditText field) {
            Object owner = extension.get();
            if (result == null || owner == null || !field.isActivated() || !field.isAttachedToWindow()) {
                return;
            }
            inserting = true;
            try {
                commit.invoke(owner, result);
                result = null;
                field.setText("");
                render(field, message(field, R.string.gboard_patches_translate_clipboard_ready), false);
            } catch (ReflectiveOperationException ignored) {
                // Keep the preview visible when the native insert method fails.
            } finally {
                inserting = false;
            }
        }

        void close() {
            closed = true;
            EditText field = editor.get();
            if (field != null) {
                field.removeTextChangedListener(this);
                field.removeOnAttachStateChangeListener(this);
                field.removeCallbacks(timeout);
            }
            result = null;
            dismiss();
        }

        private void dismiss() {
            if (popup != null) {
                popup.dismiss();
                popup = null;
                resultLabel = null;
                insertButton = null;
            }
        }
    }

    private static Button button(EditText field, int title, int color) {
        Button button = new Button(field.getContext(), null, android.R.attr.borderlessButtonStyle);
        button.setText(message(field, title));
        button.setTextColor(color);
        button.setAllCaps(false);
        button.setLayoutParams(new ViewGroup.LayoutParams(-2, -2));
        return button;
    }

    private static String message(EditText field, int resId) {
        return GboardSettingsText.get(field.getContext(), resId);
    }

    private static int dp(Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }
}
