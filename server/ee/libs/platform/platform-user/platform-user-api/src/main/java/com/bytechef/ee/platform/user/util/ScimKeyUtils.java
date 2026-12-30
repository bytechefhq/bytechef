/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.user.util;

import com.bytechef.commons.util.EncodingUtils;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.Optional;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public final class ScimKeyUtils {

    private static final String PREFIX = "scim_";
    private static final int RANDOM_BYTE_COUNT = 32;
    private static final int RANDOM_LENGTH = 43;
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static final char SEPARATOR = '_';

    private ScimKeyUtils() {
    }

    public static String createKey(String tenantId) {
        byte[] randomBytes = new byte[RANDOM_BYTE_COUNT];

        SECURE_RANDOM.nextBytes(randomBytes);

        return PREFIX + tenantId + SEPARATOR + EncodingUtils.urlEncodeBase64ToString(randomBytes);
    }

    public static Optional<String> fetchTenantId(String scimKey) {
        int separatorIndex = scimKey.length() - RANDOM_LENGTH - 1;

        if (!scimKey.startsWith(PREFIX) || separatorIndex <= PREFIX.length() ||
            scimKey.charAt(separatorIndex) != SEPARATOR) {

            return Optional.empty();
        }

        return Optional.of(scimKey.substring(PREFIX.length(), separatorIndex));
    }

    public static String hash(String scimKey) {
        try {
            MessageDigest messageDigest = MessageDigest.getInstance("SHA-256");

            byte[] digest = messageDigest.digest(scimKey.getBytes(StandardCharsets.UTF_8));

            HexFormat hexFormat = HexFormat.of();

            return hexFormat.formatHex(digest);
        } catch (NoSuchAlgorithmException noSuchAlgorithmException) {
            throw new IllegalStateException(noSuchAlgorithmException);
        }
    }
}
