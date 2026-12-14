package com.gymmanagement.identity;

import static java.nio.charset.StandardCharsets.UTF_8;

import com.gymmanagement.common.ApiException;
import com.gymmanagement.identity.IdentityDtos.LoginRequest;
import com.gymmanagement.identity.IdentityDtos.PasswordChangeRequest;
import com.gymmanagement.identity.IdentityDtos.RegisterRequest;
import com.gymmanagement.identity.IdentityDtos.TokenResponse;
import com.gymmanagement.identity.IdentityDtos.UserSummary;
import com.gymmanagement.security.JwtTokens;
import com.gymmanagement.security.JwtTokens.IssuedToken;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private static final ZoneId CLUB_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private final AccountRepository accounts;
    private final RoleRepository roles;
    private final AuthSessionRepository sessions;
    private final IdentityProfiles profiles;
    private final AccountCredentials credentials;
    private final IdentityAudit audit;
    private final PasswordEncoder passwords;
    private final JwtTokens tokens;
    private final Clock clock;
    private final String unknownUserHash;

    AuthService(AccountRepository accounts, RoleRepository roles, AuthSessionRepository sessions,
                IdentityProfiles profiles, AccountCredentials credentials, IdentityAudit audit,
                PasswordEncoder passwords, JwtTokens tokens, Clock clock) {
        this.accounts = accounts;
        this.roles = roles;
        this.sessions = sessions;
        this.profiles = profiles;
        this.credentials = credentials;
        this.audit = audit;
        this.passwords = passwords;
        this.tokens = tokens;
        this.clock = clock;
        this.unknownUserHash = passwords.encode(UUID.randomUUID().toString());
    }

    @Transactional
    public UserSummary register(RegisterRequest input) {
        checkPasswordLength(input.password());
        String email = normalizeEmail(input.email());
        if (accounts.existsByEmail(email)) {
            throw duplicateEmail();
        }

        Role member = roles.findByCode("MEMBER").orElseThrow();
        var account = new UserAccount(email, passwords.encode(input.password()), input.fullName().strip(), member);
        try {
            accounts.saveAndFlush(account);
        } catch (DataIntegrityViolationException collision) {
            // The unique index also enforces email ownership for concurrent requests.
            throw duplicateEmail();
        }
        profiles.createMember(account, input.phone(), LocalDate.now(clock.withZone(CLUB_ZONE)));
        audit.record(account.id(), "MEMBER_REGISTERED", "USER", account.id());
        return summary(account);
    }

    @Transactional
    public TokenResponse login(LoginRequest input) {
        if (input.password().getBytes(UTF_8).length > 72) {
            throw invalidCredentials();
        }
        UserAccount account = accounts.lockByEmail(normalizeEmail(input.email())).orElse(null);
        boolean active = account != null && account.isActive();
        boolean matches = passwords.matches(input.password(), active ? account.passwordHash() : unknownUserHash);
        if (!active || !matches) {
            throw invalidCredentials();
        }

        IssuedToken token = tokens.issue(account.id(), account.tokenVersion());
        sessions.save(new AuthSession(account, hashCredential(token.id()), token.expiresAt()));
        return new TokenResponse(token.value(), token.expiresAt(), summary(account));
    }

    @Transactional(readOnly = true)
    public AuthAccess authenticate(Jwt jwt) {
        UserAccount account = activeAccount(jwt);
        List<String> codes = roleCodes(account);
        return new AuthAccess(codes, effectivePermissions(account, codes));
    }

    @Transactional(readOnly = true)
    public UserSummary currentUser(Jwt jwt) {
        return summary(activeAccount(jwt));
    }

    @Transactional
    public void logout(Jwt jwt) {
        long id = userId(jwt);
        if (sessions.revoke(id, hashCredential(jwt.getId()), clock.instant()) == 1) {
            audit.record(id, "LOGOUT", "USER", id);
        }
    }

    @Transactional
    public void changePassword(Jwt jwt, PasswordChangeRequest input) {
        checkPasswordLength(input.newPassword());
        if (input.currentPassword().getBytes(UTF_8).length > 72) {
            throw invalidCredentials();
        }
        long userId = userId(jwt);
        // Keep login and password change serialized for this account.
        UserAccount account = accounts.lockById(userId).orElseThrow(AuthService::invalidSession);
        activeAccount(jwt);
        if (!passwords.matches(input.currentPassword(), account.passwordHash())) {
            throw invalidCredentials();
        }
        account.changePassword(passwords.encode(input.newPassword()));
        credentials.revokeAll(userId, clock.instant());
        audit.record(userId, "PASSWORD_CHANGED", "USER", userId);
    }

    private UserAccount activeAccount(Jwt jwt) {
        Object version = jwt.getClaims().get("ver");
        if (!(version instanceof Number tokenVersion) || jwt.getId() == null) {
            throw invalidSession();
        }
        UserAccount account = sessions.findActive(userId(jwt), hashCredential(jwt.getId()), clock.instant())
            .map(AuthSession::account).orElseThrow(AuthService::invalidSession);
        if (!account.isActive() || account.tokenVersion() != tokenVersion.longValue()) {
            throw invalidSession();
        }
        return account;
    }

    private UserSummary summary(UserAccount account) {
        List<String> codes = roleCodes(account);
        long id = account.id();
        return new UserSummary(Long.toString(id), account.email(), account.fullName(), codes,
            codes.contains("MEMBER") ? profiles.memberId(id) : null,
            codes.contains("TRAINER") ? profiles.trainerId(id) : null, effectivePermissions(account, codes));
    }

    private static List<String> roleCodes(UserAccount account) {
        return account.roles().stream().map(Role::code).sorted().toList();
    }

    private List<String> effectivePermissions(UserAccount account, List<String> codes) {
        return codes.contains("STAFF") ? profiles.staffPermissions(account.id()) : List.of();
    }

    static long userId(Jwt jwt) {
        try {
            long id = Long.parseLong(jwt.getSubject());
            if (id > 0) {
                return id;
            }
        } catch (NumberFormatException invalidSubject) {
            throw invalidSession();
        }
        throw invalidSession();
    }

    static String normalizeEmail(String email) {
        return email.strip().toLowerCase(Locale.ROOT);
    }

    static String hashCredential(String value) {
        try {
            var digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(value.getBytes(UTF_8)));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    static void checkPasswordLength(String password) {
        if (password.getBytes(UTF_8).length > 72) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "VALIDATION_ERROR",
                "Mật khẩu tối đa 72 byte UTF-8.");
        }
    }

    private static ApiException invalidCredentials() {
        return new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS",
            "Email hoặc mật khẩu không đúng.");
    }

    private static ApiException duplicateEmail() {
        return new ApiException(HttpStatus.CONFLICT, "DUPLICATE_RESOURCE", "Email đã được đăng ký.");
    }

    private static InvalidBearerTokenException invalidSession() {
        return new InvalidBearerTokenException("Phiên đăng nhập không hợp lệ.");
    }

    public record AuthAccess(List<String> roles, List<String> permissions) {}
}
