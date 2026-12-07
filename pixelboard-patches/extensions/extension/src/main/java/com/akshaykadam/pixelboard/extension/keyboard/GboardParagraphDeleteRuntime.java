package com.akshaykadam.pixelboard.extension.keyboard;

public final class GboardParagraphDeleteRuntime {
    private GboardParagraphDeleteRuntime() {
    }

    /** Returns the lengths before and after the selection, or null if there is nothing to delete. */
    public static int[] deletionRange(CharSequence text, int start, int end) {
        if (text == null || start < 0 || end < start || end > text.length()) {
            return null;
        }

        int left = start;
        int right = end;
        while (left > 0 && !isLineBreak(text.charAt(left - 1))) {
            left--;
        }
        while (right < text.length() && !isLineBreak(text.charAt(right))) {
            right++;
        }

        if (left == right) {
            if (left > 0) {
                left--;
                if (left > 0 && text.charAt(left) == '\n' && text.charAt(left - 1) == '\r') {
                    left--;
                }
            } else if (right < text.length()) {
                right++;
                if (right < text.length() && text.charAt(0) == '\r' && text.charAt(right) == '\n') {
                    right++;
                }
            } else {
                return null;
            }
        }

        return new int[] {start - left, right - end};
    }

    private static boolean isLineBreak(char character) {
        return character == '\n' || character == '\r' || character == '\u2028' || character == '\u2029';
    }
}
