package com.akshaykadam.pixelboard.extension.emoji;

import android.content.Context;
import android.util.AtomicFile;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

public final class GboardEmojiSearchRuntime {
    private static final String ASSET_NAME = "emoji_en_us_20250115185814.zip";
    private static final String SEARCH_DATA = "en_us";

    private GboardEmojiSearchRuntime() {
    }

    /** Provides Gboard's bundled search dictionary while locale-specific data is unavailable. */
    public static synchronized File bundledSearchData(Context context) {
        File directory = new File(context.getCacheDir(), ASSET_NAME);
        File dictionary = new File(directory, SEARCH_DATA);
        if (dictionary.isFile() && dictionary.length() > 0) {
            return dictionary;
        }

        AtomicFile cachedDictionary = new AtomicFile(dictionary);
        FileOutputStream output = null;
        try (ZipInputStream zip = new ZipInputStream(context.getAssets().open(ASSET_NAME))) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                if (entry.isDirectory() || !SEARCH_DATA.equals(entry.getName())) {
                    continue;
                }
                output = cachedDictionary.startWrite();
                byte[] buffer = new byte[8192];
                int count;
                while ((count = zip.read(buffer)) != -1) {
                    output.write(buffer, 0, count);
                }
                cachedDictionary.finishWrite(output);
                output = null;
                return dictionary.length() > 0 ? dictionary : null;
            }
        } catch (IOException | SecurityException ignored) {
            // Leave Gboard's normal missing-data behavior available if extraction fails.
        } finally {
            if (output != null) {
                cachedDictionary.failWrite(output);
            }
        }
        return null;
    }
}
