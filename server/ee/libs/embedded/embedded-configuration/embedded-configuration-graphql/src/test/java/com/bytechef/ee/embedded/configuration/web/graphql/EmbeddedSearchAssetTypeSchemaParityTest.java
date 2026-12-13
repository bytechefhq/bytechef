/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.web.graphql;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.ee.embedded.configuration.search.EmbeddedSearchAssetType;
import graphql.language.EnumTypeDefinition;
import graphql.language.EnumValueDefinition;
import graphql.schema.idl.SchemaParser;
import graphql.schema.idl.TypeDefinitionRegistry;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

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
