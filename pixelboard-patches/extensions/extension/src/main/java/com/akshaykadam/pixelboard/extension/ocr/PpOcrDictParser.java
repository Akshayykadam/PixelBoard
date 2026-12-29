package com.akshaykadam.pixelboard.extension.ocr;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Extracts PP-OCRv5 CTC character dictionaries from PaddlePaddle inference.yml configs.
 */
public final class PpOcrDictParser {
    private static final String SECTION_POST_PROCESS = "PostProcess";
    private static final String KEY_CHARACTER_DICT = "character_dict";
    private static final int STREAM_BUFFER_BYTES = 8192;

    private PpOcrDictParser() {
    }

    public static List<String> parseCtcDictionary(InputStream yamlStream) throws IOException {
        if (yamlStream == null) {
            throw new IllegalArgumentException("yamlStream must not be null");
        }
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        byte[] chunk = new byte[STREAM_BUFFER_BYTES];
        int read;
        while ((read = yamlStream.read(chunk)) != -1) {
            buffer.write(chunk, 0, read);
        }
        return parseCtcDictionary(new String(buffer.toByteArray(), StandardCharsets.UTF_8));
    }

    public static List<String> parseCtcDictionary(String yamlContent) {
        if (yamlContent == null) {
            throw new IllegalArgumentException("yamlContent must not be null");
        }
        String normalizedContent = (!yamlContent.isEmpty() && yamlContent.charAt(0) == '\uFEFF')
                ? yamlContent.substring(1)
                : yamlContent;

        List<String> entries = new ArrayList<String>();
        String[] lines = normalizedContent.split("\n", -1);
        String currentTopLevelSection = null;
        boolean foundCharacterDict = false;
        boolean inCharacterDict = false;
        int dictIndent = -1;

        for (String rawLine : lines) {
            String line = stripTrailingCarriageReturn(rawLine);
            int indent = countLeadingSpaces(line);
            String afterIndent = line.substring(indent);
            String trimmed = afterIndent.trim();

            if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                continue;
            }

            if (inCharacterDict) {
                if (indent < dictIndent) {
                    break;
                }
                if (!isYamlListLine(afterIndent)) {
                    break;
                }
                String parsed = parseYamlListScalar(afterIndent);
                if (parsed != null) {
                    entries.add(parsed);
                }
                continue;
            }

            if (indent == 0 && !isYamlListLine(afterIndent)) {
                String topKey = extractMappingKey(trimmed);
                if (topKey != null && !KEY_CHARACTER_DICT.equals(topKey)) {
                    currentTopLevelSection = topKey;
                }
            }

            if (isCharacterDictHeader(trimmed)
                    && (currentTopLevelSection == null
                    || SECTION_POST_PROCESS.equals(currentTopLevelSection))) {
                foundCharacterDict = true;
                inCharacterDict = true;
                dictIndent = indent;
            }
        }

        if (!foundCharacterDict || entries.isEmpty()) {
            throw new IllegalArgumentException(
                    "PP-OCR dictionary character_dict is missing or empty");
        }

        List<String> ctcDict = new ArrayList<String>(entries.size() + 2);
        ctcDict.add("");
        ctcDict.addAll(entries);
        ctcDict.add(" ");
        return Collections.unmodifiableList(ctcDict);
    }

    private static String stripTrailingCarriageReturn(String line) {
        if (!line.isEmpty() && line.charAt(line.length() - 1) == '\r') {
            return line.substring(0, line.length() - 1);
        }
        return line;
    }

    private static int countLeadingSpaces(String line) {
        int index = 0;
        while (index < line.length() && line.charAt(index) == ' ') {
            index++;
        }
        return index;
    }

    private static boolean isYamlListLine(String contentAfterIndent) {
        return contentAfterIndent.equals("-")
                || contentAfterIndent.startsWith("- ")
                || contentAfterIndent.startsWith("-\t");
    }

    private static String extractMappingKey(String trimmedLine) {
        int colon = trimmedLine.indexOf(':');
        if (colon <= 0) {
            return null;
        }
        return trimmedLine.substring(0, colon).trim();
    }

    private static boolean isCharacterDictHeader(String trimmedLine) {
        if (!trimmedLine.startsWith(KEY_CHARACTER_DICT)) {
            return false;
        }
        int afterKey = KEY_CHARACTER_DICT.length();
        int idx = afterKey;
        while (idx < trimmedLine.length() && trimmedLine.charAt(idx) == ' ') {
            idx++;
        }
        if (idx >= trimmedLine.length() || trimmedLine.charAt(idx) != ':') {
            return false;
        }
        String remainder = trimmedLine.substring(idx + 1).trim();
        return remainder.isEmpty() || remainder.startsWith("#");
    }

    private static String parseYamlListScalar(String contentAfterIndent) {
        if (contentAfterIndent.length() <= 1) {
            return null;
        }
        int pos = 1;
        while (pos < contentAfterIndent.length()
                && (contentAfterIndent.charAt(pos) == ' '
                || contentAfterIndent.charAt(pos) == '\t')) {
            pos++;
        }
        if (pos >= contentAfterIndent.length()) {
            return null;
        }
        String scalar = contentAfterIndent.substring(pos);
        char first = scalar.charAt(0);
        if (first == '\'') {
            return parseSingleQuotedScalar(scalar);
        }
        if (first == '"') {
            return parseDoubleQuotedScalar(scalar);
        }
        return parsePlainScalar(scalar);
    }

    private static String parseSingleQuotedScalar(String scalar) {
        StringBuilder out = new StringBuilder();
        int length = scalar.length();
        for (int i = 1; i < length; i++) {
            char c = scalar.charAt(i);
            if (c == '\'') {
                if (i + 1 < length && scalar.charAt(i + 1) == '\'') {
                    out.append('\'');
                    i++;
                } else {
                    return out.toString();
                }
            } else {
                out.append(c);
            }
        }
        throw new IllegalArgumentException("Unterminated single-quoted YAML scalar");
    }

    private static String parseDoubleQuotedScalar(String scalar) {
        StringBuilder out = new StringBuilder();
        int length = scalar.length();
        for (int i = 1; i < length; i++) {
            char c = scalar.charAt(i);
            if (c == '"') {
                return out.toString();
            }
            if (c == '\\') {
                if (i + 1 >= length) {
                    throw new IllegalArgumentException("Trailing escape in double-quoted YAML scalar");
                }
                char esc = scalar.charAt(++i);
                switch (esc) {
                    case '"':
                        out.append('"');
                        break;
                    case '\\':
                        out.append('\\');
                        break;
                    case '/':
                        out.append('/');
                        break;
                    case ' ':
                        out.append(' ');
                        break;
                    case '0':
                        out.append('\0');
                        break;
                    case 'b':
                        out.append('\b');
                        break;
                    case 'f':
                        out.append('\f');
                        break;
                    case 'n':
                        out.append('\n');
                        break;
                    case 'r':
                        out.append('\r');
                        break;
                    case 't':
                        out.append('\t');
                        break;
                    case 'x':
                        i = appendHexCodePoint(scalar, i + 1, 2, out) - 1;
                        break;
                    case 'u':
                        i = appendHexCodePoint(scalar, i + 1, 4, out) - 1;
                        break;
                    case 'U':
                        i = appendHexCodePoint(scalar, i + 1, 8, out) - 1;
                        break;
                    default:
                        out.append(esc);
                        break;
                }
            } else {
                out.append(c);
            }
        }
        throw new IllegalArgumentException("Unterminated double-quoted YAML scalar");
    }

    private static int appendHexCodePoint(
            String scalar,
            int start,
            int digits,
            StringBuilder out) {
        if (start + digits > scalar.length()) {
            throw new IllegalArgumentException("Incomplete unicode escape in YAML scalar");
        }
        String hex = scalar.substring(start, start + digits);
        int codePoint = Integer.parseInt(hex, 16);
        out.appendCodePoint(codePoint);
        return start + digits;
    }

    private static String parsePlainScalar(String scalar) {
        int end = scalar.length();
        for (int i = 0; i < scalar.length(); i++) {
            if (scalar.charAt(i) == '#'
                    && (i == 0 || Character.isWhitespace(scalar.charAt(i - 1)))) {
                end = i;
                break;
            }
        }
        String stripped = scalar.substring(0, end).trim();
        return stripped.isEmpty() ? null : stripped;
    }
}
