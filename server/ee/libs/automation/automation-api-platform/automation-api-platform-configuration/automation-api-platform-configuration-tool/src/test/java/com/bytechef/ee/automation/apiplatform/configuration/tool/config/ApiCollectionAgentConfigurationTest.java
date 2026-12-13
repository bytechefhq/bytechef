/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.apiplatform.configuration.tool.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import com.agui.core.exception.AGUIException;
import com.bytechef.ai.copilot.agent.SliceSpringAIAgent;
import com.bytechef.ai.mcp.server.spi.McpServerToolCallbackContributor;
import com.bytechef.automation.configuration.facade.ProjectFacade;
import com.bytechef.automation.configuration.facade.ProjectWorkflowFacade;
import com.bytechef.automation.configuration.facade.WorkspaceFacade;
import com.bytechef.ee.automation.apiplatform.configuration.facade.ApiCollectionFacade;
import com.bytechef.ee.automation.apiplatform.configuration.tool.ApiCollectionToolCallbacksFactory;
import com.bytechef.ee.automation.apiplatform.configuration.tool.GetApiCollectionToolCallback;
import com.bytechef.platform.ai.tool.RehydrateContextToolCallback;
import com.bytechef.platform.ai.tool.SecurityContextRehydrator;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.lang.reflect.Field;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.io.ClassPathResource;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
final class ApiCollectionAgentConfigurationTest {

    private final ApiCollectionAgentConfiguration configuration = createConfiguration();

    private final SecurityContextRehydrator securityContextRehydrator = mock(SecurityContextRehydrator.class);

    private final ApiCollectionToolCallbacksFactory apiCollectionToolCallbacksFactory =
        new ApiCollectionToolCallbacksFactory(mock(ApiCollectionFacade.class), mock(ProjectFacade.class));

    private final GetApiCollectionToolCallback getApiCollectionToolCallback =
        new GetApiCollectionToolCallback(mock(ApiCollectionFacade.class), mock(ProjectWorkflowFacade.class));

    @Test
    void testAskAgentUsesReadToolsAndBuildAgentUsesWriteTools() throws AGUIException {
        SliceSpringAIAgent askAgent = configuration.apiCollectionAskSpringAIAgent(
            mock(ChatMemory.class), mock(ChatModel.class), mock(ApiCollectionFacade.class),
            mock(ProjectWorkflowFacade.class), apiCollectionToolCallbacksFactory, securityContextRehydrator,
            emptyProvider());

        SliceSpringAIAgent buildAgent = configuration.apiCollectionBuildSpringAIAgent(
            mock(ChatMemory.class), mock(ChatModel.class), mock(ApiCollectionFacade.class),
            mock(ProjectWorkflowFacade.class), apiCollectionToolCallbacksFactory, securityContextRehydrator,
            emptyProvider());

        assertThat(askAgent.getAgentId()).isEqualTo("api_collection_ask");
        assertThat(buildAgent.getAgentId()).isEqualTo("api_collection_build");

        List<String> buildToolNames = toolNames(
            configuration.buildToolCallbacks(
                securityContextRehydrator, apiCollectionToolCallbacksFactory, getApiCollectionToolCallback));

        assertThat(buildToolNames).containsExactlyInAnyOrder(
            "listApiCollections", "createApiCollection", "getApiCollection");
    }

    @Test
    void testAskAgentToolsAreReadOnly() {
        List<String> askToolNames = toolNames(
            configuration.askToolCallbacks(
                securityContextRehydrator, apiCollectionToolCallbacksFactory, getApiCollectionToolCallback));

        assertThat(askToolNames).containsExactly("listApiCollections", "getApiCollection");
    }

    @Test
    void testMcpContributorRegistersBothToolsFlat() {
        McpServerToolCallbackContributor contributor = configuration.apiCollectionFlatCrudMcpContributor(
            apiCollectionToolCallbacksFactory, mock(WorkspaceFacade.class));

        List<String> toolNames = toolNames(contributor.getToolCallbacks());

        assertThat(toolNames).containsExactlyInAnyOrder("listApiCollections", "createApiCollection");
    }

    @Test
    void testMcpContributorOnlyWrapsTheWorkspaceScopedListTool() {
        McpServerToolCallbackContributor contributor = configuration.apiCollectionFlatCrudMcpContributor(
            apiCollectionToolCallbacksFactory, mock(WorkspaceFacade.class));

        Map<String, ToolCallback> toolCallbacksByName = contributor.getToolCallbacks()
            .stream()
            .collect(
                Collectors.toMap(
                    toolCallback -> toolCallback.getToolDefinition()
                        .name(),
                    toolCallback -> toolCallback));

        assertThat(
            toolCallbacksByName.get("listApiCollections")
                .getToolDefinition()
                .inputSchema()).contains("workspaceId");
        assertThat(
            toolCallbacksByName.get("createApiCollection")
                .getToolDefinition()
                .inputSchema()).doesNotContain("workspaceId");
    }

    @Test
    void testPanelToolCallbacksRehydrateTheSecurityContext() {
        assertThat(configuration.askToolCallbacks(
            securityContextRehydrator, apiCollectionToolCallbacksFactory, getApiCollectionToolCallback))
                .isNotEmpty()
                .allMatch(RehydrateContextToolCallback.class::isInstance);

        assertThat(configuration.buildToolCallbacks(
            securityContextRehydrator, apiCollectionToolCallbacksFactory, getApiCollectionToolCallback))
                .isNotEmpty()
                .allMatch(RehydrateContextToolCallback.class::isInstance);
    }

    private static ApiCollectionAgentConfiguration createConfiguration() {
        ApiCollectionAgentConfiguration configuration = new ApiCollectionAgentConfiguration();

        setResourceField(configuration, "promptApiCollectionAskResource", "prompt_api_collection_ask.txt");
        setResourceField(configuration, "promptApiCollectionBuildResource", "prompt_api_collection_build.txt");

        return configuration;
    }

    private static void setResourceField(
        ApiCollectionAgentConfiguration configuration, String fieldName, String classpathResource) {

        try {
            Field field = ApiCollectionAgentConfiguration.class.getDeclaredField(fieldName);

            field.setAccessible(true);
            field.set(configuration, new ClassPathResource(classpathResource));
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private static List<String> toolNames(List<ToolCallback> toolCallbacks) {
        return toolCallbacks.stream()
            .map(toolCallback -> toolCallback.getToolDefinition()
                .name())
            .toList();
    }

    @SuppressWarnings("unchecked")
    private static <T> ObjectProvider<T> emptyProvider() {
        return mock(ObjectProvider.class);
    }
}
