/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.runner.google.cloud;

import com.bytechef.platform.component.runner.remote.RemoteJobKey;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Names a run's job and its staged objects. Google Cloud labels cannot hold a task execution key as it is, so the key
 * is hashed, and everything else about a run follows from its job name.
 *
 * @author Ivica Cardic
 * @version ee
 */
public final class GoogleCloudJobNames {

    public static final String INPUT_OBJECT = "input.tar";
    public static final String LABEL_JOB_ID = "bytechef-job-id";
    public static final String LABEL_KEY = "bytechef-key";
    public static final String LABEL_MANAGED_BY = "bytechef-managed-by";
    public static final String MANAGED_BY = "bytechef";
    public static final String OUTPUT_OBJECT = "output.tar";

    private static final String JOB_NAME_PREFIX = "bytechef-";
    private static final int KEY_HASH_LENGTH = 32;
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private GoogleCloudJobNames() {
    }

    public static String keyHash(RemoteJobKey key) {
        try {
            MessageDigest messageDigest = MessageDigest.getInstance("SHA-256");

            byte[] digest = messageDigest.digest(key.value()
                .getBytes(StandardCharsets.UTF_8));

            return HexFormat.of()
                .formatHex(digest)
                .substring(0, KEY_HASH_LENGTH);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is not available", exception);
        }
    }

    /**
     * The name every job of this key starts with.
     */
    public static String jobNamePrefix(RemoteJobKey key) {
        return JOB_NAME_PREFIX + keyHash(key) + "-";
    }

    public static Map<String, String> labels(RemoteJobKey key) {
        Map<String, String> labels = new LinkedHashMap<>();

        labels.put(LABEL_MANAGED_BY, MANAGED_BY);
        labels.put(LABEL_KEY, keyHash(key));

        Long jobId = key.jobId();

        if (jobId != null) {
            labels.put(LABEL_JOB_ID, String.valueOf(jobId));
        }

        return labels;
    }

    public static String newJobName(RemoteJobKey key) {
        byte[] randomBytes = new byte[4];

        SECURE_RANDOM.nextBytes(randomBytes);

        return jobNamePrefix(key) + HexFormat.of()
            .formatHex(randomBytes);
    }

    public static String stagingPrefix(String jobName) {
        return "bytechef/" + jobName + "/";
    }
}
