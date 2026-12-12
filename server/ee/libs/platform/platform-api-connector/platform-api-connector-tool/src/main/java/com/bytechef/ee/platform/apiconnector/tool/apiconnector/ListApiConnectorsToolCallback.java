/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.apiconnector.tool.apiconnector;

import com.bytechef.ee.platform.apiconnector.configuration.domain.ApiConnectorEndpoint;
import com.bytechef.ee.platform.apiconnector.configuration.dto.ApiConnectorDTO;
import com.bytechef.ee.platform.apiconnector.configuration.facade.ApiConnectorFacade;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class ListApiConnectorsToolCallback
    extends AbstractApiConnectorToolCallback<ListApiConnectorsToolCallback.ListApiConnectorsInput> {

    static final String TOOL_NAME = "listApiConnectors";

    private static final String DESCRIPTION = """
        List the API connectors: components generated from an OpenAPI specification. Returns each connector's id,
        name, title, description, enabled flag, version and number of endpoints. Read-only.""";

    private static final String INPUT_SCHEMA = """
        {
            "type": "object",
            "properties": {},
            "required": []
        }""";

    private final ApiConnectorFacade apiConnectorFacade;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public ListApiConnectorsToolCallback(ApiConnectorFacade apiConnectorFacade) {
        super(TOOL_NAME, DESCRIPTION, INPUT_SCHEMA, ListApiConnectorsInput.class);

        this.apiConnectorFacade = apiConnectorFacade;
    }

    @Override
    protected Object execute(ListApiConnectorsInput input) {
        List<ApiConnectorDTO> apiConnectors = apiConnectorFacade.getApiConnectors();

        return apiConnectors.stream()
            .map(ListApiConnectorsToolCallback::toSummary)
            .toList();
    }

    private static ApiConnectorSummary toSummary(ApiConnectorDTO apiConnector) {
        List<ApiConnectorEndpoint> endpoints = apiConnector.endpoints();

        return new ApiConnectorSummary(
            apiConnector.id(), apiConnector.name(), apiConnector.title(), apiConnector.description(),
            apiConnector.enabled(), apiConnector.version(), endpoints.size());
    }

    public record ListApiConnectorsInput() {
    }

    public record ApiConnectorSummary(
        @Nullable Long apiConnectorId, String name, @Nullable String title, @Nullable String description,
        boolean enabled, int version, int endpointCount) {
    }
}
