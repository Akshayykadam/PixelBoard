package com.akshaykadam.pixelboard.extension.settings;

import android.app.Activity;
import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import com.akshaykadam.pixelboard.extension.R;
import java.io.File;
import java.io.FileNotFoundException;

public final class GboardPatchesSettingsProvider extends ContentProvider {
    private static final String TAG = "PixelBoard";
    public static final String AUTHORITY_SUFFIX = ".gboard_patches";

    @Override
    public boolean onCreate() {
        Context context = getContext();
        if (context != null) {
            try {
                android.content.pm.PackageManager pm = context.getPackageManager();
                android.content.ComponentName launcher = new android.content.ComponentName(
                    context,
                    "com.google.android.libraries.inputmethod.launcher.LauncherActivity"
                );
                int state = pm.getComponentEnabledSetting(launcher);
                if (state == android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DEFAULT) {
                    pm.setComponentEnabledSetting(
                        launcher,
                        android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                        android.content.pm.PackageManager.DONT_KILL_APP
                    );
                }
            } catch (Throwable ignored) {
            }
        }
        return true;
    }

    @Override
    public Bundle call(String method, String arg, Bundle extras) {
        return new Bundle();
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection, String[] selectionArgs,
            String sortOrder) {
        Context context = getContext();
        if (context == null) {
            return null;
        }
        String[] cols = projection != null
                ? projection
                : new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE};
        MatrixCursor cursor = new MatrixCursor(cols, 1);
        Object[] row = new Object[cols.length];
        File apk = new File(context.getApplicationInfo().sourceDir);
        for (int i = 0; i < cols.length; i++) {
            if (OpenableColumns.DISPLAY_NAME.equals(cols[i])) {
                row[i] = "PixelBoard.apk";
            } else if (OpenableColumns.SIZE.equals(cols[i])) {
                row[i] = apk.exists() ? Long.valueOf(apk.length()) : Long.valueOf(0L);
            }
        }
        cursor.addRow(row);
        return cursor;
    }

    public static void sharePixelBoardApk(Context context) {
        if (context == null) {
            return;
        }
        try {
            Uri uri = new Uri.Builder()
                    .scheme("content")
                    .authority(context.getPackageName() + AUTHORITY_SUFFIX)
                    .appendPath("share")
                    .appendPath("PixelBoard.apk")
                    .build();
            Intent sendIntent = new Intent(Intent.ACTION_SEND);
            sendIntent.setType("application/vnd.android.package-archive");
            sendIntent.putExtra(Intent.EXTRA_STREAM, uri);
            sendIntent.setClipData(android.content.ClipData.newRawUri("PixelBoard.apk", uri));
            sendIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            Intent chooser = Intent.createChooser(
                    sendIntent,
                    GboardSettingsText.get(context, R.string.gboard_patches_share_chooser_title));
            chooser.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            if (!(context instanceof Activity)) {
                chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            }
            context.startActivity(chooser);
        } catch (Throwable ignored) {
        }
    }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        Context context = getContext();
        if (context != null) {
            File apk = new File(context.getApplicationInfo().sourceDir);
            if (apk.exists()) {
                return ParcelFileDescriptor.open(apk, ParcelFileDescriptor.MODE_READ_ONLY);
            }
        }
        throw new FileNotFoundException("APK file not found");
    }

    @Override
    public String getType(Uri uri) {
        return "application/vnd.android.package-archive";
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        return null;
    }

    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs) {
        return 0;
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) {
        return 0;
    }
}
