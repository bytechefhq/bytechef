/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.public_.web.rest;

import com.bytechef.atlas.coordinator.annotation.ConditionalOnCoordinator;
import com.bytechef.ee.embedded.configuration.domain.IntegrationInstance;
import com.bytechef.ee.embedded.configuration.exception.EmbeddedIntegrationNotVisibleException;
import com.bytechef.ee.embedded.configuration.facade.ConnectedUserIntegrationFacade;
import com.bytechef.ee.embedded.configuration.public_.web.rest.converter.CaseInsensitiveEnumPropertyEditorSupport;
import com.bytechef.ee.embedded.configuration.public_.web.rest.model.CreateFrontendIntegrationInstanceRequestConnectionModel;
import com.bytechef.ee.embedded.configuration.public_.web.rest.model.CreateFrontendIntegrationInstanceRequestModel;
import com.bytechef.ee.embedded.configuration.public_.web.rest.model.EnvironmentModel;
import com.bytechef.ee.embedded.connected.user.security.ConnectedUserAuthentications;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.configuration.service.EnvironmentService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.InitBinder;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@RestController("com.bytechef.ee.embedded.configuration.public_.web.rest.IntegrationInstanceApiController")
@RequestMapping("${openapi.openAPIDefinition.base-path.embedded:}/v1")
@ConditionalOnCoordinator
@ConditionalOnEEVersion
public class IntegrationInstanceApiController implements IntegrationInstanceApi {

    private final ConnectedUserIntegrationFacade connectedUserIntegrationFacade;
    private final EnvironmentService environmentService;

    @SuppressFBWarnings("EI")
    public IntegrationInstanceApiController(ConnectedUserIntegrationFacade connectedUserIntegrationFacade,
        EnvironmentService environmentService) {
        this.connectedUserIntegrationFacade = connectedUserIntegrationFacade;
        this.environmentService = environmentService;
    }

    @Override
    @CrossOrigin
    public ResponseEntity<Long> createFrontendIntegrationInstance(
        Long id,
        CreateFrontendIntegrationInstanceRequestModel createFrontendIntegrationInstanceRequestModel,
        EnvironmentModel xEnvironment) {

        CreateFrontendIntegrationInstanceRequestConnectionModel connection =
            createFrontendIntegrationInstanceRequestModel.getConnection();

        String externalUserId = ConnectedUserAuthentications.getCurrentExternalUserId();

        Map<String, Object> parameters = connection.getParameters();

        IntegrationInstance integrationInstance = connectedUserIntegrationFacade.createIntegrationInstance(
            externalUserId, id, connection.getName(), parameters, getEnvironment(xEnvironment));

        return ResponseEntity.ok(integrationInstance.getId());
    }

    @Override
    public ResponseEntity<Long> createIntegrationInstance(
        String externalUserId, Long id,
        CreateFrontendIntegrationInstanceRequestModel createFrontendIntegrationInstanceRequestModel,
        EnvironmentModel xEnvironment) {

        ConnectedUserAuthentications.requireCurrentExternalUserId(externalUserId);

        CreateFrontendIntegrationInstanceRequestConnectionModel connection =
            createFrontendIntegrationInstanceRequestModel.getConnection();

        Map<String, Object> parameters = connection.getParameters();

        IntegrationInstance integrationInstance = connectedUserIntegrationFacade.createIntegrationInstance(
            externalUserId, id, connection.getName(), parameters, getEnvironment(xEnvironment));

        return ResponseEntity.ok(integrationInstance.getId());
    }

    @Override
    @CrossOrigin
    public ResponseEntity<Void> deleteFrontendIntegrationInstance(Long id) {
        String externalUserId = ConnectedUserAuthentications.getCurrentExternalUserId();

        connectedUserIntegrationFacade.deleteIntegrationInstance(externalUserId, id);

        return ResponseEntity.noContent()
            .build();
    }

    @Override
    public ResponseEntity<Void> deleteIntegrationInstance(String externalUserId, Long id) {
        ConnectedUserAuthentications.requireCurrentExternalUserId(externalUserId);

        connectedUserIntegrationFacade.deleteIntegrationInstance(externalUserId, id);

        return ResponseEntity.noContent()
            .build();
    }

    @ExceptionHandler(EmbeddedIntegrationNotVisibleException.class)
    public ResponseEntity<Void> handleEmbeddedIntegrationNotVisibleException() {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
            .build();
    }

    @InitBinder
    public void initBinder(WebDataBinder dataBinder) {
        dataBinder.registerCustomEditor(EnvironmentModel.class, new CaseInsensitiveEnumPropertyEditorSupport());
    }

    private Environment getEnvironment(EnvironmentModel xEnvironment) {
        return environmentService.getEnvironment(xEnvironment == null ? null : xEnvironment.name());
    }
}
