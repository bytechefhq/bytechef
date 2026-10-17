/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.tool.artifact;

import java.util.Set;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public final class AiHubChatArtifactKinds {

    public static final String WORKFLOW_CREATED = "WORKFLOW_CREATED";
    public static final String WORKFLOW_REFERENCED = "WORKFLOW_REFERENCED";
    public static final String WORKFLOW_UPDATED = "WORKFLOW_UPDATED";

    public static final Set<String> WORKFLOW_KINDS = Set.of(WORKFLOW_CREATED, WORKFLOW_REFERENCED, WORKFLOW_UPDATED);

    private AiHubChatArtifactKinds() {
    }

    public static boolean isRemovableReference(String kind) {
        return WORKFLOW_REFERENCED.equals(kind);
    }

    public static String requireKnown(String kind) {
        if (!WORKFLOW_KINDS.contains(kind)) {
            throw new IllegalArgumentException("Unknown chat artifact kind: " + kind);
        }

        return kind;
    }
}
