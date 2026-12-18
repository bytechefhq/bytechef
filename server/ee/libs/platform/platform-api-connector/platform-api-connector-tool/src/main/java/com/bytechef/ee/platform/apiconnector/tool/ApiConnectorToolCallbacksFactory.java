/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.apiconnector.tool;

import com.bytechef.ee.platform.apiconnector.configuration.facade.ApiConnectorFacade;
import com.bytechef.ee.platform.apiconnector.tool.apiconnector.CreateApiConnectorToolCallback;
import com.bytechef.ee.platform.apiconnector.tool.apiconnector.GenerateApiConnectorSpecificationToolCallback;
import com.bytechef.ee.platform.apiconnector.tool.apiconnector.GetApiConnectorGenerationJobToolCallback;
import com.bytechef.ee.platform.apiconnector.tool.apiconnector.GetApiConnectorToolCallback;
import com.bytechef.ee.platform.apiconnector.tool.apiconnector.ListApiConnectorsToolCallback;
import com.bytechef.ee.platform.apiconnector.tool.apiconnector.UpdateApiConnectorEndpointsToolCallback;
import com.bytechef.ee.platform.apiconnector.tool.apiconnector.UpdateApiConnectorToolCallback;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.List;
import org.springframework.ai.tool.ToolCallback;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class ApiConnectorToolCallbacksFactory {

    private final ApiConnectorFacade apiConnectorFacade;
    private final boolean documentationGenerationAvailable;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public ApiConnectorToolCallbacksFactory(
        ApiConnectorFacade apiConnectorFacade, boolean documentationGenerationAvailable) {

        this.apiConnectorFacade = apiConnectorFacade;
        this.documentationGenerationAvailable = documentationGenerationAvailable;
    }

    public List<ToolCallback> readToolCallbacks() {
        List<ToolCallback> toolCallbacks = new ArrayList<>();

        toolCallbacks.add(new ListApiConnectorsToolCallback(apiConnectorFacade));
        toolCallbacks.add(new GetApiConnectorToolCallback(apiConnectorFacade));
        toolCallbacks.add(new GetApiConnectorGenerationJobToolCallback(apiConnectorFacade));

        return toolCallbacks;
    }

    public List<ToolCallback> writeToolCallbacks() {
        List<ToolCallback> toolCallbacks = new ArrayList<>(readToolCallbacks());

        if (documentationGenerationAvailable) {
            toolCallbacks.add(new GenerateApiConnectorSpecificationToolCallback(apiConnectorFacade));
        }

        toolCallbacks.add(new CreateApiConnectorToolCallback(apiConnectorFacade));
        toolCallbacks.add(new UpdateApiConnectorToolCallback(apiConnectorFacade));
        toolCallbacks.add(new UpdateApiConnectorEndpointsToolCallback(apiConnectorFacade));

        return toolCallbacks;
    }
}
