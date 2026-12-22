package com.akshaykadam.pixelboard.extension.ocr;

import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Cloud OCR client targeting OpenAI-compatible {@code /chat/completions} vision endpoints.
 */
public final class OpenAiVisionOcrClient {
    public static final String DEFAULT_BASE_URL = "https://api.openai.com/v1";
    public static final String DEFAULT_MODEL = "gpt-4o-mini";

    private static final String CHAT_COMPLETIONS_SUFFIX = "/chat/completions";
    private static final float NORMALIZED_SCALE = 1000.0f;
    private static final String OCR_PROMPT =
            "Extract all visible text from this image in reading order. "
                    + "Return ONLY valid JSON with shape "
                    + "{\"lines\":[{\"text\":\"...\",\"box\":[ymin,xmin,ymax,xmax]}]} "
                    + "where box coordinates are integers normalized to 0..1000 relative to the image. "
                    + "If there is no text, return {\"lines\":[]}.";

    private final OcrHttpClient httpClient;

    public OpenAiVisionOcrClient() {
        this(new OcrHttpClient());
    }

    public OpenAiVisionOcrClient(OcrHttpClient httpClient) {
        if (httpClient == null) {
            throw new IllegalArgumentException("httpClient must not be null");
        }
        this.httpClient = httpClient;
    }

    public OcrResult.OcrDocument recognize(
            OcrImageEncoder.EncodedImage image,
            String baseUrl,
            String apiKey,
            String model) throws OcrException {
        if (image == null) {
            throw new OcrException("Encoded image must not be null");
        }

        String endpointUrl = normalizeEndpointUrl(baseUrl);
        String trimmedKey = apiKey == null ? "" : apiKey.trim();
        String resolvedModel = (model == null || model.trim().isEmpty())
                ? DEFAULT_MODEL
                : model.trim();

        String requestBody;
        try {
            requestBody = buildRequestJson(image.jpegBytes, resolvedModel);
        } catch (JSONException e) {
            throw new OcrException("Failed to serialize OpenAI Vision request", e);
        }

        Map<String, String> headers = new HashMap<String, String>();
        if (!trimmedKey.isEmpty()) {
            headers.put("Authorization", "Bearer " + trimmedKey);
        }

        OcrHttpClient.HttpResponse response;
        try {
            response = httpClient.postJson(endpointUrl, headers, requestBody);
        } catch (IOException e) {
            throw new OcrException(
                    "OpenAI Vision request failed: "
                            + OcrHttpClient.redactSecret(e.getMessage(), trimmedKey),
                    e);
        }

        if (response.statusCode >= 400) {
            throw new OcrException(OcrHttpClient.buildHttpErrorMessage(
                    "OpenAI Vision",
                    response.statusCode,
                    response.body,
                    trimmedKey));
        }

        return parseResponse(response.body, image);
    }

    static String normalizeEndpointUrl(String baseUrl) throws OcrException {
        String candidate = (baseUrl == null || baseUrl.trim().isEmpty())
                ? DEFAULT_BASE_URL
                : baseUrl.trim();
        while (candidate.endsWith("/")) {
            candidate = candidate.substring(0, candidate.length() - 1);
        }
        String lower = candidate.toLowerCase(Locale.ROOT);
        if (!lower.startsWith("https://") && !lower.startsWith("http://")) {
            throw new OcrException("OpenAI base URL must start with http:// or https://");
        }
        if (lower.endsWith(CHAT_COMPLETIONS_SUFFIX)) {
            return candidate;
        }
        return candidate + CHAT_COMPLETIONS_SUFFIX;
    }

    private static String buildRequestJson(byte[] jpegBytes, String model) throws JSONException {
        String dataUrl = "data:image/jpeg;base64,"
                + Base64.encodeToString(jpegBytes, Base64.NO_WRAP);

        JSONObject textPart = new JSONObject()
                .put("type", "text")
                .put("text", OCR_PROMPT);
        JSONObject imagePart = new JSONObject()
                .put("type", "image_url")
                .put("image_url", new JSONObject().put("url", dataUrl));

        JSONObject userMessage = new JSONObject()
                .put("role", "user")
                .put("content", new JSONArray().put(textPart).put(imagePart));

        return new JSONObject()
                .put("model", model)
                .put("temperature", 0)
                .put("messages", new JSONArray().put(userMessage))
                .toString();
    }

    private static OcrResult.OcrDocument parseResponse(
            String body,
            OcrImageEncoder.EncodedImage image) throws OcrException {
        if (body == null || body.trim().isEmpty()) {
            return OcrResult.OcrDocument.empty();
        }

        JSONObject root;
        try {
            root = new JSONObject(body);
        } catch (JSONException e) {
            throw new OcrException("Invalid OpenAI Vision JSON response", e);
        }

        String rawContent = extractAssistantContent(root);
        if (rawContent.isEmpty()) {
            return OcrResult.OcrDocument.empty();
        }

        String stripped = stripCodeFences(rawContent);
        if (stripped.isEmpty()) {
            return OcrResult.OcrDocument.empty();
        }

        List<OcrResult.OcrLine> jsonLines = tryParseStructuredLines(stripped, image);
        if (jsonLines != null) {
            return jsonLines.isEmpty()
                    ? OcrResult.OcrDocument.empty()
                    : PpOcrPrePostProcessor.groupLinesIntoDocument(jsonLines);
        }

        return buildPlainTextFallbackDocument(stripped, image);
    }

    private static String extractAssistantContent(JSONObject root) {
        JSONArray choices = root.optJSONArray("choices");
        if (choices == null || choices.length() == 0) {
            return "";
        }
        JSONObject firstChoice = choices.optJSONObject(0);
        if (firstChoice == null) {
            return "";
        }
        JSONObject message = firstChoice.optJSONObject("message");
        if (message == null) {
            return "";
        }
        Object content = message.opt("content");
        if (content == null || content == JSONObject.NULL) {
            return "";
        }
        if (content instanceof String) {
            return ((String) content).trim();
        }
        if (content instanceof JSONArray) {
            JSONArray parts = (JSONArray) content;
            StringBuilder combined = new StringBuilder();
            for (int i = 0; i < parts.length(); i++) {
                JSONObject part = parts.optJSONObject(i);
                if (part == null) {
                    continue;
                }
                String text = part.optString("text", "");
                if (!text.isEmpty()) {
                    if (combined.length() > 0) {
                        combined.append('\n');
                    }
                    combined.append(text);
                }
            }
            return combined.toString().trim();
        }
        return "";
    }

    private static String stripCodeFences(String text) {
        String trimmed = text.trim();
        if (trimmed.isEmpty()) {
            return trimmed;
        }
        String[] lines = trimmed.split("\\r?\\n", -1);
        if (lines.length == 1) {
            if (!trimmed.startsWith("```")) {
                return trimmed;
            }
            String inner = trimmed.replaceFirst("^```[a-zA-Z0-9_-]*", "").trim();
            if (inner.endsWith("```")) {
                inner = inner.substring(0, inner.length() - 3).trim();
            }
            return inner;
        }

        int openLineIdx = -1;
        for (int i = 0; i < lines.length; i++) {
            if (isOpeningFenceLine(lines[i])) {
                openLineIdx = i;
                break;
            }
        }
        if (openLineIdx < 0) {
            return trimmed;
        }

        int closeLineIdx = -1;
        for (int i = openLineIdx + 1; i < lines.length; i++) {
            if ("```".equals(lines[i].trim())) {
                closeLineIdx = i;
                break;
            }
        }

        if (closeLineIdx > openLineIdx) {
            return joinLines(lines, openLineIdx + 1, closeLineIdx);
        }
        if (openLineIdx == 0) {
            String fallback = joinLines(lines, 1, lines.length);
            if (fallback.endsWith("```")) {
                fallback = fallback.substring(0, fallback.length() - 3).trim();
            }
            return fallback;
        }
        return trimmed;
    }

    private static boolean isOpeningFenceLine(String line) {
        String candidate = line.trim();
        if (!candidate.startsWith("```")) {
            return false;
        }
        for (int i = 3; i < candidate.length(); i++) {
            char ch = candidate.charAt(i);
            boolean isLangChar = (ch >= 'a' && ch <= 'z')
                    || (ch >= 'A' && ch <= 'Z')
                    || (ch >= '0' && ch <= '9')
                    || ch == '_'
                    || ch == '-';
            if (!isLangChar) {
                return false;
            }
        }
        return true;
    }

    private static String joinLines(String[] lines, int startInclusive, int endExclusive) {
        StringBuilder builder = new StringBuilder();
        for (int i = startInclusive; i < endExclusive; i++) {
            if (i > startInclusive) {
                builder.append('\n');
            }
            builder.append(lines[i]);
        }
        return builder.toString().trim();
    }

    private static List<OcrResult.OcrLine> tryParseStructuredLines(
            String content,
            OcrImageEncoder.EncodedImage image) {
        JSONArray linesArray = null;
        if (content.startsWith("{")) {
            try {
                JSONObject obj = new JSONObject(content);
                if (obj.has("lines")) {
                    linesArray = obj.optJSONArray("lines");
                }
            } catch (JSONException ignored) {
                return null;
            }
        } else if (content.startsWith("[")) {
            try {
                linesArray = new JSONArray(content);
            } catch (JSONException ignored) {
                return null;
            }
        }

        if (linesArray == null) {
            return null;
        }

        int count = linesArray.length();
        List<OcrResult.OcrLine> parsed = new ArrayList<OcrResult.OcrLine>(count);
        for (int i = 0; i < count; i++) {
            JSONObject item = linesArray.optJSONObject(i);
            if (item == null) {
                continue;
            }
            String lineText = item.optString("text", "").trim();
            if (lineText.isEmpty()) {
                continue;
            }
            String lang = item.optString("lang", item.optString("language", ""));
            OcrResult.RectBox lineBox = parseNormalizedBox(item, image);
            if (lineBox == null) {
                lineBox = buildFallbackLineBox(i, Math.max(1, count), image);
            }
            OcrResult.OcrLine line = buildLineWithProportionalWords(lineText, lineBox, lang);
            if (line != null) {
                parsed.add(line);
            }
        }
        return parsed;
    }

    private static OcrResult.RectBox parseNormalizedBox(
            JSONObject item,
            OcrImageEncoder.EncodedImage image) {
        JSONArray coords = findBoxArray(item);
        if (coords == null || coords.length() < 4) {
            return null;
        }

        double y0 = coords.optDouble(0, Double.NaN);
        double x0 = coords.optDouble(1, Double.NaN);
        double y1 = coords.optDouble(2, Double.NaN);
        double x1 = coords.optDouble(3, Double.NaN);
        if (!isFinite(y0) || !isFinite(x0) || !isFinite(y1) || !isFinite(x1)) {
            return null;
        }

        double normTop = clampDouble(Math.min(y0, y1), 0.0, NORMALIZED_SCALE);
        double normBottom = clampDouble(Math.max(y0, y1), 0.0, NORMALIZED_SCALE);
        double normLeft = clampDouble(Math.min(x0, x1), 0.0, NORMALIZED_SCALE);
        double normRight = clampDouble(Math.max(x0, x1), 0.0, NORMALIZED_SCALE);

        int left = OcrHttpClient.clampInt(
                (int) Math.round((normLeft / NORMALIZED_SCALE) * image.originalWidth),
                0,
                image.originalWidth - 1);
        int top = OcrHttpClient.clampInt(
                (int) Math.round((normTop / NORMALIZED_SCALE) * image.originalHeight),
                0,
                image.originalHeight - 1);
        int right = OcrHttpClient.clampInt(
                (int) Math.round((normRight / NORMALIZED_SCALE) * image.originalWidth),
                left + 1,
                image.originalWidth);
        int bottom = OcrHttpClient.clampInt(
                (int) Math.round((normBottom / NORMALIZED_SCALE) * image.originalHeight),
                top + 1,
                image.originalHeight);

        return new OcrResult.RectBox(left, top, right, bottom);
    }

    private static JSONArray findBoxArray(JSONObject item) {
        for (String key : new String[] { "box", "box_2d", "bbox", "bounds" }) {
            JSONArray arr = item.optJSONArray(key);
            if (arr != null) {
                return arr;
            }
        }
        return null;
    }

    private static OcrResult.OcrDocument buildPlainTextFallbackDocument(
            String content,
            OcrImageEncoder.EncodedImage image) {
        String[] rawLines = content.split("\\r?\\n");
        List<String> nonEmptyLines = new ArrayList<String>(rawLines.length);
        for (String raw : rawLines) {
            String trimmed = raw.trim();
            if (!trimmed.isEmpty()) {
                nonEmptyLines.add(trimmed);
            }
        }
        if (nonEmptyLines.isEmpty()) {
            return OcrResult.OcrDocument.empty();
        }

        int total = nonEmptyLines.size();
        List<OcrResult.OcrLine> lines = new ArrayList<OcrResult.OcrLine>(total);
        for (int i = 0; i < total; i++) {
            OcrResult.RectBox lineBox = buildFallbackLineBox(i, total, image);
            OcrResult.OcrLine line = buildLineWithProportionalWords(
                    nonEmptyLines.get(i), lineBox, "");
            if (line != null) {
                lines.add(line);
            }
        }

        return lines.isEmpty()
                ? OcrResult.OcrDocument.empty()
                : PpOcrPrePostProcessor.groupLinesIntoDocument(lines);
    }

    private static OcrResult.RectBox buildFallbackLineBox(
            int index,
            int totalLines,
            OcrImageEncoder.EncodedImage image) {
        int top = OcrHttpClient.clampInt(
                Math.round(((float) index / (float) totalLines) * image.originalHeight),
                0,
                image.originalHeight - 1);
        int bottom = OcrHttpClient.clampInt(
                Math.round(((float) (index + 1) / (float) totalLines) * image.originalHeight),
                top + 1,
                image.originalHeight);
        return new OcrResult.RectBox(0, top, image.originalWidth, bottom);
    }

    private static OcrResult.OcrLine buildLineWithProportionalWords(
            String lineText,
            OcrResult.RectBox lineBox,
            String language) {
        String[] rawTokens = lineText.trim().split("\\s+");
        List<String> tokens = new ArrayList<String>(rawTokens.length);
        int totalChars = 0;
        for (String token : rawTokens) {
            String trimmed = token.trim();
            if (!trimmed.isEmpty()) {
                tokens.add(trimmed);
                totalChars += trimmed.length();
            }
        }
        if (tokens.isEmpty() || totalChars == 0) {
            return null;
        }

        int wordCount = tokens.size();
        int lineWidth = lineBox.width();
        List<OcrResult.OcrWord> words = new ArrayList<OcrResult.OcrWord>(wordCount);
        StringBuilder normalizedLineText = new StringBuilder();
        int charsBefore = 0;
        int prevRight = lineBox.left;

        for (int i = 0; i < wordCount; i++) {
            String token = tokens.get(i);
            int rawLeft = lineBox.left
                    + Math.round(lineWidth * ((float) charsBefore / (float) totalChars));
            charsBefore += token.length();
            int rawRight = (i == wordCount - 1)
                    ? lineBox.right
                    : lineBox.left
                            + Math.round(lineWidth * ((float) charsBefore / (float) totalChars));

            int wordLeft;
            int wordRight;
            if (lineWidth >= wordCount) {
                int minLeft = i == 0 ? lineBox.left : prevRight;
                int maxRight = lineBox.right - (wordCount - 1 - i);
                int maxLeft = maxRight - 1;
                wordLeft = OcrHttpClient.clampInt(rawLeft, minLeft, maxLeft);
                wordRight = OcrHttpClient.clampInt(rawRight, wordLeft + 1, maxRight);
                prevRight = wordRight;
            } else {
                wordLeft = OcrHttpClient.clampInt(rawLeft, lineBox.left, lineBox.right - 1);
                wordRight = OcrHttpClient.clampInt(rawRight, wordLeft + 1, lineBox.right);
            }

            OcrResult.RectBox wordBounds = new OcrResult.RectBox(
                    wordLeft, lineBox.top, wordRight, lineBox.bottom);
            words.add(new OcrResult.OcrWord(token, wordBounds, language));

            if (normalizedLineText.length() > 0) {
                normalizedLineText.append(' ');
            }
            normalizedLineText.append(token);
        }

        return new OcrResult.OcrLine(
                normalizedLineText.toString(),
                lineBox,
                language,
                0.0f,
                words);
    }

    private static boolean isFinite(double value) {
        return !Double.isNaN(value) && !Double.isInfinite(value);
    }

    private static double clampDouble(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }
}
