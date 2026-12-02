package com.akshaykadam.pixelboard.extension.phenotype;

import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Restores baseline GMS Phenotype flag values when Gboard is re-signed or renamed.
 * Runs first in {@code GboardFlagFamilyComposer} so feature-specific PixelBoard hooks keep precedence.
 */
public final class GboardPhenotypeRuntime {

    static final String FLAG_PH_FLAGS_DETECTOR = "ph_flags_detector";

    private static final Object PH_FLAGS_DETECTOR_SENTINEL = new Object();
    private static final Field MISSING_FIELD_SENTINEL = resolveMissingFieldSentinel();
    private static final Map<String, Object> BASELINE_ENTRIES = buildBaselineEntries();
    private static final ConcurrentHashMap<Class<?>, Field> FLAG_NAME_FIELDS =
            new ConcurrentHashMap<Class<?>, Field>();
    private static final int[] BASE64_DECODE_TABLE = createBase64DecodeTable();

    private static volatile CachedField lastReceiverField;
    private static volatile boolean livePhenotypeActive;

    private static final class CachedField {
        final Class<?> owner;
        final Field field;

        CachedField(Class<?> owner, Field field) {
            this.owner = owner;
            this.field = field;
        }
    }

    private GboardPhenotypeRuntime() {
    }

    public static Object applyBaselineFlagValue(Object receiver, Object originalResult) {
        if (livePhenotypeActive || receiver == null || originalResult == null) {
            return originalResult;
        }
        try {
            String flagName = readFlagName(receiver);
            if (flagName == null || flagName.isEmpty()) {
                return originalResult;
            }
            return resolveBaselineValue(flagName, originalResult);
        } catch (Throwable ignored) {
            return originalResult;
        }
    }

    static Object resolveBaselineValue(String flagName, Object originalResult) {
        if (livePhenotypeActive || flagName == null || originalResult == null) {
            return originalResult;
        }
        Object entry = BASELINE_ENTRIES.get(flagName);
        if (entry == null) {
            return originalResult;
        }
        if (entry == PH_FLAGS_DETECTOR_SENTINEL) {
            if (Boolean.TRUE.equals(originalResult)) {
                livePhenotypeActive = true;
            }
            return originalResult;
        }
        if (entry instanceof Boolean) {
            return originalResult instanceof Boolean ? entry : originalResult;
        }
        if (entry instanceof Long) {
            return originalResult instanceof Long ? entry : originalResult;
        }
        if (entry instanceof Double) {
            return originalResult instanceof Double ? entry : originalResult;
        }
        if (entry instanceof String) {
            return originalResult instanceof String ? entry : originalResult;
        }
        if (entry instanceof GboardPhenotypeManifestCatalog.MonotonicLongEntry) {
            if (!(originalResult instanceof Long)) {
                return originalResult;
            }
            Long baseline = ((GboardPhenotypeManifestCatalog.MonotonicLongEntry) entry).value;
            return isOlderNumericVersion(((Long) originalResult).longValue(), baseline.longValue())
                    ? baseline
                    : originalResult;
        }
        if (entry instanceof GboardPhenotypeManifestCatalog.MonotonicUrlEntry) {
            if (!(originalResult instanceof String)) {
                return originalResult;
            }
            GboardPhenotypeManifestCatalog.MonotonicUrlEntry urlEntry =
                    (GboardPhenotypeManifestCatalog.MonotonicUrlEntry) entry;
            String currentUrl = (String) originalResult;
            if (currentUrl.isEmpty()) {
                return urlEntry.value;
            }
            long currentDate = extractYyyyMmDdDate(currentUrl);
            return currentDate > 0L && currentDate < urlEntry.baselineDateYyyyMmDd
                    ? urlEntry.value
                    : originalResult;
        }
        if (entry instanceof GboardPhenotypeBaselineCatalog.Base64BytesEntry) {
            return originalResult instanceof byte[]
                    ? ((GboardPhenotypeBaselineCatalog.Base64BytesEntry) entry).copyBytes()
                    : originalResult;
        }
        if (entry instanceof GboardPhenotypeManifestCatalog.MonotonicMddEntry) {
            if (!(originalResult instanceof byte[])) {
                return originalResult;
            }
            GboardPhenotypeManifestCatalog.MonotonicMddEntry mddEntry =
                    (GboardPhenotypeManifestCatalog.MonotonicMddEntry) entry;
            byte[] currentBytes = (byte[]) originalResult;
            if (currentBytes.length == 0) {
                return mddEntry.copyBytes();
            }
            long currentDate = extractYyyyMmDdDate(currentBytes);
            return currentDate > 0L && currentDate < mddEntry.baselineDateYyyyMmDd
                    ? mddEntry.copyBytes()
                    : originalResult;
        }
        return originalResult;
    }

    static int baselineEntryCount() {
        return BASELINE_ENTRIES.size() - 1;
    }

    static boolean isLivePhenotypeActive() {
        return livePhenotypeActive;
    }

    static void resetForTesting() {
        livePhenotypeActive = false;
        lastReceiverField = null;
        FLAG_NAME_FIELDS.clear();
    }

    static boolean isOlderNumericVersion(long currentVersion, long baselineVersion) {
        if (currentVersion <= 0L) {
            return baselineVersion > 0L;
        }
        long currentDate = extractDateFromNumericVersion(currentVersion);
        long baselineDate = extractDateFromNumericVersion(baselineVersion);
        if (currentDate > 0L && baselineDate > 0L) {
            if (currentDate != baselineDate) {
                return currentDate < baselineDate;
            }
            int currentDigits = countPositiveDigits(currentVersion);
            int baselineDigits = countPositiveDigits(baselineVersion);
            return currentDigits == baselineDigits && currentVersion < baselineVersion;
        }
        return currentVersion < baselineVersion;
    }

    static long extractYyyyMmDdDate(String text) {
        if (text == null || text.length() < 8) {
            return -1L;
        }
        int limit = text.length() - 8;
        for (int i = 0; i <= limit; i++) {
            if (text.charAt(i) != '2' || text.charAt(i + 1) != '0') {
                continue;
            }
            if (i > 0 && isAsciiDigit(text.charAt(i - 1))) {
                continue;
            }
            long candidate = parseEightDigits(text, i);
            if (isValidYyyyMmDd(candidate)) {
                return candidate;
            }
        }
        return -1L;
    }

    static long extractYyyyMmDdDate(byte[] bytes) {
        if (bytes == null || bytes.length < 8) {
            return -1L;
        }
        int limit = bytes.length - 8;
        for (int i = 0; i <= limit; i++) {
            if (bytes[i] != '2' || bytes[i + 1] != '0') {
                continue;
            }
            if (i > 0 && isAsciiDigit(bytes[i - 1])) {
                continue;
            }
            long candidate = parseEightDigits(bytes, i);
            if (isValidYyyyMmDd(candidate)) {
                return candidate;
            }
        }
        return -1L;
    }

    private static Map<String, Object> buildBaselineEntries() {
        HashMap<String, Object> map = new HashMap<String, Object>(1024, 0.5f);
        GboardPhenotypeManifestCatalog.populateInto(map);
        GboardPhenotypeBaselineCatalog.populateInto(map);
        map.put(FLAG_PH_FLAGS_DETECTOR, PH_FLAGS_DETECTOR_SENTINEL);
        return map;
    }

    private static long extractDateFromNumericVersion(long version) {
        if (version < 20000101L) {
            return -1L;
        }
        long scaled = version;
        while (scaled >= 100000000L) {
            scaled /= 10L;
        }
        return isValidYyyyMmDd(scaled) ? scaled : -1L;
    }

    private static int countPositiveDigits(long value) {
        int digits = 1;
        long remaining = value;
        while (remaining >= 10L) {
            remaining /= 10L;
            digits++;
        }
        return digits;
    }

    private static long parseEightDigits(String text, int start) {
        long result = 0L;
        for (int offset = 0; offset < 8; offset++) {
            int c = text.charAt(start + offset);
            if (!isAsciiDigit(c)) {
                return -1L;
            }
            result = (result * 10L) + (c - '0');
        }
        return result;
    }

    private static long parseEightDigits(byte[] bytes, int start) {
        long result = 0L;
        for (int offset = 0; offset < 8; offset++) {
            int c = bytes[start + offset] & 0xFF;
            if (!isAsciiDigit(c)) {
                return -1L;
            }
            result = (result * 10L) + (c - '0');
        }
        return result;
    }

    private static boolean isValidYyyyMmDd(long value) {
        if (value < 20100101L || value > 20991231L) {
            return false;
        }
        long month = (value / 100L) % 100L;
        long day = value % 100L;
        return month >= 1L && month <= 12L && day >= 1L && day <= 31L;
    }

    private static boolean isAsciiDigit(int c) {
        return c >= '0' && c <= '9';
    }

    private static String readFlagName(Object receiver) {
        Class<?> receiverClass = receiver.getClass();
        Field field;
        CachedField cached = lastReceiverField;
        if (cached != null && cached.owner == receiverClass) {
            field = cached.field;
        } else {
            field = FLAG_NAME_FIELDS.get(receiverClass);
            if (field == null) {
                field = findFlagNameField(receiverClass);
                Field previous = FLAG_NAME_FIELDS.putIfAbsent(receiverClass, field);
                if (previous != null) {
                    field = previous;
                }
            }
            lastReceiverField = new CachedField(receiverClass, field);
        }
        if (field == MISSING_FIELD_SENTINEL) {
            return null;
        }
        try {
            Object value = field.get(receiver);
            return value instanceof String ? (String) value : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Field findFlagNameField(Class<?> receiverClass) {
        Class<?> current = receiverClass;
        while (current != null && current != Object.class) {
            try {
                Field field = current.getDeclaredField("a");
                if (field.getType() == String.class) {
                    field.setAccessible(true);
                    return field;
                }
            } catch (NoSuchFieldException ignored) {
            } catch (Throwable ignored) {
                return MISSING_FIELD_SENTINEL;
            }
            current = current.getSuperclass();
        }
        return MISSING_FIELD_SENTINEL;
    }

    private static Field resolveMissingFieldSentinel() {
        try {
            return GboardPhenotypeRuntime.class.getDeclaredField("FLAG_PH_FLAGS_DETECTOR");
        } catch (NoSuchFieldException e) {
            throw new AssertionError(e);
        }
    }

    static byte[] decodeBase64(String input) {
        if (input == null || input.isEmpty()) {
            return new byte[0];
        }
        int len = input.length();
        int validCount = 0;
        int padding = 0;
        for (int i = 0; i < len; i++) {
            char c = input.charAt(i);
            if (c == '=') {
                padding++;
            } else if (c < 128 && BASE64_DECODE_TABLE[c] >= 0) {
                validCount++;
            }
        }
        int outLen = ((validCount + padding) / 4) * 3 - padding;
        if (outLen <= 0) {
            return new byte[0];
        }
        byte[] out = new byte[outLen];
        int outIndex = 0;
        int buffer = 0;
        int bits = 0;
        for (int i = 0; i < len; i++) {
            char c = input.charAt(i);
            if (c == '=') {
                break;
            }
            if (c >= 128) {
                continue;
            }
            int value = BASE64_DECODE_TABLE[c];
            if (value < 0) {
                continue;
            }
            buffer = (buffer << 6) | value;
            bits += 6;
            if (bits >= 8) {
                bits -= 8;
                if (outIndex < outLen) {
                    out[outIndex++] = (byte) ((buffer >> bits) & 0xFF);
                }
            }
        }
        return out;
    }

    private static int[] createBase64DecodeTable() {
        int[] table = new int[128];
        for (int i = 0; i < table.length; i++) {
            table[i] = -1;
        }
        for (int c = 'A'; c <= 'Z'; c++) {
            table[c] = c - 'A';
        }
        for (int c = 'a'; c <= 'z'; c++) {
            table[c] = (c - 'a') + 26;
        }
        for (int c = '0'; c <= '9'; c++) {
            table[c] = (c - '0') + 52;
        }
        table['+'] = 62;
        table['/'] = 63;
        return table;
    }
}
