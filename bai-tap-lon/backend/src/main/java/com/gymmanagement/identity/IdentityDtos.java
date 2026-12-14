package com.gymmanagement.identity;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;

final class IdentityDtos {

    private IdentityDtos() {}

    record RegisterRequest(
        @NotBlank(message = "Vui lòng nhập họ tên.") @Size(max = 180, message = "Họ tên tối đa 180 ký tự.") String fullName,
        @NotBlank(message = "Vui lòng nhập email.") @Email(message = "Email không hợp lệ.")
        @Size(max = 254, message = "Email tối đa 254 ký tự.") String email,
        @NotBlank(message = "Vui lòng nhập số điện thoại.")
        @Pattern(regexp = "\\+?[0-9]{8,15}", message = "Số điện thoại phải có 8 đến 15 chữ số.") String phone,
        @NotBlank(message = "Vui lòng nhập mật khẩu.")
        @Size(min = 8, max = 72, message = "Mật khẩu phải có từ 8 đến 72 ký tự.") String password) {}

    record LoginRequest(
        @NotBlank(message = "Vui lòng nhập email.") @Email(message = "Email không hợp lệ.")
        @Size(max = 254, message = "Email tối đa 254 ký tự.") String email,
        @NotBlank(message = "Vui lòng nhập mật khẩu.")
        @Size(max = 72, message = "Mật khẩu tối đa 72 ký tự.") String password) {}

    record PasswordChangeRequest(
        @NotBlank(message = "Vui lòng nhập mật khẩu.")
        @Size(max = 72, message = "Mật khẩu tối đa 72 ký tự.") String currentPassword,
        @NotBlank(message = "Vui lòng nhập mật khẩu.")
        @Size(min = 8, max = 72, message = "Mật khẩu phải có từ 8 đến 72 ký tự.") String newPassword) {}

    record TokenResponse(String accessToken, Instant expiresAt, UserSummary user) {}

    record UserSummary(String id, String email, String fullName, List<String> roles,
                       String memberId, String trainerId, List<String> permissions) {}
}
