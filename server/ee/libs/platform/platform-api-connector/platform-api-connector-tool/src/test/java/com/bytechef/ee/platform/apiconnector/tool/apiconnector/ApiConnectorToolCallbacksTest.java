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
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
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

        assertThat(apiConnectorNode.get("apiConnectorId")
            .asLong()).isEqualTo(1L);
        assertThat(apiConnectorNode.get("endpointCount")
            .asInt()).isZero();
        assertThat(apiConnectorNode.has("specification")).isFalse();
    }

    @Test
    void testGetApiConnectorReturnsTheEndpointsAndOneOperation() {
        when(apiConnectorFacade.getApiConnector(1L)).thenReturn(createApiConnectorDTO());

        JsonNode result = call(
            new GetApiConnectorToolCallback(apiConnectorFacade),
            """
                {"apiConnectorId": 1, "path": "/pets", "httpMethod": "GET"}""");

        assertThat(result.get("version")
            .asInt()).isEqualTo(4);
        assertThat(result.get("endpoints")
            .get(0)
            .get("operationId")
            .asString()).isEqualTo("listPets");
        assertThat(result.get("operation")
            .asString()).contains("summary: List pets");
        assertThat(result.get("specification")
            .isNull()).isTrue();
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

        assertThat(result.get("status")
            .asString()).isEqualTo("COMPLETED");
        assertThat(result.get("endpoints")
            .get(0)
            .get("path")
            .asString()).isEqualTo("/pets");
        assertThat(result.get("specification")
            .isNull()).isTrue();
    }

    @Test
    void testGetApiConnectorGenerationJobReturnsTheFailureReason() {
        when(apiConnectorFacade.fetchGenerationJob("job-1")).thenReturn(
            Optional.of(createGenerationJob(Status.FAILED, null, "Failed to fetch documentation: HTTP 403")));

        JsonNode result = call(
            new GetApiConnectorGenerationJobToolCallback(apiConnectorFacade),
            """
                {"generationJobId": "job-1"}""");

        assertThat(result.get("status")
            .asString()).isEqualTo("FAILED");
        assertThat(result.get("errorMessage")
            .asString()).isEqualTo("Failed to fetch documentation: HTTP 403");
    }

    @Test
    void testGetApiConnectorGenerationJobReportsAnUnknownJob() {
        when(apiConnectorFacade.fetchGenerationJob("job-1")).thenReturn(Optional.empty());

        JsonNode result = call(
            new GetApiConnectorGenerationJobToolCallback(apiConnectorFacade),
            """
                {"generationJobId": "job-1"}""");

        assertThat(result.get("error")
            .asString()).contains("does not exist or has expired");
    }

    @Test
    void testGenerateApiConnectorSpecificationStartsAJob() {
        when(apiConnectorFacade.startGenerateFromDocumentationPreview("https://docs.example.com", "Only pets"))
            .thenReturn(createGenerationJob(Status.PENDING, null, null));

        JsonNode result = call(
            new GenerateApiConnectorSpecificationToolCallback(apiConnectorFacade),
            """
                {"documentationUrl": "https://docs.example.com", "instructions": "Only pets"}""");

        assertThat(result.get("generationJobId")
            .asString()).isEqualTo("job-1");
    }

    @Test
    void testGenerateApiConnectorSpecificationRejectsANonHttpUrl() {
        JsonNode result = call(
            new GenerateApiConnectorSpecificationToolCallback(apiConnectorFacade),
            """
                {"documentationUrl": "file:///etc/passwd"}""");

        assertThat(result.get("error")
            .asString()).contains("must start with http:// or https://");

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

        assertThat(result.get("apiConnectorId")
            .asLong()).isEqualTo(1L);
        assertThat(result.get("enabled")
            .asBoolean()).isFalse();
    }

    @Test
    void testCreateApiConnectorRejectsAJobThatIsNotCompleted() {
        when(apiConnectorFacade.fetchGenerationJob("job-1")).thenReturn(
            Optional.of(createGenerationJob(Status.FAILED, null, "boom")));

        JsonNode result = call(
            new CreateApiConnectorToolCallback(apiConnectorFacade),
            """
                {"name": "pet-store", "generationJobId": "job-1"}""");

        assertThat(result.get("error")
            .asString()).isEqualTo("Generation job 'job-1' is FAILED, not COMPLETED");

        verify(apiConnectorFacade, never()).createApiConnector(anyString(), any(), anyString());
    }

    @Test
    void testCreateApiConnectorRequiresExactlyOneSource() {
        JsonNode result = call(
            new CreateApiConnectorToolCallback(apiConnectorFacade),
            """
                {"name": "pet-store", "generationJobId": "job-1", "specification": "openapi: 3.0.0"}""");

        assertThat(result.get("error")
            .asString()).isEqualTo("Pass exactly one of generationJobId and specification");
    }

    @Test
    void testCreateApiConnectorExplainsAMissingAdminAuthority() {
        when(apiConnectorFacade.createApiConnector("pet-store", null, SPECIFICATION))
            .thenThrow(new AccessDeniedException("Access Denied"));

        JsonNode result = call(
            new CreateApiConnectorToolCallback(apiConnectorFacade),
            jsonMapper.writeValueAsString(
                Map.of("name", "pet-store", "specification", SPECIFICATION)));

        assertThat(result.get("error")
            .asString()).startsWith("Only an administrator");
    }

    @Test
    void testUpdateApiConnectorReturnsTheValidationError() {
        when(apiConnectorFacade.updateApiConnector(1L, null, null, SPECIFICATION, 4))
            .thenThrow(new ConfigurationException("attribute paths is missing", new TestErrorType()));

        JsonNode result = call(
            new UpdateApiConnectorToolCallback(apiConnectorFacade),
            jsonMapper.writeValueAsString(
                Map.of("apiConnectorId", 1, "version", 4, "specification", SPECIFICATION)));

        assertThat(result.get("error")
            .asString()).isEqualTo("attribute paths is missing");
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

        assertThat(result.get("apiConnectorId")
            .asLong()).isEqualTo(1L);

        ArgumentCaptor<String> specificationCaptor = ArgumentCaptor.forClass(String.class);

        verify(apiConnectorFacade).updateApiConnector(eq(1L), any(), any(), specificationCaptor.capture(), eq(4));

        assertThat(specificationCaptor.getValue()).contains("operationId: listPets", "operationId: getPet");
    }

    @Test
    void testUpdateApiConnectorEndpointsRejectsAnEmptyChange() {
        JsonNode result = call(
            new UpdateApiConnectorEndpointsToolCallback(apiConnectorFacade),
            """
                {"apiConnectorId": 1, "version": 4}""");

        assertThat(result.get("error")
            .asString()).isEqualTo("Pass at least one entry in upserts or removals");

        verify(apiConnectorFacade, never()).getApiConnector(anyLong());
    }

    private JsonNode call(ToolCallback toolCallback, String toolInput) {
        return jsonMapper.readTree(toolCallback.call(toolInput));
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
        return new ApiConnectorDTO(
            1, "admin", null, "{}", "Manages pets.", false, List.of(), null, 1L, "admin", null, "pet.store",
            SPECIFICATION, "Pet Store", 4);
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
