/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.runner.vm;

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
public final class VirtualMachineNames {

    public static final String EXIT_OBJECT = "exit";
    public static final String INPUT_OBJECT = "input.tar";
    /** Holds the machine's id, for a cloud whose machines carry no labels. */
    public static final String MACHINE_OBJECT = "machine";
    public static final String MANAGED_BY = "bytechef";
    public static final String OUTPUT_OBJECT = "output.tar";
    public static final String SCRIPT_OBJECT = "run.sh";
    public static final String STARTED_OBJECT = "started";

    private static final int KEY_HASH_LENGTH = 32;
    private static final String NAME_PREFIX = "bytechef-";
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private VirtualMachineNames() {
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
     * A new name for a machine of this key: 50 characters, all allowed in a host name.
     */
    public static String newName(RemoteJobKey key) {
        byte[] randomBytes = new byte[4];

        SECURE_RANDOM.nextBytes(randomBytes);

        return namePrefix(key) + HexFormat.of()
            .formatHex(randomBytes);
    }

    /**
     * What the name of every machine of this key starts with.
     */
    public static String namePrefix(RemoteJobKey key) {
        return NAME_PREFIX + keyHash(key) + "-";
    }

    public static String stagingPrefix(String name) {
        return "bytechef/" + name + "/";
    }
}
