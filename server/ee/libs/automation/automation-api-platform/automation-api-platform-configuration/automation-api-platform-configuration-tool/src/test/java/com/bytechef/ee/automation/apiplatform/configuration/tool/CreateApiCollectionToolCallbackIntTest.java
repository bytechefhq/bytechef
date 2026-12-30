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
import com.bytechef.automation.configuration.domain.ProjectDeployment;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade;
import com.bytechef.automation.configuration.facade.ProjectFacade;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.ee.automation.apiplatform.configuration.domain.ApiCollection;
import com.bytechef.ee.automation.apiplatform.configuration.service.ApiCollectionService;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.security.web.mcp.TestMcpApiKeyAuthentications;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import tools.jackson.databind.JsonNode;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class CreateApiCollectionToolCallbackIntTest extends AbstractApiCollectionToolIntTest {

    private static final long MISSING_PROJECT_ID = 999_999_999L;

    @Autowired
    private ApiCollectionService apiCollectionService;

    @Autowired
    private ProjectDeploymentFacade projectDeploymentFacade;

    @Autowired
    private ProjectDeploymentService projectDeploymentService;

    @Autowired
    private ProjectFacade projectFacade;

    private CreateApiCollectionToolCallback toolCallback;

    @BeforeEach
    void beforeEach() {
        toolCallback = new CreateApiCollectionToolCallback(
            apiCollectionFacade, projectDeploymentFacade, projectFacade);
    }

    @Test
    void testCreateApiCollectionDefaultsCollectionVersionToOne() throws Exception {
        Project project = createPublishedProject(WORKSPACE_ID);

        JsonNode node = jsonMapper.readTree(toolCallback.call(createInput(project.getId(), "STAGING", null)));

        ApiCollection apiCollection = getApiCollection(node);

        assertThat(node.get("projectDeploymentId")
            .asLong()).isEqualTo(apiCollection.getProjectDeploymentId());
        assertThat(node.get("contextPath")
            .asText()).isEqualTo("billing-v1");
        assertThat(node.get("collectionVersion")
            .asInt()).isEqualTo(1);

        assertThat(apiCollection.getCollectionVersion()).isEqualTo(1);
        assertThat(apiCollection.getContextPath()).isEqualTo("billing-v1");

        ProjectDeployment projectDeployment = projectDeploymentService.getProjectDeployment(
            apiCollection.getProjectDeploymentId());

        assertThat(projectDeployment.getEnvironment()).isEqualTo(Environment.STAGING);
        assertThat(projectDeployment.getProjectId()).isEqualTo(project.getId());
        assertThat(projectDeployment.getProjectVersion()).isEqualTo(1);
    }

    @Test
    void testCustomCollectionVersionPassedThrough() throws Exception {
        Project project = createPublishedProject(WORKSPACE_ID);

        JsonNode node = jsonMapper.readTree(toolCallback.call(createInput(project.getId(), "PRODUCTION", 5)));

        assertThat(node.get("collectionVersion")
            .asInt()).isEqualTo(5);

        ApiCollection apiCollection = getApiCollection(node);

        assertThat(apiCollection.getCollectionVersion()).isEqualTo(5);
    }

    @Test
    void testApiKeyBoundToAnotherEnvironmentCannotCreateACollection() throws Exception {
        Project project = createPublishedProject(WORKSPACE_ID);

        authenticateApiKey(Environment.DEVELOPMENT, WORKSPACE_ID);

        JsonNode node = jsonMapper.readTree(toolCallback.call(createInput(project.getId(), "PRODUCTION", null)));

        assertThat(node.get("error")
            .asText()).contains("not the environment DEVELOPMENT");
        assertThat(apiCollectionRepository.count()).isZero();
    }

    @Test
    void testApiKeyCannotCreateACollectionForAProjectOfAnotherWorkspace() throws Exception {
        Project project = createPublishedProject(OTHER_WORKSPACE_ID);

        authenticateApiKey(Environment.PRODUCTION, WORKSPACE_ID);

        JsonNode node = jsonMapper.readTree(toolCallback.call(createInput(project.getId(), "PRODUCTION", null)));

        assertThat(node.get("error")
            .asText()).contains("Project " + project.getId() + " not found");
        assertThat(apiCollectionRepository.count()).isZero();
    }

    @Test
    void testApiKeyCreatesACollectionInItsEnvironmentAndWorkspace() throws Exception {
        Project project = createPublishedProject(WORKSPACE_ID);

        authenticateApiKey(Environment.PRODUCTION, WORKSPACE_ID);

        JsonNode node = jsonMapper.readTree(toolCallback.call(createInput(project.getId(), "PRODUCTION", null)));

        ApiCollection apiCollection = getApiCollection(node);

        assertThat(apiCollection.getName()).isEqualTo("Billing API");
    }

    @Test
    void testCannotCreateACollectionForAProjectOutsideTheChatWorkspace() throws Exception {
        Project project = createPublishedProject(OTHER_WORKSPACE_ID);

        JsonNode node = jsonMapper.readTree(
            toolCallback.call(createInput(project.getId(), "PRODUCTION", null), workspaceToolContext(WORKSPACE_ID)));

        assertThat(node.get("error")
            .asText()).contains("Project " + project.getId() + " not found");
        assertThat(apiCollectionRepository.count()).isZero();
    }

    @Test
    void testCannotCreateACollectionForAMissingProject() throws Exception {
        JsonNode node = jsonMapper.readTree(
            toolCallback.call(createInput(MISSING_PROJECT_ID, "PRODUCTION", null), workspaceToolContext(WORKSPACE_ID)));

        assertThat(node.get("error")
            .asText()).contains("Project " + MISSING_PROJECT_ID + " not found");
        assertThat(apiCollectionRepository.count()).isZero();
    }

    @Test
    void testRejectsAMissingContextPath() throws Exception {
        Project project = createPublishedProject(WORKSPACE_ID);

        String input =
            "{\"projectId\":\"" + project.getId() +
                "\",\"projectVersion\":1,\"environment\":\"PRODUCTION\",\"name\":\"Billing API\"}";

        JsonNode node = jsonMapper.readTree(toolCallback.call(input, workspaceToolContext(WORKSPACE_ID)));

        assertThat(node.get("error")
            .asText()).contains("contextPath");
        assertThat(apiCollectionRepository.count()).isZero();
    }

    @Test
    void testCreatesACollectionForAProjectOfTheChatWorkspace() throws Exception {
        Project project = createPublishedProject(WORKSPACE_ID);

        JsonNode node = jsonMapper.readTree(
            toolCallback.call(createInput(project.getId(), "PRODUCTION", null), workspaceToolContext(WORKSPACE_ID)));

        ApiCollection apiCollection = getApiCollection(node);

        assertThat(apiCollection.getName()).isEqualTo("Billing API");
    }

    private static void authenticateApiKey(Environment environment, long workspaceId) {
        SecurityContext securityContext = SecurityContextHolder.getContext();

        securityContext.setAuthentication(
            TestMcpApiKeyAuthentications.getWorkspaceApiKeyAuthentication(environment, workspaceId));
    }

    private ApiCollection getApiCollection(JsonNode node) {
        JsonNode apiCollectionIdNode = node.get("apiCollectionId");

        return apiCollectionService.getApiCollection(apiCollectionIdNode.asLong());
    }

    private static String createInput(long projectId, String environment, Integer collectionVersion) {
        Map<String, Object> input = new LinkedHashMap<>();

        input.put("projectId", String.valueOf(projectId));
        input.put("projectVersion", 1);
        input.put("environment", environment);
        input.put("name", "Billing API");
        input.put("contextPath", "billing-v1");

        if (collectionVersion != null) {
            input.put("collectionVersion", collectionVersion);
        }

        return JsonUtils.write(input);
    }

    private static ToolContext workspaceToolContext(long workspaceId) {
        return new ToolContext(Map.of(AutomationToolInvocationContext.TOOL_CONTEXT_WORKSPACE_ID_KEY, workspaceId));
    }
}
