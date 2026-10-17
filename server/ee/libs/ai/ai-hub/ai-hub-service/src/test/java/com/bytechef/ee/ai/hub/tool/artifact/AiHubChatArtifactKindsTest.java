/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.tool.artifact;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class AiHubChatArtifactKindsTest {

    @Test
    void testKnowsTheWorkflowKinds() {
        assertThat(AiHubChatArtifactKinds.requireKnown(AiHubChatArtifactKinds.WORKFLOW_CREATED))
            .isEqualTo(AiHubChatArtifactKinds.WORKFLOW_CREATED);
    }

    @Test
    void testRejectsAnUnknownKind() {
        assertThatThrownBy(() -> AiHubChatArtifactKinds.requireKnown("FILE_CREATED"))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("FILE_CREATED");
    }

    @Test
    void testOnlyTheWorkflowReferenceCanBeRemoved() {
        assertThat(AiHubChatArtifactKinds.isRemovableReference(AiHubChatArtifactKinds.WORKFLOW_REFERENCED)).isTrue();
        assertThat(AiHubChatArtifactKinds.isRemovableReference(AiHubChatArtifactKinds.WORKFLOW_CREATED)).isFalse();
        assertThat(AiHubChatArtifactKinds.isRemovableReference("UNKNOWN")).isFalse();
    }
}
