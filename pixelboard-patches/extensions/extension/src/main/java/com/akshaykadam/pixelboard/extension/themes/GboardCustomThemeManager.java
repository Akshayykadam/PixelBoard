/**
 * PixelBoard - Gboard Enhancement Mod
 *
 * Maintained and customized by Akshay Kadam (@Akshayykadam)
 * Repository: https://github.com/Akshayykadam/PixelBoard
 * Licensed under the GNU General Public License v3.0 (GPLv3)
 */
package com.akshaykadam.pixelboard.extension.themes;

import android.content.Context;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.text.TextUtils;
import android.util.Log;

import com.akshaykadam.pixelboard.extension.R;
import com.akshaykadam.pixelboard.extension.settings.GboardSettingsText;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * Imports, lists, applies, and deletes Rboard (.pack / .zip) custom themes
 * using Gboard's native {@code files:<name>.zip} theme loader.
 */
public final class GboardCustomThemeManager {
    private static final String TAG = "PixelBoardThemes";
    static final String PREF_ADDITIONAL_KEYBOARD_THEME = "additional_keyboard_theme";
    static final String PREF_RECENT_THEMES = "recent_theme_spec_json_array";
    static final String FILES_PREFIX = "files:";
    static final String CUSTOM_THEME_PREFIX = "pixelboard_theme_";
    private static final int MAX_RECENT_THEMES = 20;
    private static final Pattern CSS_DEF_COLOR = Pattern.compile(
            "@def\\s+([a-zA-Z0-9_]+)\\s+(#[0-9a-fA-F]{6}(?:[0-9a-fA-F]{2})?)\\s*;");
    private static final Pattern CSS_COLOR_TOKEN = Pattern.compile(
            "@def\\s+(\\w+)\\s+(#[0-9a-fA-F]{6}(?:[0-9a-fA-F]{2})?|@\\w+)\\s*;");
    private static final Pattern CSS_HEX_COLOR = Pattern.compile("#([0-9a-fA-F]{6,8})");
    private static final Pattern CSS_CORNER_RADIUS_PROP = Pattern.compile(
            "(?i)(?:@def\\s+default_background_corner_radius\\s+[^;]*;|\\b(?:background_corner_radius(?:_(?:top_left|top_right|bottom_left|bottom_right))?\\s*:[^;]*;|background_shape\\s*:\\s*(?:rectangle|square|\"\")\\s*;))");
    private static final Pattern CSS_SURFACE_RULE = Pattern.compile(
            "([^{};]+)\\{([^{}]*)\\}");
    private static final Pattern CSS_BACKGROUND_COLOR = Pattern.compile(
            "(?:^|;)\\s*background_color\\s*:\\s*(#[0-9a-fA-F]{8}|[\\w@-]+)\\s*(?:;|$)");
    private static final Pattern CSS_COMMENTS = Pattern.compile("/\\*.*?\\*/", Pattern.DOTALL);
    private static final List<String> SURFACE_COLORS = List.of(
            "color_base", "color_header", "color_expression_footer_background",
            "background_color", "keyboard_background", "color_surface", "bg_color");
    private static File cachedSurfaceTheme;
    private static long cachedSurfaceThemeModified;
    private static long cachedSurfaceThemeLength;
    private static boolean cachedTranslucentSurface;

    private GboardCustomThemeManager() {
    }

    public static final class ThemeItem {
        public final String fileName;
        public final String spec;
        public final String displayName;
        public final Bitmap previewBitmap;
        public final int bgColor;
        public final int keyColor;
        public final int accentColor;
        public final int textColor;

        ThemeItem(
                String fileName,
                String spec,
                String displayName,
                Bitmap previewBitmap,
                int bgColor,
                int keyColor,
                int accentColor,
                int textColor) {
            this.fileName = fileName;
            this.spec = spec;
            this.displayName = displayName;
            this.previewBitmap = previewBitmap;
            this.bgColor = bgColor;
            this.keyColor = keyColor;
            this.accentColor = accentColor;
            this.textColor = textColor;
        }
    }

    /** Patched at build time by GboardCustomThemePatch to read Gboard's Preferences singleton. */
    public static String readGboardPref(Context context, String key, String defaultValue) {
        return defaultValue;
    }

    /** Patched at build time by GboardCustomThemePatch to write Gboard's Preferences singleton. */
    public static void writeGboardPref(Context context, String key, String value) {
    }

    public static String getActiveThemeSpec(Context context) {
        return readGboardPref(context, PREF_ADDITIONAL_KEYBOARD_THEME, "");
    }

    /** Whether the active imported theme needs the opaque stock keyboard backdrop removed. */
    public static synchronized boolean hasTranslucentKeyboardSurface(Context context) {
        String spec = getActiveThemeSpec(context);
        if (spec == null || !spec.startsWith(FILES_PREFIX)) {
            return false;
        }
        String fileName = spec.substring(FILES_PREFIX.length());
        if (!fileName.endsWith(".zip") || !fileName.equals(new File(fileName).getName())) {
            return false;
        }
        File file = new File(context.getFilesDir(), fileName);
        long modified = file.lastModified();
        long length = file.length();
        if (file.equals(cachedSurfaceTheme) && modified == cachedSurfaceThemeModified
                && length == cachedSurfaceThemeLength) {
            return cachedTranslucentSurface;
        }
        Map<String, byte[]> sheets = new LinkedHashMap<>();
        try (ZipFile zip = new ZipFile(file)) {
            for (Enumeration<? extends ZipEntry> entries = zip.entries(); entries.hasMoreElements();) {
                ZipEntry entry = entries.nextElement();
                if (!entry.isDirectory() && entry.getName().toLowerCase(Locale.ROOT).endsWith(".css")) {
                    try (InputStream stream = zip.getInputStream(entry)) {
                        sheets.put(entry.getName(), readAllBytes(stream));
                    }
                }
            }
        } catch (IOException ignored) {
            return false;
        }
        cachedSurfaceTheme = file;
        cachedSurfaceThemeModified = modified;
        cachedSurfaceThemeLength = length;
        cachedTranslucentSurface = hasTranslucentSurface(sheets);
        return cachedTranslucentSurface;
    }

    static boolean hasTranslucentSurface(Map<String, byte[]> entries) {
        Map<String, String> colors = new HashMap<>();
        List<String> surfaceValues = new ArrayList<>(SURFACE_COLORS);
        for (Map.Entry<String, byte[]> entry : entries.entrySet()) {
            if (!entry.getKey().toLowerCase(Locale.ROOT).endsWith(".css") || entry.getValue() == null) {
                continue;
            }
            String css = CSS_COMMENTS.matcher(new String(entry.getValue(), StandardCharsets.UTF_8))
                    .replaceAll("");
            Matcher definitions = CSS_COLOR_TOKEN.matcher(css);
            while (definitions.find()) {
                colors.put(definitions.group(1).toLowerCase(Locale.ROOT),
                        definitions.group(2).toLowerCase(Locale.ROOT).replaceFirst("^@", ""));
            }
            Matcher selectors = CSS_SURFACE_RULE.matcher(css);
            while (selectors.find()) {
                String selector = selectors.group(1).toLowerCase(Locale.ROOT);
                if (selector.contains(".keyboard-background") || selector.contains(".keyboard-base-area")
                        || selector.contains(".keyboard-body-area") || selector.contains(".keyboard-header-area")
                        || selector.contains(".keyboard-footer-area") || selector.contains(".candidates-area")
                        || selector.contains(".navbar")) {
                    Matcher background = CSS_BACKGROUND_COLOR.matcher(selectors.group(2));
                    if (background.find()) {
                        surfaceValues.add(background.group(1).toLowerCase(Locale.ROOT).replaceFirst("^@", ""));
                    }
                }
            }
        }
        for (String value : surfaceValues) {
            HashSet<String> visited = new HashSet<>();
            while (value != null && !value.startsWith("#") && visited.add(value)) {
                value = colors.get(value);
            }
            Integer color = value != null && value.startsWith("#") ? parseColorSafe(value) : null;
            if (color != null && Color.alpha(color) < 255) {
                return true;
            }
        }
        return false;
    }

    public static void applyTheme(Context context, String spec) {
        if (context == null || TextUtils.isEmpty(spec)) {
            return;
        }
        writeGboardPref(context, PREF_ADDITIONAL_KEYBOARD_THEME, spec);
        prependRecentTheme(context, spec);
    }

    public static boolean deleteTheme(Context context, ThemeItem item) {
        if (context == null || item == null) {
            return false;
        }
        File target = new File(context.getFilesDir(), item.fileName);
        boolean deleted = !target.exists() || target.delete();
        removeRecentTheme(context, item.spec);
        if (item.spec.equals(getActiveThemeSpec(context))) {
            writeGboardPref(context, PREF_ADDITIONAL_KEYBOARD_THEME, "");
        }
        return deleted;
    }

    public static List<ThemeItem> importFromUri(Context context, Uri uri) throws IOException {
        if (context == null || uri == null) {
            return Collections.emptyList();
        }
        String sourceName = resolveDisplayName(context, uri);
        byte[] archiveBytes;
        try (InputStream in = context.getContentResolver().openInputStream(uri)) {
            if (in == null) {
                throw new IOException("Unable to open theme file");
            }
            archiveBytes = readAllBytes(in);
        }
        return importFromBytes(context, sourceName, archiveBytes);
    }

    static List<ThemeItem> importFromBytes(Context context, String sourceName, byte[] archiveBytes)
            throws IOException {
        Map<String, byte[]> entries = readZipEntries(archiveBytes);
        if (entries.isEmpty()) {
            throw new IOException("Empty or invalid .pack / .zip archive");
        }

        List<ThemeItem> imported = new ArrayList<>();
        // Case 1: Single theme at archive root (metadata.json or *.css at root)
        if (hasRootThemeFiles(entries)) {
            ThemeItem item = writeSingleThemeZip(context, stripExtension(sourceName), entries);
            if (item != null) {
                imported.add(item);
            }
            return imported;
        }

        // Case 2: Multi-theme pack containing nested *.zip theme archives
        List<String> nestedZips = new ArrayList<>();
        for (String name : entries.keySet()) {
            if (name.toLowerCase(Locale.ROOT).endsWith(".zip")) {
                nestedZips.add(name);
            }
        }
        Collections.sort(nestedZips);
        for (String nestedZip : nestedZips) {
            Map<String, byte[]> nestedEntries = readZipEntries(entries.get(nestedZip));
            if (hasRootThemeFiles(nestedEntries)) {
                ThemeItem item = writeSingleThemeZip(
                        context,
                        stripExtension(new File(nestedZip).getName()),
                        nestedEntries);
                if (item != null) {
                    imported.add(item);
                }
            }
        }
        if (!imported.isEmpty()) {
            return imported;
        }

        // Case 3: Multi-theme pack with one directory per theme
        Map<String, Map<String, byte[]>> grouped = new LinkedHashMap<>();
        for (Map.Entry<String, byte[]> entry : entries.entrySet()) {
            String path = entry.getKey();
            int slash = path.indexOf('/');
            if (slash <= 0 || slash == path.length() - 1) {
                continue;
            }
            String folder = path.substring(0, slash);
            String innerPath = path.substring(slash + 1);
            grouped.computeIfAbsent(folder, k -> new LinkedHashMap<>()).put(innerPath, entry.getValue());
        }
        for (Map.Entry<String, Map<String, byte[]>> group : grouped.entrySet()) {
            if (hasRootThemeFiles(group.getValue())) {
                ThemeItem item = writeSingleThemeZip(context, group.getKey(), group.getValue());
                if (item != null) {
                    imported.add(item);
                }
            }
        }
        if (imported.isEmpty()) {
            throw new IOException("No valid Rboard theme (metadata.json / .css) found");
        }
        return imported;
    }

    public static List<File> listInstalledThemeFiles(Context context) {
        List<File> result = new ArrayList<>();
        if (context == null) {
            return result;
        }
        File filesDir = context.getFilesDir();
        File[] files = filesDir != null ? filesDir.listFiles() : null;
        if (files == null) {
            return result;
        }
        for (File file : files) {
            String name = file.getName();
            if (!file.isFile() || !name.endsWith(".zip")) {
                continue;
            }
            if (name.startsWith(CUSTOM_THEME_PREFIX) || looksLikeThemeZip(file)) {
                ensureKeyShapeCompatibility(file);
                result.add(file);
            }
        }
        result.sort(Comparator.comparing(
                f -> extractDisplayName(f, f.getName()).toLowerCase(Locale.ROOT)));
        return result;
    }

    public static String extractDisplayName(File file, String fallback) {
        if (file == null) {
            return TextUtils.isEmpty(fallback) ? "Custom theme" : fallback;
        }
        try (ZipFile zip = new ZipFile(file)) {
            ZipEntry entry = zip.getEntry("metadata.json");
            if (entry != null) {
                try (InputStream is = zip.getInputStream(entry)) {
                    JSONObject obj = new JSONObject(
                            new String(readAllBytes(is), StandardCharsets.UTF_8));
                    String name = obj.optString("name", "").trim();
                    if (!name.isEmpty()) {
                        return name;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        String derived = stripExtension(file.getName())
                .replaceFirst("^" + Pattern.quote(CUSTOM_THEME_PREFIX), "")
                .replace('_', ' ')
                .trim();
        if (!derived.isEmpty()) {
            return derived;
        }
        return TextUtils.isEmpty(fallback) ? "Custom theme" : fallback;
    }

    public static List<ThemeItem> listInstalledThemes(Context context) {
        List<ThemeItem> items = new ArrayList<>();
        for (File file : listInstalledThemeFiles(context)) {
            ThemeItem item = readThemeItem(file);
            if (item != null) {
                items.add(item);
            }
        }
        items.sort(Comparator.comparing(a -> a.displayName.toLowerCase(Locale.ROOT)));
        return items;
    }

    private static ThemeItem writeSingleThemeZip(
            Context context,
            String fallbackName,
            Map<String, byte[]> entries) throws IOException {
        String themeName = extractThemeName(entries, fallbackName);
        String slug = sanitizeSlug(themeName);
        String fileName = CUSTOM_THEME_PREFIX + slug + ".zip";
        File outFile = new File(context.getFilesDir(), fileName);
        boolean preserveCss = hasTranslucentSurface(entries);
        Map<String, byte[]> finalEntries = new LinkedHashMap<>(entries.size());
        for (Map.Entry<String, byte[]> entry : entries.entrySet()) {
            String key = entry.getKey();
            byte[] value = entry.getValue();
            if (!preserveCss && key.toLowerCase(Locale.ROOT).endsWith(".css") && value != null) {
                value = stripCornerRadiusFromCss(value);
            } else if ("metadata.json".equalsIgnoreCase(key) && value != null) {
                value = normalizeMetadataId(value, slug);
            }
            finalEntries.put(key, value);
        }
        if (!finalEntries.containsKey("metadata.json")) {
            byte[] synthesizedMeta = buildSyntheticMetadata(themeName, finalEntries);
            if (synthesizedMeta != null) {
                finalEntries.put("metadata.json", normalizeMetadataId(synthesizedMeta, slug));
            }
        }
        try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(outFile))) {
            for (Map.Entry<String, byte[]> entry : finalEntries.entrySet()) {
                ZipEntry ze = new ZipEntry(entry.getKey());
                zos.putNextEntry(ze);
                zos.write(entry.getValue());
                zos.closeEntry();
            }
        }
        return readThemeItem(outFile);
    }

    private static byte[] stripCornerRadiusFromCss(byte[] cssBytes) {
        String css = new String(cssBytes, StandardCharsets.UTF_8);
        Matcher m = CSS_CORNER_RADIUS_PROP.matcher(css);
        if (!m.find()) {
            return cssBytes;
        }
        return m.replaceAll("").getBytes(StandardCharsets.UTF_8);
    }

    private static byte[] normalizeMetadataId(byte[] metadataBytes, String fallbackId) {
        if (metadataBytes == null) {
            return null;
        }
        try {
            JSONObject obj = new JSONObject(new String(metadataBytes, StandardCharsets.UTF_8));
            String id = obj.optString("id", "").trim();
            if (id.isEmpty()) {
                id = sanitizeSlug(fallbackId);
            }
            if (id.endsWith("_pb1")) {
                return metadataBytes;
            }
            obj.put("id", id + "_pb1");
            return obj.toString(2).getBytes(StandardCharsets.UTF_8);
        } catch (Throwable ignored) {
            return metadataBytes;
        }
    }

    private static void ensureKeyShapeCompatibility(File file) {
        if (file == null || !file.isFile()) {
            return;
        }
        try {
            Map<String, byte[]> entries = new LinkedHashMap<>();
            boolean changed = false;
            String fallbackId = stripExtension(file.getName())
                    .replaceFirst("^" + Pattern.quote(CUSTOM_THEME_PREFIX), "");
            try (ZipFile zip = new ZipFile(file)) {
                Enumeration<? extends ZipEntry> en = zip.entries();
                while (en.hasMoreElements()) {
                    ZipEntry ze = en.nextElement();
                    if (ze.isDirectory()) {
                        continue;
                    }
                    String name = ze.getName();
                    byte[] data;
                    try (InputStream is = zip.getInputStream(ze)) {
                        data = readAllBytes(is);
                    }
                    if ("metadata.json".equalsIgnoreCase(name)) {
                        byte[] normalized = normalizeMetadataId(data, fallbackId);
                        if (normalized != data) {
                            data = normalized;
                            changed = true;
                        }
                    }
                    entries.put(name, data);
                }
            }
            if (!hasTranslucentSurface(entries)) {
                for (Map.Entry<String, byte[]> entry : entries.entrySet()) {
                    if (entry.getKey().toLowerCase(Locale.ROOT).endsWith(".css")) {
                        byte[] original = entry.getValue();
                        byte[] stripped = stripCornerRadiusFromCss(original);
                        changed |= stripped != original;
                        entry.setValue(stripped);
                    }
                }
            }
            if (!changed) {
                return;
            }
            File temp = new File(file.getParentFile(), file.getName() + ".tmp");
            try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(temp))) {
                for (Map.Entry<String, byte[]> entry : entries.entrySet()) {
                    zos.putNextEntry(new ZipEntry(entry.getKey()));
                    zos.write(entry.getValue());
                    zos.closeEntry();
                }
            }
            if (!temp.renameTo(file)) {
                temp.delete();
            }
        } catch (Throwable t) {
            Log.w(TAG, "Failed to normalize corner radius for " + file.getName(), t);
        }
    }

    private static byte[] buildSyntheticMetadata(
            String themeName,
            Map<String, byte[]> entries) {
        try {
            JSONObject obj = new JSONObject();
            obj.put("format_version", 3);
            obj.put("name", themeName);
            JSONArray styleSheets = new JSONArray();
            for (String key : entries.keySet()) {
                if (key.indexOf('/') < 0 && key.toLowerCase(Locale.ROOT).endsWith(".css")) {
                    styleSheets.put(key);
                }
            }
            if (styleSheets.length() > 0) {
                obj.put("style_sheets", styleSheets);
            }
            return obj.toString(2).getBytes(StandardCharsets.UTF_8);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static ThemeItem readThemeItem(File file) {
        try (ZipFile zip = new ZipFile(file)) {
            Map<String, byte[]> entries = new LinkedHashMap<>();
            Enumeration<? extends ZipEntry> en = zip.entries();
            while (en.hasMoreElements()) {
                ZipEntry ze = en.nextElement();
                if (ze.isDirectory()) {
                    continue;
                }
                String name = ze.getName();
                if (name.equalsIgnoreCase("metadata.json")
                        || name.toLowerCase(Locale.ROOT).endsWith(".css")
                        || isPreviewEntry(name)) {
                    try (InputStream is = zip.getInputStream(ze)) {
                        entries.put(name, readAllBytes(is));
                    }
                }
            }
            String displayName = extractThemeName(entries, stripExtension(file.getName())
                    .replaceFirst("^" + Pattern.quote(CUSTOM_THEME_PREFIX), "")
                    .replace('_', ' '));
            Bitmap preview = extractPreviewBitmap(entries);
            int[] palette = extractPreviewPalette(entries);
            return new ThemeItem(
                    file.getName(),
                    FILES_PREFIX + file.getName(),
                    displayName,
                    preview,
                    palette[0],
                    palette[1],
                    palette[2],
                    palette[3]);
        } catch (Throwable t) {
            Log.w(TAG, "Failed to read theme zip " + file.getName(), t);
            return null;
        }
    }

    private static boolean looksLikeThemeZip(File file) {
        try (ZipFile zip = new ZipFile(file)) {
            return zip.getEntry("metadata.json") != null;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean hasRootThemeFiles(Map<String, byte[]> entries) {
        for (String key : entries.keySet()) {
            if (key.indexOf('/') >= 0) {
                continue;
            }
            String lower = key.toLowerCase(Locale.ROOT);
            if (lower.equals("metadata.json") || lower.endsWith(".css")) {
                return true;
            }
        }
        return false;
    }

    private static String extractThemeName(Map<String, byte[]> entries, String fallback) {
        byte[] meta = entries.get("metadata.json");
        if (meta != null) {
            try {
                JSONObject obj = new JSONObject(new String(meta, StandardCharsets.UTF_8));
                String name = obj.optString("name", "").trim();
                if (!name.isEmpty()) {
                    return name;
                }
            } catch (Throwable ignored) {
            }
        }
        return TextUtils.isEmpty(fallback) ? "Custom theme" : fallback;
    }

    private static Bitmap extractPreviewBitmap(Map<String, byte[]> entries) {
        for (Map.Entry<String, byte[]> entry : entries.entrySet()) {
            if (isPreviewEntry(entry.getKey())) {
                byte[] data = entry.getValue();
                Bitmap bmp = BitmapFactory.decodeByteArray(data, 0, data.length);
                if (bmp != null) {
                    return bmp;
                }
            }
        }
        return null;
    }

    private static boolean isPreviewEntry(String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        return lower.equals("preview")
                || lower.equals("preview.png")
                || lower.equals("preview.jpg")
                || lower.equals("preview.jpeg")
                || lower.equals("preview.webp");
    }

    private static int[] extractPreviewPalette(Map<String, byte[]> entries) {
        int bg = 0xFF1F2229;
        int key = 0xFF323640;
        int accent = 0xFF8AB4F8;
        int text = 0xFFE8EAED;
        Map<String, Integer> defs = new HashMap<>();
        List<Integer> fallbackColors = new ArrayList<>();

        for (Map.Entry<String, byte[]> entry : entries.entrySet()) {
            if (!entry.getKey().toLowerCase(Locale.ROOT).endsWith(".css")) {
                continue;
            }
            String css = new String(entry.getValue(), StandardCharsets.UTF_8);
            Matcher m = CSS_DEF_COLOR.matcher(css);
            while (m.find()) {
                Integer parsed = parseColorSafe(m.group(2));
                if (parsed != null) {
                    defs.put(m.group(1).toLowerCase(Locale.ROOT), parsed);
                }
            }
            Matcher hm = CSS_HEX_COLOR.matcher(css);
            while (hm.find() && fallbackColors.size() < 8) {
                Integer parsed = parseColorSafe("#" + hm.group(1));
                if (parsed != null) {
                    fallbackColors.add(parsed);
                }
            }
        }

        bg = firstColor(defs, bg, "color_base", "background_color", "keyboard_background", "color_surface", "bg_color");
        key = firstColor(defs, key, "color_key", "key_background", "color_key_light", "default_key_background");
        accent = firstColor(defs, accent, "color_accent", "color_key_action", "action_key_background", "accent_color");
        text = firstColor(defs, text, "color_key_label", "color_text", "label_color", "text_color");

        if (defs.isEmpty() && !fallbackColors.isEmpty()) {
            bg = fallbackColors.get(0);
            if (fallbackColors.size() > 1) key = fallbackColors.get(1);
            if (fallbackColors.size() > 2) accent = fallbackColors.get(2);
        }
        return new int[] {bg, key, accent, text};
    }

    private static int firstColor(Map<String, Integer> defs, int fallback, String... keys) {
        for (String k : keys) {
            Integer val = defs.get(k);
            if (val != null) {
                return val;
            }
        }
        return fallback;
    }

    private static Integer parseColorSafe(String hex) {
        try {
            // Gboard theme stylesheets use #RRGGBBAA. Android's parser expects #AARRGGBB.
            if (hex.length() == 9) {
                return Color.parseColor("#" + hex.substring(7) + hex.substring(1, 7));
            }
            return Color.parseColor(hex);
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    private static void prependRecentTheme(Context context, String spec) {
        try {
            String raw = readGboardPref(context, PREF_RECENT_THEMES, "[]");
            JSONArray current = TextUtils.isEmpty(raw) ? new JSONArray() : new JSONArray(raw);
            JSONArray updated = new JSONArray();
            JSONObject newest = new JSONObject();
            newest.put(PREF_ADDITIONAL_KEYBOARD_THEME, spec);
            updated.put(newest);
            for (int i = 0; i < current.length() && updated.length() < MAX_RECENT_THEMES; i++) {
                JSONObject item = current.optJSONObject(i);
                if (item != null && !spec.equals(item.optString(PREF_ADDITIONAL_KEYBOARD_THEME))) {
                    updated.put(item);
                }
            }
            writeGboardPref(context, PREF_RECENT_THEMES, updated.toString());
        } catch (Throwable t) {
            Log.w(TAG, "Failed to update recent themes", t);
        }
    }

    private static void removeRecentTheme(Context context, String spec) {
        try {
            String raw = readGboardPref(context, PREF_RECENT_THEMES, "");
            if (TextUtils.isEmpty(raw)) {
                return;
            }
            JSONArray current = new JSONArray(raw);
            JSONArray updated = new JSONArray();
            for (int i = 0; i < current.length(); i++) {
                JSONObject item = current.optJSONObject(i);
                if (item != null && !spec.equals(item.optString(PREF_ADDITIONAL_KEYBOARD_THEME))) {
                    updated.put(item);
                }
            }
            writeGboardPref(context, PREF_RECENT_THEMES, updated.toString());
        } catch (Throwable t) {
            Log.w(TAG, "Failed to remove recent theme", t);
        }
    }

    private static Map<String, byte[]> readZipEntries(byte[] zipBytes) throws IOException {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        try (ZipInputStream zis = new ZipInputStream(new ByteArrayInputStream(zipBytes))) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                if (entry.isDirectory()) {
                    continue;
                }
                String name = entry.getName().replace('\\', '/');
                if (name.contains("..") || name.startsWith("/")) {
                    continue;
                }
                entries.put(name, readAllBytes(zis));
            }
        }
        return entries;
    }

    private static byte[] readAllBytes(InputStream in) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int read;
        while ((read = in.read(buf)) != -1) {
            baos.write(buf, 0, read);
        }
        return baos.toByteArray();
    }

    private static String resolveDisplayName(Context context, Uri uri) {
        try (Cursor c = context.getContentResolver().query(
                uri, new String[] {OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                String name = c.getString(0);
                if (!TextUtils.isEmpty(name)) {
                    return name;
                }
            }
        } catch (Throwable ignored) {
        }
        String last = uri.getLastPathSegment();
        return TextUtils.isEmpty(last) ? "custom_theme" : last;
    }

    private static String stripExtension(String name) {
        int dot = name.lastIndexOf('.');
        return dot > 0 ? name.substring(0, dot) : name;
    }

    private static String sanitizeSlug(String name) {
        String slug = name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "_")
                .replaceAll("^_+|_+$", "");
        return slug.isEmpty() ? String.valueOf(System.currentTimeMillis()) : slug;
    }
}
