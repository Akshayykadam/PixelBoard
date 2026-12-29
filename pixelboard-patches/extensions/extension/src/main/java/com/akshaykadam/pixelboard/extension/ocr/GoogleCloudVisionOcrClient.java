package com.akshaykadam.pixelboard.extension.ocr;

import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Cloud OCR client backed by Google Cloud Vision {@code images:annotate} ({@code DOCUMENT_TEXT_DETECTION}).
 */
public final class GoogleCloudVisionOcrClient {
    public static final String ENDPOINT_URL = "https://vision.googleapis.com/v1/images:annotate";

    private final OcrHttpClient httpClient;

    public GoogleCloudVisionOcrClient() {
        this(new OcrHttpClient());
    }

    public GoogleCloudVisionOcrClient(OcrHttpClient httpClient) {
        if (httpClient == null) {
            throw new IllegalArgumentException("httpClient must not be null");
        }
        this.httpClient = httpClient;
    }

    public OcrResult.OcrDocument recognize(OcrImageEncoder.EncodedImage image, String apiKey)
            throws OcrException {
        if (image == null) {
            throw new OcrException("Encoded image must not be null");
        }
        String trimmedKey = apiKey == null ? "" : apiKey.trim();
        if (trimmedKey.isEmpty()) {
            throw new OcrException("Google Cloud Vision API key is required");
        }

        String requestBody;
        try {
            requestBody = buildRequestJson(image.jpegBytes);
        } catch (JSONException e) {
            throw new OcrException("Failed to serialize Google Cloud Vision request", e);
        }

        Map<String, String> headers = new HashMap<String, String>();
        headers.put("X-Goog-Api-Key", trimmedKey);

        OcrHttpClient.HttpResponse response;
        try {
            response = httpClient.postJson(ENDPOINT_URL, headers, requestBody);
        } catch (IOException e) {
            throw new OcrException(
                    "Google Cloud Vision request failed: "
                            + OcrHttpClient.redactSecret(e.getMessage(), trimmedKey),
                    e);
        }

        if (response.statusCode >= 400) {
            throw new OcrException(OcrHttpClient.buildHttpErrorMessage(
                    "Google Cloud Vision",
                    response.statusCode,
                    response.body,
                    trimmedKey));
        }

        return parseResponse(response.body, image, trimmedKey);
    }

    private static String buildRequestJson(byte[] jpegBytes) throws JSONException {
        String encoded = Base64.encodeToString(jpegBytes, Base64.NO_WRAP);
        JSONObject imageObj = new JSONObject().put("content", encoded);
        JSONObject featureObj = new JSONObject().put("type", "DOCUMENT_TEXT_DETECTION");
        JSONObject requestItem = new JSONObject()
                .put("image", imageObj)
                .put("features", new JSONArray().put(featureObj));
        return new JSONObject()
                .put("requests", new JSONArray().put(requestItem))
                .toString();
    }

    private static OcrResult.OcrDocument parseResponse(
            String body,
            OcrImageEncoder.EncodedImage image,
            String secretKey) throws OcrException {
        if (body == null || body.trim().isEmpty()) {
            return OcrResult.OcrDocument.empty();
        }

        JSONObject root;
        try {
            root = new JSONObject(body);
        } catch (JSONException e) {
            throw new OcrException("Invalid Google Cloud Vision JSON response", e);
        }

        JSONArray responses = root.optJSONArray("responses");
        if (responses == null || responses.length() == 0) {
            return OcrResult.OcrDocument.empty();
        }

        JSONObject first = responses.optJSONObject(0);
        if (first == null) {
            return OcrResult.OcrDocument.empty();
        }

        JSONObject errorObj = first.optJSONObject("error");
        if (errorObj != null) {
            String message = errorObj.optString("message", "Unknown Vision API error");
            throw new OcrException(
                    "Google Cloud Vision error: "
                            + OcrHttpClient.redactSecret(message, secretKey));
        }

        JSONObject fullTextAnnotation = first.optJSONObject("fullTextAnnotation");
        if (fullTextAnnotation == null) {
            return OcrResult.OcrDocument.empty();
        }

        JSONArray pages = fullTextAnnotation.optJSONArray("pages");
        if (pages == null || pages.length() == 0) {
            return OcrResult.OcrDocument.empty();
        }

        List<OcrResult.OcrBlock> blocks = new ArrayList<OcrResult.OcrBlock>();
        for (int p = 0; p < pages.length(); p++) {
            JSONObject pageObj = pages.optJSONObject(p);
            if (pageObj == null) {
                continue;
            }
            String pageLang = extractLanguage(pageObj, "");
            JSONArray pageBlocks = pageObj.optJSONArray("blocks");
            if (pageBlocks == null) {
                continue;
            }
            for (int b = 0; b < pageBlocks.length(); b++) {
                JSONObject blockObj = pageBlocks.optJSONObject(b);
                if (blockObj == null) {
                    continue;
                }
                OcrResult.OcrBlock block = parseBlock(blockObj, pageLang, image);
                if (block != null) {
                    blocks.add(block);
                }
            }
        }

        return blocks.isEmpty()
                ? OcrResult.OcrDocument.empty()
                : new OcrResult.OcrDocument(blocks);
    }

    private static OcrResult.OcrBlock parseBlock(
            JSONObject blockObj,
            String pageLang,
            OcrImageEncoder.EncodedImage image) {
        String blockLang = extractLanguage(blockObj, pageLang);
        JSONArray paragraphs = blockObj.optJSONArray("paragraphs");
        if (paragraphs == null || paragraphs.length() == 0) {
            return null;
        }

        List<OcrResult.OcrLine> blockLines = new ArrayList<OcrResult.OcrLine>();
        for (int p = 0; p < paragraphs.length(); p++) {
            JSONObject paragraphObj = paragraphs.optJSONObject(p);
            if (paragraphObj == null) {
                continue;
            }
            parseParagraphLines(paragraphObj, blockLang, image, blockLines);
        }

        if (blockLines.isEmpty()) {
            return null;
        }

        StringBuilder blockText = new StringBuilder();
        OcrResult.RectBox blockBounds = null;
        String resolvedLang = blockLang;
        for (OcrResult.OcrLine line : blockLines) {
            if (blockText.length() > 0) {
                blockText.append('\n');
            }
            blockText.append(line.text);
            blockBounds = OcrHttpClient.unionRect(blockBounds, line.bounds);
            if (resolvedLang.isEmpty() && !line.language.isEmpty()) {
                resolvedLang = line.language;
            }
        }

        return new OcrResult.OcrBlock(
                blockText.toString(),
                blockBounds,
                resolvedLang,
                blockLines);
    }

    private static void parseParagraphLines(
            JSONObject paragraphObj,
            String blockLang,
            OcrImageEncoder.EncodedImage image,
            List<OcrResult.OcrLine> outLines) {
        String paragraphLang = extractLanguage(paragraphObj, blockLang);
        JSONArray wordsJson = paragraphObj.optJSONArray("words");
        if (wordsJson == null || wordsJson.length() == 0) {
            return;
        }

        List<OcrResult.OcrWord> currentLineWords = new ArrayList<OcrResult.OcrWord>();
        for (int w = 0; w < wordsJson.length(); w++) {
            JSONObject wordObj = wordsJson.optJSONObject(w);
            if (wordObj == null) {
                continue;
            }
            String wordLang = extractLanguage(wordObj, paragraphLang);
            StringBuilder wordTextBuilder = new StringBuilder();
            OcrResult.RectBox symbolUnionBounds = null;
            boolean endsLine = false;

            JSONArray symbols = wordObj.optJSONArray("symbols");
            if (symbols != null && symbols.length() > 0) {
                for (int s = 0; s < symbols.length(); s++) {
                    JSONObject symbolObj = symbols.optJSONObject(s);
                    if (symbolObj == null) {
                        continue;
                    }
                    wordTextBuilder.append(symbolObj.optString("text", ""));
                    OcrResult.RectBox symBox = parseBoundingBox(
                            symbolObj.optJSONObject("boundingBox"),
                            image);
                    if (symBox != null) {
                        symbolUnionBounds = OcrHttpClient.unionRect(symbolUnionBounds, symBox);
                    }
                    if (isLineBreakSymbol(symbolObj)) {
                        endsLine = true;
                    }
                }
            } else {
                wordTextBuilder.append(wordObj.optString("text", ""));
            }

            String trimmedWord = wordTextBuilder.toString().trim();
            if (!trimmedWord.isEmpty()) {
                OcrResult.RectBox wordBounds = parseBoundingBox(
                        wordObj.optJSONObject("boundingBox"),
                        image);
                if (wordBounds == null) {
                    wordBounds = symbolUnionBounds;
                }
                if (wordBounds == null) {
                    wordBounds = new OcrResult.RectBox(
                            0, 0, image.originalWidth, image.originalHeight);
                }
                currentLineWords.add(new OcrResult.OcrWord(trimmedWord, wordBounds, wordLang));
            }

            if (endsLine && !currentLineWords.isEmpty()) {
                outLines.add(buildLine(currentLineWords, paragraphLang));
                currentLineWords = new ArrayList<OcrResult.OcrWord>();
            }
        }

        if (!currentLineWords.isEmpty()) {
            outLines.add(buildLine(currentLineWords, paragraphLang));
        }
    }

    private static OcrResult.OcrLine buildLine(
            List<OcrResult.OcrWord> words,
            String fallbackLanguage) {
        StringBuilder lineText = new StringBuilder();
        OcrResult.RectBox lineBounds = null;
        String language = fallbackLanguage;

        for (OcrResult.OcrWord word : words) {
            if (lineText.length() > 0) {
                lineText.append(' ');
            }
            lineText.append(word.text);
            lineBounds = OcrHttpClient.unionRect(lineBounds, word.bounds);
            if (language.isEmpty() && !word.language.isEmpty()) {
                language = word.language;
            }
        }

        return new OcrResult.OcrLine(
                lineText.toString(),
                lineBounds,
                language,
                0.0f,
                words);
    }

    private static boolean isLineBreakSymbol(JSONObject symbolObj) {
        JSONObject prop = symbolObj.optJSONObject("property");
        if (prop == null) {
            return false;
        }
        JSONObject detectedBreak = prop.optJSONObject("detectedBreak");
        if (detectedBreak == null) {
            return false;
        }
        String breakType = detectedBreak.optString("type", "");
        return "EOL_SURE_SPACE".equals(breakType) || "LINE_BREAK".equals(breakType);
    }

    private static String extractLanguage(JSONObject obj, String fallback) {
        JSONObject prop = obj.optJSONObject("property");
        if (prop != null) {
            JSONArray languages = prop.optJSONArray("detectedLanguages");
            if (languages != null && languages.length() > 0) {
                JSONObject firstLang = languages.optJSONObject(0);
                if (firstLang != null) {
                    String code = firstLang.optString("languageCode", "").trim();
                    if (!code.isEmpty()) {
                        return code;
                    }
                }
            }
        }
        return fallback == null ? "" : fallback;
    }

    private static OcrResult.RectBox parseBoundingBox(
            JSONObject boundingBox,
            OcrImageEncoder.EncodedImage image) {
        if (boundingBox == null) {
            return null;
        }
        JSONArray vertices = boundingBox.optJSONArray("vertices");
        if (vertices == null || vertices.length() == 0) {
            return null;
        }

        int minX = Integer.MAX_VALUE;
        int minY = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE;
        int maxY = Integer.MIN_VALUE;

        for (int i = 0; i < vertices.length(); i++) {
            JSONObject vertex = vertices.optJSONObject(i);
            if (vertex == null) {
                continue;
            }
            int x = vertex.optInt("x", 0);
            int y = vertex.optInt("y", 0);
            if (x < minX) {
                minX = x;
            }
            if (y < minY) {
                minY = y;
            }
            if (x > maxX) {
                maxX = x;
            }
            if (y > maxY) {
                maxY = y;
            }
        }

        if (minX == Integer.MAX_VALUE || minY == Integer.MAX_VALUE) {
            return null;
        }

        float invScale = 1.0f / image.scaleFactor;
        int left = OcrHttpClient.clampInt(
                Math.round(minX * invScale), 0, image.originalWidth - 1);
        int top = OcrHttpClient.clampInt(
                Math.round(minY * invScale), 0, image.originalHeight - 1);
        int right = OcrHttpClient.clampInt(
                Math.round(maxX * invScale), left + 1, image.originalWidth);
        int bottom = OcrHttpClient.clampInt(
                Math.round(maxY * invScale), top + 1, image.originalHeight);

        return new OcrResult.RectBox(left, top, right, bottom);
    }
}
