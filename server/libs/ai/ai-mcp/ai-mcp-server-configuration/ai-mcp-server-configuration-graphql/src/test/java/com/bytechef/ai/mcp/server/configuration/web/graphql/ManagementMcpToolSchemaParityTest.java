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

package com.bytechef.ai.mcp.server.configuration.web.graphql;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.ai.mcp.server.domain.ManagementMcpToolArea;
import com.bytechef.ai.mcp.server.domain.ManagementMcpToolSection;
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
class ManagementMcpToolSchemaParityTest {

    @Test
    void testSchemaEnumDeclaresExactlyTheAreas() throws IOException {
        assertThat(getSchemaValueNames("ManagementMcpToolAreaId"))
            .containsExactlyInAnyOrderElementsOf(getNames(ManagementMcpToolArea.values()));
    }

    @Test
    void testSchemaEnumDeclaresExactlyTheSections() throws IOException {
        assertThat(getSchemaValueNames("ManagementMcpToolSectionId"))
            .containsExactlyInAnyOrderElementsOf(getNames(ManagementMcpToolSection.values()));
    }

    private static List<String> getNames(Enum<?>[] values) {
        return Arrays.stream(values)
            .map(Enum::name)
            .toList();
    }

    private List<String> getSchemaValueNames(String enumName) throws IOException {
        TypeDefinitionRegistry typeDefinitionRegistry = readSchema();

        EnumTypeDefinition enumTypeDefinition = typeDefinitionRegistry.getTypeOrNull(
            enumName, EnumTypeDefinition.class);

        assertThat(enumTypeDefinition).isNotNull();

        return enumTypeDefinition.getEnumValueDefinitions()
            .stream()
            .map(EnumValueDefinition::getName)
            .toList();
    }

    private TypeDefinitionRegistry readSchema() throws IOException {
        try (InputStream inputStream = getClass().getResourceAsStream("/graphql/management-mcp-server.graphqls")) {
            assertThat(inputStream).isNotNull();

            try (Reader reader = new InputStreamReader(inputStream, StandardCharsets.UTF_8)) {
                SchemaParser schemaParser = new SchemaParser();

                return schemaParser.parse(reader);
            }
        }
    }
}
