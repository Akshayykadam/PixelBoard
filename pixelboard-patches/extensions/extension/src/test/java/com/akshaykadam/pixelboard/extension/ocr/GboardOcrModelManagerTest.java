package com.akshaykadam.pixelboard.extension.ocr;

import org.junit.Assert;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

public final class GboardOcrModelManagerTest {

    @Rule
    public final TemporaryFolder tempFolder = new TemporaryFolder();

    @Test
    public void downloadsDetectorAndRecognizerAndReusesDiskCacheOnSecondCall() throws Exception {
        byte[] detBytes = "fake-det-onnx-payload".getBytes(StandardCharsets.UTF_8);
        byte[] cyrBytes = "fake-cyrillic-onnx-payload".getBytes(StandardCharsets.UTF_8);
        byte[] cyrYml = "PostProcess:\n  character_dict:\n    - А\n".getBytes(StandardCharsets.UTF_8);

        OcrScript.ModelSpec detSpec = new OcrScript.ModelSpec(
                OcrScript.DETECTOR.key,
                OcrScript.DETECTOR.repoId,
                detBytes.length,
                sha256Hex(detBytes),
                false);
        OcrScript.ModelSpec cyrSpec = new OcrScript.ModelSpec(
                OcrScript.CYRILLIC.modelSpec().key,
                OcrScript.CYRILLIC.modelSpec().repoId,
                cyrBytes.length,
                sha256Hex(cyrBytes),
                true);

        Map<String, byte[]> payloads = new HashMap<String, byte[]>();
        payloads.put(detSpec.onnxUrl(), detBytes);
        payloads.put(cyrSpec.onnxUrl(), cyrBytes);
        payloads.put(cyrSpec.ymlUrl(), cyrYml);

        AtomicInteger fetchCount = new AtomicInteger(0);
        GboardOcrModelManager.HttpFetcher fetcher = new GboardOcrModelManager.HttpFetcher() {
            @Override
            public void downloadTo(
                    String url,
                    OutputStream out,
                    GboardOcrModelManager.ProgressCallback progress) throws IOException {
                fetchCount.incrementAndGet();
                byte[] data = payloads.get(url);
                if (data == null) {
                    throw new IOException("Unexpected URL: " + url);
                }
                if (progress != null) {
                    progress.onProgress("", 50);
                }
                out.write(data);
                if (progress != null) {
                    progress.onProgress("", 100);
                }
            }
        };

        File root = tempFolder.newFolder("ocr_models");
        GboardOcrModelManager manager = new GboardOcrModelManager(
                root,
                fetcher,
                testResolver(detSpec, OcrScript.CYRILLIC, cyrSpec));

        Assert.assertFalse(manager.isDetectorReady());
        Assert.assertFalse(manager.isScriptReady(OcrScript.CYRILLIC));
        Assert.assertEquals(0L, manager.getTotalCacheBytes());
        Assert.assertTrue(manager.getInstalledScripts().isEmpty());

        List<String> progressKeys = new ArrayList<String>();
        GboardOcrModelManager.ModelFiles first = manager.ensureModelsReady(
                OcrScript.CYRILLIC,
                new GboardOcrModelManager.ProgressCallback() {
                    @Override
                    public void onProgress(String modelKey, int percent) {
                        progressKeys.add(modelKey + ":" + percent);
                    }
                });

        Assert.assertEquals(3, fetchCount.get());
        Assert.assertTrue(first.detectorOnnx.isFile());
        Assert.assertTrue(first.recognizerOnnx.isFile());
        Assert.assertNotNull(first.recognizerYml);
        Assert.assertTrue(first.recognizerYml.isFile());
        Assert.assertTrue(manager.isDetectorReady());
        Assert.assertTrue(manager.isScriptReady(OcrScript.CYRILLIC));
        Assert.assertEquals(
                Collections.singletonList(OcrScript.CYRILLIC),
                manager.getInstalledScripts());
        Assert.assertEquals(
                (long) detBytes.length + cyrBytes.length + cyrYml.length,
                manager.getTotalCacheBytes());
        Assert.assertFalse(progressKeys.isEmpty());

        GboardOcrModelManager.DownloadState state = manager.getDownloadState();
        Assert.assertFalse(state.downloading);
        Assert.assertEquals("", state.lastError);

        GboardOcrModelManager.ModelFiles second = manager.ensureModelsReady(OcrScript.CYRILLIC, null);
        Assert.assertEquals(3, fetchCount.get());
        Assert.assertEquals(first.detectorOnnx, second.detectorOnnx);
        Assert.assertEquals(first.recognizerOnnx, second.recognizerOnnx);
        Assert.assertEquals(first.recognizerYml, second.recognizerYml);
    }

    @Test
    public void sha256MismatchThrowsRemovesTmpLeavesNotReadyAndSetsLastError() throws Exception {
        byte[] validDet = "valid-det-bytes".getBytes(StandardCharsets.UTF_8);
        byte[] wrongContentSameLength = "WRONG-det-bytes".getBytes(StandardCharsets.UTF_8);
        Assert.assertEquals(validDet.length, wrongContentSameLength.length);

        OcrScript.ModelSpec detSpec = new OcrScript.ModelSpec(
                OcrScript.DETECTOR.key,
                OcrScript.DETECTOR.repoId,
                validDet.length,
                sha256Hex(validDet),
                false);
        OcrScript.ModelSpec enSpec = new OcrScript.ModelSpec(
                OcrScript.EN.modelSpec().key,
                OcrScript.EN.modelSpec().repoId,
                4,
                sha256Hex("test".getBytes(StandardCharsets.UTF_8)),
                true);

        GboardOcrModelManager.HttpFetcher badHashFetcher = new GboardOcrModelManager.HttpFetcher() {
            @Override
            public void downloadTo(
                    String url,
                    OutputStream out,
                    GboardOcrModelManager.ProgressCallback progress) throws IOException {
                out.write(wrongContentSameLength);
            }
        };

        File root = tempFolder.newFolder("ocr_bad_sha");
        GboardOcrModelManager manager = new GboardOcrModelManager(
                root,
                badHashFetcher,
                testResolver(detSpec, OcrScript.EN, enSpec));

        try {
            manager.ensureModelsReady(OcrScript.EN, null);
            Assert.fail("Expected IOException on SHA-256 mismatch");
        } catch (IOException expected) {
            Assert.assertTrue(expected.getMessage().toLowerCase(Locale.ROOT).contains("sha"));
        }

        Assert.assertFalse(manager.isDetectorReady());
        Assert.assertFalse(manager.isScriptReady(OcrScript.EN));
        Assert.assertEquals(0L, manager.getTotalCacheBytes());
        assertNoTmpFiles(root);

        GboardOcrModelManager.DownloadState state = manager.getDownloadState();
        Assert.assertFalse(state.downloading);
        Assert.assertNotNull(state.lastError);
        Assert.assertFalse(state.lastError.isEmpty());
    }

    @Test
    public void partialStreamFailureLeavesNoTmpOrCorruptTargetFile() throws Exception {
        byte[] detBytes = "det-bytes".getBytes(StandardCharsets.UTF_8);
        OcrScript.ModelSpec detSpec = new OcrScript.ModelSpec(
                OcrScript.DETECTOR.key,
                OcrScript.DETECTOR.repoId,
                detBytes.length,
                sha256Hex(detBytes),
                false);
        OcrScript.ModelSpec cyrSpec = new OcrScript.ModelSpec(
                OcrScript.CYRILLIC.modelSpec().key,
                OcrScript.CYRILLIC.modelSpec().repoId,
                100L,
                sha256Hex(new byte[100]),
                true);

        GboardOcrModelManager.HttpFetcher partialFailFetcher = new GboardOcrModelManager.HttpFetcher() {
            @Override
            public void downloadTo(
                    String url,
                    OutputStream out,
                    GboardOcrModelManager.ProgressCallback progress) throws IOException {
                if (url.equals(detSpec.onnxUrl())) {
                    out.write("part".getBytes(StandardCharsets.UTF_8));
                    throw new IOException("Simulated network drop");
                }
            }
        };

        File root = tempFolder.newFolder("ocr_partial");
        GboardOcrModelManager manager = new GboardOcrModelManager(
                root,
                partialFailFetcher,
                testResolver(detSpec, OcrScript.CYRILLIC, cyrSpec));

        try {
            manager.ensureModelsReady(OcrScript.CYRILLIC, null);
            Assert.fail("Expected IOException on partial stream");
        } catch (IOException expected) {
            Assert.assertTrue(expected.getMessage().contains("Simulated network drop"));
        }

        Assert.assertFalse(new File(root, "det/inference.onnx").exists());
        Assert.assertFalse(manager.isDetectorReady());
        Assert.assertFalse(manager.isScriptReady(OcrScript.CYRILLIC));
        Assert.assertEquals(0L, manager.getTotalCacheBytes());
        assertNoTmpFiles(root);
    }

    @Test
    public void clearAllModelsDeletesCachedFilesAndResetsBytesToZero() throws Exception {
        byte[] detBytes = "det-cache".getBytes(StandardCharsets.UTF_8);
        byte[] enBytes = "en-cache".getBytes(StandardCharsets.UTF_8);
        byte[] enYml = "PostProcess:\n  character_dict:\n    - a\n".getBytes(StandardCharsets.UTF_8);

        OcrScript.ModelSpec detSpec = new OcrScript.ModelSpec(
                OcrScript.DETECTOR.key,
                OcrScript.DETECTOR.repoId,
                detBytes.length,
                sha256Hex(detBytes),
                false);
        OcrScript.ModelSpec enSpec = new OcrScript.ModelSpec(
                OcrScript.EN.modelSpec().key,
                OcrScript.EN.modelSpec().repoId,
                enBytes.length,
                sha256Hex(enBytes),
                true);

        Map<String, byte[]> payloads = new HashMap<String, byte[]>();
        payloads.put(detSpec.onnxUrl(), detBytes);
        payloads.put(enSpec.onnxUrl(), enBytes);
        payloads.put(enSpec.ymlUrl(), enYml);

        GboardOcrModelManager manager = new GboardOcrModelManager(
                tempFolder.newFolder("ocr_clear"),
                (url, out, progress) -> out.write(payloads.get(url)),
                testResolver(detSpec, OcrScript.EN, enSpec));

        manager.ensureModelsReady(OcrScript.EN, null);
        Assert.assertTrue(manager.getTotalCacheBytes() > 0L);
        Assert.assertTrue(manager.isScriptReady(OcrScript.EN));

        manager.clearAllModels();

        Assert.assertEquals(0L, manager.getTotalCacheBytes());
        Assert.assertFalse(manager.isDetectorReady());
        Assert.assertFalse(manager.isScriptReady(OcrScript.EN));
        Assert.assertTrue(manager.getInstalledScripts().isEmpty());
    }

    @Test
    public void defaultFetcherRejectsNonHttpsUrlsAndNonHttpsRedirects() throws Exception {
        GboardOcrModelManager.DefaultHttpFetcher insecureRedirectFetcher =
                new GboardOcrModelManager.DefaultHttpFetcher(new GboardOcrModelManager.UrlConnectionOpener() {
                    @Override
                    public HttpURLConnection open(URL url) {
                        return new StubHttpUrlConnection(
                                url,
                                302,
                                "http://insecure.cdn.example.com/inference.onnx",
                                new byte[0]);
                    }
                });

        try {
            insecureRedirectFetcher.downloadTo(
                    "https://huggingface.co/PaddlePaddle/PP-OCRv5_mobile_det_onnx/resolve/main/inference.onnx",
                    new java.io.ByteArrayOutputStream(),
                    null);
            Assert.fail("Expected IOException for non-HTTPS redirect");
        } catch (IOException expected) {
            Assert.assertTrue(expected.getMessage().toLowerCase(Locale.ROOT).contains("https"));
        }

        try {
            insecureRedirectFetcher.downloadTo(
                    "http://huggingface.co/PaddlePaddle/PP-OCRv5_mobile_det_onnx/resolve/main/inference.onnx",
                    new java.io.ByteArrayOutputStream(),
                    null);
            Assert.fail("Expected IOException for non-HTTPS initial URL");
        } catch (IOException expected) {
            Assert.assertTrue(expected.getMessage().toLowerCase(Locale.ROOT).contains("https"));
        }
    }

    @Test
    public void defaultFetcherFollowsValidHttpsRedirectsIncludingRelativeLocation() throws Exception {
        byte[] payload = "redirected-model-content".getBytes(StandardCharsets.UTF_8);
        GboardOcrModelManager.DefaultHttpFetcher redirectFetcher =
                new GboardOcrModelManager.DefaultHttpFetcher(new GboardOcrModelManager.UrlConnectionOpener() {
                    @Override
                    public HttpURLConnection open(URL url) {
                        String s = url.toString();
                        if (s.equals("https://huggingface.co/repo/resolve/main/inference.onnx")) {
                            return new StubHttpUrlConnection(url, 302, "/cdn/blob/123", new byte[0]);
                        }
                        if (s.equals("https://huggingface.co/cdn/blob/123")) {
                            return new StubHttpUrlConnection(
                                    url,
                                    307,
                                    "https://cas-bridge.xethub.hf.co/file.onnx",
                                    new byte[0]);
                        }
                        return new StubHttpUrlConnection(url, 200, null, payload);
                    }
                });

        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        redirectFetcher.downloadTo(
                "https://huggingface.co/repo/resolve/main/inference.onnx",
                out,
                null);
        Assert.assertArrayEquals(payload, out.toByteArray());

        GboardOcrModelManager.DefaultHttpFetcher tooManyRedirectsFetcher =
                new GboardOcrModelManager.DefaultHttpFetcher(new GboardOcrModelManager.UrlConnectionOpener() {
                    @Override
                    public HttpURLConnection open(URL url) {
                        return new StubHttpUrlConnection(
                                url,
                                302,
                                "https://huggingface.co/next",
                                new byte[0]);
                    }
                });
        try {
            tooManyRedirectsFetcher.downloadTo(
                    "https://huggingface.co/start",
                    new java.io.ByteArrayOutputStream(),
                    null);
            Assert.fail("Expected IOException when exceeding 5 redirects");
        } catch (IOException expected) {
            Assert.assertTrue(expected.getMessage().toLowerCase(Locale.ROOT).contains("redirect"));
        }
    }

    @Test
    public void autoOrNullScriptResolvesToConcreteLocaleScript() throws Exception {
        Locale previous = Locale.getDefault();
        try {
            Locale.setDefault(Locale.US);
            byte[] detBytes = "det".getBytes(StandardCharsets.UTF_8);
            byte[] enBytes = "en".getBytes(StandardCharsets.UTF_8);
            byte[] enYml = "PostProcess:\n  character_dict:\n    - e\n".getBytes(StandardCharsets.UTF_8);

            OcrScript.ModelSpec detSpec = new OcrScript.ModelSpec(
                    "det", "test/det", detBytes.length, sha256Hex(detBytes), false);
            OcrScript.ModelSpec enSpec = new OcrScript.ModelSpec(
                    "en", "test/en", enBytes.length, sha256Hex(enBytes), true);

            Map<String, byte[]> payloads = new HashMap<String, byte[]>();
            payloads.put(detSpec.onnxUrl(), detBytes);
            payloads.put(enSpec.onnxUrl(), enBytes);
            payloads.put(enSpec.ymlUrl(), enYml);

            GboardOcrModelManager manager = new GboardOcrModelManager(
                    tempFolder.newFolder("ocr_auto"),
                    (url, out, progress) -> out.write(payloads.get(url)),
                    testResolver(detSpec, OcrScript.EN, enSpec));

            CountDownLatch done = new CountDownLatch(1);
            manager.downloadInBackground(OcrScript.AUTO, new Runnable() {
                @Override
                public void run() {
                    if (!manager.getDownloadState().downloading && manager.isScriptReady(null)) {
                        done.countDown();
                    }
                }
            });
            Assert.assertTrue(done.await(5, TimeUnit.SECONDS));
            Assert.assertTrue(manager.isScriptReady(OcrScript.AUTO));
            Assert.assertTrue(manager.isScriptReady(null));

            CountDownLatch cachedDone = new CountDownLatch(1);
            manager.downloadInBackground(OcrScript.AUTO, new Runnable() {
                @Override
                public void run() {
                    if (!manager.getDownloadState().downloading) {
                        cachedDone.countDown();
                    }
                }
            });
            Assert.assertTrue(cachedDone.await(5, TimeUnit.SECONDS));
            Assert.assertFalse(manager.getDownloadState().downloading);
        } finally {
            Locale.setDefault(previous);
        }
    }

    private static GboardOcrModelManager.SpecResolver testResolver(
            OcrScript.ModelSpec detSpec,
            OcrScript targetScript,
            OcrScript.ModelSpec recSpec) {
        return new GboardOcrModelManager.SpecResolver() {
            @Override
            public OcrScript.ModelSpec detector() {
                return detSpec;
            }

            @Override
            public OcrScript.ModelSpec recognizer(OcrScript script) {
                return script == targetScript ? recSpec : script.modelSpec();
            }
        };
    }

    private static String sha256Hex(byte[] bytes) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        byte[] hash = digest.digest(bytes);
        StringBuilder sb = new StringBuilder(hash.length * 2);
        for (byte b : hash) {
            sb.append(Character.forDigit((b >> 4) & 0xF, 16));
            sb.append(Character.forDigit(b & 0xF, 16));
        }
        return sb.toString();
    }

    private static void assertNoTmpFiles(File dir) {
        File[] children = dir.listFiles();
        if (children == null) {
            return;
        }
        for (File child : children) {
            if (child.isDirectory()) {
                assertNoTmpFiles(child);
            } else {
                Assert.assertFalse("Unexpected leftover tmp file: " + child.getName(),
                        child.getName().endsWith(".tmp"));
            }
        }
    }

    private static final class StubHttpUrlConnection extends HttpURLConnection {
        private final int statusCode;
        private final String location;
        private final byte[] body;

        StubHttpUrlConnection(URL u, int statusCode, String location, byte[] body) {
            super(u);
            this.statusCode = statusCode;
            this.location = location;
            this.body = body;
        }

        @Override
        public void disconnect() {
        }

        @Override
        public boolean usingProxy() {
            return false;
        }

        @Override
        public void connect() {
        }

        @Override
        public int getResponseCode() {
            return statusCode;
        }

        @Override
        public String getHeaderField(String name) {
            if ("Location".equalsIgnoreCase(name)) {
                return location;
            }
            if ("Content-Length".equalsIgnoreCase(name) && statusCode == 200) {
                return String.valueOf(body.length);
            }
            return null;
        }

        @Override
        public InputStream getInputStream() {
            return new ByteArrayInputStream(body);
        }
    }
}
