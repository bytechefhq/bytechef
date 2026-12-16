/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.apiconnector.handler;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.component.ComponentHandler;
import com.bytechef.ee.platform.apiconnector.configuration.domain.ApiConnector;
import com.bytechef.ee.platform.apiconnector.configuration.service.ApiConnectorService;
import com.bytechef.ee.platform.apiconnector.handler.reader.ComponentDefinitionReader;
import com.bytechef.platform.component.definition.ComponentDefinitionWrapper;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class ApiConnectorDynamicComponentHandlerRegistryTest {

    private final ApiConnectorService apiConnectorService = mock(ApiConnectorService.class);
    private final ComponentDefinitionReader componentDefinitionReader = mock(ComponentDefinitionReader.class);
    private final ApiConnectorDynamicComponentHandlerRegistry registry =
        new ApiConnectorDynamicComponentHandlerRegistry(apiConnectorService, componentDefinitionReader);

    @Test
    void testComponentHandlerReadsTheCurrentDefinitionWhenTheConnectorIsUpdatedMeanwhile() {
        ApiConnector staleApiConnector = createApiConnector(1);
        ApiConnector currentApiConnector = createApiConnector(2);
        ComponentDefinitionWrapper componentDefinition = mock(ComponentDefinitionWrapper.class);

        when(apiConnectorService.fetchApiConnector("pet.store", 1)).thenReturn(Optional.of(staleApiConnector));
        when(apiConnectorService.fetchApiConnector(1L)).thenReturn(Optional.of(currentApiConnector));
        when(componentDefinitionReader.readComponentDefinition(same(staleApiConnector)))
            .thenThrow(new IllegalStateException("File not found"));
        when(componentDefinitionReader.readComponentDefinition(same(currentApiConnector)))
            .thenReturn(componentDefinition);

        ComponentHandler componentHandler = fetchComponentHandler();

        assertThat(componentHandler.getDefinition()).isSameAs(componentDefinition);
    }

    @Test
    void testComponentHandlerFailsWhenTheConnectorIsUnchanged() {
        ApiConnector apiConnector = createApiConnector(1);

        when(apiConnectorService.fetchApiConnector("pet.store", 1)).thenReturn(Optional.of(apiConnector));
        when(apiConnectorService.fetchApiConnector(1L)).thenReturn(Optional.of(apiConnector));
        when(componentDefinitionReader.readComponentDefinition(apiConnector))
            .thenThrow(new IllegalStateException("File not found"));

        ComponentHandler componentHandler = fetchComponentHandler();

        assertThatThrownBy(componentHandler::getDefinition)
            .isInstanceOf(IllegalStateException.class)
            .hasMessage("File not found");
    }

    @Test
    void testDeletedConnectorIsSkippedInTheListAndReportedByItsHandler() {
        ApiConnector apiConnector = createApiConnector(1);

        when(apiConnectorService.getApiConnectors()).thenReturn(List.of(apiConnector));
        when(apiConnectorService.fetchApiConnector("pet.store", 1)).thenReturn(Optional.of(apiConnector));
        when(apiConnectorService.fetchApiConnector(1L)).thenReturn(Optional.empty());
        when(componentDefinitionReader.readComponentDefinition(apiConnector))
            .thenThrow(new IllegalStateException("File not found"));

        assertThat(registry.getComponentHandlers()).isEmpty();

        ComponentHandler componentHandler = fetchComponentHandler();

        assertThatThrownBy(componentHandler::getDefinition)
            .isInstanceOf(NoSuchElementException.class)
            .hasMessage("API connector pet.store was deleted");
    }

    @Test
    void testADisabledConnectorIsNotListedButFoundByItsName() {
        ApiConnector apiConnector = createApiConnector(1);

        apiConnector.setEnabled(false);

        ComponentDefinitionWrapper componentDefinition = mock(ComponentDefinitionWrapper.class);

        when(apiConnectorService.getApiConnectors()).thenReturn(List.of(apiConnector));
        when(componentDefinitionReader.readComponentDefinition(apiConnector)).thenReturn(componentDefinition);

        assertThat(registry.getComponentHandlers()).isEmpty();
        assertThat(registry.getComponentHandlers("pet.store")).hasSize(1);
        assertThat(registry.getComponentHandlers("other")).isEmpty();
    }

    private static ApiConnector createApiConnector(int version) {
        ApiConnector apiConnector = new ApiConnector();

        apiConnector.setEnabled(true);
        apiConnector.setId(1L);
        apiConnector.setName("pet.store");
        apiConnector.setVersion(version);

        return apiConnector;
    }

    private ComponentHandler fetchComponentHandler() {
        return registry.fetchComponentHandler("pet.store", 1)
            .orElseThrow();
    }
}
