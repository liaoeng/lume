package io.lume.framework.storage;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;

/**
 * HMAC-SHA256 URL signer for local private file access with constant-time signature verification.
 * Files stored under the {@code avatars/} prefix are treated as public raster assets.
 */
public final class StorageUrlSigner {

    public static final String PUBLIC_AVATAR_PREFIX = "avatars/";
    private static final String HMAC_ALG = "HmacSHA256";

    private final byte[] secretKey;

    public StorageUrlSigner(String configuredSecret) {
        if (configuredSecret != null && !configuredSecret.isBlank()) {
            this.secretKey = sha256(configuredSecret.trim().getBytes(StandardCharsets.UTF_8));
        } else {
            byte[] random = new byte[32];
            new SecureRandom().nextBytes(random);
            this.secretKey = random;
        }
    }

    public static boolean isSafeStorageKey(String storageKey) {
        if (storageKey == null || storageKey.isBlank()) {
            return false;
        }
        if (storageKey.startsWith("/") || storageKey.endsWith("/") || storageKey.indexOf('\\') >= 0) {
            return false;
        }
        for (int i = 0; i < storageKey.length(); i++) {
            char c = storageKey.charAt(i);
            if (c < 0x20 || c == 0x7F) {
                return false;
            }
        }
        for (String segment : storageKey.split("/", -1)) {
            if (segment.isEmpty() || ".".equals(segment) || "..".equals(segment)) {
                return false;
            }
        }
        return true;
    }

    public static boolean isPublicKey(String storageKey) {
        return isSafeStorageKey(storageKey) && storageKey.startsWith(PUBLIC_AVATAR_PREFIX);
    }

    public String sign(String storageKey, long expiresEpochSeconds) {
        try {
            Mac mac = Mac.getInstance(HMAC_ALG);
            mac.init(new SecretKeySpec(secretKey, HMAC_ALG));
            byte[] payload = (storageKey + ":" + expiresEpochSeconds).getBytes(StandardCharsets.UTF_8);
            byte[] digest = mac.doFinal(payload);
            return Base64.getUrlEncoder().withoutPadding().encodeToString(digest);
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("Failed to sign storage URL", ex);
        }
    }

    public boolean verify(String storageKey, Long expiresEpochSeconds, String signature) {
        if (storageKey == null || storageKey.isBlank()
            || expiresEpochSeconds == null
            || signature == null || signature.isBlank()) {
            return false;
        }
        if (expiresEpochSeconds < Instant.now().getEpochSecond()) {
            return false;
        }
        String expected = sign(storageKey, expiresEpochSeconds);
        return MessageDigest.isEqual(
            expected.getBytes(StandardCharsets.UTF_8),
            signature.getBytes(StandardCharsets.UTF_8)
        );
    }

    private static byte[] sha256(byte[] input) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(input);
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }
}
