/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.dto;

import com.bytechef.automation.configuration.domain.ProjectDeploymentWorkflowConnection;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Map;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SuppressFBWarnings("EI")
public record WorkflowConfigurationDTO(
    String workflowUuid, Map<String, ?> inputs, List<ProjectDeploymentWorkflowConnection> connections) {
}
