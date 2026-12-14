package com.gymmanagement.access;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;

final class CheckinDtos {

    private CheckinDtos() {}

    enum Method {
        MEMBER_CODE, DEMO_QR
    }

    record Write(@NotBlank @Size(max = 64) String credential, @NotNull Method method) {}

    record Summary(String id, String memberId, String membershipId,
                   String memberCode, String memberName, Instant checkedInAt, Method method) {}

    record QrCredential(String qrPayload, Instant expiresAt) {}
}
