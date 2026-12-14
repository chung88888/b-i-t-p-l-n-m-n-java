package com.gymmanagement.members;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.gymmanagement.common.ApiException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;
import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

@Component
class HealthRecordEncryption {

    private static final String TRANSFORMATION = "AES/GCM/NoPadding";
    private final ObjectMapper json;
    private final SecureRandom random = new SecureRandom();
    private final SecretKey key;
    private final String keyId;

    HealthRecordEncryption(ObjectMapper json,
         @Value("${app.health.encryption-key:${HEALTH_ENCRYPTION_KEY:}}") String encoded) {
        this.json = json;
        if (encoded.isBlank()) {
            this.key = null;
            this.keyId = null;
            return;
        }
        try {
            byte[] bytes = Base64.getDecoder().decode(encoded.strip());
            if (bytes.length != 32) {
                throw new IllegalArgumentException("HEALTH_ENCRYPTION_KEY cần đúng 32 byte sau giải mã Base64.");
            }
            this.key = new SecretKeySpec(bytes, "AES");
            this.keyId = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes), 0, 16);
        } catch (GeneralSecurityException | IllegalArgumentException failure) {
            throw new IllegalStateException("HEALTH_ENCRYPTION_KEY phải là Base64 của 32 byte.");
        }
    }

    Encrypted encrypt(long memberId, String recordKey, HealthRecordDtos.Payload data) {
        requireKey();
        byte[] nonce = new byte[12];
        random.nextBytes(nonce);
        try {
            return new Encrypted(operation(Cipher.ENCRYPT_MODE, memberId, recordKey, nonce)
                .doFinal(json.writeValueAsBytes(data)), nonce, keyId);
        } catch (GeneralSecurityException | IOException failure) {
            throw new IllegalStateException("Không mã hóa được hồ sơ sức khỏe.");
        }
    }

    HealthRecordDtos.Payload decrypt(long memberId, String recordKey, Encrypted data) {
        requireKey();
        if (!keyId.equals(data.keyId())) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "HEALTH_KEY_UNAVAILABLE",
                "Không có khóa đọc hồ sơ sức khỏe này.");
        }
        try {
            byte[] plaintext = operation(Cipher.DECRYPT_MODE, memberId, recordKey, data.nonce())
                .doFinal(data.ciphertext());
            return json.readValue(plaintext, HealthRecordDtos.Payload.class);
        } catch (GeneralSecurityException | IOException failure) {
            throw new IllegalStateException("Không đọc được hồ sơ sức khỏe.");
        }
    }

    private void requireKey() {
        if (key == null) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "HEALTH_KEY_UNAVAILABLE",
                "Chưa cấu hình khóa hồ sơ sức khỏe.");
        }
    }

    private Cipher operation(int mode, long memberId, String recordKey, byte[] nonce) throws GeneralSecurityException {
        Cipher cipher = Cipher.getInstance(TRANSFORMATION);
        cipher.init(mode, key, new GCMParameterSpec(128, nonce));
        cipher.updateAAD(("fitzone-health-v1:" + memberId + ":" + recordKey).getBytes(StandardCharsets.UTF_8));
        return cipher;
    }

    record Encrypted(byte[] ciphertext, byte[] nonce, String keyId) {}
}
