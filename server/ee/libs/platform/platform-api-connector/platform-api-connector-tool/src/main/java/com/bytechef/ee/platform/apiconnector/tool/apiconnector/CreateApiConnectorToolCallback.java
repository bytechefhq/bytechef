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
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Optional;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class CreateApiConnectorToolCallback
    extends AbstractApiConnectorToolCallback<CreateApiConnectorToolCallback.CreateApiConnectorInput> {

    static final String TOOL_NAME = "createApiConnector";

    private static final String DESCRIPTION = """
        Create an API connector from an OpenAPI 3 document. Pass exactly one of generationJobId, the id of a COMPLETED
        generation job, or specification, the document itself. Every endpoint becomes an action. The name must not be
        taken; to change an existing connector use updateApiConnector or updateApiConnectorEndpoints. A new connector
        is disabled: the user must switch it on in Settings, API Connectors before workflows can use it.""";

    private static final String INPUT_SCHEMA = """
        {
            "type": "object",
            "properties": {
                "name": {
                    "type": "string",
                    "description": "The machine name: letters, digits and hyphens, e.g. acme-crm"
                },
                "generationJobId": {
                    "type": "string",
                    "description": "The id of a COMPLETED generation job whose specification to use"
                },
                "specification": {"type": "string", "description": "An OpenAPI 3 document in YAML or JSON"}
            },
            "required": ["name"]
        }""";

    private final ApiConnectorFacade apiConnectorFacade;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public CreateApiConnectorToolCallback(ApiConnectorFacade apiConnectorFacade) {
        super(TOOL_NAME, DESCRIPTION, INPUT_SCHEMA, CreateApiConnectorInput.class);

        this.apiConnectorFacade = apiConnectorFacade;
    }

    @Override
    protected Object execute(CreateApiConnectorInput input) {
        String name = requireValue(input.name(), "name");

        return ApiConnectorResult.of(apiConnectorFacade.createApiConnector(name, null, getSpecification(input)));
    }

    private String getSpecification(CreateApiConnectorInput input) {
        String generationJobId = input.generationJobId();
        String specification = input.specification();

        boolean generationJobIdBlank = StringUtils.isBlank(generationJobId);
        boolean specificationBlank = StringUtils.isBlank(specification);

        if (generationJobIdBlank == specificationBlank) {
            throw new IllegalArgumentException("Pass exactly one of generationJobId and specification");
        }

        if (generationJobIdBlank) {
            return specification;
        }

        Optional<ApiConnectorGenerationJob> generationJobOptional = apiConnectorFacade.fetchGenerationJob(
            generationJobId);

        ApiConnectorGenerationJob generationJob = generationJobOptional.orElseThrow(
            () -> new IllegalArgumentException(
                "Generation job '%s' does not exist or has expired".formatted(generationJobId)));

        if (generationJob.getStatus() != Status.COMPLETED) {
            throw new IllegalArgumentException(
                "Generation job '%s' is %s, not COMPLETED".formatted(generationJobId, generationJob.getStatus()));
        }

        return generationJob.getSpecification();
    }

    public record CreateApiConnectorInput(
        @Nullable String name, @Nullable String generationJobId, @Nullable String specification) {
    }
}
