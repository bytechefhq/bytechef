/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.user.scim.util;

import java.util.Optional;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public final class ScimGroupIds {

    private static final String PREFIX = "group-";

    private ScimGroupIds() {
    }

    public static Optional<Long> parse(String publicId) {
        if (!publicId.startsWith(PREFIX)) {
            return Optional.empty();
        }

        try {
            long id = Long.parseLong(publicId.substring(PREFIX.length()));

            return publicId.equals(toPublicId(id)) ? Optional.of(id) : Optional.empty();
        } catch (NumberFormatException numberFormatException) {
            return Optional.empty();
        }
    }

    public static String toPublicId(long id) {
        return PREFIX + id;
    }
}
