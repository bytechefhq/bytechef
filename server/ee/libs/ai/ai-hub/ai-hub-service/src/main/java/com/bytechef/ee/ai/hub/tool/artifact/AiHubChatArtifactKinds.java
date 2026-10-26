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

    public static final String AI_AGENT_REFERENCED = "AI_AGENT_REFERENCED";
    public static final String WORKFLOW_CREATED = "WORKFLOW_CREATED";
    public static final String WORKFLOW_REFERENCED = "WORKFLOW_REFERENCED";
    public static final String WORKFLOW_UPDATED = "WORKFLOW_UPDATED";

    public static final Set<String> WORKFLOW_KINDS = Set.of(WORKFLOW_CREATED, WORKFLOW_REFERENCED, WORKFLOW_UPDATED);

    private static final Set<String> KNOWN_KINDS = Set.of(
        AI_AGENT_REFERENCED, WORKFLOW_CREATED, WORKFLOW_REFERENCED, WORKFLOW_UPDATED);
    private static final Set<String> REMOVABLE_REFERENCE_KINDS = Set.of(AI_AGENT_REFERENCED, WORKFLOW_REFERENCED);

    private AiHubChatArtifactKinds() {
    }

    public static Set<String> sameArtifactKinds(String kind) {
        return WORKFLOW_KINDS.contains(kind) ? WORKFLOW_KINDS : Set.of(kind);
    }

    public static boolean isRemovableReference(String kind) {
        return REMOVABLE_REFERENCE_KINDS.contains(kind);
    }

    public static String requireKnown(String kind) {
        if (!KNOWN_KINDS.contains(kind)) {
            throw new IllegalArgumentException("Unknown chat artifact kind: " + kind);
        }

        return kind;
    }
}
