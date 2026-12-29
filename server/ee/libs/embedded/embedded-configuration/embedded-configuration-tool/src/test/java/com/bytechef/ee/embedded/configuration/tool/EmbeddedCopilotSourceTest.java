/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.tool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.ai.copilot.util.Mode;
import com.bytechef.ee.embedded.configuration.tool.copilot.EmbeddedCopilotWorkflowOwners;
import org.junit.jupiter.api.Test;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class EmbeddedCopilotSourceTest {

    @Test
    void testEmbeddedSourcesAreOwnedByTheIntegrationDomain() {
        assertThat(EmbeddedCopilotSource.values())
            .filteredOn(source -> source.name()
                .endsWith("_EMBEDDED"))
            .hasSize(3)
            .allMatch(source -> EmbeddedCopilotWorkflowOwners.INTEGRATION.equals(source.workflowOwner()));
    }

    @Test
    void testEverySourceIsEmbedded() {
        assertThat(EmbeddedCopilotSource.values()).allMatch(EmbeddedCopilotSource::isEmbedded);
    }

    @Test
    void testEmbeddedAutomationSourceRunsTheWorkflowEditorAgents() {
        EmbeddedCopilotSource source = EmbeddedCopilotSource.WORKFLOW_EDITOR_EMBEDDED_AUTOMATION;

        assertThat(source.id()).isEqualTo("workflow_editor_embedded_automation");
        assertThat(source.agentId(Mode.ASK)).isEqualTo("workflow_editor_ask");
        assertThat(source.agentId(Mode.BUILD)).isEqualTo("workflow_editor_build");
        assertThat(source.workflowOwner()).isEqualTo(EmbeddedCopilotWorkflowOwners.AUTOMATION_PROJECT);

        assertThatThrownBy(() -> source.resolveMode(null)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void testEmbeddedAutomationCodeWorkflowSourceRunsItsOwnAgentsOnTheAutomationProject() {
        EmbeddedCopilotSource source = EmbeddedCopilotSource.CODE_WORKFLOW_EMBEDDED_AUTOMATION;

        assertThat(source.agentId(Mode.ASK)).isEqualTo("code_workflow_embedded_automation_ask");
        assertThat(source.agentId(Mode.BUILD)).isEqualTo("code_workflow_embedded_automation_build");
        assertThat(source.workflowOwner()).isEqualTo(EmbeddedCopilotWorkflowOwners.AUTOMATION_PROJECT);
    }

    @Test
    void testEmbeddedAgentIdsCombineTheSourceAndMode() {
        assertThat(EmbeddedCopilotSource.WORKFLOW_EDITOR_EMBEDDED.agentId(Mode.BUILD))
            .isEqualTo("workflow_editor_embedded_build");
    }
}
