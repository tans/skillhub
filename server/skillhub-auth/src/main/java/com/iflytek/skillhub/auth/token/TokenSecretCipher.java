package com.iflytek.skillhub.auth.token;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;

/** At-rest storage for recoverable personal tokens; bearer verification remains hash-only. */
@Component
public final class TokenSecretCipher {
    private static final int NONCE_BYTES = 12;
    private static final int TAG_BITS = 128;
    private final SecureRandom random = new SecureRandom();
    private final SecretKeySpec key;

    public TokenSecretCipher(@Value("${SKILLHUB_TOKEN_RECOVERY_KEY:}") String configuredKey) {
        if (configuredKey.isBlank()) {
            key = null;
            return;
        }
        byte[] decoded;
        try {
            decoded = Base64.getDecoder().decode(configuredKey.trim());
        } catch (IllegalArgumentException ignored) {
            throw new IllegalArgumentException("Token recovery key must be a base64-encoded 32-byte key");
        }
        if (decoded.length != 32) {
            throw new IllegalArgumentException("Token recovery key must be a base64-encoded 32-byte key");
        }
        key = new SecretKeySpec(decoded, "AES");
        java.util.Arrays.fill(decoded, (byte) 0);
    }

    public boolean enabled() {
        return key != null;
    }

    String seal(String value, String owner, String fingerprint) {
        byte[] nonce = new byte[NONCE_BYTES];
        random.nextBytes(nonce);
        try {
            byte[] ciphertext = cipher(Cipher.ENCRYPT_MODE, nonce, owner, fingerprint)
                    .doFinal(value.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(ByteBuffer.allocate(nonce.length + ciphertext.length)
                    .put(nonce).put(ciphertext).array());
        } catch (GeneralSecurityException ignored) {
            throw new IllegalStateException("Token recovery encryption failed");
        }
    }

    String open(String encoded, String owner, String fingerprint) {
        try {
            byte[] record = Base64.getDecoder().decode(encoded);
            if (record.length < NONCE_BYTES + TAG_BITS / 8) {
                throw new IllegalArgumentException("Incomplete encrypted token");
            }
            byte[] nonce = java.util.Arrays.copyOfRange(record, 0, NONCE_BYTES);
            return new String(cipher(Cipher.DECRYPT_MODE, nonce, owner, fingerprint)
                    .doFinal(record, NONCE_BYTES, record.length - NONCE_BYTES), StandardCharsets.UTF_8);
        } catch (GeneralSecurityException | IllegalArgumentException ignored) {
            throw new IllegalStateException("Token recovery decryption failed");
        }
    }

    private Cipher cipher(int mode, byte[] nonce, String owner, String fingerprint)
            throws GeneralSecurityException {
        if (key == null) throw new IllegalStateException("Token recovery is not configured");
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(mode, key, new GCMParameterSpec(TAG_BITS, nonce));
        cipher.updateAAD(("skillhub-api-token-v1\0" + owner + "\0" + fingerprint).getBytes(StandardCharsets.UTF_8));
        return cipher;
    }
}
