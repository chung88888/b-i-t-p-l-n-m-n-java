package com.gymmanagement.booking;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class BookingTimeTest {
    @Test
    void removesOverlappingBookingsAndKeepsBackToBackIntervals() {
        assertThat(BookingTime.available(
            List.of(time("08:00", "12:00"), time("12:00", "13:00")),
            List.of(time("07:30", "08:30"), time("09:30", "10:30"), time("10:00", "11:30")),
            time("08:15", "12:30"), Duration.ofMinutes(30)
        )).containsExactly(time("08:30", "09:30"), time("11:30", "12:00"), time("12:00", "12:30"));
    }

    @Test
    void discardsGapsShorterThanRequestedDuration() {
        assertThat(BookingTime.available(
            List.of(time("08:00", "09:00")), List.of(time("08:20", "08:50")),
            time("08:00", "09:00"), Duration.ofMinutes(30)
        )).isEmpty();
    }

    private static BookingTime time(String start, String end) {
        return new BookingTime(Instant.parse("2030-01-01T" + start + ":00Z"),
            Instant.parse("2030-01-01T" + end + ":00Z"));
    }
}
