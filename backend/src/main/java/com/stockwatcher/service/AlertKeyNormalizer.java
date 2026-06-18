package com.stockwatcher.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

final class AlertKeyNormalizer {
    private static final int MAX_ALERT_KEY_LENGTH = 180;
    private static final int READABLE_PREFIX_LENGTH = 120;
    private static final int HASH_PREFIX_LENGTH = 32;

    private AlertKeyNormalizer() {
    }

    static String normalize(String value) {
        String compact = value == null ? "" : value.trim().replaceAll("\\s+", " ");
        if (compact.isBlank()) {
            return "alert:unknown";
        }
        if (compact.length() <= MAX_ALERT_KEY_LENGTH) {
            return compact;
        }
        String readablePrefix = compact.substring(0, Math.min(READABLE_PREFIX_LENGTH, compact.length()));
        return "%s:sha256:%s".formatted(readablePrefix, sha256(compact).substring(0, HASH_PREFIX_LENGTH));
    }

    private static String sha256(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 digest is not available.", exception);
        }
    }
}
