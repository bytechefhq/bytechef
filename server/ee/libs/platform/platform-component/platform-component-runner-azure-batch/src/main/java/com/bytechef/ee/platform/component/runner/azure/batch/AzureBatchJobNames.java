/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.runner.azure.batch;

import com.bytechef.platform.component.runner.remote.RemoteJobKey;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.HexFormat;

/**
 * @author Ivica Cardic
 * @version ee
 */
final class AzureBatchJobNames {

    static final String INPUT_BLOB = "input.tar";
    static final String METADATA_JOB_ID = "bytechef.io/job-id";
    static final String METADATA_KEY = "bytechef.io/key";
    static final String METADATA_MANAGED_BY = "bytechef.io/managed-by";
    static final String MANAGED_BY = "bytechef";
    static final String OUTPUT_BLOB = "output.tar";
    static final String SCRIPT_BLOB = "bytechef-run.sh";

    private static final String JOB_ID_PREFIX = "bytechef-";
    private static final int KEY_HASH_LENGTH = 32;
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private AzureBatchJobNames() {
    }

    /**
     * What the ID of every job of this key starts with. The key is hashed because a job ID holds at most 64 characters.
     */
    static String jobIdPrefix(RemoteJobKey key) {
        return JOB_ID_PREFIX + sha256Hex(key.value()).substring(0, KEY_HASH_LENGTH) + "-";
    }

    static String newJobId(RemoteJobKey key) {
        byte[] randomBytes = new byte[4];

        SECURE_RANDOM.nextBytes(randomBytes);

        return jobIdPrefix(key) + HexFormat.of()
            .formatHex(randomBytes);
    }

    static String stagingPrefix(String jobId) {
        return "bytechef/" + jobId + "/";
    }

    private static String sha256Hex(String value) {
        try {
            MessageDigest messageDigest = MessageDigest.getInstance("SHA-256");

            return HexFormat.of()
                .formatHex(messageDigest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is not available", exception);
        }
    }
}
