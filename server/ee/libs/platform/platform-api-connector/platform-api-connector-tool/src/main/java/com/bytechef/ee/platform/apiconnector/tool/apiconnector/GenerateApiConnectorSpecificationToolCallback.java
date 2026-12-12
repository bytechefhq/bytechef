/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.apiconnector.tool.apiconnector;

import com.bytechef.ee.platform.apiconnector.configuration.domain.ApiConnectorGenerationJob;
import com.bytechef.ee.platform.apiconnector.configuration.facade.ApiConnectorFacade;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class GenerateApiConnectorSpecificationToolCallback extends
    AbstractApiConnectorToolCallback<GenerateApiConnectorSpecificationToolCallback.GenerateSpecificationInput> {

    static final String TOOL_NAME = "generateApiConnectorSpecification";

    private static final String DESCRIPTION = """
        Start a background job that reads one API documentation page and generates an OpenAPI specification from it.
        Returns a generationJobId. Does NOT create a connector: follow the job with getApiConnectorGenerationJob,
        then pass the generationJobId to createApiConnector. Only use a documentation URL the user gave you.""";

    private static final String INPUT_SCHEMA = """
        {
            "type": "object",
            "properties": {
                "documentationUrl": {
                    "type": "string",
                    "description": "The http or https URL of the API documentation page"
                },
                "instructions": {
                    "type": "string",
                    "description": "Optional. Which endpoints to include, e.g. Only the user management endpoints"
                }
            },
            "required": ["documentationUrl"]
        }""";

    private final ApiConnectorFacade apiConnectorFacade;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public GenerateApiConnectorSpecificationToolCallback(ApiConnectorFacade apiConnectorFacade) {
        super(TOOL_NAME, DESCRIPTION, INPUT_SCHEMA, GenerateSpecificationInput.class);

        this.apiConnectorFacade = apiConnectorFacade;
    }

    @Override
    protected Object execute(GenerateSpecificationInput input) {
        String documentationUrl = requireValue(input.documentationUrl(), "documentationUrl");

        if (!documentationUrl.startsWith("http://") && !documentationUrl.startsWith("https://")) {
            throw new IllegalArgumentException("documentationUrl must start with http:// or https://");
        }

        ApiConnectorGenerationJob generationJob = apiConnectorFacade.startGenerateFromDocumentationPreview(
            documentationUrl, input.instructions());

        return new GenerateSpecificationOutput(generationJob.getId());
    }

    public record GenerateSpecificationInput(@Nullable String documentationUrl, @Nullable String instructions) {
    }

    public record GenerateSpecificationOutput(String generationJobId) {
    }
}
