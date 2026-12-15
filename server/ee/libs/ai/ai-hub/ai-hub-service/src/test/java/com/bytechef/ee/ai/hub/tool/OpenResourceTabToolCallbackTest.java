/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.tool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.ai.tool.artifact.ToolArtifactRecorder;
import com.bytechef.ai.tool.context.AgentToolInvocationContext;
import com.bytechef.automation.ai.a2a.domain.A2aServer;
import com.bytechef.automation.ai.a2a.facade.A2aServerFacade;
import com.bytechef.automation.assetfile.domain.AssetFile;
import com.bytechef.automation.assetfile.exception.AssetFileNotFoundException;
import com.bytechef.automation.assetfile.facade.AssetFileFacade;
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.dto.ProjectDeploymentDTO;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade;
import com.bytechef.automation.knowledgebase.facade.WorkspaceKnowledgeBaseFacade;
import com.bytechef.automation.workflow.execution.dto.WorkflowExecutionDTO;
import com.bytechef.automation.workflow.execution.facade.ProjectWorkflowExecutionFacade;
import com.bytechef.ee.automation.apiplatform.configuration.dto.ApiCollectionDTO;
import com.bytechef.ee.automation.apiplatform.configuration.facade.ApiCollectionFacade;
import com.bytechef.platform.knowledgebase.domain.KnowledgeBase;
import java.util.List;
import java.util.NoSuchElementException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.security.access.AccessDeniedException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
final class OpenResourceTabToolCallbackTest {

    private static final long ENVIRONMENT_ID = 2L;
    private static final long WORKSPACE_ID = 7L;

    private static final ToolContext TOOL_CONTEXT = new ToolContext(
        new AgentToolInvocationContext(WORKSPACE_ID, 42L, ENVIRONMENT_ID, "thread-9", null).toToolContext());

    private final A2aServerFacade a2aServerFacade = mock(A2aServerFacade.class);
    private final ApiCollectionFacade apiCollectionFacade = mock(ApiCollectionFacade.class);
    private final ToolArtifactRecorder artifactRecorder = mock(ToolArtifactRecorder.class);
    private final AssetFileFacade assetFileFacade = mock(AssetFileFacade.class);
    private final JsonMapper jsonMapper = new JsonMapper();
    private final ProjectDeploymentFacade projectDeploymentFacade = mock(ProjectDeploymentFacade.class);
    private final ProjectWorkflowExecutionFacade projectWorkflowExecutionFacade =
        mock(ProjectWorkflowExecutionFacade.class);
    private final WorkspaceKnowledgeBaseFacade workspaceKnowledgeBaseFacade = mock(WorkspaceKnowledgeBaseFacade.class);

    private final OpenResourceTabToolCallbacksFactory openResourceTabToolCallbacksFactory =
        new OpenResourceTabToolCallbacksFactory(
            provider(A2aServerFacade.class, a2aServerFacade),
            provider(ApiCollectionFacade.class, apiCollectionFacade),
            provider(AssetFileFacade.class, assetFileFacade),
            provider(ProjectDeploymentFacade.class, projectDeploymentFacade),
            provider(ProjectWorkflowExecutionFacade.class, projectWorkflowExecutionFacade),
            provider(WorkspaceKnowledgeBaseFacade.class, workspaceKnowledgeBaseFacade));

    @BeforeEach
    void beforeEach() {
        A2aServer a2aServer = mock(A2aServer.class);
        ApiCollectionDTO apiCollection = apiCollection(WORKSPACE_ID);
        ApiCollectionDTO otherWorkspaceApiCollection = apiCollection(8L);
        KnowledgeBase knowledgeBase = mock(KnowledgeBase.class);
        ProjectDeploymentDTO projectDeployment = projectDeployment(WORKSPACE_ID);
        ProjectDeploymentDTO otherWorkspaceProjectDeployment = projectDeployment(8L);

        when(a2aServer.getId()).thenReturn(12L);
        when(knowledgeBase.getId()).thenReturn(12L);

        when(a2aServerFacade.getWorkspaceA2aServers(WORKSPACE_ID)).thenReturn(List.of(a2aServer));
        when(apiCollectionFacade.getApiCollection(12L)).thenReturn(apiCollection);
        when(apiCollectionFacade.getApiCollection(13L)).thenReturn(otherWorkspaceApiCollection);
        when(apiCollectionFacade.getApiCollection(14L)).thenThrow(new NoSuchElementException("missing"));
        when(assetFileFacade.findByIdInWorkspace(12L, WORKSPACE_ID)).thenReturn(mock(AssetFile.class));
        when(assetFileFacade.findByIdInWorkspace(13L, WORKSPACE_ID)).thenThrow(new AccessDeniedException("denied"));
        when(assetFileFacade.findByIdInWorkspace(14L, WORKSPACE_ID)).thenThrow(
            new AssetFileNotFoundException("missing"));
        when(projectDeploymentFacade.getProjectDeployment(12L)).thenReturn(projectDeployment);
        when(projectDeploymentFacade.getProjectDeployment(13L)).thenReturn(otherWorkspaceProjectDeployment);
        when(projectDeploymentFacade.getProjectDeployment(14L)).thenThrow(new NoSuchElementException("missing"));
        when(projectWorkflowExecutionFacade.getWorkspaceWorkflowExecution(WORKSPACE_ID, ENVIRONMENT_ID, 12L))
            .thenReturn(mock(WorkflowExecutionDTO.class));
        when(projectWorkflowExecutionFacade.getWorkspaceWorkflowExecution(WORKSPACE_ID, ENVIRONMENT_ID, 13L))
            .thenThrow(new AccessDeniedException("denied"));
        when(workspaceKnowledgeBaseFacade.getWorkspaceKnowledgeBases(WORKSPACE_ID, ENVIRONMENT_ID))
            .thenReturn(List.of(knowledgeBase));
    }

    @ParameterizedTest
    @CsvSource({
        "openA2aServerTab, a2aServerId, A2A_SERVER",
        "openApiCollectionTab, apiCollectionId, API_COLLECTION",
        "openFileTab, assetFileId, FILE",
        "openKnowledgeBaseTab, knowledgeBaseId, KNOWLEDGE_BASE",
        "openProjectDeploymentTab, projectDeploymentId, PROJECT_DEPLOYMENT",
        "openWorkflowExecutionTab, workflowExecutionId, WORKFLOW_EXECUTION"
    })
    void testCallOpensAVisibleResourceAndRecordsItsReference(String toolName, String idName, String artifactType) {
        JsonNode resultJsonNode = call(toolName, "{\"%s\":\"12\",\"name\":\"Orders\"}".formatted(idName));

        assertThat(resultJsonNode.get("opened")
            .asBoolean()).isTrue();
        assertThat(resultJsonNode.get(idName)
            .asString()).isEqualTo("12");
        assertThat(resultJsonNode.get("name")
            .asString()).isEqualTo("Orders");

        verify(artifactRecorder).recordReference("thread-9", 42L, artifactType, "12", "Orders");
    }

    @ParameterizedTest
    @CsvSource({
        "openA2aServerTab, a2aServerId", "openApiCollectionTab, apiCollectionId", "openFileTab, assetFileId",
        "openKnowledgeBaseTab, knowledgeBaseId", "openProjectDeploymentTab, projectDeploymentId",
        "openWorkflowExecutionTab, workflowExecutionId"
    })
    void testCallRefusesAHiddenMissingOrMalformedResource(String toolName, String idName) {
        assertErrorWithoutRecord(toolName, "{\"%s\":\"13\",\"name\":\"Hidden\"}".formatted(idName));
        assertErrorWithoutRecord(toolName, "{\"%s\":\"14\",\"name\":\"Missing\"}".formatted(idName));
        assertErrorWithoutRecord(toolName, "{\"%s\":\"abc\",\"name\":\"Malformed\"}".formatted(idName));
        assertErrorWithoutRecord(toolName, "{\"name\":\"No id\"}");
        assertErrorWithoutRecord(toolName, "{\"%s\":\"12\"}".formatted(idName));
        assertErrorWithoutRecord(toolName, "not-json");
    }

    @Test
    void testCallNeedsAWorkspace() {
        ToolCallback toolCallback = toolCallback("openProjectDeploymentTab", artifactRecorder);

        JsonNode resultJsonNode = jsonMapper.readTree(
            toolCallback.call("{\"projectDeploymentId\":\"12\",\"name\":\"Orders\"}"));

        assertThat(resultJsonNode.has("error")).isTrue();

        verifyNoInteractions(artifactRecorder, projectDeploymentFacade);
    }

    @Test
    void testCallOpensWithoutARecorder() {
        ToolCallback toolCallback = toolCallback("openFileTab", null);

        JsonNode resultJsonNode = jsonMapper.readTree(
            toolCallback.call("{\"assetFileId\":\"12\",\"name\":\"report.md\"}", TOOL_CONTEXT));

        assertThat(resultJsonNode.get("opened")
            .asBoolean()).isTrue();
    }

    @Test
    void testInputSchemaNamesTheId() {
        ToolCallback toolCallback = toolCallback("openKnowledgeBaseTab", null);

        ToolDefinition toolDefinition = toolCallback.getToolDefinition();

        JsonNode schemaJsonNode = jsonMapper.readTree(toolDefinition.inputSchema());

        assertThat(schemaJsonNode.at("/properties/knowledgeBaseId/description")
            .asString()).isEqualTo("Knowledge base id");
        assertThat(schemaJsonNode.at("/required/0")
            .asString()).isEqualTo("knowledgeBaseId");
    }

    @Test
    void testToolsAreOfferedOnlyForAvailableFacades() {
        OpenResourceTabToolCallbacksFactory onlyDeploymentsFactory = new OpenResourceTabToolCallbacksFactory(
            provider(A2aServerFacade.class, null), provider(ApiCollectionFacade.class, null),
            provider(AssetFileFacade.class, null), provider(ProjectDeploymentFacade.class, projectDeploymentFacade),
            provider(ProjectWorkflowExecutionFacade.class, null), provider(WorkspaceKnowledgeBaseFacade.class, null));

        assertThat(onlyDeploymentsFactory.getToolCallbacks(null))
            .extracting(OpenResourceTabToolCallbackTest::toolName)
            .containsExactly("openProjectDeploymentTab");
    }

    private static ApiCollectionDTO apiCollection(long workspaceId) {
        ApiCollectionDTO apiCollection = mock(ApiCollectionDTO.class);
        Project project = project(workspaceId);

        when(apiCollection.project()).thenReturn(project);

        return apiCollection;
    }

    private void assertErrorWithoutRecord(String toolName, String toolInput) {
        JsonNode resultJsonNode = call(toolName, toolInput);

        assertThat(resultJsonNode.has("error")).isTrue();
        assertThat(resultJsonNode.has("opened")).isFalse();

        verify(artifactRecorder, never()).recordReference(anyString(), any(), anyString(), anyString(), anyString());
    }

    private JsonNode call(String toolName, String toolInput) {
        ToolCallback toolCallback = toolCallback(toolName, artifactRecorder);

        return jsonMapper.readTree(toolCallback.call(toolInput, TOOL_CONTEXT));
    }

    private static Project project(long workspaceId) {
        Project project = mock(Project.class);

        when(project.getWorkspaceId()).thenReturn(workspaceId);

        return project;
    }

    private static ProjectDeploymentDTO projectDeployment(long workspaceId) {
        ProjectDeploymentDTO projectDeployment = mock(ProjectDeploymentDTO.class);
        Project project = project(workspaceId);

        when(projectDeployment.project()).thenReturn(project);

        return projectDeployment;
    }

    private static <T> ObjectProvider<T> provider(Class<T> beanClass, T bean) {
        StaticListableBeanFactory beanFactory = new StaticListableBeanFactory();

        if (bean != null) {
            beanFactory.addBean(beanClass.getSimpleName(), bean);
        }

        return beanFactory.getBeanProvider(beanClass);
    }

    private ToolCallback toolCallback(String toolName, ToolArtifactRecorder toolArtifactRecorder) {
        return openResourceTabToolCallbacksFactory.getToolCallbacks(toolArtifactRecorder)
            .stream()
            .filter(toolCallback -> toolName.equals(toolName(toolCallback)))
            .findFirst()
            .orElseThrow();
    }

    private static String toolName(ToolCallback toolCallback) {
        ToolDefinition toolDefinition = toolCallback.getToolDefinition();

        return toolDefinition.name();
    }
}
