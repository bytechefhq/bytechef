/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.workflow;

import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectDeployment;
import com.bytechef.ee.automation.app.reach.AppReach.WorkflowReach;
import com.bytechef.platform.configuration.domain.Environment;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface AppCallableWorkflowResolver {

    Optional<CallableWorkflow> fetchCallableWorkflow(String workflowId);

    List<BindableWorkflow> getBindableWorkflows(long workspaceId, Environment environment);

    CallableWorkflow getCallableWorkflow(long workspaceId, Environment environment, WorkflowReach workflowReach);

    Optional<CallableWorkflow> resolve(
        long workspaceId, Environment environment, long projectDeploymentId, String workflowUuid);

    /**
     * A project deployment workflow resolved to the workflow it runs, its Call-workflow trigger and its schemas.
     */
    @SuppressFBWarnings("EI")
    record CallableWorkflow(
        String workflowId, String triggerName, String label, @Nullable String description,
        @Nullable String inputSchema, @Nullable String outputSchema, Map<String, ?> deploymentInputs) {
    }

    @SuppressFBWarnings("EI")
    record BindableWorkflow(
        ProjectDeployment projectDeployment, Project project, String workflowUuid,
        CallableWorkflow callableWorkflow, boolean agent) {
    }
}
