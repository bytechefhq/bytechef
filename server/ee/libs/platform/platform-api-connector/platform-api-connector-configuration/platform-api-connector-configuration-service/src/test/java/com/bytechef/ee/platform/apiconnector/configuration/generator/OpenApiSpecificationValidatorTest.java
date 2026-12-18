/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.apiconnector.configuration.generator;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.exception.ConfigurationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class OpenApiSpecificationValidatorTest {

    @ParameterizedTest
    @ValueSource(strings = {
        "openapi: 3.0.0\npaths: {}\n",
        "openapi: 3.1.0\ninfo:\n  title: Pets\n",
        "{\"openapi\": \"3.0.0\", \"paths\": {\"/pets\": {\"get\": {\"operationId\": \"listPets\"}}}}",
        "openapi: 3.0.0\npaths:\n  /pets:\n    parameters: []\n    get:\n      operationId: listPets\n" +
            "      responses:\n        200:\n          $ref: '#/components/responses/Pets'\n"
    })
    void testValidateAcceptsSupportedDocuments(String specification) {
        assertThatCode(() -> OpenApiSpecificationValidator.validate(specification)).doesNotThrowAnyException();
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "", "just some text", "- openapi\n- paths\n"
    })
    void testValidateRejectsOtherFiles(String specification) {
        assertRejected(specification, "The file is not an OpenAPI document");
    }

    @Test
    void testValidateRejectsMalformedYaml() {
        assertRejected("openapi: 3.0.0\npaths: [\n", "The document is not valid YAML or JSON");
    }

    @Test
    void testValidateRejectsSwagger2() {
        assertRejected("swagger: '2.0'\npaths: {}\n", "Swagger 2.0 documents are not supported");
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "./pet.yaml#/Pet", "https://example.com/pet.yaml", "file:///etc/hosts"
    })
    void testValidateRejectsExternalReferences(String reference) {
        assertRejected(
            "openapi: 3.0.0\ncomponents:\n  schemas:\n    Pets:\n      allOf:\n        - $ref: '" + reference + "'\n",
            "refers to another file or address: '" + reference + "'");
    }

    @Test
    void testValidateListsOperationsWithoutOperationId() {
        assertRejected(
            "openapi: 3.0.0\npaths:\n  /pets:\n    get: {}\n    post:\n      operationId: addPet\n" +
                "  /owners:\n    delete:\n      operationId: ' '\n",
            "it is missing for GET /pets, DELETE /owners");
    }

    @Test
    void testValidateShortensALongOperationList() {
        StringBuilder specification = new StringBuilder("openapi: 3.0.0\npaths:\n");

        for (int i = 1; i <= 7; i++) {
            specification.append("  /p")
                .append(i)
                .append(":\n    get: {}\n");
        }

        assertRejected(specification.toString(), "GET /p5 and 2 more");
    }

    private static void assertRejected(String specification, String message) {
        assertThatThrownBy(() -> OpenApiSpecificationValidator.validate(specification))
            .isInstanceOf(ConfigurationException.class)
            .hasMessageContaining(message);
    }
}
