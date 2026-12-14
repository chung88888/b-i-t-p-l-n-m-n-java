package com.gymmanagement.membership;

import com.gymmanagement.common.ApiException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import org.springframework.http.HttpStatus;

public final class ClubHours {

    public static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private ClubHours() {}

    public record Window(int weekday, String opensAt, String closesAt) {}

    public static int parseMinute(String text) {
        if ("24:00".equals(text)) {
            return 1440;
        }
        if (text == null || !text.matches("(?:[01][0-9]|2[0-3]):[0-5][0-9]")) {
            throw invalidWindow();
        }
        return Integer.parseInt(text.substring(0, 2)) * 60 + Integer.parseInt(text.substring(3));
    }

    public static String formatMinute(int minute) {
        return String.format(Locale.ROOT, "%02d:%02d", minute / 60, minute % 60);
    }

    public static List<Window> validate(List<Window> windows) {
        if (windows == null || windows.size() > 70 || windows.stream().anyMatch(java.util.Objects::isNull)) {
            throw invalidWindow();
        }
        var ordered = windows.stream().sorted(Comparator.comparingInt(Window::weekday)
                .thenComparingInt(window -> parseMinute(window.opensAt()))).toList();
        int weekday = 0;
        int lastClose = 0;
        for (Window window : ordered) {
            int open = parseMinute(window.opensAt());
            int close = parseMinute(window.closesAt());
            if (window.weekday() < 1 || window.weekday() > 7 || open >= close
                    || (weekday == window.weekday() && open < lastClose)) {
                throw invalidWindow();
            }
            weekday = window.weekday();
            lastClose = close;
        }
        return ordered;
    }

    static boolean covers(List<Window> windows, Instant startsAt, Instant endsAt) {
        ZonedDateTime cursor = startsAt.atZone(ZONE);
        while (cursor.toInstant().isBefore(endsAt)) {
            LocalDate day = cursor.toLocalDate();
            ZonedDateTime midnight = day.atStartOfDay(ZONE);
            int weekday = day.getDayOfWeek().getValue();
            ZonedDateTime next = cursor;
            for (Window window : windows) {
                if (window.weekday() != weekday) {
                    continue;
                }
                ZonedDateTime opening = midnight.plusMinutes(parseMinute(window.opensAt()));
                ZonedDateTime closing = midnight.plusMinutes(parseMinute(window.closesAt()));
                if (!next.isBefore(opening) && next.isBefore(closing)) {
                    next = closing;
                }
            }
            if (next.equals(cursor)) {
                return false;
            }
            cursor = next;
        }
        return true;
    }

    private static ApiException invalidWindow() {
        return new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "VALIDATION_ERROR", "Khung giờ sử dụng không hợp lệ.");
    }
}
