/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.apiconnector.configuration.web.graphql;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.ee.platform.apiconnector.configuration.domain.ApiConnector;
import com.bytechef.ee.platform.apiconnector.configuration.service.ApiConnectorGenerationJobService;
import com.bytechef.ee.platform.apiconnector.configuration.service.ApiConnectorService;
import com.bytechef.ee.platform.apiconnector.configuration.service.OpenApiSpecificationGenerator;
import com.bytechef.ee.platform.apiconnector.configuration.web.graphql.config.ApiConnectorGraphQlTestConfiguration;
import com.bytechef.platform.apiconnector.file.storage.ApiConnectorFileStorage;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.graphql.test.autoconfigure.GraphQlTest;
import org.springframework.graphql.ResponseError;
import org.springframework.graphql.test.tester.GraphQlTester;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ContextConfiguration(classes = {
    ApiConnectorGraphQlTestConfiguration.class, ApiConnectorGraphQlController.class
})
@GraphQlTest(
    controllers = ApiConnectorGraphQlController.class,
    properties = {
        "bytechef.coordinator.enabled=true",
        "bytechef.edition=ee",
        "spring.graphql.schema.locations=classpath*:/graphql/"
    })
class ApiConnectorGraphQlControllerIntTest {

    private static final String SPECIFICATION = """
        openapi: 3.0.0
        info:
          title: Pet Store
          version: 1.0.0
        paths: {}
        """;

    @MockitoBean
    private ApiConnectorFileStorage apiConnectorFileStorage;

    @MockitoBean
    private ApiConnectorGenerationJobService apiConnectorGenerationJobService;

    @MockitoBean
    private ApiConnectorService apiConnectorService;

    @Autowired
    private GraphQlTester graphQlTester;

    @MockitoBean
    private OpenApiSpecificationGenerator openApiSpecificationGenerator;

    @Test
    void testUpdateApiConnectorRejectsAStaleVersion() {
        when(apiConnectorService.getApiConnector(1L)).thenReturn(createApiConnector());

        graphQlTester
            .document("""
                mutation {
                    updateApiConnector(id: "1", input: {title: "Pets", version: 2}) {
                        id
                    }
                }
                """)
            .execute()
            .errors()
            .satisfy(errors -> assertThat(errors).singleElement()
                .satisfies(ApiConnectorGraphQlControllerIntTest::assertVersionConflict));

        verify(apiConnectorService, never()).update(any());
    }

    @Test
    void testUpdateApiConnectorAppliesTheChangeForTheCurrentVersion() {
        when(apiConnectorService.getApiConnector(1L)).thenReturn(createApiConnector());
        when(apiConnectorService.update(any())).thenAnswer(invocation -> invocation.getArgument(0));

        graphQlTester
            .document("""
                mutation {
                    updateApiConnector(id: "1", input: {title: "Pets", version: 3}) {
                        name
                        title
                    }
                }
                """)
            .execute()
            .path("updateApiConnector.name")
            .entity(String.class)
            .isEqualTo("pet.store")
            .path("updateApiConnector.title")
            .entity(String.class)
            .isEqualTo("Pets");
    }

    @Test
    void testImportOpenApiSpecificationRejectsAStaleVersion() {
        when(apiConnectorService.fetchApiConnector("pet.store", 1)).thenReturn(Optional.of(createApiConnector()));

        graphQlTester
            .document("""
                mutation($specification: String!) {
                    importOpenApiSpecification(
                        input: {name: "pet-store", specification: $specification, version: 2}
                    ) {
                        id
                    }
                }
                """)
            .variable("specification", SPECIFICATION)
            .execute()
            .errors()
            .satisfy(errors -> assertThat(errors).singleElement()
                .satisfies(ApiConnectorGraphQlControllerIntTest::assertVersionConflict));

        verify(apiConnectorService, never()).update(any());
        verifyNoInteractions(apiConnectorFileStorage);
    }

    private static void assertVersionConflict(ResponseError responseError) {
        Map<String, Object> extensions = responseError.getExtensions();

        assertThat(responseError.getMessage()).contains("modified by someone else");
        assertThat(extensions).containsEntry("entityClass", "ApiConnector")
            .containsEntry("errorKey", 102);
    }

    private static ApiConnector createApiConnector() {
        ApiConnector apiConnector = new ApiConnector();

        apiConnector.setConnectorVersion(1);
        apiConnector.setId(1L);
        apiConnector.setName("pet.store");
        apiConnector.setTitle("Pet Store");
        apiConnector.setVersion(3);

        return apiConnector;
    }
}
