/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.apiconnector.tool.apiconnector;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.ee.platform.apiconnector.configuration.domain.ApiConnector;
import com.bytechef.ee.platform.apiconnector.configuration.domain.ApiConnectorGenerationJob;
import com.bytechef.ee.platform.apiconnector.configuration.domain.ApiConnectorGenerationJob.Status;
import com.bytechef.ee.platform.apiconnector.configuration.dto.ApiConnectorDTO;
import com.bytechef.ee.platform.apiconnector.configuration.facade.ApiConnectorFacade;
import com.bytechef.exception.AbstractErrorType;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.security.access.AccessDeniedException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class ApiConnectorToolCallbacksTest {

    private static final String SPECIFICATION = """
        openapi: 3.0.0
        info:
          title: Pet Store
          version: 1.0.0
        paths:
          /pets:
            get:
              operationId: listPets
              summary: List pets
              responses:
                '200':
                  description: The pets.
        """;

    private final ApiConnectorFacade apiConnectorFacade = mock(ApiConnectorFacade.class);
    private final JsonMapper jsonMapper = new JsonMapper();

    @Test
    void testListApiConnectorsReturnsSummariesWithoutTheSpecification() {
        when(apiConnectorFacade.getApiConnectors()).thenReturn(List.of(createApiConnectorDTO()));

        JsonNode result = call(new ListApiConnectorsToolCallback(apiConnectorFacade), "{}");

        JsonNode apiConnectorNode = result.get(0);

        assertThat(longAt(apiConnectorNode, "/apiConnectorId")).isEqualTo(1L);
        assertThat(intAt(apiConnectorNode, "/endpointCount")).isZero();
        assertThat(apiConnectorNode.has("specification")).isFalse();
    }

    @Test
    void testGetApiConnectorReturnsTheEndpointsAndOneOperation() {
        when(apiConnectorFacade.getApiConnector(1L)).thenReturn(createApiConnectorDTO());

        JsonNode result = call(
            new GetApiConnectorToolCallback(apiConnectorFacade),
            """
                {"apiConnectorId": 1, "path": "/pets", "httpMethod": "GET"}""");

        assertThat(intAt(result, "/version")).isEqualTo(4);
        assertThat(stringAt(result, "/endpoints/0/operationId")).isEqualTo("listPets");
        assertThat(stringAt(result, "/operation")).contains("summary: List pets");
        assertThat(isNullAt(result, "/specification")).isTrue();
    }

    @Test
    void testGetApiConnectorGenerationJobWaitsForARunningJob() {
        when(apiConnectorFacade.fetchGenerationJob("job-1")).thenReturn(
            Optional.of(createGenerationJob(Status.PROCESSING, null, null)),
            Optional.of(createGenerationJob(Status.COMPLETED, SPECIFICATION, null)));

        JsonNode result = call(
            new GetApiConnectorGenerationJobToolCallback(apiConnectorFacade, Duration.ZERO, Duration.ofSeconds(5)),
            """
                {"generationJobId": "job-1"}""");

        assertThat(stringAt(result, "/status")).isEqualTo("COMPLETED");
        assertThat(stringAt(result, "/endpoints/0/path")).isEqualTo("/pets");
        assertThat(isNullAt(result, "/specification")).isTrue();
    }

    @Test
    void testGetApiConnectorGenerationJobReturnsTheFailureReason() {
        when(apiConnectorFacade.fetchGenerationJob("job-1")).thenReturn(
            Optional.of(createGenerationJob(Status.FAILED, null, "Failed to fetch documentation: HTTP 403")));

        JsonNode result = call(
            new GetApiConnectorGenerationJobToolCallback(apiConnectorFacade),
            """
                {"generationJobId": "job-1"}""");

        assertThat(stringAt(result, "/status")).isEqualTo("FAILED");
        assertThat(stringAt(result, "/errorMessage")).isEqualTo("Failed to fetch documentation: HTTP 403");
    }

    @Test
    void testGetApiConnectorGenerationJobReportsAnUnknownJob() {
        when(apiConnectorFacade.fetchGenerationJob("job-1")).thenReturn(Optional.empty());

        JsonNode result = call(
            new GetApiConnectorGenerationJobToolCallback(apiConnectorFacade),
            """
                {"generationJobId": "job-1"}""");

        assertThat(stringAt(result, "/error")).contains("does not exist or has expired");
    }

    @Test
    void testGenerateApiConnectorSpecificationStartsAJob() {
        when(apiConnectorFacade.startGenerateFromDocumentationPreview("https://docs.example.com", "Only pets"))
            .thenReturn(createGenerationJob(Status.PENDING, null, null));

        JsonNode result = call(
            new GenerateApiConnectorSpecificationToolCallback(apiConnectorFacade),
            """
                {"documentationUrl": "https://docs.example.com", "instructions": "Only pets"}""");

        assertThat(stringAt(result, "/generationJobId")).isEqualTo("job-1");
    }

    @Test
    void testGenerateApiConnectorSpecificationRejectsANonHttpUrl() {
        JsonNode result = call(
            new GenerateApiConnectorSpecificationToolCallback(apiConnectorFacade),
            """
                {"documentationUrl": "file:///etc/passwd"}""");

        assertThat(stringAt(result, "/error")).contains("must start with http:// or https://");

        verify(apiConnectorFacade, never()).startGenerateFromDocumentationPreview(anyString(), any());
    }

    @Test
    void testCreateApiConnectorUsesTheSpecificationOfACompletedJob() {
        when(apiConnectorFacade.fetchGenerationJob("job-1")).thenReturn(
            Optional.of(createGenerationJob(Status.COMPLETED, SPECIFICATION, null)));
        when(apiConnectorFacade.createApiConnector("pet-store", null, SPECIFICATION))
            .thenReturn(createApiConnector());

        JsonNode result = call(
            new CreateApiConnectorToolCallback(apiConnectorFacade),
            """
                {"name": "pet-store", "generationJobId": "job-1"}""");

        assertThat(longAt(result, "/apiConnectorId")).isEqualTo(1L);
        assertThat(booleanAt(result, "/enabled")).isFalse();
    }

    @Test
    void testCreateApiConnectorRejectsAJobThatIsNotCompleted() {
        when(apiConnectorFacade.fetchGenerationJob("job-1")).thenReturn(
            Optional.of(createGenerationJob(Status.FAILED, null, "boom")));

        JsonNode result = call(
            new CreateApiConnectorToolCallback(apiConnectorFacade),
            """
                {"name": "pet-store", "generationJobId": "job-1"}""");

        assertThat(stringAt(result, "/error")).isEqualTo("Generation job 'job-1' is FAILED, not COMPLETED");

        verify(apiConnectorFacade, never()).createApiConnector(anyString(), any(), anyString());
    }

    @Test
    void testCreateApiConnectorRequiresExactlyOneSource() {
        JsonNode result = call(
            new CreateApiConnectorToolCallback(apiConnectorFacade),
            """
                {"name": "pet-store", "generationJobId": "job-1", "specification": "openapi: 3.0.0"}""");

        assertThat(stringAt(result, "/error")).isEqualTo("Pass exactly one of generationJobId and specification");
    }

    @Test
    void testCreateApiConnectorExplainsAMissingAdminAuthority() {
        when(apiConnectorFacade.createApiConnector("pet-store", null, SPECIFICATION))
            .thenThrow(new AccessDeniedException("Access Denied"));

        JsonNode result = call(
            new CreateApiConnectorToolCallback(apiConnectorFacade),
            jsonMapper.writeValueAsString(
                Map.of("name", "pet-store", "specification", SPECIFICATION)));

        assertThat(stringAt(result, "/error")).startsWith("Only an administrator");
    }

    @Test
    void testUpdateApiConnectorReturnsTheValidationError() {
        when(apiConnectorFacade.updateApiConnector(1L, null, null, SPECIFICATION, 4))
            .thenThrow(new ConfigurationException("attribute paths is missing", new TestErrorType()));

        JsonNode result = call(
            new UpdateApiConnectorToolCallback(apiConnectorFacade),
            jsonMapper.writeValueAsString(
                Map.of("apiConnectorId", 1, "version", 4, "specification", SPECIFICATION)));

        assertThat(stringAt(result, "/error")).isEqualTo("attribute paths is missing");
    }

    @Test
    void testUpdateApiConnectorEndpointsEditsTheStoredSpecification() {
        when(apiConnectorFacade.getApiConnector(1L)).thenReturn(createApiConnectorDTO());
        when(apiConnectorFacade.updateApiConnector(eq(1L), any(), any(), anyString(), eq(4)))
            .thenReturn(createApiConnector());

        JsonNode result = call(
            new UpdateApiConnectorEndpointsToolCallback(apiConnectorFacade),
            """
                {
                    "apiConnectorId": 1,
                    "version": 4,
                    "upserts": [
                        {
                            "path": "/pets/{id}",
                            "httpMethod": "GET",
                            "operation": {"operationId": "getPet", "responses": {"200": {"description": "The pet."}}}
                        }
                    ]
                }""");

        assertThat(longAt(result, "/apiConnectorId")).isEqualTo(1L);

        ArgumentCaptor<String> specificationCaptor = ArgumentCaptor.forClass(String.class);

        verify(apiConnectorFacade).updateApiConnector(eq(1L), any(), any(), specificationCaptor.capture(), eq(4));

        assertThat(specificationCaptor.getValue()).contains("operationId: listPets", "operationId: getPet");
    }

    @Test
    void testUpdateApiConnectorEndpointsKeepsThePathSettingsWhenItsOnlyEndpointIsReplaced() {
        String specification = """
            openapi: 3.0.0
            info:
              title: Pet Store
              version: 1.0.0
            paths:
              /pets:
                parameters:
                  - name: tenant
                    in: header
                get:
                  operationId: listPets
              /owners:
                get:
                  operationId: listOwners
            """;

        when(apiConnectorFacade.getApiConnector(1L)).thenReturn(createApiConnectorDTO(specification));
        when(apiConnectorFacade.updateApiConnector(eq(1L), any(), any(), anyString(), eq(4)))
            .thenReturn(createApiConnector());

        call(
            new UpdateApiConnectorEndpointsToolCallback(apiConnectorFacade),
            """
                {
                    "apiConnectorId": 1,
                    "version": 4,
                    "upserts": [
                        {"path": "/pets", "httpMethod": "POST", "operation": {"operationId": "createPet"}}
                    ],
                    "removals": [
                        {"path": "/pets", "httpMethod": "GET"},
                        {"path": "/owners", "httpMethod": "GET"}
                    ]
                }""");

        ArgumentCaptor<String> specificationCaptor = ArgumentCaptor.forClass(String.class);

        verify(apiConnectorFacade).updateApiConnector(eq(1L), any(), any(), specificationCaptor.capture(), eq(4));

        assertThat(specificationCaptor.getValue()).contains("name: tenant", "operationId: createPet")
            .doesNotContain("listPets", "/owners");
    }

    @Test
    void testUpdateApiConnectorEndpointsRejectsAnEmptyChange() {
        JsonNode result = call(
            new UpdateApiConnectorEndpointsToolCallback(apiConnectorFacade),
            """
                {"apiConnectorId": 1, "version": 4}""");

        assertThat(stringAt(result, "/error")).isEqualTo("Pass at least one entry in upserts or removals");

        verify(apiConnectorFacade, never()).getApiConnector(anyLong());
    }

    private JsonNode call(ToolCallback toolCallback, String toolInput) {
        return jsonMapper.readTree(toolCallback.call(toolInput));
    }

    private static boolean booleanAt(JsonNode jsonNode, String pointer) {
        JsonNode valueNode = jsonNode.at(pointer);

        return valueNode.asBoolean();
    }

    private static int intAt(JsonNode jsonNode, String pointer) {
        JsonNode valueNode = jsonNode.at(pointer);

        return valueNode.asInt();
    }

    private static boolean isNullAt(JsonNode jsonNode, String pointer) {
        JsonNode valueNode = jsonNode.at(pointer);

        return valueNode.isNull();
    }

    private static long longAt(JsonNode jsonNode, String pointer) {
        JsonNode valueNode = jsonNode.at(pointer);

        return valueNode.asLong();
    }

    private static String stringAt(JsonNode jsonNode, String pointer) {
        JsonNode valueNode = jsonNode.at(pointer);

        return valueNode.asString();
    }

    private static ApiConnector createApiConnector() {
        ApiConnector apiConnector = new ApiConnector();

        apiConnector.setId(1L);
        apiConnector.setName("pet.store");
        apiConnector.setTitle("Pet Store");
        apiConnector.setVersion(5);

        return apiConnector;
    }

    private static ApiConnectorDTO createApiConnectorDTO() {
        return createApiConnectorDTO(SPECIFICATION);
    }

    private static ApiConnectorDTO createApiConnectorDTO(String specification) {
        return new ApiConnectorDTO(
            1, "admin", null, "{}", "Manages pets.", false, List.of(), null, 1L, "admin", null, "pet.store",
            specification, "Pet Store", 4);
    }

    private static ApiConnectorGenerationJob createGenerationJob(
        Status status, String specification, String errorMessage) {

        ApiConnectorGenerationJob apiConnectorGenerationJob = new ApiConnectorGenerationJob();

        apiConnectorGenerationJob.setDocumentationUrl("https://docs.example.com");
        apiConnectorGenerationJob.setErrorMessage(errorMessage);
        apiConnectorGenerationJob.setId("job-1");
        apiConnectorGenerationJob.setSpecification(specification);
        apiConnectorGenerationJob.setStatus(status);

        return apiConnectorGenerationJob;
    }

    private static class TestErrorType extends AbstractErrorType {

        TestErrorType() {
            super(ApiConnector.class, 100);
        }
    }
}
