/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.tool;

import com.bytechef.ai.copilot.util.Source;
import com.bytechef.ee.embedded.configuration.tool.copilot.EmbeddedCopilotWorkflowOwners;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public enum EmbeddedCopilotSource implements Source {

    WORKFLOW_EDITOR_EMBEDDED(EmbeddedCopilotWorkflowOwners.INTEGRATION, false, null),
    CODE_WORKFLOW_EMBEDDED(EmbeddedCopilotWorkflowOwners.INTEGRATION, false, null),
    WORKFLOW_EXECUTION_EMBEDDED(EmbeddedCopilotWorkflowOwners.INTEGRATION, false, null),
    WORKFLOW_EDITOR_EMBEDDED_AUTOMATION(EmbeddedCopilotWorkflowOwners.AUTOMATION_PROJECT, false, "WORKFLOW_EDITOR"),
    CODE_WORKFLOW_EMBEDDED_AUTOMATION(EmbeddedCopilotWorkflowOwners.AUTOMATION_PROJECT, false, null);

    private final WorkflowOwner workflowOwner;
    private final boolean buildOnly;
    private final @Nullable String agentName;

    EmbeddedCopilotSource(WorkflowOwner workflowOwner, boolean buildOnly, @Nullable String agentName) {
        this.workflowOwner = workflowOwner;
        this.buildOnly = buildOnly;
        this.agentName = agentName;
    }

    @Override
    public String agentName() {
        return agentName == null ? name() : agentName;
    }

    @Override
    public boolean isBuildOnly() {
        return buildOnly;
    }

    @Override
    public boolean isEmbedded() {
        return true;
    }

    @Override
    public WorkflowOwner workflowOwner() {
        return workflowOwner;
    }
}
