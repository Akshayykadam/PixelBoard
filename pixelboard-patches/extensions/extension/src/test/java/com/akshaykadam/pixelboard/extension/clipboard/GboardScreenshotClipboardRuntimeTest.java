package com.akshaykadam.pixelboard.extension.clipboard;

import static com.akshaykadam.pixelboard.extension.clipboard.GboardScreenshotClipboardRuntime.isRecentScreenshot;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.time.LocalDateTime;
import java.time.ZoneId;
import org.junit.Test;

public class GboardScreenshotClipboardRuntimeTest {
    private static final long NOW = LocalDateTime.of(2026, 12, 1, 10, 40, 5)
            .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
    private static final long RECENTLY_ADDED = (NOW - 1_000) / 1_000;
    private static final String CAPTURE = "Screenshot_20261201-104000.png";

    @Test
    public void acceptsRecentCapturesInScreenshotFolders() {
        assertTrue(isRecentScreenshot("Pictures/Screenshots/", CAPTURE, RECENTLY_ADDED, NOW - 2_000, NOW));
        assertTrue(isRecentScreenshot("DCIM/Screenshots/", CAPTURE, RECENTLY_ADDED, 0, NOW));
        assertTrue(isRecentScreenshot("screenshots", CAPTURE, RECENTLY_ADDED, 0, NOW));
        assertTrue(isRecentScreenshot("Pictures/Screenshots/", "Screenshot_2026-12-01-10-40-00-123.png",
                RECENTLY_ADDED, 0, NOW));
    }

    @Test
    public void rejectsGalleryPhotosAndScreenshotDownloads() {
        assertFalse(isRecentScreenshot("Pictures/Screenshots/", "IMG_20261201.png", RECENTLY_ADDED, 0, NOW));
        assertFalse(isRecentScreenshot("Pictures/Screenshots Archive/", CAPTURE, RECENTLY_ADDED, 0, NOW));
        assertFalse(isRecentScreenshot("Download/", CAPTURE, RECENTLY_ADDED, 0, NOW));
    }

    @Test
    public void rejectsOldRowsAndNewlyImportedOldCaptures() {
        long oldCapture = NOW - 5 * 60_000;
        assertFalse(isRecentScreenshot("Pictures/Screenshots/", CAPTURE, oldCapture / 1_000, 0, NOW));
        assertFalse(isRecentScreenshot("Pictures/Screenshots/", CAPTURE, RECENTLY_ADDED, oldCapture, NOW));
        assertFalse(isRecentScreenshot("Pictures/Screenshots/", "Screenshot_20251001-104000.png",
                RECENTLY_ADDED, 0, NOW));
        assertFalse(isRecentScreenshot("Pictures/Screenshots/", "Screenshot_mislabeled.png",
                RECENTLY_ADDED, 0, NOW));
    }
}
