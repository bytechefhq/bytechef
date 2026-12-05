/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.approval;

import java.util.Set;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface AiHubToolApprovalPolicy {

    Decision decide(long workspaceId);

    default boolean isGatedByDefault(String toolName) {
        return AiHubToolApprovalDefaults.isGatedByPrefix(toolName);
    }

    record Decision(Set<String> required, Set<String> exempt) {

        public Decision {
            required = Set.copyOf(required);
            exempt = Set.copyOf(exempt);
        }

        public boolean isGated(String toolName) {
            if (exempt.contains(toolName)) {
                return false;
            }

            return required.contains(toolName) || AiHubToolApprovalDefaults.isGatedByPrefix(toolName);
        }

        public boolean isComponentToolGated(String toolName, String clusterElementName) {
            if (exempt.contains(toolName)) {
                return false;
            }

            return required.contains(toolName) || AiHubToolApprovalDefaults.isComponentToolGatedByDefault(
                clusterElementName);
        }
    }
}
