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
import com.bytechef.automation.configuration.facade.ProjectWorkflowFacade;
import com.bytechef.ee.automation.apiplatform.configuration.dto.ApiCollectionDTO;
import com.bytechef.platform.configuration.domain.Environment;
import java.util.HashMap;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.JsonNode;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class GetApiCollectionToolCallbackIntTest extends AbstractApiCollectionToolIntTest {

    private static final long MISSING_API_COLLECTION_ID = 999_999_999L;

    @Autowired
    private ProjectWorkflowFacade projectWorkflowFacade;

    private GetApiCollectionToolCallback toolCallback;

    @BeforeEach
    void beforeEach() {
        toolCallback = new GetApiCollectionToolCallback(apiCollectionFacade, projectWorkflowFacade);
    }

    @Test
    void testReturnsACollectionOfTheChatWorkspace() throws Exception {
        Project project = createPublishedProject(WORKSPACE_ID);

        ApiCollectionDTO apiCollection = createApiCollection(project.getId(), Environment.PRODUCTION, "Billing API");

        JsonNode node = call(apiCollection.id(), toolContext(WORKSPACE_ID, null));

        assertThat(node.get("name")
            .asText()).isEqualTo("Billing API");
        assertThat(node.get("environment")
            .asText()).isEqualTo("PRODUCTION");
        assertThat(node.get("projectName")
            .asText()).isEqualTo(project.getName());
    }

    @Test
    void testHidesACollectionOfAnotherWorkspace() throws Exception {
        Project project = createPublishedProject(OTHER_WORKSPACE_ID);

        ApiCollectionDTO apiCollection = createApiCollection(project.getId(), Environment.PRODUCTION, "Billing API");

        JsonNode node = call(apiCollection.id(), toolContext(WORKSPACE_ID, null));

        assertThat(node.get("error")
            .asText()).contains("API collection " + apiCollection.id() + " not found");
    }

    @Test
    void testHidesACollectionOfAnotherEnvironment() throws Exception {
        Project project = createPublishedProject(WORKSPACE_ID);

        ApiCollectionDTO apiCollection = createApiCollection(
            project.getId(), Environment.DEVELOPMENT, "Billing API");

        JsonNode node = call(
            apiCollection.id(), toolContext(WORKSPACE_ID, (long) Environment.PRODUCTION.ordinal()));

        assertThat(node.get("error")
            .asText()).contains("API collection " + apiCollection.id() + " not found");
    }

    @Test
    void testReportsAMissingCollectionAsNotFound() throws Exception {
        JsonNode node = call(MISSING_API_COLLECTION_ID, toolContext(WORKSPACE_ID, null));

        assertThat(node.get("error")
            .asText()).contains("API collection " + MISSING_API_COLLECTION_ID + " not found");
    }

    @Test
    void testRequiresAWorkspace() throws Exception {
        Project project = createPublishedProject(WORKSPACE_ID);

        ApiCollectionDTO apiCollection = createApiCollection(project.getId(), Environment.PRODUCTION, "Billing API");

        JsonNode node = jsonMapper.readTree(toolCallback.call("{\"apiCollectionId\": " + apiCollection.id() + "}"));

        assertThat(node.get("error")
            .asText()).contains("Workspace context unavailable");
    }

    private JsonNode call(long apiCollectionId, ToolContext toolContext) throws Exception {
        return jsonMapper.readTree(toolCallback.call("{\"apiCollectionId\": " + apiCollectionId + "}", toolContext));
    }

    private static ToolContext toolContext(long workspaceId, @Nullable Long environmentId) {
        Map<String, Object> context = new HashMap<>();

        context.put(AutomationToolInvocationContext.TOOL_CONTEXT_WORKSPACE_ID_KEY, workspaceId);

        if (environmentId != null) {
            context.put(AutomationToolInvocationContext.TOOL_CONTEXT_ENVIRONMENT_ID_KEY, environmentId);
        }

        return new ToolContext(context);
    }
}
