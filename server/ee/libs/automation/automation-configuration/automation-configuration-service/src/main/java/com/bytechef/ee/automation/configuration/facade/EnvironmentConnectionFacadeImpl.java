/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.facade;

import com.bytechef.automation.configuration.facade.WorkspaceConnectionFacade;
import com.bytechef.component.definition.Authorization.AuthorizationType;
import com.bytechef.ee.automation.configuration.exception.EnvironmentResourceErrorType;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.exception.NotFoundException;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.component.domain.Authorization;
import com.bytechef.platform.component.domain.ConnectionDefinition;
import com.bytechef.platform.component.domain.Property;
import com.bytechef.platform.component.service.ConnectionDefinitionService;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.connection.dto.ConnectionDTO;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Service
@Transactional
@ConditionalOnEEVersion
public class EnvironmentConnectionFacadeImpl implements EnvironmentConnectionFacade {

    private static final Set<AuthorizationType> BROWSER_AUTHORIZATION_TYPES = EnumSet.of(
        AuthorizationType.OAUTH2_AUTHORIZATION_CODE, AuthorizationType.OAUTH2_AUTHORIZATION_CODE_PKCE,
        AuthorizationType.OAUTH2_IMPLICIT_CODE);

    private final ConnectionDefinitionService connectionDefinitionService;
    private final WorkspaceConnectionFacade workspaceConnectionFacade;

    @SuppressFBWarnings("EI")
    public EnvironmentConnectionFacadeImpl(
        ConnectionDefinitionService connectionDefinitionService, WorkspaceConnectionFacade workspaceConnectionFacade) {

        this.connectionDefinitionService = connectionDefinitionService;
        this.workspaceConnectionFacade = workspaceConnectionFacade;
    }

    @Override
    @PreAuthorize("hasWorkspaceScopeInEnvironment(#workspaceId, 'CONNECTION_CREATE', #environment)")
    public long createConnection(
        long workspaceId, Environment environment, String name, String componentName,
        @Nullable Integer connectionVersion, @Nullable AuthorizationType authorizationType,
        Map<String, ?> parameters) {

        ConnectionDefinition connectionDefinition = connectionVersion == null
            ? connectionDefinitionService.getConnectionDefinition(componentName, null)
            : connectionDefinitionService.getConnectionConnectionDefinition(componentName, connectionVersion);

        Authorization authorization = resolveAuthorization(connectionDefinition, authorizationType);

        checkRequiredParameters(connectionDefinition, authorization, parameters);

        ConnectionDTO.Builder builder = ConnectionDTO.builder();

        return workspaceConnectionFacade.create(
            workspaceId,
            builder
                .authorizationType(authorization == null ? null : authorization.getType())
                .componentName(connectionDefinition.getComponentName())
                .connectionVersion(connectionDefinition.getVersion())
                .environmentId(environment.ordinal())
                .name(name)
                .parameters(parameters)
                .tags(List.of())
                .build());
    }

    @Override
    @PreAuthorize("hasWorkspaceScopeInEnvironment(#workspaceId, 'CONNECTION_DELETE', #environment)")
    public void deleteConnection(long workspaceId, Environment environment, long connectionId) {
        List<Long> environmentConnectionIds = workspaceConnectionFacade.getConnectionIds(
            workspaceId, environment.ordinal());

        if (!environmentConnectionIds.contains(connectionId)) {
            throw new NotFoundException(
                "Connection id=%s is not in this workspace and environment".formatted(connectionId),
                EnvironmentResourceErrorType.CONNECTION_NOT_FOUND);
        }

        workspaceConnectionFacade.delete(connectionId);
    }

    private static void checkRequiredParameters(
        ConnectionDefinition connectionDefinition, @Nullable Authorization authorization, Map<String, ?> parameters) {

        List<Property> properties = new ArrayList<>(connectionDefinition.getProperties());

        if (authorization != null) {
            properties.addAll(authorization.getProperties());
        }

        String missingParameterNames = properties.stream()
            .filter(property -> property.getRequired() && property.getDisplayCondition() == null)
            .map(Property::getName)
            .filter(propertyName -> isBlank(parameters.get(propertyName)))
            .distinct()
            .collect(Collectors.joining(", "));

        if (!missingParameterNames.isEmpty()) {
            throw new ConfigurationException(
                "Connection parameters are missing: %s".formatted(missingParameterNames),
                EnvironmentResourceErrorType.INVALID_CONNECTION);
        }
    }

    private static boolean isBlank(@Nullable Object value) {
        if (value instanceof String string) {
            return string.isBlank();
        }

        return value == null;
    }

    private static @Nullable Authorization resolveAuthorization(
        ConnectionDefinition connectionDefinition, @Nullable AuthorizationType authorizationType) {

        List<Authorization> authorizations = connectionDefinition.getAuthorizations();

        if (authorizationType == null && authorizations.isEmpty()) {
            return null;
        }

        if (authorizationType == null && !connectionDefinition.isAuthorizationRequired()) {
            return null;
        }

        List<Authorization> matchingAuthorizations = authorizations.stream()
            .filter(authorization -> authorizationType == null || authorization.getType() == authorizationType)
            .toList();

        if (matchingAuthorizations.size() != 1) {
            String authorizationTypes = authorizations.stream()
                .map(Authorization::getType)
                .map(AuthorizationType::name)
                .collect(Collectors.joining(", "));

            throw new ConfigurationException(
                "Component %s needs one of these authorization types: %s".formatted(
                    connectionDefinition.getComponentName(), authorizationTypes),
                EnvironmentResourceErrorType.INVALID_CONNECTION);
        }

        Authorization authorization = matchingAuthorizations.getFirst();

        if (BROWSER_AUTHORIZATION_TYPES.contains(authorization.getType())) {
            throw new ConfigurationException(
                "Authorization type %s needs a sign-in in the browser. Create this connection in ByteChef".formatted(
                    authorization.getType()),
                EnvironmentResourceErrorType.INVALID_CONNECTION);
        }

        return authorization;
    }
}
