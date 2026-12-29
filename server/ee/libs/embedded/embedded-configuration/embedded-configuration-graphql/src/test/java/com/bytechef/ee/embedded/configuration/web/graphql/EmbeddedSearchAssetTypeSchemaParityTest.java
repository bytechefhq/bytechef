/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.web.graphql;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.ee.embedded.configuration.search.AutomationProjectConfigurationSearchResult;
import com.bytechef.ee.embedded.configuration.search.AutomationProjectSearchResult;
import com.bytechef.ee.embedded.configuration.search.AutomationWorkflowSearchResult;
import com.bytechef.ee.embedded.configuration.search.EmbeddedConnectionSearchResult;
import com.bytechef.ee.embedded.configuration.search.EmbeddedSearchAssetType;
import com.bytechef.ee.embedded.configuration.search.EmbeddedSearchResult;
import com.bytechef.ee.embedded.configuration.search.IntegrationInstanceConfigurationSearchResult;
import com.bytechef.ee.embedded.configuration.search.IntegrationSearchResult;
import com.bytechef.ee.embedded.configuration.search.IntegrationWorkflowSearchResult;
import graphql.language.EnumTypeDefinition;
import graphql.language.EnumValueDefinition;
import graphql.language.FieldDefinition;
import graphql.language.ObjectTypeDefinition;
import graphql.schema.idl.SchemaParser;
import graphql.schema.idl.TypeDefinitionRegistry;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.lang.reflect.RecordComponent;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class EmbeddedSearchAssetTypeSchemaParityTest {

    @Test
    void testSchemaEnumDeclaresExactlyTheAssetTypes() throws IOException {
        TypeDefinitionRegistry typeDefinitionRegistry = readSchema();

        EnumTypeDefinition enumTypeDefinition = typeDefinitionRegistry.getTypeOrNull(
            "EmbeddedSearchAssetType", EnumTypeDefinition.class);

        assertThat(enumTypeDefinition).isNotNull();

        List<String> schemaValueNames = enumTypeDefinition.getEnumValueDefinitions()
            .stream()
            .map(EnumValueDefinition::getName)
            .toList();

        List<String> assetTypeNames = Arrays.stream(EmbeddedSearchAssetType.values())
            .map(Enum::name)
            .toList();

        assertThat(schemaValueNames).containsExactlyInAnyOrderElementsOf(assetTypeNames);
    }

    @ParameterizedTest
    @ValueSource(classes = {
        AutomationProjectConfigurationSearchResult.class, AutomationProjectSearchResult.class,
        AutomationWorkflowSearchResult.class, EmbeddedConnectionSearchResult.class,
        IntegrationInstanceConfigurationSearchResult.class, IntegrationSearchResult.class,
        IntegrationWorkflowSearchResult.class
    })
    void testSchemaDeclaresTheFieldsOfTheSearchResult(Class<? extends EmbeddedSearchResult> searchResultClass)
        throws IOException {

        TypeDefinitionRegistry typeDefinitionRegistry = readSchema();

        ObjectTypeDefinition objectTypeDefinition = typeDefinitionRegistry.getTypeOrNull(
            searchResultClass.getSimpleName(), ObjectTypeDefinition.class);

        assertThat(objectTypeDefinition).isNotNull();

        List<String> schemaFieldNames = objectTypeDefinition.getFieldDefinitions()
            .stream()
            .map(FieldDefinition::getName)
            .toList();

        List<String> searchResultFieldNames = Stream.concat(
            Stream.of("type"),
            Arrays.stream(searchResultClass.getRecordComponents())
                .map(RecordComponent::getName))
            .toList();

        assertThat(schemaFieldNames).containsExactlyInAnyOrderElementsOf(searchResultFieldNames);
    }

    private TypeDefinitionRegistry readSchema() throws IOException {
        try (InputStream inputStream = getClass().getResourceAsStream("/graphql/embedded-search.graphqls")) {
            assertThat(inputStream).isNotNull();

            try (Reader reader = new InputStreamReader(inputStream, StandardCharsets.UTF_8)) {
                SchemaParser schemaParser = new SchemaParser();

                return schemaParser.parse(reader);
            }
        }
    }
}
