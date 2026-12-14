package com.gymmanagement.identity;

import com.gymmanagement.common.ApiException;
import java.time.Clock;
import java.util.HashMap;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

@Component
class AuthRateLimiter {

    private static final int MAX_BUCKETS = 10_000;
    private static final long WINDOW_SECONDS = 60;

    private final Clock clock;
    private final Map<String, Integer> counts = new HashMap<>();
    private long currentWindow = Long.MIN_VALUE;

    AuthRateLimiter(Clock clock) {
        this.clock = clock;
    }

    synchronized void enforce(String operation, String discriminator, int attemptLimit) {
        long window = Math.floorDiv(clock.instant().getEpochSecond(), WINDOW_SECONDS);
        if (window != currentWindow) {
            counts.clear();
            currentWindow = window;
        }

        String key = operation + ':' + discriminator;
        Integer attempts = counts.get(key);
        if ((attempts == null && counts.size() == MAX_BUCKETS) || (attempts != null && attempts >= attemptLimit)) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "RATE_LIMITED",
                "Đã vượt quá số lần thử. Vui lòng thử lại sau.");
        }
        counts.put(key, attempts == null ? 1 : attempts + 1);
    }
}
