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

package com.bytechef.server.config;

import static org.assertj.core.api.Assertions.assertThat;

import io.swagger.parser.OpenAPIParser;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.PathItem;
import io.swagger.v3.oas.models.Paths;
import io.swagger.v3.parser.core.models.SwaggerParseResult;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class OpenApiParserTest {

    private static final String JSON_SPECIFICATION = """
        {
          "openapi": "3.0.1",
          "info": {"title": "Pets", "version": "1.0.0"},
          "paths": {"/pets": {"get": {"operationId": "listPets", "responses": {"200": {"description": "OK"}}}}}
        }
        """;

    private static final String YAML_SPECIFICATION = """
        openapi: 3.0.1
        info:
          title: Pets
          version: 1.0.0
        paths:
          /pets:
            get:
              operationId: listPets
              responses:
                "200":
                  description: OK
        """;

    @Test
    void testParsesYamlSpecificationOnTheServerClasspath() {
        assertListPetsOperation(YAML_SPECIFICATION);
    }

    @Test
    void testParsesJsonSpecificationOnTheServerClasspath() {
        assertListPetsOperation(JSON_SPECIFICATION);
    }

    private static void assertListPetsOperation(String specification) {
        OpenAPIParser openAPIParser = new OpenAPIParser();

        SwaggerParseResult swaggerParseResult = openAPIParser.readContents(specification, null, null);

        assertThat(swaggerParseResult.getMessages()).isEmpty();

        OpenAPI openAPI = swaggerParseResult.getOpenAPI();

        Paths paths = openAPI.getPaths();

        PathItem pathItem = paths.get("/pets");

        Operation operation = pathItem.getGet();

        assertThat(operation.getOperationId()).isEqualTo("listPets");
    }
}
