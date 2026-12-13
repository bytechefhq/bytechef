/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.automation.configuration.facade.WorkspaceConnectionFacade;
import com.bytechef.component.definition.Authorization.AuthorizationType;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.exception.NotFoundException;
import com.bytechef.platform.component.domain.Authorization;
import com.bytechef.platform.component.domain.ConnectionDefinition;
import com.bytechef.platform.component.domain.Property;
import com.bytechef.platform.component.service.ConnectionDefinitionService;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.connection.dto.ConnectionDTO;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class EnvironmentConnectionFacadeTest {

    private static final String COMPONENT_NAME = "acme";
    private static final long CONNECTION_ID = 5L;
    private static final long WORKSPACE_ID = 100L;

    private final ConnectionDefinition connectionDefinition = mock(ConnectionDefinition.class);
    private final ConnectionDefinitionService connectionDefinitionService = mock(ConnectionDefinitionService.class);
    private final WorkspaceConnectionFacade workspaceConnectionFacade = mock(WorkspaceConnectionFacade.class);

    private final EnvironmentConnectionFacade environmentConnectionFacade = new EnvironmentConnectionFacadeImpl(
        connectionDefinitionService, workspaceConnectionFacade);

    @BeforeEach
    void beforeEach() {
        when(connectionDefinition.getComponentName()).thenReturn(COMPONENT_NAME);
        when(connectionDefinition.getProperties()).thenReturn(List.of());
        when(connectionDefinition.getVersion()).thenReturn(3);
        when(connectionDefinition.isAuthorizationRequired()).thenReturn(true);
        when(connectionDefinitionService.getConnectionDefinition(COMPONENT_NAME, null))
            .thenReturn(connectionDefinition);
    }

    @Test
    void testCreateConnectionUsesTheOnlyAuthorizationTypeAndTheApiKeyEnvironment() {
        mockAuthorizations(createAuthorization(AuthorizationType.BEARER_TOKEN, "token"));

        when(workspaceConnectionFacade.create(anyLong(), any(ConnectionDTO.class))).thenReturn(CONNECTION_ID);

        long connectionId = environmentConnectionFacade.createConnection(
            WORKSPACE_ID, Environment.STAGING, "name", COMPONENT_NAME, null, null, Map.of("token", "value"));

        assertThat(connectionId).isEqualTo(CONNECTION_ID);

        ArgumentCaptor<ConnectionDTO> argumentCaptor = ArgumentCaptor.forClass(ConnectionDTO.class);

        verify(workspaceConnectionFacade).create(
            eq(WORKSPACE_ID), argumentCaptor.capture());

        ConnectionDTO connectionDTO = argumentCaptor.getValue();

        assertThat(connectionDTO.authorizationType()).isEqualTo(AuthorizationType.BEARER_TOKEN);
        assertThat(connectionDTO.connectionVersion()).isEqualTo(3);
        assertThat(connectionDTO.environmentId()).isEqualTo(Environment.STAGING.ordinal());
    }

    @Test
    void testCreateConnectionWithABrowserSignInIsRefused() {
        mockAuthorizations(createAuthorization(AuthorizationType.OAUTH2_AUTHORIZATION_CODE, "clientId"));

        assertCreateRefused(AuthorizationType.OAUTH2_AUTHORIZATION_CODE, Map.of("clientId", "id"), "browser");
    }

    @Test
    void testCreateConnectionWithAMissingRequiredParameterIsRefused() {
        mockAuthorizations(createAuthorization(AuthorizationType.BEARER_TOKEN, "token"));

        assertCreateRefused(AuthorizationType.BEARER_TOKEN, Map.of("token", " "), "token");
    }

    @Test
    void testCreateConnectionWithSeveralAuthorizationTypesNeedsAChoice() {
        mockAuthorizations(
            createAuthorization(AuthorizationType.BEARER_TOKEN, "token"),
            createAuthorization(AuthorizationType.API_KEY, "key"));

        assertCreateRefused(null, Map.of(), "BEARER_TOKEN, API_KEY");
    }

    @Test
    void testCreateConnectionWithAnUnsupportedAuthorizationTypeIsRefused() {
        mockAuthorizations(createAuthorization(AuthorizationType.BEARER_TOKEN, "token"));

        assertCreateRefused(AuthorizationType.BASIC_AUTH, Map.of(), "BEARER_TOKEN");
    }

    @Test
    void testDeleteConnection() {
        mockConnections(Environment.STAGING, CONNECTION_ID);

        environmentConnectionFacade.deleteConnection(WORKSPACE_ID, Environment.STAGING, CONNECTION_ID);

        verify(workspaceConnectionFacade).delete(CONNECTION_ID);
    }

    @Test
    void testDeleteConnectionOfAnotherEnvironmentIsNotFound() {
        mockConnections(Environment.STAGING, CONNECTION_ID);

        assertThatThrownBy(
            () -> environmentConnectionFacade.deleteConnection(WORKSPACE_ID, Environment.PRODUCTION, CONNECTION_ID))
                .isInstanceOf(NotFoundException.class);

        verify(workspaceConnectionFacade, never()).delete(anyLong());
    }

    private void assertCreateRefused(
        AuthorizationType authorizationType, Map<String, ?> parameters, String expectedMessage) {

        assertThatThrownBy(
            () -> environmentConnectionFacade.createConnection(
                WORKSPACE_ID, Environment.STAGING, "name", COMPONENT_NAME, null, authorizationType, parameters))
                    .isInstanceOf(ConfigurationException.class)
                    .hasMessageContaining(expectedMessage);

        verify(workspaceConnectionFacade, never()).create(anyLong(), any(ConnectionDTO.class));
    }

    private static Authorization createAuthorization(AuthorizationType authorizationType, String propertyName) {
        Property property = mock(Property.class);

        when(property.getName()).thenReturn(propertyName);
        when(property.getRequired()).thenReturn(true);

        Authorization authorization = mock(Authorization.class);

        when(authorization.getProperties()).thenAnswer(invocation -> List.of(property));
        when(authorization.getType()).thenReturn(authorizationType);

        return authorization;
    }

    private void mockAuthorizations(Authorization... authorizations) {
        when(connectionDefinition.getAuthorizations()).thenReturn(List.of(authorizations));
    }

    private void mockConnections(Environment environment, long connectionId) {
        when(workspaceConnectionFacade.getConnectionIds(WORKSPACE_ID, environment.ordinal()))
            .thenReturn(List.of(connectionId));
    }
}
