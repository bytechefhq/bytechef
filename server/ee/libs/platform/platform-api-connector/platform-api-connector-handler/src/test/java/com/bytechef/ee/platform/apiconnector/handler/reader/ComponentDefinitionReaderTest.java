/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.apiconnector.handler.reader;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.component.definition.ActionDefinition;
import com.bytechef.component.definition.ConnectionDefinition;
import com.bytechef.component.definition.ConnectionDefinition.BaseUriFunction;
import com.bytechef.component.definition.Property;
import com.bytechef.ee.platform.apiconnector.configuration.domain.ApiConnector;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.platform.apiconnector.file.storage.ApiConnectorFileStorage;
import com.bytechef.platform.component.definition.ComponentDefinitionWrapper;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class ComponentDefinitionReaderTest {

    private static final String LEGACY_DEFINITION = """
        {
          "name": "legacyConnector",
          "title": "Legacy Connector",
          "triggers": null,
          "actions": [ {
            "name": "getItem",
            "title": "Get Item",
            "batch": null,
            "deprecated": null,
            "metadata": null,
            "properties": [ {
              "type": "STRING",
              "name": "itemId",
              "advancedOption": null,
              "expressionEnabled": null,
              "hidden": null,
              "metadata": null,
              "options": null,
              "required": null
            } ]
          }, {
            "name": "listItems",
            "title": "List Items",
            "batch": null,
            "deprecated": null,
            "properties": null
          } ]
        }
        """;

    private static final String CONNECTION_DEFINITION = """
        {
          "name": "itemStore",
          "title": "Item Store",
          "connection": {
            "authorizations": null,
            "baseUri": null,
            "properties": null,
            "version": 1
          },
          "actions": null
        }
        """;

    @Test
    void testReadComponentDefinitionAppliesDefaultsToLegacyNullValues() {
        ComponentDefinitionWrapper componentDefinition = readComponentDefinition(new ApiConnector());

        assertThat(componentDefinition.getTriggers()).isEmpty();

        List<? extends ActionDefinition> actionDefinitions = componentDefinition.getActions();

        assertThat(actionDefinitions).hasSize(2);

        ActionDefinition getItemActionDefinition = actionDefinitions.getFirst();

        assertThat(getItemActionDefinition.getBatch()).isFalse();
        assertThat(getItemActionDefinition.getDeprecated()).isFalse();
        assertThat(getItemActionDefinition.getMetadata()).isEmpty();

        Property property = getItemActionDefinition.getProperties()
            .getFirst();

        assertThat(property.getName()).isEqualTo("itemId");
        assertThat(property.getAdvancedOption()).isFalse();
        assertThat(property.getExpressionEnabled()).isTrue();
        assertThat(property.getHidden()).isFalse();
        assertThat(property.getMetadata()).isEmpty();
        assertThat(property.getRequired()).isFalse();

        ActionDefinition listItemsActionDefinition = actionDefinitions.get(1);

        assertThat(listItemsActionDefinition.getBatch()).isFalse();
        assertThat(listItemsActionDefinition.getProperties()).isEmpty();
    }

    @Test
    void testReadComponentDefinitionUsesTheConnectorTitleDescriptionAndIcon() {
        ApiConnector apiConnector = new ApiConnector();

        apiConnector.setDescription("Reads items");
        apiConnector.setIcon("<svg/>");
        apiConnector.setTitle("Item Store");

        ComponentDefinitionWrapper componentDefinition = readComponentDefinition(apiConnector);

        assertThat(componentDefinition.getDescription()).hasValue("Reads items");
        assertThat(componentDefinition.getIcon()).hasValue("<svg/>");
        assertThat(componentDefinition.getTitle()).hasValue("Item Store");
    }

    @Test
    void testReadComponentDefinitionIgnoresAnIconThatPointsToAServerFile() {
        ApiConnector apiConnector = new ApiConnector();

        apiConnector.setIcon("path:config/application.yml");

        ComponentDefinitionWrapper componentDefinition = readComponentDefinition(apiConnector);

        assertThat(componentDefinition.getIcon()).isEmpty();
        assertThat(componentDefinition.getTitle()).hasValue("Legacy Connector");
    }

    @Test
    void testReadComponentDefinitionTakesTheBaseUriFromTheSpecificationServer() {
        ConnectionDefinition connectionDefinition = readConnectionDefinition(
            "openapi: 3.0.0\nservers:\n  - url: https://api.example.com/v2/\npaths: {}\n");

        Optional<BaseUriFunction> baseUriFunction = connectionDefinition.getBaseUri();

        assertThat(baseUriFunction).isPresent();
        assertThat(baseUriFunction.get()
            .apply(null, null)).isEqualTo("https://api.example.com/v2");
    }

    @Test
    void testReadComponentDefinitionIgnoresARelativeServerUrl() {
        ConnectionDefinition connectionDefinition = readConnectionDefinition(
            "openapi: 3.0.0\nservers:\n  - url: /v2\npaths: {}\n");

        assertThat(connectionDefinition.getBaseUri()).isEmpty();
    }

    private static ConnectionDefinition readConnectionDefinition(String specification) {
        ApiConnectorFileStorage apiConnectorFileStorage = mock(ApiConnectorFileStorage.class);

        when(apiConnectorFileStorage.readApiConnectorDefinition(any())).thenReturn(CONNECTION_DEFINITION);
        when(apiConnectorFileStorage.readApiConnectorSpecification(any())).thenReturn(specification);

        ApiConnector apiConnector = new ApiConnector();

        apiConnector.setSpecification(new FileEntry("spec.yaml", "base64:///spec.yaml"));

        ComponentDefinitionReader componentDefinitionReader = new ComponentDefinitionReader(
            apiConnectorFileStorage, JsonMapper.builder()
                .build());

        ComponentDefinitionWrapper componentDefinition = componentDefinitionReader.readComponentDefinition(
            apiConnector);

        return componentDefinition.getConnection()
            .orElseThrow();
    }

    private static ComponentDefinitionWrapper readComponentDefinition(ApiConnector apiConnector) {
        ApiConnectorFileStorage apiConnectorFileStorage = mock(ApiConnectorFileStorage.class);

        when(apiConnectorFileStorage.readApiConnectorDefinition(any())).thenReturn(LEGACY_DEFINITION);

        ComponentDefinitionReader componentDefinitionReader = new ComponentDefinitionReader(
            apiConnectorFileStorage, JsonMapper.builder()
                .build());

        return componentDefinitionReader.readComponentDefinition(apiConnector);
    }
}
