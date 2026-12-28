package io.github.pavelvoid.linktracker.bot.telegram;

import java.util.ArrayList;
import java.util.List;

public final class TelegramText {
    private static final int LIMIT = 4096;

    private TelegramText() {}

    public static List<String> split(String text) {
        List<String> parts = new ArrayList<>();
        int start = 0;
        while (start < text.length()) {
            int end = Math.min(start + LIMIT, text.length());
            if (end < text.length()) {
                int newline = text.lastIndexOf('\n', end - 1);
                if (newline > start + LIMIT / 2) {
                    end = newline + 1;
                } else if (Character.isHighSurrogate(text.charAt(end - 1))) {
                    end--;
                }
            }
            parts.add(text.substring(start, end));
            start = end;
        }
        return parts;
    }
}
