package com.akshaykadam.pixelboard.extension.ocr;

import android.content.Context;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;

import java.io.File;
import java.io.FileOutputStream;
import java.io.FilterOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;

/**
 * Downloads, SHA-256 verifies, and caches PP-OCRv5 ONNX detector and script recognizer models.
 */
public final class GboardOcrModelManager {
    private static final String CACHE_DIR_NAME = "pixelboard_ocr_models";
    private static final String ONNX_FILE_NAME = "inference.onnx";
    private static final String YML_FILE_NAME = "inference.yml";
    private static final String TMP_SUFFIX = ".tmp";
    private static final int MAX_REDIRECTS = 5;
    private static final int CONNECT_TIMEOUT_MS = 15000;
    private static final int READ_TIMEOUT_MS = 60000;
    private static final int BUFFER_BYTES = 16384;

    public interface HttpFetcher {
        void downloadTo(String url, OutputStream out, ProgressCallback progress) throws IOException;
    }

    public interface ProgressCallback {
        void onProgress(String modelKey, int percent);
    }

    interface UrlConnectionOpener {
        HttpURLConnection open(URL url) throws IOException;
    }

    interface SpecResolver {
        OcrScript.ModelSpec detector();

        OcrScript.ModelSpec recognizer(OcrScript script);
    }

    public static final class ModelFiles {
        public final File detectorOnnx;
        public final File recognizerOnnx;
        public final File recognizerYml;

        public ModelFiles(File detectorOnnx, File recognizerOnnx, File recognizerYml) {
            this.detectorOnnx = detectorOnnx;
            this.recognizerOnnx = recognizerOnnx;
            this.recognizerYml = recognizerYml;
        }
    }

    public static final class DownloadState {
        public final boolean downloading;
        public final String activeKey;
        public final int percent;
        public final String lastError;

        public DownloadState(
                boolean downloading,
                String activeKey,
                int percent,
                String lastError) {
            this.downloading = downloading;
            this.activeKey = activeKey == null ? "" : activeKey;
            this.percent = percent;
            this.lastError = lastError == null ? "" : lastError;
        }
    }

    private static final SpecResolver DEFAULT_SPEC_RESOLVER = new SpecResolver() {
        @Override
        public OcrScript.ModelSpec detector() {
            return OcrScript.DETECTOR;
        }

        @Override
        public OcrScript.ModelSpec recognizer(OcrScript script) {
            return script.modelSpec();
        }
    };

    private static volatile GboardOcrModelManager instance;

    private final File cacheRootDir;
    private final HttpFetcher fetcher;
    private final SpecResolver specResolver;
    private final Object downloadLock = new Object();
    private final ExecutorService backgroundExecutor;
    private volatile DownloadState downloadState = new DownloadState(false, "", 0, "");

    public GboardOcrModelManager(File cacheRootDir, HttpFetcher fetcher) {
        this(cacheRootDir, fetcher, DEFAULT_SPEC_RESOLVER);
    }

    GboardOcrModelManager(File cacheRootDir, HttpFetcher fetcher, SpecResolver specResolver) {
        if (cacheRootDir == null) {
            throw new IllegalArgumentException("cacheRootDir must not be null");
        }
        this.cacheRootDir = cacheRootDir;
        this.fetcher = fetcher != null ? fetcher : new DefaultHttpFetcher();
        this.specResolver = specResolver != null ? specResolver : DEFAULT_SPEC_RESOLVER;
        this.backgroundExecutor = Executors.newSingleThreadExecutor(new ThreadFactory() {
            @Override
            public Thread newThread(Runnable runnable) {
                Thread thread = new Thread(runnable, "PixelBoardOcrDownload");
                thread.setDaemon(true);
                return thread;
            }
        });
    }

    public static GboardOcrModelManager getInstance(Context context) {
        if (instance == null) {
            synchronized (GboardOcrModelManager.class) {
                if (instance == null) {
                    if (context == null) {
                        throw new IllegalArgumentException("context must not be null");
                    }
                    Context appContext = context.getApplicationContext();
                    Context resolvedContext = appContext != null ? appContext : context;
                    Context storageContext = resolveStorageContext(resolvedContext);
                    File cacheDir = new File(storageContext.getFilesDir(), CACHE_DIR_NAME);
                    instance = new GboardOcrModelManager(cacheDir, new DefaultHttpFetcher());
                }
            }
        }
        return instance;
    }

    static void resetForTesting() {
        synchronized (GboardOcrModelManager.class) {
            instance = null;
        }
    }

    private static Context resolveStorageContext(Context resolvedContext) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            try {
                if (!resolvedContext.isDeviceProtectedStorage()) {
                    Context deContext = resolvedContext.createDeviceProtectedStorageContext();
                    if (deContext != null && deContext.getFilesDir() != null) {
                        return deContext;
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        return resolvedContext;
    }

    public boolean isModelInstalled(OcrScript.ModelSpec spec) {
        if (spec == null) {
            return false;
        }
        if (!isOnnxReady(spec)) {
            return false;
        }
        return !spec.hasYamlDict || isYamlReady(spec);
    }

    public boolean isDetectorReady() {
        return isModelInstalled(specResolver.detector());
    }

    public boolean isScriptReady(OcrScript script) {
        OcrScript resolved = resolveConcreteScript(script);
        return isDetectorReady() && isModelInstalled(specResolver.recognizer(resolved));
    }

    public long getTotalCacheBytes() {
        return directoryBytes(cacheRootDir);
    }

    public List<OcrScript> getInstalledScripts() {
        List<OcrScript> installed = new ArrayList<OcrScript>();
        for (OcrScript script : OcrScript.downloadableScripts()) {
            OcrScript.ModelSpec spec = specResolver.recognizer(script);
            if (isModelInstalled(spec)) {
                installed.add(script);
            }
        }
        return Collections.unmodifiableList(installed);
    }

    public DownloadState getDownloadState() {
        return downloadState;
    }

    public ModelFiles ensureModelsReady(OcrScript script, ProgressCallback callback)
            throws IOException {
        OcrScript resolved = resolveConcreteScript(script);
        OcrScript.ModelSpec detSpec = specResolver.detector();
        OcrScript.ModelSpec recSpec = specResolver.recognizer(resolved);

        synchronized (downloadLock) {
            boolean needDet = !isModelInstalled(detSpec);
            boolean needRec = !isModelInstalled(recSpec);
            if (!needDet && !needRec) {
                downloadState = new DownloadState(false, "", 100, "");
                return buildModelFiles(detSpec, recSpec);
            }

            try {
                if (needDet) {
                    downloadModelSpec(detSpec, callback);
                }
                if (needRec) {
                    downloadModelSpec(recSpec, callback);
                }
                downloadState = new DownloadState(false, "", 100, "");
                return buildModelFiles(detSpec, recSpec);
            } catch (IOException e) {
                setErrorState(e);
                throw e;
            } catch (RuntimeException e) {
                setErrorState(e);
                throw e;
            }
        }
    }

    public void downloadInBackground(OcrScript script, final Runnable onStateChanged) {
        final OcrScript resolved = resolveConcreteScript(script);
        backgroundExecutor.execute(new Runnable() {
            @Override
            public void run() {
                final OcrScript.ModelSpec recSpec = specResolver.recognizer(resolved);
                downloadState = new DownloadState(true, recSpec.key, 0, "");
                notifyStateChanged(onStateChanged);
                final int[] lastReportedPercent = new int[] { -1 };
                try {
                    ensureModelsReady(resolved, new ProgressCallback() {
                        @Override
                        public void onProgress(String modelKey, int percent) {
                            if (percent != lastReportedPercent[0]) {
                                lastReportedPercent[0] = percent;
                                notifyStateChanged(onStateChanged);
                            }
                        }
                    });
                } catch (IOException ignored) {
                    // Error state is recorded in downloadState by ensureModelsReady.
                } catch (RuntimeException ignored) {
                    // Error state is recorded in downloadState by ensureModelsReady.
                } finally {
                    notifyStateChanged(onStateChanged);
                }
            }
        });
    }

    public void clearAllModels() {
        synchronized (downloadLock) {
            deleteChildrenRecursively(cacheRootDir);
            downloadState = new DownloadState(false, "", 0, "");
        }
    }

    private ModelFiles buildModelFiles(OcrScript.ModelSpec detSpec, OcrScript.ModelSpec recSpec) {
        File detOnnx = onnxFile(detSpec);
        File recOnnx = onnxFile(recSpec);
        File recYml = recSpec.hasYamlDict ? ymlFile(recSpec) : null;
        return new ModelFiles(detOnnx, recOnnx, recYml);
    }

    private void downloadModelSpec(
            final OcrScript.ModelSpec spec,
            final ProgressCallback callback) throws IOException {
        File modelDir = modelDir(spec);
        if (!modelDir.isDirectory() && !modelDir.mkdirs()) {
            throw new IOException("Failed to create model cache directory for " + spec.key);
        }

        if (!isOnnxReady(spec)) {
            File targetOnnx = onnxFile(spec);
            deleteIfExists(targetOnnx);
            downloadVerifiedOnnx(spec, targetOnnx, callback);
        }

        if (spec.hasYamlDict && !isYamlReady(spec)) {
            File targetYml = ymlFile(spec);
            deleteIfExists(targetYml);
            downloadNonEmptyYaml(spec, targetYml);
        }
    }

    private void downloadVerifiedOnnx(
            final OcrScript.ModelSpec spec,
            File targetOnnx,
            final ProgressCallback callback) throws IOException {
        File tmpOnnx = new File(targetOnnx.getParentFile(), ONNX_FILE_NAME + TMP_SUFFIX);
        deleteQuietly(tmpOnnx);

        updateDownloadProgress(spec.key, 0, callback);
        ProgressCallback wrappedProgress = new ProgressCallback() {
            @Override
            public void onProgress(String ignoredKey, int percent) {
                int clamped = Math.max(0, Math.min(100, percent));
                updateDownloadProgress(spec.key, clamped, callback);
            }
        };

        MessageDigest digest = newSha256Digest();
        CountingDigestOutputStream out = null;
        try {
            out = new CountingDigestOutputStream(new FileOutputStream(tmpOnnx), digest);
            fetcher.downloadTo(spec.onnxUrl(), out, wrappedProgress);
            out.flush();
            long bytesRead = out.bytesWritten();
            out.close();
            out = null;

            if (bytesRead != spec.expectedBytes || tmpOnnx.length() != spec.expectedBytes) {
                throw new IOException("Byte length mismatch for " + spec.key
                        + ": expected " + spec.expectedBytes + ", got " + bytesRead);
            }
            String actualSha256 = toLowerHex(digest.digest());
            String expectedSha256 = spec.expectedSha256.toLowerCase(Locale.ROOT);
            if (!expectedSha256.equals(actualSha256)) {
                throw new IOException("SHA-256 verification failed for " + spec.key);
            }

            replaceFileAtomically(tmpOnnx, targetOnnx);
            updateDownloadProgress(spec.key, 100, callback);
        } finally {
            closeQuietly(out);
            deleteQuietly(tmpOnnx);
        }
    }

    private void downloadNonEmptyYaml(OcrScript.ModelSpec spec, File targetYml) throws IOException {
        File tmpYml = new File(targetYml.getParentFile(), YML_FILE_NAME + TMP_SUFFIX);
        deleteQuietly(tmpYml);

        FileOutputStream out = null;
        try {
            out = new FileOutputStream(tmpYml);
            fetcher.downloadTo(spec.ymlUrl(), out, null);
            out.flush();
            out.close();
            out = null;

            if (tmpYml.length() <= 0L) {
                throw new IOException("Downloaded empty YAML dictionary for " + spec.key);
            }
            replaceFileAtomically(tmpYml, targetYml);
        } finally {
            closeQuietly(out);
            deleteQuietly(tmpYml);
        }
    }

    private void updateDownloadProgress(String key, int percent, ProgressCallback callback) {
        downloadState = new DownloadState(true, key, percent, "");
        if (callback != null) {
            callback.onProgress(key, percent);
        }
    }

    private void setErrorState(Throwable error) {
        String message = error.getMessage();
        if (message == null || message.trim().isEmpty()) {
            message = error.getClass().getSimpleName();
        }
        downloadState = new DownloadState(false, "", 0, message);
    }

    private boolean isOnnxReady(OcrScript.ModelSpec spec) {
        File file = onnxFile(spec);
        return file.isFile() && file.length() == spec.expectedBytes;
    }

    private boolean isYamlReady(OcrScript.ModelSpec spec) {
        File file = ymlFile(spec);
        return file.isFile() && file.length() > 0L;
    }

    private File modelDir(OcrScript.ModelSpec spec) {
        return new File(cacheRootDir, spec.key);
    }

    private File onnxFile(OcrScript.ModelSpec spec) {
        return new File(modelDir(spec), ONNX_FILE_NAME);
    }

    private File ymlFile(OcrScript.ModelSpec spec) {
        return new File(modelDir(spec), YML_FILE_NAME);
    }

    private static OcrScript resolveConcreteScript(OcrScript script) {
        if (script == null || script == OcrScript.AUTO || script.modelSpec() == null) {
            return OcrScript.resolveFromLanguageTag(null);
        }
        return script;
    }

    private static void replaceFileAtomically(File tmpFile, File targetFile) throws IOException {
        deleteIfExists(targetFile);
        if (!tmpFile.renameTo(targetFile)) {
            throw new IOException("Failed to move file into cache: " + targetFile.getName());
        }
    }

    private static void deleteIfExists(File file) throws IOException {
        if (file.exists() && !file.delete()) {
            throw new IOException("Failed to delete existing file: " + file.getName());
        }
    }

    private static void deleteQuietly(File file) {
        if (file != null && file.exists()) {
            //noinspection ResultOfMethodCallIgnored
            file.delete();
        }
    }

    private static void closeQuietly(OutputStream stream) {
        if (stream != null) {
            try {
                stream.close();
            } catch (IOException ignored) {
            }
        }
    }

    private static long directoryBytes(File dir) {
        if (dir == null || !dir.exists()) {
            return 0L;
        }
        if (dir.isFile()) {
            return dir.length();
        }
        File[] children = dir.listFiles();
        if (children == null) {
            return 0L;
        }
        long total = 0L;
        for (File child : children) {
            total += directoryBytes(child);
        }
        return total;
    }

    private static void deleteChildrenRecursively(File dir) {
        if (dir == null || !dir.exists()) {
            return;
        }
        File[] children = dir.listFiles();
        if (children == null) {
            return;
        }
        for (File child : children) {
            if (child.isDirectory()) {
                deleteChildrenRecursively(child);
            }
            //noinspection ResultOfMethodCallIgnored
            child.delete();
        }
    }

    private static MessageDigest newSha256Digest() throws IOException {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IOException("SHA-256 algorithm unavailable", e);
        }
    }

    private static String toLowerHex(byte[] bytes) {
        StringBuilder builder = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            builder.append(Character.forDigit((b >> 4) & 0xF, 16));
            builder.append(Character.forDigit(b & 0xF, 16));
        }
        return builder.toString();
    }

    private static void notifyStateChanged(Runnable onStateChanged) {
        if (onStateChanged == null) {
            return;
        }
        try {
            Looper mainLooper = Looper.getMainLooper();
            if (mainLooper != null && mainLooper != Looper.myLooper()) {
                new Handler(mainLooper).post(onStateChanged);
                return;
            }
        } catch (Throwable ignored) {
        }
        onStateChanged.run();
    }

    static URL validateHttpsUrl(String urlString) throws IOException {
        if (urlString == null || urlString.trim().isEmpty()) {
            throw new IOException("Download URL must not be empty");
        }
        URL url = new URL(urlString);
        ensureHttpsScheme(url);
        return url;
    }

    static URL resolveHttpsRedirect(URL currentUrl, String locationHeader) throws IOException {
        if (locationHeader == null || locationHeader.trim().isEmpty()) {
            throw new IOException("Redirect response missing Location header");
        }
        URL nextUrl = new URL(currentUrl, locationHeader.trim());
        ensureHttpsScheme(nextUrl);
        return nextUrl;
    }

    private static void ensureHttpsScheme(URL url) throws IOException {
        if (!"https".equalsIgnoreCase(url.getProtocol())) {
            throw new IOException("Only HTTPS URLs are permitted: " + url.getProtocol());
        }
        if (url.getHost() == null || url.getHost().trim().isEmpty()) {
            throw new IOException("Download URL must specify a host");
        }
    }

    static final class DefaultHttpFetcher implements HttpFetcher {
        private final UrlConnectionOpener opener;

        DefaultHttpFetcher() {
            this(new UrlConnectionOpener() {
                @Override
                public HttpURLConnection open(URL url) throws IOException {
                    return (HttpURLConnection) url.openConnection();
                }
            });
        }

        DefaultHttpFetcher(UrlConnectionOpener opener) {
            this.opener = opener;
        }

        @Override
        public void downloadTo(
                String urlString,
                OutputStream out,
                ProgressCallback progress) throws IOException {
            if (out == null) {
                throw new IllegalArgumentException("out must not be null");
            }
            URL currentUrl = validateHttpsUrl(urlString);

            for (int redirectCount = 0; redirectCount <= MAX_REDIRECTS; redirectCount++) {
                HttpURLConnection connection = opener.open(currentUrl);
                try {
                    connection.setInstanceFollowRedirects(false);
                    connection.setConnectTimeout(CONNECT_TIMEOUT_MS);
                    connection.setReadTimeout(READ_TIMEOUT_MS);
                    connection.setRequestMethod("GET");
                    connection.setRequestProperty("Accept-Encoding", "identity");

                    int status = connection.getResponseCode();
                    if (isRedirectStatus(status)) {
                        String location = connection.getHeaderField("Location");
                        if (redirectCount >= MAX_REDIRECTS) {
                            throw new IOException(
                                    "Exceeded maximum redirect hops (" + MAX_REDIRECTS + ")");
                        }
                        currentUrl = resolveHttpsRedirect(currentUrl, location);
                        continue;
                    }

                    if (status != HttpURLConnection.HTTP_OK) {
                        throw new IOException("HTTP " + status + " downloading model artifact");
                    }

                    streamResponseBody(connection, out, progress);
                    return;
                } finally {
                    connection.disconnect();
                }
            }
        }

        private static void streamResponseBody(
                HttpURLConnection connection,
                OutputStream out,
                ProgressCallback progress) throws IOException {
            long contentLength = parseContentLength(connection);
            InputStream input = null;
            try {
                input = connection.getInputStream();
                byte[] buffer = new byte[BUFFER_BYTES];
                long totalRead = 0L;
                int lastPercent = -1;
                int bytesRead;
                while ((bytesRead = input.read(buffer)) != -1) {
                    out.write(buffer, 0, bytesRead);
                    totalRead += bytesRead;
                    if (progress != null && contentLength > 0L) {
                        int percent = (int) Math.min(100L, (totalRead * 100L) / contentLength);
                        if (percent != lastPercent) {
                            lastPercent = percent;
                            progress.onProgress("", percent);
                        }
                    }
                }
                if (progress != null && lastPercent < 100) {
                    progress.onProgress("", 100);
                }
            } finally {
                if (input != null) {
                    try {
                        input.close();
                    } catch (IOException ignored) {
                    }
                }
                connection.disconnect();
            }
        }

        private static long parseContentLength(HttpURLConnection connection) {
            String header = connection.getHeaderField("Content-Length");
            if (header != null) {
                try {
                    long parsed = Long.parseLong(header.trim());
                    if (parsed >= 0L) {
                        return parsed;
                    }
                } catch (NumberFormatException ignored) {
                }
            }
            return connection.getContentLength();
        }

        private static boolean isRedirectStatus(int status) {
            return status == HttpURLConnection.HTTP_MOVED_PERM
                    || status == HttpURLConnection.HTTP_MOVED_TEMP
                    || status == HttpURLConnection.HTTP_SEE_OTHER
                    || status == 307
                    || status == 308;
        }
    }

    private static final class CountingDigestOutputStream extends FilterOutputStream {
        private final MessageDigest digest;
        private long bytesWritten;

        CountingDigestOutputStream(OutputStream out, MessageDigest digest) {
            super(out);
            this.digest = digest;
        }

        long bytesWritten() {
            return bytesWritten;
        }

        @Override
        public void write(int b) throws IOException {
            out.write(b);
            digest.update((byte) b);
            bytesWritten++;
        }

        @Override
        public void write(byte[] b, int off, int len) throws IOException {
            out.write(b, off, len);
            digest.update(b, off, len);
            bytesWritten += len;
        }
    }
}
