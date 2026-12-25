package com.iflytek.skillhub.auth.oneauth;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.Signature;
import java.security.spec.X509EncodedKeySpec;
import java.time.Instant;
import java.util.Base64;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "skillhub.oneauth.enabled", havingValue = "true")
final class OneAuthAssertionVerifier {
    static final String ISSUER = "https://oneauth.minapp.xin";
    private static final Pattern JWT_PART = Pattern.compile("[A-Za-z0-9_-]+");
    private static final Pattern EMAIL =
            Pattern.compile("[a-z0-9.!#$%&'*+/=?^_`{|}~-]+@[a-z0-9.-]+\\.[a-z]{2,}");

    private final ObjectMapper mapper;
    private final PublicKey publicKey;

    OneAuthAssertionVerifier(ObjectMapper mapper, @Value("${skillhub.oneauth.public-key}") String publicKey) {
        this.mapper = mapper;
        try {
            this.publicKey = KeyFactory.getInstance("Ed25519").generatePublic(
                    new X509EncodedKeySpec(Base64.getDecoder().decode(publicKey)));
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            throw new IllegalStateException("Invalid OneAuth public key");
        }
    }

    String verify(String token, String callback, Instant now) {
        if (token.length() > 8192) {
            throw invalidAssertion();
        }
        String[] parts = token.split("\\.", -1);
        if (parts.length != 3 || !JWT_PART.matcher(parts[0]).matches()
                || !JWT_PART.matcher(parts[1]).matches() || !JWT_PART.matcher(parts[2]).matches()) {
            throw invalidAssertion();
        }

        try {
            var decoder = Base64.getUrlDecoder();
            Signature verifier = Signature.getInstance("Ed25519");
            verifier.initVerify(publicKey);
            verifier.update((parts[0] + "." + parts[1]).getBytes(StandardCharsets.US_ASCII));
            if (!verifier.verify(decoder.decode(parts[2]))) {
                throw invalidAssertion();
            }

            JsonNode header = mapper.readTree(decoder.decode(parts[0]));
            JsonNode claims = mapper.readTree(decoder.decode(parts[1]));
            JsonNode issued = claims.path("iat");
            JsonNode expires = claims.path("exp");
            String email = claims.path("email").asText("");
            long second = now.getEpochSecond();
            if (!"EdDSA".equals(header.path("alg").textValue())
                    || !"JWT".equals(header.path("typ").textValue())
                    || !ISSUER.equals(claims.path("iss").textValue())
                    || !callback.equals(claims.path("aud").textValue())
                    || !issued.isIntegralNumber() || !issued.canConvertToLong()
                    || !expires.isIntegralNumber() || !expires.canConvertToLong()
                    || issued.longValue() < second - 60 || issued.longValue() > second + 5
                    || expires.longValue() <= second || expires.longValue() <= issued.longValue()
                    || expires.longValue() > issued.longValue() + 60
                    || email.length() > 254 || !EMAIL.matcher(email).matches()) {
                throw invalidAssertion();
            }
            return email;
        } catch (IOException | GeneralSecurityException e) {
            throw invalidAssertion();
        }
    }

    private IllegalArgumentException invalidAssertion() {
        return new IllegalArgumentException("Invalid OneAuth assertion");
    }
}
