/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.apiconnector.tool.specification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.ee.platform.apiconnector.tool.specification.OpenApiSpecificationEditor.Endpoint;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class OpenApiSpecificationEditorTest {

    private static final String SPECIFICATION = """
        openapi: 3.0.0
        info:
          title: Pet Store
          version: 1.10
          x-released: 2024-01-01
        paths:
          /pets:
            parameters:
              - name: tenant
                in: header
            get:
              operationId: listPets
              summary: List pets
              responses:
                '200':
                  description: The pets.
            post:
              operationId: createPet
              responses:
                '201':
                  description: Created.
          /pets/{id}:
            delete:
              operationId: deletePet
              responses:
                '204':
                  description: Deleted.
        """;

    @Test
    void testGetEndpointsListsEveryOperation() {
        OpenApiSpecificationEditor openApiSpecificationEditor = OpenApiSpecificationEditor.parse(SPECIFICATION);

        assertThat(openApiSpecificationEditor.getEndpoints()).containsExactly(
            new Endpoint("GET", "/pets", "listPets", "List pets"),
            new Endpoint("POST", "/pets", "createPet", null),
            new Endpoint("DELETE", "/pets/{id}", "deletePet", null));
    }

    @Test
    void testGetOperationReturnsTheOperationAsYaml() {
        OpenApiSpecificationEditor openApiSpecificationEditor = OpenApiSpecificationEditor.parse(SPECIFICATION);

        assertThat(openApiSpecificationEditor.getOperation("/pets", "get")).contains("operationId: listPets")
            .doesNotContain("createPet");
    }

    @Test
    void testPutEndpointKeepsTheUntouchedPartsVerbatim() {
        OpenApiSpecificationEditor openApiSpecificationEditor = OpenApiSpecificationEditor.parse(SPECIFICATION);

        openApiSpecificationEditor.putEndpoint("/owners", "GET", createOperation("listOwners"));

        String specification = openApiSpecificationEditor.toSpecification();

        assertThat(specification).contains("version: 1.10", "x-released: 2024-01-01", "'200':", "operationId: listPets")
            .contains("""
                  /owners:
                    get:
                      operationId: listOwners
                """);
    }

    @Test
    void testPutEndpointReplacesAnExistingOperation() {
        OpenApiSpecificationEditor openApiSpecificationEditor = OpenApiSpecificationEditor.parse(SPECIFICATION);

        openApiSpecificationEditor.putEndpoint("/pets", "get", createOperation("findPets"));

        OpenApiSpecificationEditor reparsedOpenApiSpecificationEditor = OpenApiSpecificationEditor.parse(
            openApiSpecificationEditor.toSpecification());

        List<Endpoint> endpoints = reparsedOpenApiSpecificationEditor.getEndpoints();

        assertThat(endpoints).extracting(Endpoint::operationId)
            .containsExactly("findPets", "createPet", "deletePet");
    }

    @Test
    void testPutEndpointQuotesStatusCodes() {
        OpenApiSpecificationEditor openApiSpecificationEditor = OpenApiSpecificationEditor.parse(SPECIFICATION);

        openApiSpecificationEditor.putEndpoint("/owners", "post", createOperation("createOwner"));

        assertThat(openApiSpecificationEditor.getOperation("/owners", "post")).contains("'200':");
    }

    @Test
    void testPutEndpointAddsPathsToAnEmptyDocument() {
        OpenApiSpecificationEditor openApiSpecificationEditor = OpenApiSpecificationEditor.parse("""
            {"openapi": "3.0.0", "info": {"title": "Empty", "version": "1"}, "paths": {}}""");

        openApiSpecificationEditor.putEndpoint("/pets", "GET", createOperation("listPets"));

        OpenApiSpecificationEditor reparsedOpenApiSpecificationEditor = OpenApiSpecificationEditor.parse(
            openApiSpecificationEditor.toSpecification());

        assertThat(reparsedOpenApiSpecificationEditor.getEndpoints())
            .containsExactly(new Endpoint("GET", "/pets", "listPets", "Does listPets"));
    }

    @Test
    void testRemoveEndpointKeepsThePathWhileItHasOperations() {
        OpenApiSpecificationEditor openApiSpecificationEditor = OpenApiSpecificationEditor.parse(SPECIFICATION);

        openApiSpecificationEditor.removeEndpoint("/pets", "POST");

        assertThat(openApiSpecificationEditor.getEndpoints()).extracting(Endpoint::operationId)
            .containsExactly("listPets", "deletePet");
        assertThat(openApiSpecificationEditor.toSpecification()).contains("name: tenant");
    }

    @Test
    void testRemoveEndpointRemovesAPathWithoutOperations() {
        OpenApiSpecificationEditor openApiSpecificationEditor = OpenApiSpecificationEditor.parse(SPECIFICATION);

        openApiSpecificationEditor.removeEndpoint("/pets/{id}", "DELETE");

        assertThat(openApiSpecificationEditor.toSpecification()).doesNotContain("/pets/{id}");
    }

    @Test
    void testRemoveEndpointRejectsAnUnknownEndpoint() {
        OpenApiSpecificationEditor openApiSpecificationEditor = OpenApiSpecificationEditor.parse(SPECIFICATION);

        assertThatThrownBy(() -> openApiSpecificationEditor.removeEndpoint("/pets", "PUT"))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("The specification has no endpoint PUT /pets");
    }

    @Test
    void testPutEndpointRejectsAnUnsupportedMethodOrPath() {
        OpenApiSpecificationEditor openApiSpecificationEditor = OpenApiSpecificationEditor.parse(SPECIFICATION);

        assertThatThrownBy(() -> openApiSpecificationEditor.putEndpoint("/pets", "TRACE", createOperation("trace")))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("must be DELETE, GET, PATCH, POST or PUT");
        assertThatThrownBy(() -> openApiSpecificationEditor.putEndpoint("pets", "GET", createOperation("listPets")))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("must start with /");
    }

    @Test
    void testParseRejectsADocumentThatIsNotAMapping() {
        assertThatThrownBy(() -> OpenApiSpecificationEditor.parse("- just\n- a list"))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("The specification is not an OpenAPI document");
        assertThatThrownBy(() -> OpenApiSpecificationEditor.parse("paths: [unclosed"))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageStartingWith("The specification is not valid YAML or JSON");
    }

    private static Map<String, Object> createOperation(String operationId) {
        Map<String, Object> operation = new LinkedHashMap<>();

        operation.put("operationId", operationId);
        operation.put("summary", "Does " + operationId);
        operation.put("responses", Map.of("200", Map.of("description", "OK")));

        return operation;
    }
}
