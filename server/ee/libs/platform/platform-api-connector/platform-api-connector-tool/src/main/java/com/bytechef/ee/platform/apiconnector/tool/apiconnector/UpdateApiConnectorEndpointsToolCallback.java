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
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class UpdateApiConnectorEndpointsToolCallback
    extends AbstractApiConnectorToolCallback<UpdateApiConnectorEndpointsToolCallback.UpdateEndpointsInput> {

    static final String TOOL_NAME = "updateApiConnectorEndpoints";

    private static final String DESCRIPTION = """
        Add, change or remove endpoints of an API connector. The rest of its OpenAPI document stays as it is. An entry
        in upserts replaces the whole operation when the endpoint exists and adds it when it does not, so read the
        current operation first with getApiConnector, path and httpMethod. Removing an endpoint removes the action
        from the component, which breaks workflows that use it: confirm removals with the user first.""";

    private static final String INPUT_SCHEMA =
        """
            {
                "type": "object",
                "properties": {
                    "apiConnectorId": {"type": "integer", "description": "The id returned by listApiConnectors"},
                    "version": {"type": "integer", "description": "The version returned by getApiConnector"},
                    "upserts": {
                        "type": "array",
                        "description": "The endpoints to add or replace",
                        "items": {
                            "type": "object",
                            "properties": {
                                "path": {"type": "string", "description": "e.g. /users/{id}"},
                                "httpMethod": {"type": "string", "enum": ["DELETE", "GET", "PATCH", "POST", "PUT"]},
                                "operation": {
                                    "type": "object",
                                    "description": "The OpenAPI operation object: operationId, summary, description, parameters, requestBody, responses. operationId and responses are required."
                                }
                            },
                            "required": ["path", "httpMethod", "operation"]
                        }
                    },
                    "removals": {
                        "type": "array",
                        "description": "The endpoints to remove",
                        "items": {
                            "type": "object",
                            "properties": {
                                "path": {"type": "string"},
                                "httpMethod": {"type": "string", "enum": ["DELETE", "GET", "PATCH", "POST", "PUT"]}
                            },
                            "required": ["path", "httpMethod"]
                        }
                    }
                },
                "required": ["apiConnectorId", "version"]
            }""";

    private final ApiConnectorFacade apiConnectorFacade;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public UpdateApiConnectorEndpointsToolCallback(ApiConnectorFacade apiConnectorFacade) {
        super(TOOL_NAME, DESCRIPTION, INPUT_SCHEMA, UpdateEndpointsInput.class);

        this.apiConnectorFacade = apiConnectorFacade;
    }

    @Override
    protected Object execute(UpdateEndpointsInput input) {
        long apiConnectorId = requireValue(input.apiConnectorId(), "apiConnectorId");
        Integer version = requireValue(input.version(), "version");

        List<EndpointRemoval> removals = Objects.requireNonNullElse(input.removals(), List.of());
        List<EndpointUpsert> upserts = Objects.requireNonNullElse(input.upserts(), List.of());

        if (removals.isEmpty() && upserts.isEmpty()) {
            throw new IllegalArgumentException("Pass at least one entry in upserts or removals");
        }

        ApiConnectorDTO apiConnector = apiConnectorFacade.getApiConnector(apiConnectorId);

        OpenApiSpecificationEditor openApiSpecificationEditor = OpenApiSpecificationEditor.parse(
            apiConnector.specification());

        for (EndpointRemoval removal : removals) {
            openApiSpecificationEditor.removeEndpoint(
                requireValue(removal.path(), "path"), requireValue(removal.httpMethod(), "httpMethod"));
        }

        for (EndpointUpsert upsert : upserts) {
            openApiSpecificationEditor.putEndpoint(
                requireValue(upsert.path(), "path"), requireValue(upsert.httpMethod(), "httpMethod"),
                requireValue(upsert.operation(), "operation"));
        }

        for (EndpointRemoval removal : removals) {
            openApiSpecificationEditor.removePathWithoutOperations(requireValue(removal.path(), "path"));
        }

        return ApiConnectorResult.of(
            apiConnectorFacade.updateApiConnector(
                apiConnectorId, null, null, openApiSpecificationEditor.toSpecification(), version));
    }

    public record EndpointRemoval(@Nullable String path, @Nullable String httpMethod) {
    }

    @SuppressFBWarnings("EI")
    public record EndpointUpsert(
        @Nullable String path, @Nullable String httpMethod, @Nullable Map<String, Object> operation) {
    }

    @SuppressFBWarnings("EI")
    public record UpdateEndpointsInput(
        @Nullable Long apiConnectorId, @Nullable Integer version, @Nullable List<EndpointUpsert> upserts,
        @Nullable List<EndpointRemoval> removals) {
    }
}
