/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.apiconnector.tool.apiconnector;

import com.bytechef.ee.platform.apiconnector.configuration.dto.ApiConnectorDTO;
import com.bytechef.ee.platform.apiconnector.configuration.facade.ApiConnectorFacade;
import com.bytechef.ee.platform.apiconnector.tool.specification.OpenApiSpecificationEditor;
import com.bytechef.ee.platform.apiconnector.tool.specification.OpenApiSpecificationEditor.Endpoint;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class GetApiConnectorToolCallback
    extends AbstractApiConnectorToolCallback<GetApiConnectorToolCallback.GetApiConnectorInput> {

    static final String TOOL_NAME = "getApiConnector";

    private static final String DESCRIPTION = """
        Get one API connector with its endpoints. Pass path and httpMethod together to also get the OpenAPI
        operation of that one endpoint, which is what you need before you change it. Pass includeSpecification only
        when you need the whole OpenAPI document, because it can be large. The returned version is required by
        updateApiConnector and updateApiConnectorEndpoints. Read-only.""";

    private static final String INPUT_SCHEMA = """
        {
            "type": "object",
            "properties": {
                "apiConnectorId": {"type": "integer", "description": "The id returned by listApiConnectors"},
                "path": {"type": "string", "description": "Optional. The path of one endpoint, e.g. /users/{id}"},
                "httpMethod": {
                    "type": "string",
                    "enum": ["DELETE", "GET", "PATCH", "POST", "PUT"],
                    "description": "Optional. The HTTP method of that endpoint"
                },
                "includeSpecification": {
                    "type": "boolean",
                    "description": "Return the whole OpenAPI document. Default false."
                }
            },
            "required": ["apiConnectorId"]
        }""";

    private final ApiConnectorFacade apiConnectorFacade;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public GetApiConnectorToolCallback(ApiConnectorFacade apiConnectorFacade) {
        super(TOOL_NAME, DESCRIPTION, INPUT_SCHEMA, GetApiConnectorInput.class);

        this.apiConnectorFacade = apiConnectorFacade;
    }

    @Override
    protected Object execute(GetApiConnectorInput input) {
        long apiConnectorId = requireValue(input.apiConnectorId(), "apiConnectorId");

        ApiConnectorDTO apiConnector = apiConnectorFacade.getApiConnector(apiConnectorId);

        String specification = apiConnector.specification();

        OpenApiSpecificationEditor openApiSpecificationEditor = OpenApiSpecificationEditor.parse(specification);

        String operation = null;

        if (input.path() != null || input.httpMethod() != null) {
            String path = requireValue(input.path(), "path");
            String httpMethod = requireValue(input.httpMethod(), "httpMethod");

            operation = openApiSpecificationEditor.getOperation(path, httpMethod);
        }

        return new GetApiConnectorOutput(
            apiConnector.id(), apiConnector.name(), apiConnector.title(), apiConnector.description(),
            apiConnector.enabled(), apiConnector.version(), openApiSpecificationEditor.getEndpoints(), operation,
            Boolean.TRUE.equals(input.includeSpecification()) ? specification : null);
    }

    public record GetApiConnectorInput(
        @Nullable Long apiConnectorId, @Nullable String path, @Nullable String httpMethod,
        @Nullable Boolean includeSpecification) {
    }

    @SuppressFBWarnings("EI")
    public record GetApiConnectorOutput(
        @Nullable Long apiConnectorId, String name, @Nullable String title, @Nullable String description,
        boolean enabled, int version, List<Endpoint> endpoints, @Nullable String operation,
        @Nullable String specification) {
    }
}
