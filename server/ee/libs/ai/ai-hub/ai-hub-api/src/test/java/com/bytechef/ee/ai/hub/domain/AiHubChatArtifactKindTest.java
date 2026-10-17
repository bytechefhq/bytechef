/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class AiHubChatArtifactKindTest {

    @Test
    void testEveryWorkflowKindIsAWorkflow() {
        assertThat(AiHubChatArtifactKind.values()).allSatisfy(kind -> assertThat(kind.isWorkflow()).isTrue());
    }

    @Test
    void testOnlyTheWorkflowReferenceCanBeRemoved() {
        assertThat(AiHubChatArtifactKind.WORKFLOW_REFERENCED.isRemovableReference()).isTrue();
        assertThat(AiHubChatArtifactKind.WORKFLOW_CREATED.isRemovableReference()).isFalse();
        assertThat(AiHubChatArtifactKind.WORKFLOW_UPDATED.isRemovableReference()).isFalse();
    }
}
