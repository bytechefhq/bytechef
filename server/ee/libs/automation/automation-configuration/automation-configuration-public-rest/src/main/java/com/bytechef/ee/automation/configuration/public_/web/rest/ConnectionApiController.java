/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.public_.web.rest;

import com.bytechef.atlas.coordinator.annotation.ConditionalOnCoordinator;
import com.bytechef.automation.configuration.service.WorkspaceApiKeyService;
import com.bytechef.component.definition.Authorization.AuthorizationType;
import com.bytechef.ee.automation.configuration.facade.EnvironmentConnectionFacade;
import com.bytechef.ee.automation.configuration.public_.web.rest.ApiKeyScopeResolver.ApiKeyScope;
import com.bytechef.ee.automation.configuration.public_.web.rest.model.ConnectionAuthorizationTypeModel;
import com.bytechef.ee.automation.configuration.public_.web.rest.model.CreateConnectionRequestModel;
import com.bytechef.ee.automation.configuration.public_.web.rest.model.CreatedConnectionModel;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@RestController("com.bytechef.ee.automation.configuration.public_.web.rest.ConnectionApiController")
@RequestMapping("${openapi.openAPIDefinition.base-path.automation:}/v1")
@ConditionalOnCoordinator
@ConditionalOnEEVersion
public class ConnectionApiController implements ConnectionApi {

    private final ApiKeyScopeResolver apiKeyScopeResolver;
    private final EnvironmentConnectionFacade environmentConnectionFacade;

    @SuppressFBWarnings("EI")
    public ConnectionApiController(
        EnvironmentConnectionFacade environmentConnectionFacade, WorkspaceApiKeyService workspaceApiKeyService) {

        this.apiKeyScopeResolver = new ApiKeyScopeResolver(workspaceApiKeyService);
        this.environmentConnectionFacade = environmentConnectionFacade;
    }

    @Override
    public ResponseEntity<CreatedConnectionModel> createConnection(
        CreateConnectionRequestModel createConnectionRequestModel) {

        ApiKeyScope apiKeyScope = apiKeyScopeResolver.resolve(createConnectionRequestModel.getWorkspaceId());
        ConnectionAuthorizationTypeModel authorizationTypeModel = createConnectionRequestModel.getAuthorizationType();
        Map<String, Object> parameters = createConnectionRequestModel.getParameters();

        long connectionId = environmentConnectionFacade.createConnection(
            apiKeyScope.workspaceId(), apiKeyScope.environment(), createConnectionRequestModel.getName(),
            createConnectionRequestModel.getComponentName(), createConnectionRequestModel.getConnectionVersion(),
            authorizationTypeModel == null ? null : AuthorizationType.valueOf(authorizationTypeModel.name()),
            parameters == null ? Map.of() : parameters);

        return ResponseEntity.ok(new CreatedConnectionModel().id(connectionId));
    }

    @Override
    public ResponseEntity<Void> deleteConnection(Long id) {
        ApiKeyScope apiKeyScope = apiKeyScopeResolver.resolve();

        environmentConnectionFacade.deleteConnection(apiKeyScope.workspaceId(), apiKeyScope.environment(), id);

        return ResponseEntity.noContent()
            .build();
    }
}
