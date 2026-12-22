package com.akshaykadam.pixelboard.extension.ocr;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Map;

/**
 * Lightweight HTTP JSON client backed by {@link HttpURLConnection}.
 */
public class OcrHttpClient {
    private static final int CONNECT_TIMEOUT_MS = 15_000;
    private static final int READ_TIMEOUT_MS = 30_000;
    private static final int BUFFER_SIZE = 4096;
    private static final int MAX_ERROR_DETAIL_LENGTH = 240;

    /**
     * Immutable HTTP response payload with status code and UTF-8 body text.
     */
    public static final class HttpResponse {
        public final int statusCode;
        public final String body;

        public HttpResponse(int statusCode, String body) {
            this.statusCode = statusCode;
            this.body = body == null ? "" : body;
        }
    }

    public HttpResponse postJson(String url, Map<String, String> headers, String jsonBody)
            throws IOException {
        if (url == null || url.trim().isEmpty()) {
            throw new IOException("URL must not be null or empty");
        }
        HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
        try {
            connection.setRequestMethod("POST");
            connection.setConnectTimeout(CONNECT_TIMEOUT_MS);
            connection.setReadTimeout(READ_TIMEOUT_MS);
            connection.setDoInput(true);
            connection.setDoOutput(true);
            connection.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
            connection.setRequestProperty("Accept", "application/json");

            if (headers != null) {
                for (Map.Entry<String, String> entry : headers.entrySet()) {
                    String key = entry.getKey();
                    String value = entry.getValue();
                    if (key != null && !key.trim().isEmpty() && value != null) {
                        connection.setRequestProperty(key, value);
                    }
                }
            }

            byte[] payload = (jsonBody == null ? "" : jsonBody).getBytes(StandardCharsets.UTF_8);
            connection.setFixedLengthStreamingMode(payload.length);
            try (OutputStream out = connection.getOutputStream()) {
                out.write(payload);
            }

            int statusCode = connection.getResponseCode();
            InputStream stream = statusCode >= 400
                    ? connection.getErrorStream()
                    : connection.getInputStream();
            String body = stream == null ? "" : readStreamUtf8(stream);
            return new HttpResponse(statusCode, body);
        } finally {
            connection.disconnect();
        }
    }

    private static String readStreamUtf8(InputStream stream) throws IOException {
        try (InputStream in = stream;
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[BUFFER_SIZE];
            int read;
            while ((read = in.read(buffer)) != -1) {
                out.write(buffer, 0, read);
            }
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        }
    }

    static int clampInt(int value, int min, int max) {
        if (max < min) {
            return min;
        }
        return Math.max(min, Math.min(max, value));
    }

    static OcrResult.RectBox unionRect(OcrResult.RectBox current, OcrResult.RectBox next) {
        if (current == null) {
            return next;
        }
        if (next == null) {
            return current;
        }
        return new OcrResult.RectBox(
                Math.min(current.left, next.left),
                Math.min(current.top, next.top),
                Math.max(current.right, next.right),
                Math.max(current.bottom, next.bottom));
    }

    static String redactSecret(String text, String secret) {
        if (text == null) {
            return "";
        }
        if (secret == null || secret.isEmpty()) {
            return text;
        }
        return text.replace(secret, "[REDACTED]");
    }

    static String buildHttpErrorMessage(
            String provider,
            int statusCode,
            String body,
            String secret) {
        String base = provider + " API error (HTTP " + statusCode + ")";
        String detail = extractErrorDetail(body);
        if (detail.isEmpty()) {
            return base;
        }
        String sanitized = redactSecret(detail, secret);
        if (sanitized.length() > MAX_ERROR_DETAIL_LENGTH) {
            sanitized = sanitized.substring(0, MAX_ERROR_DETAIL_LENGTH) + "...";
        }
        return base + ": " + sanitized;
    }

    private static String extractErrorDetail(String body) {
        if (body == null || body.trim().isEmpty()) {
            return "";
        }
        try {
            JSONObject json = new JSONObject(body);
            JSONObject error = json.optJSONObject("error");
            if (error != null) {
                String msg = error.optString("message", "").trim();
                if (!msg.isEmpty()) {
                    return msg;
                }
            }
            String message = json.optString("message", "").trim();
            if (!message.isEmpty()) {
                return message;
            }
        } catch (Exception ignored) {
            // Non-JSON error bodies still surface a truncated plain-text detail below.
        }
        return body.trim();
    }
}
