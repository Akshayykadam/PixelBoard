/**
 * PixelBoard - Gboard Enhancement Mod
 *
 * Maintained and customized by Akshay Kadam (@Akshayykadam)
 * Repository: https://github.com/Akshayykadam/PixelBoard
 * Licensed under the GNU General Public License v3.0 (GPLv3)
 */
package com.akshaykadam.pixelboard.extension.themes;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.util.Log;
import android.widget.Toast;

import com.akshaykadam.pixelboard.extension.R;
import com.akshaykadam.pixelboard.extension.settings.GboardSettingsText;

import java.util.List;

/**
 * Lightweight ACTION_VIEW receiver for external Rboard (.pack / .zip) theme files.
 * Imports the theme archive and forwards immediately into Gboard's native Theme section.
 */
public final class GboardCustomThemesActivity extends Activity {
    private static final String TAG = "PixelBoardThemes";
    private static final String EXTRA_SHOW_FRAGMENT = ":android:show_fragment";
    private static final String THEME_LISTING_FRAGMENT =
            "com.google.android.apps.inputmethod.libs.theme.listing.ThemeListingFragment";
    private static final String SETTINGS_ACTIVITY_CLASS =
            "com.google.android.apps.inputmethod.latin.preference.SettingsActivity";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        handleIncomingIntentAndForward(getIntent());
        finish();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        handleIncomingIntentAndForward(intent);
        finish();
    }

    private void handleIncomingIntentAndForward(Intent intent) {
        if (intent != null && Intent.ACTION_VIEW.equals(intent.getAction())) {
            Uri data = intent.getData();
            if (data != null) {
                importThemeUri(data);
            }
        }
        try {
            Intent themeSettingsIntent = new Intent(this, Class.forName(SETTINGS_ACTIVITY_CLASS));
            themeSettingsIntent.putExtra(EXTRA_SHOW_FRAGMENT, THEME_LISTING_FRAGMENT);
            themeSettingsIntent.addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            startActivity(themeSettingsIntent);
        } catch (Throwable t) {
            Log.w(TAG, "Unable to open native theme settings", t);
        }
    }

    private void importThemeUri(Uri uri) {
        try {
            List<GboardCustomThemeManager.ThemeItem> imported =
                    GboardCustomThemeManager.importFromUri(this, uri);
            if (imported.size() == 1) {
                Toast.makeText(
                        this,
                        GboardSettingsText.format(
                                this,
                                R.string.gboard_patches_custom_themes_imported_one,
                                imported.get(0).displayName),
                        Toast.LENGTH_SHORT).show();
            } else {
                Toast.makeText(
                        this,
                        GboardSettingsText.format(
                                this,
                                R.string.gboard_patches_custom_themes_imported_many,
                                imported.size()),
                        Toast.LENGTH_SHORT).show();
            }
        } catch (Throwable t) {
            Toast.makeText(
                    this,
                    GboardSettingsText.format(
                            this,
                            R.string.gboard_patches_custom_themes_import_failed,
                            t.getMessage()),
                    Toast.LENGTH_LONG).show();
        }
    }
}
