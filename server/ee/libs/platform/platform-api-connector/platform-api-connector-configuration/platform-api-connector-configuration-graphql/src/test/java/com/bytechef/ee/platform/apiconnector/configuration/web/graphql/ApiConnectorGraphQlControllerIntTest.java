/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.apiconnector.configuration.web.graphql;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.when;

import com.bytechef.ee.platform.apiconnector.configuration.domain.ApiConnector;
import com.bytechef.ee.platform.apiconnector.configuration.dto.ApiConnectorDTO;
import com.bytechef.ee.platform.apiconnector.configuration.dto.EndpointDefinitionDTO;
import com.bytechef.ee.platform.apiconnector.configuration.dto.GenerateSpecificationRequestDTO;
import com.bytechef.ee.platform.apiconnector.configuration.exception.ApiConnectorErrorType;
import com.bytechef.ee.platform.apiconnector.configuration.facade.ApiConnectorFacade;
import com.bytechef.ee.platform.apiconnector.configuration.web.graphql.config.ApiConnectorGraphQlTestConfiguration;
import com.bytechef.exception.ConfigurationException;
import java.util.List;
import java.util.Map;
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
    private ApiConnectorFacade apiConnectorFacade;

    @Autowired
    private GraphQlTester graphQlTester;

    @Test
    void testApiConnectorReturnsTheStoredSpecification() {
        when(apiConnectorFacade.getApiConnector(1L))
            .thenReturn(new ApiConnectorDTO(createApiConnector("Pet Store"), "{}", SPECIFICATION, List.of()));

        graphQlTester
            .document("""
                query {
                    apiConnector(id: "1") {
                        name
                        specification
                    }
                }
                """)
            .execute()
            .path("apiConnector.name")
            .entity(String.class)
            .isEqualTo("pet.store")
            .path("apiConnector.specification")
            .entity(String.class)
            .isEqualTo(SPECIFICATION);
    }

    @Test
    void testUpdateApiConnectorPassesTheLoadedVersion() {
        when(apiConnectorFacade.updateApiConnector(1L, null, "Pets", null, null, 3))
            .thenReturn(createApiConnector("Pets"));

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
    void testUpdateApiConnectorReportsAVersionConflict() {
        when(apiConnectorFacade.updateApiConnector(1L, null, "Pets", null, null, 2))
            .thenThrow(createVersionConflictException());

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
    }

    @Test
    void testImportOpenApiSpecificationReportsAVersionConflict() {
        when(apiConnectorFacade.importOpenApiSpecification("pet-store", "<svg/>", SPECIFICATION, 2))
            .thenThrow(createVersionConflictException());

        graphQlTester
            .document("""
                mutation($specification: String!) {
                    importOpenApiSpecification(
                        input: {name: "pet-store", icon: "<svg/>", specification: $specification, version: 2}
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
    }

    @Test
    void testGenerateSpecificationReturnsTheFacadeSpecification() {
        when(apiConnectorFacade.generateSpecification(argThat(ApiConnectorGraphQlControllerIntTest::isPetsRequest)))
            .thenReturn(SPECIFICATION);

        graphQlTester
            .document("""
                mutation {
                    generateSpecification(
                        input: {
                            name: "Pet Store", baseUrl: "https://api.example.com",
                            endpoints: [{path: "/pets", httpMethod: GET, operationId: "listPets"}]
                        }
                    ) {
                        specification
                    }
                }
                """)
            .execute()
            .path("generateSpecification.specification")
            .entity(String.class)
            .isEqualTo(SPECIFICATION);
    }

    private static void assertVersionConflict(ResponseError responseError) {
        Map<String, Object> extensions = responseError.getExtensions();

        assertThat(responseError.getMessage()).contains("modified by someone else");
        assertThat(extensions).containsEntry("entityClass", "ApiConnector")
            .containsEntry("errorKey", 102);
    }

    private static ApiConnector createApiConnector(String title) {
        ApiConnector apiConnector = new ApiConnector();

        apiConnector.setConnectorVersion(1);
        apiConnector.setId(1L);
        apiConnector.setName("pet.store");
        apiConnector.setTitle(title);
        apiConnector.setVersion(3);

        return apiConnector;
    }

    private static ConfigurationException createVersionConflictException() {
        return new ConfigurationException(
            "The API connector was modified by someone else; reload it and reapply the changes",
            ApiConnectorErrorType.API_CONNECTOR_VERSION_CONFLICT);
    }

    private static boolean isPetsRequest(GenerateSpecificationRequestDTO generateSpecificationRequestDTO) {
        if (generateSpecificationRequestDTO == null) {
            return false;
        }

        List<EndpointDefinitionDTO> endpoints = generateSpecificationRequestDTO.endpoints();

        return "Pet Store".equals(generateSpecificationRequestDTO.name()) &&
            "https://api.example.com".equals(generateSpecificationRequestDTO.baseUrl()) && endpoints.size() == 1;
    }
}
