/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.apiplatform.configuration.tool;

import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade;
import com.bytechef.automation.configuration.facade.ProjectFacade;
import com.bytechef.automation.configuration.facade.ProjectWorkflowFacade;
import com.bytechef.ee.automation.apiplatform.configuration.facade.ApiCollectionFacade;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.List;
import org.springframework.ai.tool.ToolCallback;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class ApiCollectionToolCallbacksFactory {

    private final ApiCollectionFacade apiCollectionFacade;
    private final ProjectDeploymentFacade projectDeploymentFacade;
    private final ProjectFacade projectFacade;
    private final ProjectWorkflowFacade projectWorkflowFacade;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public ApiCollectionToolCallbacksFactory(
        ApiCollectionFacade apiCollectionFacade, ProjectDeploymentFacade projectDeploymentFacade,
        ProjectFacade projectFacade, ProjectWorkflowFacade projectWorkflowFacade) {

        this.apiCollectionFacade = apiCollectionFacade;
        this.projectDeploymentFacade = projectDeploymentFacade;
        this.projectFacade = projectFacade;
        this.projectWorkflowFacade = projectWorkflowFacade;
    }

    public List<ToolCallback> readToolCallbacks() {
        List<ToolCallback> toolCallbacks = new ArrayList<>();

        toolCallbacks.add(new ListApiCollectionsToolCallback(apiCollectionFacade));
        toolCallbacks.add(new GetApiCollectionToolCallback(apiCollectionFacade, projectWorkflowFacade));

        return toolCallbacks;
    }

    public List<ToolCallback> writeToolCallbacks() {
        List<ToolCallback> toolCallbacks = new ArrayList<>(readToolCallbacks());

        toolCallbacks.add(
            new CreateApiCollectionToolCallback(apiCollectionFacade, projectDeploymentFacade, projectFacade));

        return toolCallbacks;
    }
}
