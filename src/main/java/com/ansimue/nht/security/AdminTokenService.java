package com.ansimue.nht.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Optional;

/**
 * Jetons d'authentification admin signés en HMAC-SHA256 (aucune dépendance externe).
 * Format : base64url("userId:expirationEpochSecondes") + "." + base64url(signature)
 */
@Service
public class AdminTokenService {

    @Value("${admin.token.secret:nht-admin-dev-secret-change-me}")
    private String secret;

    @Value("${admin.token.ttl-hours:24}")
    private long ttlHours;

    public String createToken(Long userId) {
        long expiration = System.currentTimeMillis() / 1000L + ttlHours * 3600L;
        String payload = userId + ":" + expiration;
        String encodedPayload = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(payload.getBytes(StandardCharsets.UTF_8));
        return encodedPayload + "." + sign(encodedPayload);
    }

    public Optional<Long> verifyToken(String token) {
        if (token == null || token.isBlank()) {
            return Optional.empty();
        }
        String[] parts = token.split("\\.");
        if (parts.length != 2) {
            return Optional.empty();
        }
        if (!constantTimeEquals(sign(parts[0]), parts[1])) {
            return Optional.empty();
        }
        try {
            String payload = new String(Base64.getUrlDecoder().decode(parts[0]), StandardCharsets.UTF_8);
            String[] bits = payload.split(":");
            if (bits.length != 2) {
                return Optional.empty();
            }
            long userId = Long.parseLong(bits[0]);
            long expiration = Long.parseLong(bits[1]);
            if (expiration < System.currentTimeMillis() / 1000L) {
                return Optional.empty();
            }
            return Optional.of(userId);
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    private String sign(String data) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return Base64.getUrlEncoder().withoutPadding()
                    .encodeToString(mac.doFinal(data.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException("Impossible de signer le jeton administrateur", e);
        }
    }

    private boolean constantTimeEquals(String a, String b) {
        if (a == null || b == null) {
            return false;
        }
        byte[] x = a.getBytes(StandardCharsets.UTF_8);
        byte[] y = b.getBytes(StandardCharsets.UTF_8);
        if (x.length != y.length) {
            return false;
        }
        int diff = 0;
        for (int i = 0; i < x.length; i++) {
            diff |= x[i] ^ y[i];
        }
        return diff == 0;
    }
}
