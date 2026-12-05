/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.tool;

import com.bytechef.ai.copilot.util.Source;
import com.bytechef.ee.embedded.configuration.tool.copilot.EmbeddedCopilotWorkflowOwners;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public enum EmbeddedCopilotSource implements Source {

    WORKFLOW_EDITOR_EMBEDDED(EmbeddedCopilotWorkflowOwners.INTEGRATION, false),
    CODE_WORKFLOW_EMBEDDED(EmbeddedCopilotWorkflowOwners.INTEGRATION, false),
    WORKFLOW_EXECUTION_EMBEDDED(EmbeddedCopilotWorkflowOwners.INTEGRATION, false);

    private final WorkflowOwner workflowOwner;
    private final boolean buildOnly;

    EmbeddedCopilotSource(WorkflowOwner workflowOwner, boolean buildOnly) {
        this.workflowOwner = workflowOwner;
        this.buildOnly = buildOnly;
    }

    @Override
    public boolean isBuildOnly() {
        return buildOnly;
    }

    @Override
    public WorkflowOwner workflowOwner() {
        return workflowOwner;
    }
}
