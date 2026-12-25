package com.iflytek.skillhub.auth.oneauth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.Signature;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import org.junit.jupiter.api.Test;

class OneAuthAssertionVerifierTest {
    private static final String CALLBACK = "https://skillhub.minapp.xin/login/oauth2/oneauth?state=nonce";
    private static final Instant ISSUED = Instant.parse("2026-12-25T00:00:00Z");
    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void acceptsOnlyAnUnexpiredAssertionForTheExactCallbackAndPinnedKey() throws Exception {
        var generator = KeyPairGenerator.getInstance("Ed25519");
        var keyPair = generator.generateKeyPair();
        var verifier = new OneAuthAssertionVerifier(
                mapper, Base64.getEncoder().encodeToString(keyPair.getPublic().getEncoded()));
        String valid = assertion(keyPair.getPrivate(), OneAuthAssertionVerifier.ISSUER);
        Instant now = ISSUED.plusSeconds(10);

        assertThat(verifier.verify(valid, CALLBACK, now)).isEqualTo("person@example.org");
        assertThatIllegalArgumentException().isThrownBy(() ->
                verifier.verify(valid, CALLBACK.replace("nonce", "different"), now));
        assertThatIllegalArgumentException().isThrownBy(() ->
                verifier.verify(valid, CALLBACK, ISSUED.plusSeconds(60)));
        String otherIssuer = assertion(keyPair.getPrivate(), "https://other.example.org");
        assertThatIllegalArgumentException().isThrownBy(() -> verifier.verify(otherIssuer, CALLBACK, now));
        String otherKey = assertion(generator.generateKeyPair().getPrivate(), OneAuthAssertionVerifier.ISSUER);
        assertThatIllegalArgumentException().isThrownBy(() -> verifier.verify(otherKey, CALLBACK, now));
    }

    private String assertion(PrivateKey key, String issuer) throws Exception {
        var encoder = Base64.getUrlEncoder().withoutPadding();
        String header = encoder.encodeToString(mapper.writeValueAsBytes(Map.of("typ", "JWT", "alg", "EdDSA")));
        String payload = encoder.encodeToString(mapper.writeValueAsBytes(Map.of(
                "iss", issuer, "aud", CALLBACK, "email", "person@example.org",
                "iat", ISSUED.getEpochSecond(), "exp", ISSUED.plusSeconds(60).getEpochSecond())));
        var signature = Signature.getInstance("Ed25519");
        signature.initSign(key);
        signature.update((header + "." + payload).getBytes(StandardCharsets.US_ASCII));
        return header + "." + payload + "." + encoder.encodeToString(signature.sign());
    }
}
