package com.gymmanagement.members;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.LocalDate;

final class MemberDtos {

    private MemberDtos() {}

    record Write(
        @NotBlank(message = "Vui lòng nhập họ tên.") @Size(max = 180, message = "Họ tên tối đa 180 ký tự.")
        String fullName,
        LocalDate birthDate,
        Gender gender,
        @Pattern(regexp = "\\+?[0-9]{8,15}", message = "Số điện thoại phải có 8 đến 15 chữ số.") String phone,
        @Email(message = "Email không hợp lệ.") @Size(max = 254, message = "Email tối đa 254 ký tự.") String email,
        @Size(max = 255, message = "Địa chỉ tối đa 255 ký tự.") String address,
        @Size(max = 2048, message = "Đường dẫn ảnh tối đa 2048 ký tự.") String avatarUrl,
        @Size(max = 4000, message = "Ghi chú tối đa 4.000 ký tự.") String notes) {}

    record Summary(String id, String code, String fullName, LocalDate birthDate, String gender, String phone,
                   String email, String address, LocalDate registeredOn, String status,
                   String avatarUrl, String notes, Instant createdAt, boolean accountLinked) {

        Write toWrite() {
            return new Write(fullName, birthDate, gender == null ? null : Gender.valueOf(gender), phone,
                email, address, avatarUrl, notes);
        }

        Summary omitNotes() {
            return new Summary(id, code, fullName, birthDate, gender, phone, email, address,
                registeredOn, status, avatarUrl, null, createdAt, accountLinked);
        }
    }

    enum Gender {
        FEMALE, MALE, OTHER, UNDISCLOSED
    }
}
