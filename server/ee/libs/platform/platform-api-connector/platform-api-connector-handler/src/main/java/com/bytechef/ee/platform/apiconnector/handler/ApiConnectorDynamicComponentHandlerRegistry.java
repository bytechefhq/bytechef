/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.apiconnector.handler;

import com.bytechef.commons.util.OptionalUtils;
import com.bytechef.component.ComponentHandler;
import com.bytechef.ee.platform.apiconnector.configuration.domain.ApiConnector;
import com.bytechef.ee.platform.apiconnector.configuration.service.ApiConnectorService;
import com.bytechef.ee.platform.apiconnector.configuration.util.ApiConnectorUtils;
import com.bytechef.ee.platform.apiconnector.handler.reader.ComponentDefinitionReader;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.component.definition.ComponentDefinitionWrapper;
import com.bytechef.platform.component.handler.DynamicComponentHandlerRegistry;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Predicate;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class ApiConnectorDynamicComponentHandlerRegistry implements DynamicComponentHandlerRegistry {

    private final ApiConnectorService apiConnectorService;
    private final ComponentDefinitionReader componentDefinitionReader;

    @SuppressFBWarnings("EI")
    public ApiConnectorDynamicComponentHandlerRegistry(
        ApiConnectorService apiConnectorService, ComponentDefinitionReader componentDefinitionReader) {

        this.apiConnectorService = apiConnectorService;
        this.componentDefinitionReader = componentDefinitionReader;
    }

    @Override
    public List<? extends ComponentHandler> getComponentHandlers() {
        return getComponentHandlers(ApiConnector::getEnabled);
    }

    @Override
    public List<? extends ComponentHandler> getComponentHandlers(String name) {
        return getComponentHandlers(apiConnector -> Objects.equals(apiConnector.getName(), name));
    }

    private List<? extends ComponentHandler> getComponentHandlers(Predicate<ApiConnector> predicate) {
        return apiConnectorService.getApiConnectors()
            .stream()
            .filter(predicate)
            .map(this::readComponentDefinition)
            .flatMap(Optional::stream)
            .map(componentDefinition -> (ComponentHandler) () -> componentDefinition)
            .toList();
    }

    @Override
    public Optional<ComponentHandler> fetchComponentHandler(String name, int connectorVersion) {
        return apiConnectorService.fetchApiConnector(name, connectorVersion)
            .map(apiConnector -> () -> OptionalUtils.get(
                readComponentDefinition(apiConnector), "API connector %s was deleted".formatted(name)));
    }

    private Optional<ComponentDefinitionWrapper> readComponentDefinition(ApiConnector apiConnector) {
        return ApiConnectorUtils.readFiles(
            apiConnector, apiConnectorService, componentDefinitionReader::readComponentDefinition);
    }
}
