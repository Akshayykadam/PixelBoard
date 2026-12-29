package com.akshaykadam.pixelboard.extension.ocr;

import android.graphics.Point;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Assert;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public final class OpenAiVisionOcrClientTest {

    @Test
    public void normalizesBaseUrlAndSendsAuthorizationOnlyWhenApiKeyIsNonBlank() throws Exception {
        OcrImageEncoder.EncodedImage image =
                new OcrImageEncoder.EncodedImage(new byte[] { 7, 8, 9 }, 640, 480, 1.0f);

        String[][] cases = new String[][] {
                { "https://api.openai.com/v1", "https://api.openai.com/v1/chat/completions", "" },
                { "https://api.openai.com/v1/", "https://api.openai.com/v1/chat/completions", "   " },
                { "http://localhost:11434/v1/chat/completions", "http://localhost:11434/v1/chat/completions", null },
                { "http://127.0.0.1:8000/v1/", "http://127.0.0.1:8000/v1/chat/completions", "sk-secret-token" }
        };

        for (final String[] tc : cases) {
            final AtomicReference<String> capturedUrl = new AtomicReference<String>();
            final AtomicReference<Map<String, String>> capturedHeaders =
                    new AtomicReference<Map<String, String>>();
            final AtomicReference<String> capturedBody = new AtomicReference<String>();

            OcrHttpClient stubHttp = new OcrHttpClient() {
                @Override
                public HttpResponse postJson(
                        String url,
                        Map<String, String> headers,
                        String jsonBody) {
                    capturedUrl.set(url);
                    capturedHeaders.set(new HashMap<String, String>(headers));
                    capturedBody.set(jsonBody);
                    return new HttpResponse(200, "{\"choices\":[{\"message\":{\"content\":\"{\\\"lines\\\":[]}\"}}]}");
                }
            };

            OpenAiVisionOcrClient client = new OpenAiVisionOcrClient(stubHttp);
            OcrResult.OcrDocument doc = client.recognize(image, tc[0], tc[2], "qwen2.5-vl");

            Assert.assertTrue(doc.isEmpty());
            Assert.assertEquals(tc[1], capturedUrl.get());

            if (tc[2] == null || tc[2].trim().isEmpty()) {
                Assert.assertFalse(capturedHeaders.get().containsKey("Authorization"));
            } else {
                Assert.assertEquals(
                        "Bearer " + tc[2].trim(),
                        capturedHeaders.get().get("Authorization"));
            }

            JSONObject body = new JSONObject(capturedBody.get());
            Assert.assertEquals("qwen2.5-vl", body.getString("model"));
            JSONArray content = body.getJSONArray("messages")
                    .getJSONObject(0)
                    .getJSONArray("content");
            String imageUrl = content.getJSONObject(1)
                    .getJSONObject("image_url")
                    .getString("url");
            Assert.assertTrue(imageUrl.startsWith("data:image/jpeg;base64,"));
        }
    }

    @Test
    public void parsesCodeFencedJsonLinesWithNormalizedBoxesIntoOriginalImageCoordinates()
            throws Exception {
        OcrImageEncoder.EncodedImage image =
                new OcrImageEncoder.EncodedImage(new byte[] { 1, 2 }, 1000, 2000, 0.8f);

        String fencedContent = "```json\n"
                + "{\n"
                + "  \"lines\": [\n"
                + "    {\"text\": \"Привет мир\", \"box\": [100, 100, 200, 500]},\n"
                + "    {\"text\": \"OpenAI OCR\", \"box\": [300, 200, 350, 800]}\n"
                + "  ]\n"
                + "}\n"
                + "```";

        JSONObject responseObj = new JSONObject();
        JSONObject messageObj = new JSONObject();
        messageObj.put("content", fencedContent);
        JSONObject choiceObj = new JSONObject();
        choiceObj.put("message", messageObj);
        responseObj.put("choices", new JSONArray().put(choiceObj));
        final String responseJson = responseObj.toString();

        OcrHttpClient stubHttp = new OcrHttpClient() {
            @Override
            public HttpResponse postJson(
                    String url,
                    Map<String, String> headers,
                    String jsonBody) {
                return new HttpResponse(200, responseJson);
            }
        };

        OpenAiVisionOcrClient client = new OpenAiVisionOcrClient(stubHttp);
        OcrResult.OcrDocument doc = client.recognize(
                image,
                "https://api.openai.com/v1",
                "sk-valid",
                "gpt-4o-mini");

        Assert.assertFalse(doc.isEmpty());
        Assert.assertEquals("Привет мир\nOpenAI OCR", doc.fullText());
        Assert.assertEquals(2, doc.blocks.size());

        OcrResult.OcrLine line1 = doc.blocks.get(0).lines.get(0);
        Assert.assertEquals(new OcrResult.RectBox(100, 200, 500, 400), line1.bounds);
        Assert.assertEquals(2, line1.words.size());
        Assert.assertEquals("Привет", line1.words.get(0).text);
        Assert.assertEquals("мир", line1.words.get(1).text);
        Assert.assertTrue(line1.words.get(0).bounds.right <= line1.words.get(1).bounds.left);

        OcrResult.OcrLine line2 = doc.blocks.get(1).lines.get(0);
        Assert.assertEquals(new OcrResult.RectBox(200, 600, 800, 700), line2.bounds);
        Assert.assertEquals(2, line2.words.size());
        Assert.assertEquals("OpenAI", line2.words.get(0).text);
        Assert.assertEquals("OCR", line2.words.get(1).text);
        Assert.assertTrue(line2.words.get(0).bounds.right <= line2.words.get(1).bounds.left);

        for (OcrResult.OcrBlock block : doc.blocks) {
            for (OcrResult.OcrLine line : block.lines) {
                for (OcrResult.OcrWord word : line.words) {
                    assertValidWordGeometry(word, 1000, 2000);
                }
            }
        }

        // Also verify content-part array responses (choices[0].message.content as JSONArray).
        final String arrayContentResponse = new JSONObject()
                .put("choices", new JSONArray().put(
                        new JSONObject().put("message", new JSONObject().put("content",
                                new JSONArray().put(new JSONObject()
                                        .put("type", "text")
                                        .put("text", fencedContent))))))
                .toString();
        OcrResult.OcrDocument arrayDoc = new OpenAiVisionOcrClient(new OcrHttpClient() {
            @Override
            public HttpResponse postJson(String url, Map<String, String> headers, String jsonBody) {
                return new HttpResponse(200, arrayContentResponse);
            }
        }).recognize(image, "https://api.openai.com/v1", "sk-valid", "gpt-4o-mini");
        Assert.assertEquals("Привет мир\nOpenAI OCR", arrayDoc.fullText());
    }

    @Test
    public void parsesCodeFencedJsonWrappedInLeadingAndTrailingCommentary() throws Exception {
        OcrImageEncoder.EncodedImage image =
                new OcrImageEncoder.EncodedImage(new byte[] { 1, 2 }, 1000, 1000, 1.0f);

        String commentaryWrappedJson = "Here is the recognized text from the image:\n"
                + "```json\n"
                + "{\n"
                + "  \"lines\": [\n"
                + "    {\"text\": \"Привет мир\", \"box\": [100, 100, 200, 500]},\n"
                + "    {\"text\": \"Комментарий убран\", \"box\": [300, 200, 400, 800]}\n"
                + "  ]\n"
                + "}\n"
                + "```\n"
                + "Let me know if you need anything else.";

        final String response1 = new JSONObject()
                .put("choices", new JSONArray().put(
                        new JSONObject().put("message",
                                new JSONObject().put("content", commentaryWrappedJson))))
                .toString();

        OcrResult.OcrDocument doc1 = new OpenAiVisionOcrClient(new OcrHttpClient() {
            @Override
            public HttpResponse postJson(String url, Map<String, String> headers, String jsonBody) {
                return new HttpResponse(200, response1);
            }
        }).recognize(image, "https://api.openai.com/v1", "sk-valid", "gpt-4o-mini");

        Assert.assertEquals("Привет мир\nКомментарий убран", doc1.fullText());
        Assert.assertEquals(1, doc1.blocks.size());
        Assert.assertEquals(2, doc1.blocks.get(0).lines.size());
        Assert.assertEquals(
                new OcrResult.RectBox(100, 100, 500, 200),
                doc1.blocks.get(0).lines.get(0).bounds);
        Assert.assertEquals(
                new OcrResult.RectBox(200, 300, 800, 400),
                doc1.blocks.get(0).lines.get(1).bounds);

        String crlfPlainFence = "Result:\r\n```\r\n{\"lines\":[{\"text\":\"CRLF OK\",\"box\":[0,0,100,200]}]}\r\n```\r\nDone.";
        final String response2 = new JSONObject()
                .put("choices", new JSONArray().put(
                        new JSONObject().put("message",
                                new JSONObject().put("content", crlfPlainFence))))
                .toString();
        OcrResult.OcrDocument doc2 = new OpenAiVisionOcrClient(new OcrHttpClient() {
            @Override
            public HttpResponse postJson(String url, Map<String, String> headers, String jsonBody) {
                return new HttpResponse(200, response2);
            }
        }).recognize(image, "https://api.openai.com/v1", "sk-valid", "gpt-4o-mini");
        Assert.assertEquals("CRLF OK", doc2.fullText());

        String rawJsonContainingBackticks = "{\"lines\":[{\"text\":\"code ``` snippet\",\"box\":[0,0,100,300]}]}";
        final String response3 = new JSONObject()
                .put("choices", new JSONArray().put(
                        new JSONObject().put("message",
                                new JSONObject().put("content", rawJsonContainingBackticks))))
                .toString();
        OcrResult.OcrDocument doc3 = new OpenAiVisionOcrClient(new OcrHttpClient() {
            @Override
            public HttpResponse postJson(String url, Map<String, String> headers, String jsonBody) {
                return new HttpResponse(200, response3);
            }
        }).recognize(image, "https://api.openai.com/v1", "sk-valid", "gpt-4o-mini");
        Assert.assertEquals("code ``` snippet", doc3.fullText());
    }

    @Test
    public void fallsBackToPlainTextLayoutWhenModelIgnoresJsonSchema() throws Exception {
        OcrImageEncoder.EncodedImage image =
                new OcrImageEncoder.EncodedImage(new byte[] { 1, 2 }, 900, 600, 1.0f);

        JSONObject responseObj = new JSONObject()
                .put("choices", new JSONArray().put(
                        new JSONObject().put("message",
                                new JSONObject().put("content", "Первая строка\nВторая строка"))));
        final String responseJson = responseObj.toString();

        OcrHttpClient stubHttp = new OcrHttpClient() {
            @Override
            public HttpResponse postJson(
                    String url,
                    Map<String, String> headers,
                    String jsonBody) {
                return new HttpResponse(200, responseJson);
            }
        };

        OcrResult.OcrDocument doc = new OpenAiVisionOcrClient(stubHttp)
                .recognize(image, "http://localhost:11434/v1", "", "llava");

        Assert.assertFalse(doc.isEmpty());
        Assert.assertEquals("Первая строка\nВторая строка", doc.fullText());

        int totalWords = 0;
        for (OcrResult.OcrBlock block : doc.blocks) {
            for (OcrResult.OcrLine line : block.lines) {
                for (OcrResult.OcrWord word : line.words) {
                    assertValidWordGeometry(word, 900, 600);
                    totalWords++;
                }
            }
        }
        Assert.assertEquals(4, totalWords);
    }

    @Test
    public void handlesEmptyResponsesMalformedCoordinatesAndErrorsSafely() throws Exception {
        OcrImageEncoder.EncodedImage image =
                new OcrImageEncoder.EncodedImage(new byte[] { 1 }, 500, 400, 1.0f);

        String[] emptyResponses = new String[] {
                "{}",
                "{\"choices\":[]}",
                "{\"choices\":[{\"message\":{\"content\":\"\"}}]}",
                "{\"choices\":[{\"message\":{\"content\":\"   \"}}]}",
                "{\"choices\":[{\"message\":{\"content\":\"{\\\"lines\\\":[]}\"}}]}"
        };
        for (final String payload : emptyResponses) {
            OcrHttpClient stubHttp = new OcrHttpClient() {
                @Override
                public HttpResponse postJson(
                        String url,
                        Map<String, String> headers,
                        String jsonBody) {
                    return new HttpResponse(200, payload);
                }
            };
            OcrResult.OcrDocument doc = new OpenAiVisionOcrClient(stubHttp)
                    .recognize(image, "https://api.openai.com/v1", "sk-x", "gpt-4o");
            Assert.assertTrue("Expected empty doc for " + payload, doc.isEmpty());
        }

        // Swapped and out-of-range coordinates plus malformed box entry should clamp safely.
        String weirdJson = "{\"lines\":["
                + "{\"text\":\"Clamped\",\"box\":[900, 1200, -50, 800]},"
                + "{\"text\":\"Fallback\",\"box\":[10, 20]}"
                + "]}";
        final String wrapped = new JSONObject()
                .put("choices", new JSONArray().put(
                        new JSONObject().put("message",
                                new JSONObject().put("content", weirdJson))))
                .toString();

        OcrHttpClient weirdHttp = new OcrHttpClient() {
            @Override
            public HttpResponse postJson(
                    String url,
                    Map<String, String> headers,
                    String jsonBody) {
                return new HttpResponse(200, wrapped);
            }
        };

        OcrResult.OcrDocument clampedDoc = new OpenAiVisionOcrClient(weirdHttp)
                .recognize(image, "https://api.openai.com/v1", "sk-x", "gpt-4o");
        Assert.assertFalse(clampedDoc.isEmpty());
        for (OcrResult.OcrBlock block : clampedDoc.blocks) {
            for (OcrResult.OcrLine line : block.lines) {
                for (OcrResult.OcrWord word : line.words) {
                    assertValidWordGeometry(word, 500, 400);
                }
            }
        }

        final String secretKey = "sk-super-secret-leak-999";
        OcrHttpClient errorHttp = new OcrHttpClient() {
            @Override
            public HttpResponse postJson(
                    String url,
                    Map<String, String> headers,
                    String jsonBody) {
                return new HttpResponse(
                        401,
                        "{\"error\":{\"message\":\"Bad token " + secretKey + "\"}}");
            }
        };
        try {
            new OpenAiVisionOcrClient(errorHttp)
                    .recognize(image, "https://api.openai.com/v1", secretKey, "gpt-4o");
            Assert.fail("Expected OcrException on HTTP 401");
        } catch (OcrException expected) {
            Assert.assertFalse(expected.getMessage().contains(secretKey));
            Assert.assertTrue(expected.getMessage().contains("401"));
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
