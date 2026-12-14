package com.gymmanagement.membership;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.gymmanagement.common.ApiException;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class ClubHoursTest {

    @Test
    void lateSessionCanEndExactlyAtClosingButCannotExtendPastIt() {
        var monday = List.of(new ClubHours.Window(1, "06:00", "22:00"));
        Instant start = Instant.parse("2026-12-14T14:00:00Z");
        Instant close = Instant.parse("2026-12-14T15:00:00Z");
        assertThat(ClubHours.covers(monday, start, close)).isTrue();
        assertThat(ClubHours.covers(monday, start, close.plusNanos(1000))).isFalse();
    }

    @Test
    void adjacentOpenWindowsAreContinuousButOverlappingWindowsAreRejected() {
        var monday = ClubHours.validate(List.of(new ClubHours.Window(1, "08:00", "09:00"),
                new ClubHours.Window(1, "06:00", "08:00")));
        assertThat(ClubHours.covers(monday, Instant.parse("2026-12-14T00:30:00Z"),
                Instant.parse("2026-12-14T01:30:00Z"))).isTrue();
        assertThatThrownBy(() -> ClubHours.validate(List.of(new ClubHours.Window(1, "06:00", "08:30"),
                new ClubHours.Window(1, "08:00", "09:00")))).isInstanceOf(ApiException.class);
    }
}
