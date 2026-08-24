/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.bytechef.automation.search.web.graphql;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.automation.search.SearchAssetType;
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
 * @author Ivica Cardic
 */
class SearchAssetTypeSchemaParityTest {

    @Test
    void testSchemaEnumDeclaresExactlyTheAssetTypes() throws IOException {
        TypeDefinitionRegistry typeDefinitionRegistry = readSchema();

        EnumTypeDefinition enumTypeDefinition = typeDefinitionRegistry.getTypeOrNull(
            "SearchAssetType", EnumTypeDefinition.class);

        assertThat(enumTypeDefinition).isNotNull();

        List<String> schemaValueNames = enumTypeDefinition.getEnumValueDefinitions()
            .stream()
            .map(EnumValueDefinition::getName)
            .toList();

        List<String> assetTypeNames = Arrays.stream(SearchAssetType.values())
            .map(Enum::name)
            .toList();

        assertThat(schemaValueNames).containsExactlyInAnyOrderElementsOf(assetTypeNames);
    }

    private TypeDefinitionRegistry readSchema() throws IOException {
        try (InputStream inputStream = getClass().getResourceAsStream("/graphql/automation-search.graphqls")) {
            assertThat(inputStream).isNotNull();

            try (Reader reader = new InputStreamReader(inputStream, StandardCharsets.UTF_8)) {
                SchemaParser schemaParser = new SchemaParser();

                return schemaParser.parse(reader);
            }
        }
    }
}
