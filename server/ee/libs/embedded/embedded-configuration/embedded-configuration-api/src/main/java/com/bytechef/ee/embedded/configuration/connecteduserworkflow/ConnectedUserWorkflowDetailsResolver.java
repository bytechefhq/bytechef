/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.connecteduserworkflow;

import java.util.List;
import java.util.Optional;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface ConnectedUserWorkflowDetailsResolver {

    Optional<ConnectedUserWorkflowReference>
        fetchConnectedUserWorkflow(ConnectedUserRun connectedUserRun, String workflowUuid);

    Optional<ConnectedUserWorkflowRunTarget>
        fetchRunTarget(ConnectedUserWorkflowReference connectedUserWorkflowReference);

    List<ConnectedUserWorkflowReference> getConnectedUserWorkflows(ConnectedUserRun connectedUserRun);

    ConnectedUserWorkflowDetails getDetails(ConnectedUserWorkflowReference connectedUserWorkflowReference);
}
