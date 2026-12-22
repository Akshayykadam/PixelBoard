package com.akshaykadam.pixelboard.extension.ocr;

import android.graphics.Bitmap;
import android.graphics.Point;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Assert;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public final class GoogleCloudVisionOcrClientTest {

    @Test
    public void sendsApiKeyOnlyInHeaderAndRequestsDocumentTextDetection() throws Exception {
        byte[] jpegPayload = new byte[] { 1, 2, 3, 4, 5 };
        OcrImageEncoder.EncodedImage image =
                new OcrImageEncoder.EncodedImage(jpegPayload, 800, 600, 1.0f);

        AtomicReference<String> capturedUrl = new AtomicReference<String>();
        AtomicReference<Map<String, String>> capturedHeaders =
                new AtomicReference<Map<String, String>>();
        AtomicReference<String> capturedBody = new AtomicReference<String>();

        OcrHttpClient stubHttp = new OcrHttpClient() {
            @Override
            public HttpResponse postJson(
                    String url,
                    Map<String, String> headers,
                    String jsonBody) {
                capturedUrl.set(url);
                capturedHeaders.set(new HashMap<String, String>(headers));
                capturedBody.set(jsonBody);
                return new HttpResponse(200, "{}");
            }
        };

        GoogleCloudVisionOcrClient client = new GoogleCloudVisionOcrClient(stubHttp);
        String apiKey = "AIzaSyTestSecretKeyValue";
        OcrResult.OcrDocument doc = client.recognize(image, apiKey);

        Assert.assertTrue(doc.isEmpty());
        Assert.assertEquals(
                "https://vision.googleapis.com/v1/images:annotate",
                capturedUrl.get());
        Assert.assertFalse(capturedUrl.get().contains("key="));
        Assert.assertFalse(capturedUrl.get().contains(apiKey));

        Assert.assertEquals(apiKey, capturedHeaders.get().get("X-Goog-Api-Key"));

        JSONObject body = new JSONObject(capturedBody.get());
        JSONArray requests = body.getJSONArray("requests");
        Assert.assertEquals(1, requests.length());
        JSONObject req = requests.getJSONObject(0);
        Assert.assertEquals(
                Base64.encodeToString(jpegPayload, Base64.NO_WRAP),
                req.getJSONObject("image").getString("content"));
        Assert.assertEquals(
                "DOCUMENT_TEXT_DETECTION",
                req.getJSONArray("features").getJSONObject(0).getString("type"));
    }

    @Test
    public void parsesCyrillicAndMixedLanguageFullTextAnnotationAndUnscalesCoordinates()
            throws Exception {
        OcrImageEncoder.EncodedImage image =
                new OcrImageEncoder.EncodedImage(new byte[] { 10, 20 }, 1000, 500, 0.5f);

        String responseJson = "{"
                + "\"responses\":[{"
                + "  \"fullTextAnnotation\":{"
                + "    \"text\":\"Привет мир\\nHello 42\","
                + "    \"pages\":[{"
                + "      \"blocks\":[{"
                + "        \"property\":{\"detectedLanguages\":[{\"languageCode\":\"ru\"}]},"
                + "        \"paragraphs\":[{"
                + "          \"words\":["
                + "            {"
                + "              \"property\":{\"detectedLanguages\":[{\"languageCode\":\"ru\"}]},"
                + "              \"boundingBox\":{\"vertices\":[{\"x\":10,\"y\":20},{\"x\":60,\"y\":20},{\"x\":60,\"y\":40},{\"x\":10,\"y\":40}]},"
                + "              \"symbols\":["
                + "                {\"text\":\"П\"},{\"text\":\"р\"},{\"text\":\"и\"},{\"text\":\"в\"},{\"text\":\"е\"},"
                + "                {\"text\":\"т\",\"property\":{\"detectedBreak\":{\"type\":\"SPACE\"}}}"
                + "              ]"
                + "            },"
                + "            {"
                + "              \"boundingBox\":{\"vertices\":[{\"x\":70,\"y\":20},{\"x\":120,\"y\":20},{\"x\":120,\"y\":40},{\"x\":70,\"y\":40}]},"
                + "              \"symbols\":["
                + "                {\"text\":\"м\"},{\"text\":\"и\"},"
                + "                {\"text\":\"р\",\"property\":{\"detectedBreak\":{\"type\":\"EOL_SURE_SPACE\"}}}"
                + "              ]"
                + "            },"
                + "            {"
                + "              \"property\":{\"detectedLanguages\":[{\"languageCode\":\"en\"}]},"
                + "              \"boundingBox\":{\"vertices\":[{\"y\":60},{\"x\":80,\"y\":60},{\"x\":80,\"y\":90},{\"y\":90}]},"
                + "              \"symbols\":["
                + "                {\"text\":\"H\"},{\"text\":\"e\"},{\"text\":\"l\"},{\"text\":\"l\"},"
                + "                {\"text\":\"o\",\"property\":{\"detectedBreak\":{\"type\":\"SPACE\"}}}"
                + "              ]"
                + "            },"
                + "            {"
                + "              \"property\":{\"detectedLanguages\":[{\"languageCode\":\"en\"}]},"
                + "              \"boundingBox\":{\"vertices\":[{\"x\":90,\"y\":60},{\"x\":550,\"y\":60},{\"x\":550,\"y\":90},{\"x\":90,\"y\":90}]},"
                + "              \"symbols\":["
                + "                {\"text\":\"4\"},"
                + "                {\"text\":\"2\",\"property\":{\"detectedBreak\":{\"type\":\"LINE_BREAK\"}}}"
                + "              ]"
                + "            }"
                + "          ]"
                + "        }]"
                + "      }]"
                + "    }]"
                + "  }"
                + "}]"
                + "}";

        OcrHttpClient stubHttp = new OcrHttpClient() {
            @Override
            public HttpResponse postJson(
                    String url,
                    Map<String, String> headers,
                    String jsonBody) {
                return new HttpResponse(200, responseJson);
            }
        };

        GoogleCloudVisionOcrClient client = new GoogleCloudVisionOcrClient(stubHttp);
        OcrResult.OcrDocument doc = client.recognize(image, "valid-key");

        Assert.assertFalse(doc.isEmpty());
        Assert.assertEquals("Привет мир\nHello 42", doc.fullText());
        Assert.assertEquals(1, doc.blocks.size());

        OcrResult.OcrBlock block = doc.blocks.get(0);
        Assert.assertEquals(2, block.lines.size());

        OcrResult.OcrLine line1 = block.lines.get(0);
        Assert.assertEquals("Привет мир", line1.text);
        Assert.assertEquals(2, line1.words.size());
        Assert.assertEquals("Привет", line1.words.get(0).text);
        Assert.assertEquals("ru", line1.words.get(0).language);
        Assert.assertEquals(new OcrResult.RectBox(20, 40, 120, 80), line1.words.get(0).bounds);
        Assert.assertEquals("мир", line1.words.get(1).text);
        Assert.assertEquals("ru", line1.words.get(1).language);
        Assert.assertEquals(new OcrResult.RectBox(140, 40, 240, 80), line1.words.get(1).bounds);

        OcrResult.OcrLine line2 = block.lines.get(1);
        Assert.assertEquals("Hello 42", line2.text);
        Assert.assertEquals(2, line2.words.size());
        Assert.assertEquals("Hello", line2.words.get(0).text);
        Assert.assertEquals("en", line2.words.get(0).language);
        Assert.assertEquals(new OcrResult.RectBox(0, 120, 160, 180), line2.words.get(0).bounds);
        Assert.assertEquals("42", line2.words.get(1).text);
        Assert.assertEquals(new OcrResult.RectBox(180, 120, 1000, 180), line2.words.get(1).bounds);

        for (OcrResult.OcrLine line : block.lines) {
            for (OcrResult.OcrWord word : line.words) {
                assertValidWordGeometry(word, 1000, 500);
            }
        }
    }

    @Test
    public void emptyOrMissingFullTextAnnotationReturnsEmptyDocument() throws Exception {
        OcrImageEncoder.EncodedImage image =
                new OcrImageEncoder.EncodedImage(new byte[] { 1 }, 400, 200, 1.0f);

        String[] payloads = new String[] {
                "{}",
                "{\"responses\":[]}",
                "{\"responses\":[{}]}",
                "{\"responses\":[{\"fullTextAnnotation\":{}}]}"
        };

        for (final String payload : payloads) {
            OcrHttpClient stubHttp = new OcrHttpClient() {
                @Override
                public HttpResponse postJson(
                        String url,
                        Map<String, String> headers,
                        String jsonBody) {
                    return new HttpResponse(200, payload);
                }
            };
            OcrResult.OcrDocument doc =
                    new GoogleCloudVisionOcrClient(stubHttp).recognize(image, "valid-key");
            Assert.assertTrue("Expected empty doc for " + payload, doc.isEmpty());
        }
    }

    @Test
    public void missingApiKeyAndHttpErrorsThrowOcrExceptionWithoutLeakingKey() {
        OcrImageEncoder.EncodedImage image =
                new OcrImageEncoder.EncodedImage(new byte[] { 1 }, 400, 200, 1.0f);

        AtomicBoolean httpCalled = new AtomicBoolean(false);
        OcrHttpClient trackingHttp = new OcrHttpClient() {
            @Override
            public HttpResponse postJson(
                    String url,
                    Map<String, String> headers,
                    String jsonBody) {
                httpCalled.set(true);
                return new HttpResponse(200, "{}");
            }
        };

        GoogleCloudVisionOcrClient noCallClient = new GoogleCloudVisionOcrClient(trackingHttp);
        for (String missingKey : new String[] { null, "", "   " }) {
            try {
                noCallClient.recognize(image, missingKey);
                Assert.fail("Expected OcrException for missing key");
            } catch (OcrException expected) {
                Assert.assertFalse(httpCalled.get());
            }
        }

        final String secretKey = "AIzaSySuperSecretLeakTest999";
        for (final int status : new int[] { 401, 403 }) {
            OcrHttpClient errorHttp = new OcrHttpClient() {
                @Override
                public HttpResponse postJson(
                        String url,
                        Map<String, String> headers,
                        String jsonBody) {
                    return new HttpResponse(
                            status,
                            "{\"error\":{\"message\":\"Denied key " + secretKey + "\"}}");
                }
            };
            try {
                new GoogleCloudVisionOcrClient(errorHttp).recognize(image, secretKey);
                Assert.fail("Expected OcrException for HTTP " + status);
            } catch (OcrException expected) {
                Assert.assertFalse(expected.getMessage().contains(secretKey));
                Assert.assertTrue(expected.getMessage().contains(String.valueOf(status)));
            }
        }

        OcrHttpClient ioFailureHttp = new OcrHttpClient() {
            @Override
            public HttpResponse postJson(
                    String url,
                    Map<String, String> headers,
                    String jsonBody) throws IOException {
                throw new IOException("Transport error with " + secretKey);
            }
        };
        try {
            new GoogleCloudVisionOcrClient(ioFailureHttp).recognize(image, secretKey);
            Assert.fail("Expected OcrException on IOException");
        } catch (OcrException expected) {
            Assert.assertFalse(expected.getMessage().contains(secretKey));
        }
    }

    @Test
    public void imageEncoderDownscalesLargeBitmapsAndPreservesSmallOnes() {
        Bitmap large = Bitmap.createBitmap(3200, 1600, Bitmap.Config.ARGB_8888);
        OcrImageEncoder.EncodedImage largeEncoded = OcrImageEncoder.encodeBitmap(large);
        Assert.assertEquals(3200, largeEncoded.originalWidth);
        Assert.assertEquals(1600, largeEncoded.originalHeight);
        Assert.assertEquals(0.5f, largeEncoded.scaleFactor, 1e-4f);
        Assert.assertTrue(largeEncoded.jpegBytes.length > 0);
        Assert.assertFalse(large.isRecycled());

        Bitmap small = Bitmap.createBitmap(800, 600, Bitmap.Config.ARGB_8888);
        OcrImageEncoder.EncodedImage smallEncoded = OcrImageEncoder.encodeBitmap(small);
        Assert.assertEquals(800, smallEncoded.originalWidth);
        Assert.assertEquals(600, smallEncoded.originalHeight);
        Assert.assertEquals(1.0f, smallEncoded.scaleFactor, 1e-4f);
        Assert.assertTrue(smallEncoded.jpegBytes.length > 0);
        Assert.assertFalse(small.isRecycled());

        try {
            OcrImageEncoder.encodeBitmap(null);
            Assert.fail("Expected IllegalArgumentException for null bitmap");
        } catch (IllegalArgumentException expected) {
            // Expected.
        }
    }

    private static void assertValidWordGeometry(
            OcrResult.OcrWord word,
            int maxWidth,
            int maxHeight) {
        Assert.assertFalse(word.text.trim().isEmpty());
        OcrResult.RectBox b = word.bounds;
        Assert.assertTrue(b.left >= 0);
        Assert.assertTrue(b.top >= 0);
        Assert.assertTrue(b.left < b.right);
        Assert.assertTrue(b.top < b.bottom);
        Assert.assertTrue(b.right <= maxWidth);
        Assert.assertTrue(b.bottom <= maxHeight);

        List<Point> corners = b.toAxisAlignedCorners();
        Assert.assertEquals(4, corners.size());
        Assert.assertEquals(new Point(b.left, b.top), corners.get(0));
        Assert.assertEquals(new Point(b.right, b.top), corners.get(1));
        Assert.assertEquals(new Point(b.right, b.bottom), corners.get(2));
        Assert.assertEquals(new Point(b.left, b.bottom), corners.get(3));
    }
}
