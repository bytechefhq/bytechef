/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.scheduler.aws.util;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public final class AwsScheduleNameUtils {

    private static final int LEGACY_SCHEDULE_NAME_ID_LENGTH = 16;
    private static final int SCHEDULE_NAME_HASH_LENGTH = 32;

    private AwsScheduleNameUtils() {
    }

    public static String getLegacyScheduleName(String groupName, String workflowExecutionId) {
        return groupName + workflowExecutionId.substring(0, LEGACY_SCHEDULE_NAME_ID_LENGTH);
    }

    public static String getScheduleName(String groupName, String workflowExecutionId) {
        try {
            MessageDigest messageDigest = MessageDigest.getInstance("SHA-256");

            byte[] digest = messageDigest.digest(workflowExecutionId.getBytes(StandardCharsets.UTF_8));

            HexFormat hexFormat = HexFormat.of();

            String hash = hexFormat.formatHex(digest);

            return groupName + "_" + hash.substring(0, SCHEDULE_NAME_HASH_LENGTH);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is not available", exception);
        }
    }
}
