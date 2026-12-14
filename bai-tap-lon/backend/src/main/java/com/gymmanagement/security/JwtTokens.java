package com.gymmanagement.security;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtIssuerValidator;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.stereotype.Component;

@Component
public class JwtTokens {

    private static final String ISSUER = "fitzone-api";
    private static final String AUDIENCE = "fitzone-web";

    private final JwtEncoder encoder;
    private final Clock clock;
    private final Duration ttl;

    JwtTokens(JwtEncoder encoder, Clock clock, @Value("${app.security.jwt-ttl:PT20M}") Duration ttl) {
        if (ttl.compareTo(Duration.ofMinutes(1)) < 0 || ttl.compareTo(Duration.ofHours(1)) > 0) {
            throw new IllegalArgumentException("Thời hạn JWT phải từ 1 đến 60 phút.");
        }
        this.encoder = encoder;
        this.clock = clock;
        this.ttl = ttl;
    }

    public IssuedToken issue(long userId, long tokenVersion) {
        String id = UUID.randomUUID().toString();
        Instant issuedAt = clock.instant().truncatedTo(ChronoUnit.SECONDS);
        Instant expiresAt = issuedAt.plus(ttl);
        JwtClaimsSet claims = JwtClaimsSet.builder().id(id).subject(Long.toString(userId))
            .issuer(ISSUER).audience(List.of(AUDIENCE)).issuedAt(issuedAt)
            .notBefore(issuedAt).expiresAt(expiresAt).claim("ver", tokenVersion).build();
        String value = encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
            .getTokenValue();
        return new IssuedToken(id, value, expiresAt);
    }

    public record IssuedToken(String id, String value, Instant expiresAt) {}

    @Configuration(proxyBeanMethods = false)
    static class ConfigurationBeans {

        @Bean
        Clock identityClock() {
            return Clock.systemUTC();
        }

        @Bean
        SecretKey jwtSigningKey(@Value("${app.security.jwt-secret}") String encoded) {
            byte[] bytes;
            try {
                bytes = Base64.getDecoder().decode(encoded);
            } catch (IllegalArgumentException invalidBase64) {
                throw new IllegalStateException("JWT_SECRET phải là chuỗi Base64 hợp lệ.");
            }
            if (bytes.length < 32) {
                throw new IllegalStateException("JWT_SECRET cần tối thiểu 32 byte sau khi giải mã Base64.");
            }
            return new SecretKeySpec(bytes, "HmacSHA256");
        }

        @Bean
        JwtEncoder jwtEncoder(SecretKey jwtSigningKey) {
            return new NimbusJwtEncoder(new ImmutableSecret<>(jwtSigningKey));
        }

        @Bean
        JwtDecoder jwtDecoder(SecretKey jwtSigningKey, Clock clock) {
            NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(jwtSigningKey).macAlgorithm(MacAlgorithm.HS256)
                .build();
            JwtTimestampValidator timestamps = new JwtTimestampValidator(Duration.ZERO);
            timestamps.setClock(clock);
            decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                new JwtIssuerValidator(ISSUER), timestamps, jwt -> {
                    List<String> audience = jwt.getAudience();
                    if (audience != null && audience.contains(AUDIENCE)
                            && jwt.getExpiresAt() != null && jwt.getNotBefore() != null) {
                        return OAuth2TokenValidatorResult.success();
                    }
                    return OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token"));
                }));
            return decoder;
        }
    }
}
