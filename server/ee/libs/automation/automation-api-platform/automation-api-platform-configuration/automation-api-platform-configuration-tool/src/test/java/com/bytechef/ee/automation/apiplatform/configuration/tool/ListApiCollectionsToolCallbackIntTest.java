/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.apiplatform.configuration.tool;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.automation.ai.tool.AutomationToolInvocationContext;
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.ee.automation.apiplatform.configuration.dto.ApiCollectionDTO;
import com.bytechef.platform.configuration.domain.Environment;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ToolContext;
import tools.jackson.databind.JsonNode;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class ListApiCollectionsToolCallbackIntTest extends AbstractApiCollectionToolIntTest {

    private ApiCollectionDTO developmentApiCollection;
    private ApiCollectionDTO productionApiCollection;
    private ListApiCollectionsToolCallback toolCallback;

    @BeforeEach
    void beforeEach() {
        Project project = createPublishedProject(WORKSPACE_ID);

        developmentApiCollection = createApiCollection(project.getId(), Environment.DEVELOPMENT, "development-api");
        productionApiCollection = createApiCollection(project.getId(), Environment.PRODUCTION, "production-api");

        toolCallback = new ListApiCollectionsToolCallback(apiCollectionFacade);
    }

    @Test
    void testListsTheDefaultEnvironmentWhenTheChatHasNone() throws Exception {
        String result = toolCallback.call(
            "{}", new ToolContext(Map.of(AutomationToolInvocationContext.TOOL_CONTEXT_WORKSPACE_ID_KEY, WORKSPACE_ID)));

        assertThat(ids(jsonMapper.readTree(result))).containsExactly(developmentApiCollection.id());
    }

    @Test
    void testListsTheEnvironmentOfTheChat() throws Exception {
        String result = toolCallback.call(
            "{}",
            new ToolContext(
                Map.of(
                    AutomationToolInvocationContext.TOOL_CONTEXT_WORKSPACE_ID_KEY, WORKSPACE_ID,
                    AutomationToolInvocationContext.TOOL_CONTEXT_ENVIRONMENT_ID_KEY, 2L)));

        assertThat(ids(jsonMapper.readTree(result))).containsExactly(productionApiCollection.id());
    }

    private static List<Long> ids(JsonNode arrayNode) {
        List<Long> ids = new ArrayList<>();

        for (JsonNode itemNode : arrayNode) {
            JsonNode idNode = itemNode.get("id");

            ids.add(idNode.asLong());
        }

        return ids;
    }
}
