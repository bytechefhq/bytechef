/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.approval;

import java.util.List;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public final class AiHubToolApprovalDefaults {

    private static final List<String> GATED_PREFIXES = List.of("delete", "drop", "rollback", "promote");

    private AiHubToolApprovalDefaults() {
    }

    public static boolean isGatedByPrefix(String toolName) {
        for (String prefix : GATED_PREFIXES) {
            if (toolName.startsWith(prefix) && toolName.length() > prefix.length()
                && Character.isUpperCase(toolName.charAt(prefix.length()))) {

                return true;
            }
        }

        return false;
    }
}
