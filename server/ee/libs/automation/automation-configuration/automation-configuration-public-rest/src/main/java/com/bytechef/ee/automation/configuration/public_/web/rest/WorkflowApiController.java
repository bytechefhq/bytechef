/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.public_.web.rest;

import com.bytechef.atlas.coordinator.annotation.ConditionalOnCoordinator;
import com.bytechef.automation.configuration.service.WorkspaceApiKeyService;
import com.bytechef.ee.automation.configuration.facade.EnvironmentProjectFacade;
import com.bytechef.ee.automation.configuration.public_.web.rest.ApiKeyScopeResolver.ApiKeyScope;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@RestController("com.bytechef.ee.automation.configuration.public_.web.rest.WorkflowApiController")
@RequestMapping("${openapi.openAPIDefinition.base-path.automation:}/v1")
@ConditionalOnCoordinator
@ConditionalOnEEVersion
public class WorkflowApiController implements WorkflowApi {

    private final ApiKeyScopeResolver apiKeyScopeResolver;
    private final EnvironmentProjectFacade environmentProjectFacade;

    @SuppressFBWarnings("EI")
    public WorkflowApiController(
        EnvironmentProjectFacade environmentProjectFacade, WorkspaceApiKeyService workspaceApiKeyService) {

        this.apiKeyScopeResolver = new ApiKeyScopeResolver(workspaceApiKeyService);
        this.environmentProjectFacade = environmentProjectFacade;
    }

    @Override
    public ResponseEntity<Void> deleteWorkflow(String id) {
        ApiKeyScope apiKeyScope = apiKeyScopeResolver.resolve();

        environmentProjectFacade.deleteWorkflow(apiKeyScope.workspaceId(), id);

        return ResponseEntity.noContent()
            .build();
    }
}
