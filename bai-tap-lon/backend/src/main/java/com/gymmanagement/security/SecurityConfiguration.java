package com.gymmanagement.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.gymmanagement.common.ApiErrorResponse;
import com.gymmanagement.identity.AuthService;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Map;
import java.util.UUID;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;

@Configuration(proxyBeanMethods = false)
@EnableMethodSecurity
class SecurityConfiguration {

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }

    @Bean
    SecurityFilterChain apiSecurity(HttpSecurity http, AuthService auth, ObjectMapper json) throws Exception {
        AuthenticationEntryPoint unauthorized = (request, response, exception) -> {
            response.setHeader(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
            writeError(response, json, 401, "UNAUTHORIZED", "Phiên đăng nhập không hợp lệ.");
        };
        // Only bearer headers authenticate API requests, with no cookie-backed session.
        return http.csrf(AbstractHttpConfigurer::disable)
            .sessionManagement(sessions -> sessions.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .exceptionHandling(errors -> errors.authenticationEntryPoint(unauthorized)
                .accessDeniedHandler((request, response, exception) -> writeError(
                    response, json, 403, "FORBIDDEN", "Bạn không có quyền thực hiện thao tác này.")))
            .authorizeHttpRequests(routes -> routes
                .requestMatchers(HttpMethod.GET, "/api/v1/health").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/v1/auth/register", "/api/v1/auth/login",
                    "/api/v1/auth/password-reset-requests", "/api/v1/auth/password-resets").permitAll()
                .anyRequest().authenticated())
            .oauth2ResourceServer(server -> server.authenticationEntryPoint(unauthorized).jwt(jwt ->
                jwt.jwtAuthenticationConverter(token -> {
                    AuthService.AuthAccess access = auth.authenticate(token);
                    var authorities = new ArrayList<GrantedAuthority>();
                    access.roles().forEach(role -> authorities.add(new SimpleGrantedAuthority("ROLE_" + role)));
                    access.permissions().forEach(permission -> authorities.add(new SimpleGrantedAuthority(permission)));
                    return new JwtAuthenticationToken(token, authorities);
                })))
            .build();
    }

    private static void writeError(HttpServletResponse response, ObjectMapper json, int status,
                                   String code, String message) throws IOException {
        response.setStatus(status);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        json.writeValue(response.getOutputStream(), ApiErrorResponse.of(
            code, message, Map.of(), UUID.randomUUID().toString()));
    }
}
