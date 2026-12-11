/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.facade;

import com.bytechef.ee.embedded.configuration.connecteduserworkflow.ConnectedUserRun;
import com.bytechef.ee.embedded.configuration.connecteduserworkflow.ConnectedUserWorkflowRunTarget;
import com.bytechef.ee.embedded.configuration.connecteduserworkflow.ConnectedUserWorkflowTarget;
import com.bytechef.ee.embedded.configuration.dto.ConnectedUserWorkflowDTO;
import com.bytechef.ee.embedded.configuration.dto.ConnectedUserWorkflowResultDTO;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface ConnectedUserWorkflowFacade {

    ConnectedUserWorkflowResultDTO
        build(
            ConnectedUserRun connectedUserRun, ConnectedUserWorkflowTarget connectedUserWorkflowTarget, String prompt);

    ConnectedUserWorkflowResultDTO delete(
        ConnectedUserRun connectedUserRun, ConnectedUserWorkflowTarget connectedUserWorkflowTarget, String workflowUuid,
        @Nullable String confirmationToken);

    ConnectedUserWorkflowResultDTO disable(
        ConnectedUserRun connectedUserRun, ConnectedUserWorkflowTarget connectedUserWorkflowTarget,
        String workflowUuid);

    ConnectedUserWorkflowResultDTO enable(
        ConnectedUserRun connectedUserRun, ConnectedUserWorkflowTarget connectedUserWorkflowTarget, String workflowUuid,
        @Nullable String confirmationToken);

    ConnectedUserWorkflowRunTarget getRunTarget(
        ConnectedUserRun connectedUserRun, ConnectedUserWorkflowTarget connectedUserWorkflowTarget,
        String workflowUuid);

    List<ConnectedUserWorkflowDTO> getWorkflows(ConnectedUserRun connectedUserRun, @Nullable String group);

    ConnectedUserWorkflowResultDTO update(
        ConnectedUserRun connectedUserRun, ConnectedUserWorkflowTarget connectedUserWorkflowTarget, String workflowUuid,
        String change);
}
