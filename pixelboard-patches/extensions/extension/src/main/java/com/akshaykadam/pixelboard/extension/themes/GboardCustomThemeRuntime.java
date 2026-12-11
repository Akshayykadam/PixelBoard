/**
 * PixelBoard - Gboard Enhancement Mod
 *
 * Maintained and customized by Akshay Kadam (@Akshayykadam)
 * Repository: https://github.com/Akshayykadam/PixelBoard
 * Licensed under the GNU General Public License v3.0 (GPLv3)
 */
package com.akshaykadam.pixelboard.extension.themes;

import android.app.Activity;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.Toast;

import com.akshaykadam.pixelboard.extension.R;
import com.akshaykadam.pixelboard.extension.settings.GboardSettingsText;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * Integrates custom theme import and browsing directly inside Gboard's native
 * {@code ThemeListingFragment}, using Gboard's own Material 3 card styles, icons,
 * theme preview renderer, and details dialog.
 */
public final class GboardCustomThemeRuntime {
    private static final String TAG = "PixelBoardThemes";
    public static final int REQUEST_IMPORT_THEME = 0x5042;
    private static final int CATEGORY_TYPE_USER = 6;

    private static final Set<String> IMPORT_LABELS =
            Collections.synchronizedSet(new HashSet<>());
    private static final Set<Object> CUSTOM_SECTION_ADAPTERS =
            Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<>()));
    private static final WeakHashMap<Object, String> LAST_SECTION_SIGNATURES = new WeakHashMap<>();
    private static final WeakHashMap<ImageView, Drawable.ConstantState> ORIGINAL_ADD_ICONS =
            new WeakHashMap<>();

    private GboardCustomThemeRuntime() {
    }

    // ---- Build-time bytecode bridge stubs (wired by GboardCustomThemePatch) ----

    public static Context getPeerContext(Object peer) {
        return null;
    }

    public static Object getCategoryAdapter(Object peer) {
        return null;
    }

    public static int getDefaultCategoryTitleResId() {
        return 0;
    }

    public static void launchActivityForResultFromPeer(
            Object peer, Intent intent, int requestCode, Bundle options) {
    }

    public static void refreshPeerAdapters(Object peer) {
    }

    public static void openThemeDetailsPreview(
            Object peer, String title, Object themeSpec, int categoryType) {
    }

    public static Object createAddOrImportTile(String label) {
        if (TAG.equals(label)) {
            return new Object();
        }
        return null;
    }

    public static String getAddTileLabel(Object tile) {
        return null;
    }

    public static Object createCustomThemeItem(String title, Object themeSpec) {
        if (TAG.equals(title) && themeSpec == null) {
            return new Object();
        }
        return null;
    }

    public static Object createThemeItemSpec(Context context, String fileSubpath) {
        if (context == null && TAG.equals(fileSubpath)) {
            return new Object();
        }
        return null;
    }

    public static String getThemeItemSpecId(Object themeSpec) {
        return null;
    }

    public static Object createCategoryItemAdapter(
            int categoryType, List<Object> items, Object peer) {
        if (categoryType == -999 && items == null && peer == null) {
            return new Object();
        }
        return null;
    }

    public static List<String> getCategoryTitles(Object categoryAdapter) {
        return null;
    }

    public static List<Object> getCategoryItemAdapters(Object categoryAdapter) {
        return null;
    }

    public static List<Object> getCategoryPeers(Object categoryAdapter) {
        return null;
    }

    public static void notifyCategoryDataSetChanged(Object categoryAdapter) {
    }

    // ---- Hooks invoked from ThemeListingFragment / Peer / AddThemeItem ----

    private static boolean isImportTile(Object tile) {
        if (tile == null) {
            return false;
        }
        String label = getAddTileLabel(tile);
        return label != null && IMPORT_LABELS.contains(label);
    }

    /** Filters custom imported themes out of "My themes" recents so they only appear in "Custom themes". */
    public static List<Object> filterMyThemesRecents(List<Object> recents) {
        if (recents == null || recents.isEmpty()) {
            return recents;
        }
        List<Object> filtered = new ArrayList<>(recents.size());
        for (Object spec : recents) {
            String id = spec != null ? getThemeItemSpecId(spec) : null;
            if (id != null && id.startsWith(
                    GboardCustomThemeManager.FILES_PREFIX
                            + GboardCustomThemeManager.CUSTOM_THEME_PREFIX)) {
                continue;
            }
            filtered.add(spec);
        }
        return filtered;
    }

    /** Called at the end of AddThemeItem.c(View, State) to swap icon for the Import tile. */
    public static void onBindAddOrImportCard(Object tile, View view) {
        if (tile == null || view == null) {
            return;
        }
        Context context = view.getContext();
        ImageView iconView = findFirstImageView(view);
        if (iconView == null) {
            return;
        }

        synchronized (ORIGINAL_ADD_ICONS) {
            if (!ORIGINAL_ADD_ICONS.containsKey(iconView)) {
                Drawable current = iconView.getDrawable();
                if (current != null && current.getConstantState() != null) {
                    ORIGINAL_ADD_ICONS.put(iconView, current.getConstantState());
                }
            }
        }

        if (isImportTile(tile)) {
            int importIconId = context.getResources().getIdentifier(
                    "ic_pixelboard_import_theme", "drawable", context.getPackageName());
            if (importIconId != 0) {
                ColorStateList existingTint = iconView.getImageTintList();
                iconView.setImageResource(importIconId);
                if (existingTint != null) {
                    iconView.setImageTintList(existingTint);
                }
            }
            String label = GboardSettingsText.get(
                    context, R.string.gboard_patches_custom_themes_import);
            view.setContentDescription(label);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                view.setTooltipText(label);
            }
        } else {
            Drawable.ConstantState originalState;
            synchronized (ORIGINAL_ADD_ICONS) {
                originalState = ORIGINAL_ADD_ICONS.get(iconView);
            }
            if (originalState != null) {
                iconView.setImageDrawable(originalState.newDrawable(context.getResources()).mutate());
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                view.setTooltipText(null);
            }
        }
    }

    /** Called at the start of AddThemeItem.f(Peer, Adapter, pos). */
    public static boolean onImportTileClicked(Object tile, Object peer) {
        if (tile == null || peer == null || !isImportTile(tile)) {
            return false;
        }
        try {
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("*/*");
            intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
            launchActivityForResultFromPeer(peer, intent, REQUEST_IMPORT_THEME, new Bundle());
        } catch (Throwable t) {
            Log.w(TAG, "Unable to launch theme picker", t);
            Context context = getPeerContext(peer);
            if (context != null) {
                Toast.makeText(
                        context,
                        GboardSettingsText.format(
                                context,
                                R.string.gboard_patches_custom_themes_import_failed,
                                t.getMessage()),
                        Toast.LENGTH_LONG).show();
            }
        }
        return true;
    }

    /** Called at the start of ThemeListingFragment.onActivityResult (X). */
    public static boolean onActivityResult(
            Object peer, int requestCode, int resultCode, Intent data) {
        if (requestCode != REQUEST_IMPORT_THEME) {
            return false;
        }
        if (peer == null || resultCode != Activity.RESULT_OK || data == null) {
            return true;
        }
        Context context = getPeerContext(peer);
        if (context == null) {
            return true;
        }

        List<Uri> uris = collectPickedUris(data);
        if (uris.isEmpty()) {
            return true;
        }

        List<GboardCustomThemeManager.ThemeItem> importedAll = new ArrayList<>();
        try {
            for (Uri uri : uris) {
                importedAll.addAll(GboardCustomThemeManager.importFromUri(context, uri));
            }
        } catch (Throwable t) {
            Log.w(TAG, "Theme import failed", t);
            Toast.makeText(
                    context,
                    GboardSettingsText.format(
                            context,
                            R.string.gboard_patches_custom_themes_import_failed,
                            t.getMessage()),
                    Toast.LENGTH_LONG).show();
            if (importedAll.isEmpty()) {
                return true;
            }
        }

        syncCustomThemeSection(context, peer);
        refreshPeerAdapters(peer);

        if (importedAll.size() == 1) {
            GboardCustomThemeManager.ThemeItem item = importedAll.get(0);
            Toast.makeText(
                    context,
                    GboardSettingsText.format(
                            context,
                            R.string.gboard_patches_custom_themes_imported_one,
                            item.displayName),
                    Toast.LENGTH_SHORT).show();
            Object themeSpec = createThemeItemSpec(context, item.fileName);
            if (themeSpec != null) {
                openThemeDetailsPreview(peer, item.displayName, themeSpec, CATEGORY_TYPE_USER);
            }
        } else if (!importedAll.isEmpty()) {
            Toast.makeText(
                    context,
                    GboardSettingsText.format(
                            context,
                            R.string.gboard_patches_custom_themes_imported_many,
                            importedAll.size()),
                    Toast.LENGTH_SHORT).show();
        }
        return true;
    }

    /**
     * Inserts, updates, or removes the "Custom themes" section immediately below "Default"
     * based on whether any custom themes have been imported.
     */
    public static void syncCustomThemeSection(Context context, Object peer) {
        if (context == null || peer == null) {
            return;
        }
        try {
            Object categoryAdapter = getCategoryAdapter(peer);
            if (categoryAdapter == null) {
                return;
            }
            List<String> titles = getCategoryTitles(categoryAdapter);
            List<Object> adapters = getCategoryItemAdapters(categoryAdapter);
            List<Object> peers = getCategoryPeers(categoryAdapter);
            if (titles == null || adapters == null || peers == null) {
                return;
            }

            List<File> files = GboardCustomThemeManager.listInstalledThemeFiles(context);
            int existingIndex = findCustomSectionIndex(adapters);

            String signature = buildFilesSignature(files);
            synchronized (LAST_SECTION_SIGNATURES) {
                if (existingIndex >= 0
                        && signature.equals(LAST_SECTION_SIGNATURES.get(categoryAdapter))) {
                    return;
                }
            }

            List<Object> items = new ArrayList<>(files.size() + 1);
            String importLabel = GboardSettingsText.get(
                    context, R.string.gboard_patches_custom_themes_import);
            Object importTile = createAddOrImportTile(importLabel);
            if (importTile != null) {
                IMPORT_LABELS.add(importLabel);
                items.add(importTile);
            }

            String fallbackTitle = GboardSettingsText.get(
                    context, R.string.gboard_patches_custom_themes_section);
            for (File file : files) {
                Object themeSpec = createThemeItemSpec(context, file.getName());
                if (themeSpec == null) {
                    continue;
                }
                String title = GboardCustomThemeManager.extractDisplayName(file, fallbackTitle);
                Object item = createCustomThemeItem(title, themeSpec);
                if (item != null) {
                    items.add(item);
                }
            }

            if (items.isEmpty()) {
                return;
            }

            Object customAdapter = createCategoryItemAdapter(CATEGORY_TYPE_USER, items, peer);
            if (customAdapter == null) {
                return;
            }
            CUSTOM_SECTION_ADAPTERS.add(customAdapter);

            String sectionTitle = GboardSettingsText.get(
                    context, R.string.gboard_patches_custom_themes_section);

            if (existingIndex >= 0) {
                titles.set(existingIndex, sectionTitle);
                adapters.set(existingIndex, customAdapter);
                peers.set(existingIndex, peer);
            } else {
                int defaultResId = getDefaultCategoryTitleResId();
                String defaultTitle = defaultResId != 0 ? context.getString(defaultResId) : null;
                int defaultIdx = defaultTitle != null ? titles.indexOf(defaultTitle) : -1;
                int insertIndex = defaultIdx >= 0
                        ? defaultIdx
                        : Math.min(1, adapters.size());
                titles.add(insertIndex, sectionTitle);
                adapters.add(insertIndex, customAdapter);
                peers.add(insertIndex, peer);
            }

            synchronized (LAST_SECTION_SIGNATURES) {
                LAST_SECTION_SIGNATURES.put(categoryAdapter, signature);
            }
            notifyCategoryDataSetChanged(categoryAdapter);
        } catch (Throwable t) {
            Log.w(TAG, "Failed to sync Custom themes section", t);
        }
    }

    private static int findCustomSectionIndex(List<Object> adapters) {
        for (int i = 0; i < adapters.size(); i++) {
            if (CUSTOM_SECTION_ADAPTERS.contains(adapters.get(i))) {
                return i;
            }
        }
        return -1;
    }

    private static String buildFilesSignature(List<File> files) {
        if (files.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (File file : files) {
            sb.append(file.getName())
                    .append(':')
                    .append(file.length())
                    .append(':')
                    .append(file.lastModified())
                    .append('|');
        }
        return sb.toString();
    }

    private static List<Uri> collectPickedUris(Intent data) {
        List<Uri> uris = new ArrayList<>();
        ClipData clip = data.getClipData();
        if (clip != null && clip.getItemCount() > 0) {
            for (int i = 0; i < clip.getItemCount(); i++) {
                Uri itemUri = clip.getItemAt(i).getUri();
                if (itemUri != null) {
                    uris.add(itemUri);
                }
            }
        }
        if (uris.isEmpty() && data.getData() != null) {
            uris.add(data.getData());
        }
        return uris;
    }

    private static ImageView findFirstImageView(View root) {
        if (root instanceof ImageView imageView) {
            return imageView;
        }
        if (root instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                ImageView found = findFirstImageView(group.getChildAt(i));
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }
}
