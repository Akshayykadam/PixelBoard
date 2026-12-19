/**
 * PixelBoard - Gboard Enhancement Mod
 *
 * Maintained and customized by Akshay Kadam (@Akshayykadam)
 * Repository: https://github.com/Akshayykadam/PixelBoard
 * Licensed under the GNU General Public License v3.0 (GPLv3)
 */
package com.akshaykadam.pixelboard.extension.translate;

import android.os.Handler;
import android.os.Looper;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Splits oversized Google Translate queries into URL-safe chunks and stitches the translated
 * responses back together before invoking Gboard's callback on the main thread.
 */
public final class GboardTranslateRuntime {
    static final int MAX_CHUNK_ENCODED_BYTES = 1400;
    private static final int FAST_ASCII_SKIP_LENGTH = MAX_CHUNK_ENCODED_BYTES / 9;
    private static final int STATUS_SUCCESS = 0;
    private static final int STATUS_ERROR = 1;

    private static final Handler MAIN_HANDLER = new Handler(Looper.getMainLooper());
    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "PixelBoard-TranslateChunk");
        thread.setDaemon(true);
        return thread;
    });
    private static final AtomicLong ACTIVE_GENERATION = new AtomicLong(0L);
    private static final ConcurrentHashMap<String, ResolvedHandles> HANDLE_CACHE =
            new ConcurrentHashMap<>();
    private static volatile Future<?> inFlightChunkFuture;

    private GboardTranslateRuntime() {
    }

    /**
     * Entry point injected at the start of {@code ThrottledTranslator.e(Request, Callback)}.
     *
     * @return {@code true} if handled via chunked translation; {@code false} to run stock Gboard
     *         single-request flow untouched.
     */
    public static boolean translateIfNeeded(
            Object translator,
            Object request,
            Object callback,
            String metadataSpec) {
        if (translator == null || request == null || callback == null || metadataSpec == null) {
            return false;
        }
        try {
            ResolvedHandles handles = resolveHandles(translator.getClass(), request.getClass(), callback.getClass(), metadataSpec);
            if (handles == null) {
                return false;
            }
            Object rawQuery = handles.reqQueryField.get(request);
            if (!(rawQuery instanceof String)) {
                return false;
            }
            String query = (String) rawQuery;
            if (!needsChunking(query)) {
                // Cancel any older oversized translation still running so it cannot overwrite short queries.
                ACTIVE_GENERATION.incrementAndGet();
                cancelInFlightChunk();
                return false;
            }

            final long generation = ACTIVE_GENERATION.incrementAndGet();
            cancelInFlightChunk();

            final List<Chunk> chunks = splitIntoChunks(query, MAX_CHUNK_ENCODED_BYTES);
            if (chunks.size() <= 1) {
                return false;
            }

            EXECUTOR.execute(() -> executeChunked(translator, request, callback, handles, chunks, generation));
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static void executeChunked(
            Object translator,
            Object originalRequest,
            Object callback,
            ResolvedHandles handles,
            List<Chunk> chunks,
            long generation) {
        try {
            StringBuilder combinedText = new StringBuilder();
            List<Object> detectedLanguages = null;

            for (int i = 0; i < chunks.size(); i++) {
                if (generation != ACTIVE_GENERATION.get()) {
                    return;
                }
                Chunk chunk = chunks.get(i);
                Object chunkRequest = cloneRequestWithQuery(originalRequest, handles, chunk.text);
                Object futureObj = handles.translateFutureMethod.invoke(translator, chunkRequest);
                if (!(futureObj instanceof Future<?>)) {
                    dispatchResult(callback, handles, createErrorResult(handles, STATUS_ERROR), generation);
                    return;
                }
                Future<?> chunkFuture = (Future<?>) futureObj;
                inFlightChunkFuture = chunkFuture;
                Object chunkResult;
                try {
                    chunkResult = chunkFuture.get();
                } finally {
                    if (inFlightChunkFuture == chunkFuture) {
                        inFlightChunkFuture = null;
                    }
                }

                if (generation != ACTIVE_GENERATION.get()) {
                    return;
                }
                if (chunkResult == null) {
                    dispatchResult(callback, handles, createErrorResult(handles, STATUS_ERROR), generation);
                    return;
                }

                int status = handles.resultStatusField.getInt(chunkResult);
                if (status != STATUS_SUCCESS) {
                    dispatchResult(callback, handles, chunkResult, generation);
                    return;
                }

                Object translatedObj = handles.resultTextField.get(chunkResult);
                if (translatedObj != null) {
                    combinedText.append(translatedObj);
                }
                combinedText.append(chunk.trailingSeparator);

                if (detectedLanguages == null) {
                    Object langsObj = handles.resultLangsField.get(chunkResult);
                    if (langsObj instanceof List<?> && !((List<?>) langsObj).isEmpty()) {
                        detectedLanguages = new ArrayList<>((List<?>) langsObj);
                    }
                }
            }

            if (generation != ACTIVE_GENERATION.get()) {
                return;
            }
            Object finalResult = handles.resultConstructor.newInstance(STATUS_SUCCESS);
            handles.resultStatusField.setInt(finalResult, STATUS_SUCCESS);
            handles.resultTextField.set(finalResult, combinedText.toString());
            if (detectedLanguages != null) {
                Object targetLangs = handles.resultLangsField.get(finalResult);
                if (targetLangs instanceof List<?>) {
                    @SuppressWarnings("unchecked")
                    List<Object> mutableLangs = (List<Object>) targetLangs;
                    mutableLangs.clear();
                    mutableLangs.addAll(detectedLanguages);
                }
            }
            dispatchResult(callback, handles, finalResult, generation);
        } catch (CancellationException | InterruptedException ignored) {
            if (ignored instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
        } catch (Throwable ignored) {
            if (generation == ACTIVE_GENERATION.get()) {
                try {
                    dispatchResult(callback, handles, createErrorResult(handles, STATUS_ERROR), generation);
                } catch (Throwable ignoredSecondary) {
                }
            }
        }
    }

    private static void dispatchResult(
            Object callback,
            ResolvedHandles handles,
            Object result,
            long generation) {
        MAIN_HANDLER.post(() -> {
            if (generation != ACTIVE_GENERATION.get()) {
                return;
            }
            try {
                handles.callbackMethod.invoke(callback, result);
            } catch (Throwable ignored) {
            }
        });
    }

    private static Object createErrorResult(ResolvedHandles handles, int status) throws Exception {
        return handles.resultConstructor.newInstance(status);
    }

    private static Object cloneRequestWithQuery(
            Object originalRequest,
            ResolvedHandles handles,
            String chunkQuery) throws Exception {
        Object builder = handles.builderConstructor.newInstance();
        Object clone = handles.requestConstructor.newInstance(builder);
        for (Field field : handles.requestFields) {
            if (field.equals(handles.reqQueryField)) {
                field.set(clone, chunkQuery);
            } else {
                field.set(clone, field.get(originalRequest));
            }
        }
        return clone;
    }

    private static void cancelInFlightChunk() {
        Future<?> future = inFlightChunkFuture;
        if (future != null && !future.isDone()) {
            future.cancel(true);
        }
    }

    static boolean needsChunking(String query) {
        if (query == null || query.length() <= FAST_ASCII_SKIP_LENGTH) {
            return false;
        }
        return estimateEncodedBytes(query) > MAX_CHUNK_ENCODED_BYTES;
    }

    static int estimateEncodedBytes(String text) {
        int total = 0;
        int len = text.length();
        for (int i = 0; i < len; i++) {
            total += charEncodedBytes(text.charAt(i));
        }
        return total;
    }

    private static int charEncodedBytes(char ch) {
        if ((ch >= 'a' && ch <= 'z')
                || (ch >= 'A' && ch <= 'Z')
                || (ch >= '0' && ch <= '9')
                || ch == '-' || ch == '_' || ch == '.' || ch == '~') {
            return 1;
        }
        if (ch <= 0x7F) {
            return 3;
        }
        if (ch <= 0x7FF) {
            return 6;
        }
        if (Character.isHighSurrogate(ch) || Character.isLowSurrogate(ch)) {
            return 6; // Surrogate pair -> 4 UTF-8 bytes -> 12 encoded bytes (6 per UTF-16 code unit).
        }
        return 9;
    }

    static List<Chunk> splitIntoChunks(String text, int maxEncodedBytes) {
        List<Chunk> chunks = new ArrayList<>();
        int length = text.length();
        int start = 0;

        while (start < length) {
            int encoded = 0;
            int end = start;
            while (end < length) {
                char c = text.charAt(end);
                int charBytes = charEncodedBytes(c);
                if (Character.isHighSurrogate(c) && end + 1 < length && Character.isLowSurrogate(text.charAt(end + 1))) {
                    charBytes += charEncodedBytes(text.charAt(end + 1));
                    if (encoded + charBytes > maxEncodedBytes && end > start) {
                        break;
                    }
                    encoded += charBytes;
                    end += 2;
                } else {
                    if (encoded + charBytes > maxEncodedBytes && end > start) {
                        break;
                    }
                    encoded += charBytes;
                    end++;
                }
            }

            if (end >= length) {
                chunks.add(new Chunk(text.substring(start, length), ""));
                break;
            }

            int splitPoint = chooseSplitPoint(text, start, end);
            int contentEnd = splitPoint;
            while (contentEnd > start && Character.isWhitespace(text.charAt(contentEnd - 1))) {
                contentEnd--;
            }

            if (contentEnd == start) {
                // Edge case: long run of whitespace inside bounds; emit up to splitPoint as-is.
                chunks.add(new Chunk(text.substring(start, splitPoint), ""));
                start = splitPoint;
            } else {
                String trailingSeparator = text.substring(contentEnd, splitPoint);
                chunks.add(new Chunk(text.substring(start, contentEnd), trailingSeparator));
                start = splitPoint;
            }
        }
        return chunks;
    }

    private static int chooseSplitPoint(String text, int start, int maxEnd) {
        int minPreferred = start + (maxEnd - start) / 2;

        // 1. Prefer splitting right after a newline.
        for (int i = maxEnd; i > minPreferred; i--) {
            if (text.charAt(i - 1) == '\n') {
                return i;
            }
        }
        // 2. Next prefer splitting after sentence-ending punctuation (+ following whitespace).
        for (int i = maxEnd; i > minPreferred; i--) {
            char c = text.charAt(i - 1);
            if (Character.isWhitespace(c) && i - 2 >= start && isSentenceEnd(text.charAt(i - 2))) {
                return i;
            }
            if (isCjkSentenceEnd(c)) {
                return i;
            }
        }
        // 3. Next prefer any whitespace boundary.
        for (int i = maxEnd; i > minPreferred; i--) {
            if (Character.isWhitespace(text.charAt(i - 1))) {
                return i;
            }
        }
        // 4. Fallback: hard split at maxEnd without breaking a surrogate pair.
        if (maxEnd > start + 1 && Character.isHighSurrogate(text.charAt(maxEnd - 1))) {
            return maxEnd - 1;
        }
        return maxEnd;
    }

    private static boolean isSentenceEnd(char ch) {
        return ch == '.' || ch == '!' || ch == '?' || ch == '।' || ch == '؛' || ch == '؟';
    }

    private static boolean isCjkSentenceEnd(char ch) {
        return ch == '。' || ch == '！' || ch == '？';
    }

    private static ResolvedHandles resolveHandles(
            Class<?> translatorClass,
            Class<?> requestClass,
            Class<?> callbackClass,
            String metadataSpec) {
        String cacheKey = translatorClass.getName() + "|" + metadataSpec;
        ResolvedHandles cached = HANDLE_CACHE.get(cacheKey);
        if (cached != null) {
            return cached;
        }

        // Format: futureMethod|reqQueryField|builderBinaryName|callbackMethod|resultBinaryName|statusField|textField|langsField
        String[] parts = metadataSpec.split("\\|");
        if (parts.length != 8) {
            return null;
        }
        String futureMethodName = parts[0];
        String reqQueryFieldName = parts[1];
        String builderBinaryName = parts[2];
        String callbackMethodName = parts[3];
        String resultBinaryName = parts[4];
        String statusFieldName = parts[5];
        String textFieldName = parts[6];
        String langsFieldName = parts[7];

        try {
            ClassLoader classLoader = translatorClass.getClassLoader();
            Class<?> builderClass = Class.forName(builderBinaryName, false, classLoader);
            Class<?> resultClass = Class.forName(resultBinaryName, false, classLoader);

            Method translateFutureMethod = resolveDeclaredMethod(translatorClass, futureMethodName, requestClass);
            if (translateFutureMethod == null) {
                return null;
            }
            translateFutureMethod.setAccessible(true);

            Field reqQueryField = requestClass.getDeclaredField(reqQueryFieldName);
            reqQueryField.setAccessible(true);

            Field[] requestFields = requestClass.getDeclaredFields();
            List<Field> instanceFields = new ArrayList<>();
            for (Field f : requestFields) {
                if (!java.lang.reflect.Modifier.isStatic(f.getModifiers())) {
                    f.setAccessible(true);
                    instanceFields.add(f);
                }
            }

            Constructor<?> builderConstructor = builderClass.getDeclaredConstructor();
            builderConstructor.setAccessible(true);

            Constructor<?> requestConstructor = requestClass.getDeclaredConstructor(builderClass);
            requestConstructor.setAccessible(true);

            Method callbackMethod = callbackClass.getDeclaredMethod(callbackMethodName, resultClass);
            callbackMethod.setAccessible(true);

            Constructor<?> resultConstructor = resultClass.getDeclaredConstructor(int.class);
            resultConstructor.setAccessible(true);

            Field resultStatusField = resultClass.getDeclaredField(statusFieldName);
            resultStatusField.setAccessible(true);
            Field resultTextField = resultClass.getDeclaredField(textFieldName);
            resultTextField.setAccessible(true);
            Field resultLangsField = resultClass.getDeclaredField(langsFieldName);
            resultLangsField.setAccessible(true);

            ResolvedHandles resolved = new ResolvedHandles(
                    translateFutureMethod,
                    reqQueryField,
                    instanceFields.toArray(new Field[0]),
                    builderConstructor,
                    requestConstructor,
                    callbackMethod,
                    resultConstructor,
                    resultStatusField,
                    resultTextField,
                    resultLangsField);
            HANDLE_CACHE.putIfAbsent(cacheKey, resolved);
            return resolved;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Method resolveDeclaredMethod(Class<?> startClass, String name, Class<?> paramType) {
        for (Class<?> c = startClass; c != null && c != Object.class; c = c.getSuperclass()) {
            try {
                return c.getDeclaredMethod(name, paramType);
            } catch (NoSuchMethodException ignored) {
            }
        }
        return null;
    }

    static final class Chunk {
        final String text;
        final String trailingSeparator;

        Chunk(String text, String trailingSeparator) {
            this.text = text;
            this.trailingSeparator = trailingSeparator;
        }
    }

    private static final class ResolvedHandles {
        final Method translateFutureMethod;
        final Field reqQueryField;
        final Field[] requestFields;
        final Constructor<?> builderConstructor;
        final Constructor<?> requestConstructor;
        final Method callbackMethod;
        final Constructor<?> resultConstructor;
        final Field resultStatusField;
        final Field resultTextField;
        final Field resultLangsField;

        ResolvedHandles(
                Method translateFutureMethod,
                Field reqQueryField,
                Field[] requestFields,
                Constructor<?> builderConstructor,
                Constructor<?> requestConstructor,
                Method callbackMethod,
                Constructor<?> resultConstructor,
                Field resultStatusField,
                Field resultTextField,
                Field resultLangsField) {
            this.translateFutureMethod = translateFutureMethod;
            this.reqQueryField = reqQueryField;
            this.requestFields = requestFields;
            this.builderConstructor = builderConstructor;
            this.requestConstructor = requestConstructor;
            this.callbackMethod = callbackMethod;
            this.resultConstructor = resultConstructor;
            this.resultStatusField = resultStatusField;
            this.resultTextField = resultTextField;
            this.resultLangsField = resultLangsField;
        }
    }
}
