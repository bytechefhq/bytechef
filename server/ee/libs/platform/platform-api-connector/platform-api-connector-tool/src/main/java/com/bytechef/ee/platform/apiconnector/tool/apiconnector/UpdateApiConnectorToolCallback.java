/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.apiconnector.tool.apiconnector;

import com.bytechef.ee.platform.apiconnector.configuration.facade.ApiConnectorFacade;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class UpdateApiConnectorToolCallback
    extends AbstractApiConnectorToolCallback<UpdateApiConnectorToolCallback.UpdateApiConnectorInput> {

    static final String TOOL_NAME = "updateApiConnector";

    private static final String DESCRIPTION = """
        Replace the whole OpenAPI document of an API connector. Use it for changes outside single endpoints, such as
        the title, the server URL, the authentication or the shared schemas. To add, change or remove endpoints use
        updateApiConnectorEndpoints instead. Every endpoint missing from the new document disappears from the
        component, which breaks workflows that use it. Read the current document first with getApiConnector and
        includeSpecification, and pass the version it returned.""";

    private static final String INPUT_SCHEMA = """
        {
            "type": "object",
            "properties": {
                "apiConnectorId": {"type": "integer", "description": "The id returned by listApiConnectors"},
                "version": {"type": "integer", "description": "The version returned by getApiConnector"},
                "specification": {
                    "type": "string",
                    "description": "The complete new OpenAPI 3 document in YAML or JSON"
                }
            },
            "required": ["apiConnectorId", "version", "specification"]
        }""";

    private final ApiConnectorFacade apiConnectorFacade;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public UpdateApiConnectorToolCallback(ApiConnectorFacade apiConnectorFacade) {
        super(TOOL_NAME, DESCRIPTION, INPUT_SCHEMA, UpdateApiConnectorInput.class);

        this.apiConnectorFacade = apiConnectorFacade;
    }

    @Override
    protected Object execute(UpdateApiConnectorInput input) {
        long apiConnectorId = requireValue(input.apiConnectorId(), "apiConnectorId");
        Integer version = requireValue(input.version(), "version");
        String specification = requireValue(input.specification(), "specification");

        return ApiConnectorResult.of(
            apiConnectorFacade.updateApiConnector(apiConnectorId, null, null, specification, version));
    }

    public record UpdateApiConnectorInput(
        @Nullable Long apiConnectorId, @Nullable Integer version, @Nullable String specification) {
    }
}
