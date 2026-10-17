/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.domain;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public enum AiHubChatArtifactKind {

    WORKFLOW_CREATED,
    WORKFLOW_REFERENCED,
    WORKFLOW_UPDATED;

    public static final Set<AiHubChatArtifactKind> WORKFLOW_KINDS = Collections.unmodifiableSet(
        EnumSet.of(WORKFLOW_CREATED, WORKFLOW_REFERENCED, WORKFLOW_UPDATED));

    public boolean isRemovableReference() {
        return this == WORKFLOW_REFERENCED;
    }

    public boolean isWorkflow() {
        return WORKFLOW_KINDS.contains(this);
    }
}
