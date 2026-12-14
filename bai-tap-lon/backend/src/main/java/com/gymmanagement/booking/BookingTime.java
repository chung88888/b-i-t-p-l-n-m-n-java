package com.gymmanagement.booking;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

record BookingTime(Instant startAt, Instant endAt) {

    static List<BookingTime> available(List<BookingTime> shifts, List<BookingTime> busy, BookingTime requested,
                                       Duration minimum) {
        List<BookingTime> orderedBusy = busy.stream().sorted(Comparator.comparing(BookingTime::startAt)).toList();
        List<BookingTime> result = new ArrayList<>();
        for (BookingTime shift : shifts) {
            Instant cursor = later(shift.startAt(), requested.startAt());
            Instant end = earlier(shift.endAt(), requested.endAt());
            if (!cursor.isBefore(end)) {
                continue;
            }
            for (BookingTime occupied : orderedBusy) {
                if (!occupied.startAt().isBefore(end)) {
                    break;
                }
                if (!occupied.endAt().isAfter(cursor)) {
                    continue;
                }
                addIfLongEnough(result, cursor, earlier(occupied.startAt(), end), minimum);
                cursor = later(cursor, occupied.endAt());
            }
            addIfLongEnough(result, cursor, end, minimum);
        }
        return result;
    }

    private static void addIfLongEnough(List<BookingTime> result, Instant start, Instant end, Duration minimum) {
        if (Duration.between(start, end).compareTo(minimum) >= 0) {
            result.add(new BookingTime(start, end));
        }
    }

    private static Instant later(Instant first, Instant second) {
        return first.isAfter(second) ? first : second;
    }

    private static Instant earlier(Instant first, Instant second) {
        return first.isBefore(second) ? first : second;
    }
}
