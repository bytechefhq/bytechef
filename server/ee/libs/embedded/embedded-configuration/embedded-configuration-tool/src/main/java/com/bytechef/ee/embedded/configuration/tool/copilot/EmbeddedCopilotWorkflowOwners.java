/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.tool.copilot;

import com.bytechef.ai.copilot.util.Source.WorkflowOwner;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public final class EmbeddedCopilotWorkflowOwners {

    public static final WorkflowOwner AUTOMATION_PROJECT = new WorkflowOwner("AUTOMATION_PROJECT", true);

    public static final WorkflowOwner INTEGRATION = new WorkflowOwner("INTEGRATION", false);

    private EmbeddedCopilotWorkflowOwners() {
    }
}
