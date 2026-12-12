/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.apiconnector.tool.apiconnector;

import com.bytechef.ee.platform.apiconnector.configuration.domain.ApiConnectorGenerationJob;
import com.bytechef.ee.platform.apiconnector.configuration.domain.ApiConnectorGenerationJob.Status;
import com.bytechef.ee.platform.apiconnector.configuration.facade.ApiConnectorFacade;
import com.bytechef.ee.platform.apiconnector.tool.specification.OpenApiSpecificationEditor;
import com.bytechef.ee.platform.apiconnector.tool.specification.OpenApiSpecificationEditor.Endpoint;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class GetApiConnectorGenerationJobToolCallback
    extends AbstractApiConnectorToolCallback<GetApiConnectorGenerationJobToolCallback.GetGenerationJobInput> {

    static final String TOOL_NAME = "getApiConnectorGenerationJob";

    private static final Duration DEFAULT_POLL_INTERVAL = Duration.ofSeconds(1);
    private static final Duration DEFAULT_WAIT_TIMEOUT = Duration.ofSeconds(30);

    private static final String DESCRIPTION = """
        Get a job that generates an OpenAPI specification from API documentation: one started by
        generateApiConnectorSpecification, or by the Create from documentation URL wizard. Waits up to 30 seconds for
        a running job, so call it again while the status is PENDING or PROCESSING. A COMPLETED job returns the
        endpoints that were found. A FAILED job returns errorMessage, the reason it failed. Pass
        includeSpecification to get the generated OpenAPI document. Read-only.""";

    private static final String INPUT_SCHEMA = """
        {
            "type": "object",
            "properties": {
                "generationJobId": {"type": "string", "description": "The id of the generation job"},
                "includeSpecification": {
                    "type": "boolean",
                    "description": "Return the generated OpenAPI document. Default false."
                }
            },
            "required": ["generationJobId"]
        }""";

    private final ApiConnectorFacade apiConnectorFacade;
    private final Duration pollInterval;
    private final Duration waitTimeout;

    public GetApiConnectorGenerationJobToolCallback(ApiConnectorFacade apiConnectorFacade) {
        this(apiConnectorFacade, DEFAULT_POLL_INTERVAL, DEFAULT_WAIT_TIMEOUT);
    }

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    GetApiConnectorGenerationJobToolCallback(
        ApiConnectorFacade apiConnectorFacade, Duration pollInterval, Duration waitTimeout) {

        super(TOOL_NAME, DESCRIPTION, INPUT_SCHEMA, GetGenerationJobInput.class);

        this.apiConnectorFacade = apiConnectorFacade;
        this.pollInterval = pollInterval;
        this.waitTimeout = waitTimeout;
    }

    @Override
    protected Object execute(GetGenerationJobInput input) {
        String generationJobId = requireValue(input.generationJobId(), "generationJobId");

        ApiConnectorGenerationJob generationJob = awaitGenerationJob(generationJobId);

        String specification = generationJob.getSpecification();

        List<Endpoint> endpoints = null;
        String errorMessage = generationJob.getErrorMessage();

        if (specification != null) {
            try {
                OpenApiSpecificationEditor openApiSpecificationEditor =
                    OpenApiSpecificationEditor.parse(specification);

                endpoints = openApiSpecificationEditor.getEndpoints();
            } catch (IllegalArgumentException exception) {
                errorMessage = exception.getMessage();
            }
        }

        return new GetGenerationJobOutput(
            generationJob.getId(), toName(generationJob.getStatus()), generationJob.getDocumentationUrl(), errorMessage,
            endpoints, Boolean.TRUE.equals(input.includeSpecification()) ? specification : null);
    }

    private ApiConnectorGenerationJob awaitGenerationJob(String generationJobId) {
        long deadline = System.nanoTime() + waitTimeout.toNanos();

        ApiConnectorGenerationJob generationJob = getGenerationJob(generationJobId);

        while (isRunning(generationJob) && System.nanoTime() < deadline) {
            try {
                Thread.sleep(pollInterval);
            } catch (InterruptedException exception) {
                Thread currentThread = Thread.currentThread();

                currentThread.interrupt();

                return generationJob;
            }

            generationJob = getGenerationJob(generationJobId);
        }

        return generationJob;
    }

    private ApiConnectorGenerationJob getGenerationJob(String generationJobId) {
        Optional<ApiConnectorGenerationJob> generationJobOptional = apiConnectorFacade.fetchGenerationJob(
            generationJobId);

        return generationJobOptional.orElseThrow(
            () -> new IllegalArgumentException(
                "Generation job '%s' does not exist or has expired".formatted(generationJobId)));
    }

    private static boolean isRunning(ApiConnectorGenerationJob generationJob) {
        Status status = generationJob.getStatus();

        return status == Status.PENDING || status == Status.PROCESSING;
    }

    private static String toName(Status status) {
        return status.name();
    }

    public record GetGenerationJobInput(@Nullable String generationJobId, @Nullable Boolean includeSpecification) {
    }

    @SuppressFBWarnings("EI")
    public record GetGenerationJobOutput(
        String generationJobId, String status, @Nullable String documentationUrl, @Nullable String errorMessage,
        @Nullable List<Endpoint> endpoints, @Nullable String specification) {
    }
}
