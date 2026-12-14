package com.gymmanagement.common;

import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;

public record PhaseActor(long userId, Set<String> authorities) {

    public static PhaseActor from(Authentication caller) {
        return new PhaseActor(Long.parseLong(caller.getName()), caller.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority).collect(Collectors.toUnmodifiableSet()));
    }

    public boolean has(String authority) {
        return authorities.contains(authority);
    }

    public boolean managesClub() {
        return has("ROLE_ADMIN") || has("ROLE_MANAGER");
    }

    public boolean isOperator() {
        return managesClub() || has("ROLE_STAFF");
    }

    public void requireOperator() {
        if (!isOperator()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN", "Bạn không có quyền thực hiện thao tác này.");
        }
    }
}
