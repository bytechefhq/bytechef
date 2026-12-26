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
import com.bytechef.automation.ai.mcp.facade.WorkspaceMcpServerFacade;
import com.bytechef.automation.assetfile.domain.AssetFile;
import com.bytechef.automation.assetfile.exception.AssetFileNotFoundException;
import com.bytechef.automation.assetfile.facade.AssetFileFacade;
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.dto.ProjectDTO;
import com.bytechef.automation.configuration.dto.ProjectDeploymentDTO;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade;
import com.bytechef.automation.configuration.facade.ProjectFacade;
import com.bytechef.automation.datasync.domain.DataSync;
import com.bytechef.automation.datasync.dto.DataSyncDTO;
import com.bytechef.automation.datasync.facade.DataSyncFacade;
import com.bytechef.automation.knowledgebase.facade.WorkspaceKnowledgeBaseFacade;
import com.bytechef.automation.workflow.execution.dto.WorkflowExecutionDTO;
import com.bytechef.automation.workflow.execution.exception.ProjectWorkflowExecutionErrorType;
import com.bytechef.automation.workflow.execution.facade.ProjectWorkflowExecutionFacade;
import com.bytechef.ee.automation.apiplatform.configuration.dto.ApiCollectionDTO;
import com.bytechef.ee.automation.apiplatform.configuration.facade.ApiCollectionFacade;
import com.bytechef.ee.automation.app.domain.AppKind;
import com.bytechef.ee.automation.app.dto.AppDTO;
import com.bytechef.ee.automation.app.facade.AppFacade;
import com.bytechef.ee.platform.apiconnector.configuration.dto.ApiConnectorDTO;
import com.bytechef.ee.platform.apiconnector.configuration.facade.ApiConnectorFacade;
import com.bytechef.ee.platform.component.rule.domain.ComponentRule;
import com.bytechef.ee.platform.component.rule.facade.ComponentRuleFacade;
import com.bytechef.exception.NotFoundException;
import com.bytechef.platform.knowledgebase.domain.KnowledgeBase;
import com.bytechef.platform.mcp.domain.McpServer;
import com.bytechef.platform.security.constant.AuthorityConstants;
import java.util.List;
import java.util.NoSuchElementException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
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

    private static final ToolContext TOOL_CONTEXT = toolContext(ENVIRONMENT_ID);
    private static final ToolContext DEVELOPMENT_TOOL_CONTEXT = toolContext(0L);

    private final A2aServerFacade a2aServerFacade = mock(A2aServerFacade.class);
    private final ApiCollectionFacade apiCollectionFacade = mock(ApiCollectionFacade.class);
    private final ApiConnectorFacade apiConnectorFacade = mock(ApiConnectorFacade.class);
    private final AppFacade appFacade = mock(AppFacade.class);
    private final ToolArtifactRecorder artifactRecorder = mock(ToolArtifactRecorder.class);
    private final AssetFileFacade assetFileFacade = mock(AssetFileFacade.class);
    private final ComponentRuleFacade componentRuleFacade = mock(ComponentRuleFacade.class);
    private final DataSyncFacade dataSyncFacade = mock(DataSyncFacade.class);
    private final JsonMapper jsonMapper = new JsonMapper();
    private final ProjectDeploymentFacade projectDeploymentFacade = mock(ProjectDeploymentFacade.class);
    private final ProjectFacade projectFacade = mock(ProjectFacade.class);
    private final ProjectWorkflowExecutionFacade projectWorkflowExecutionFacade =
        mock(ProjectWorkflowExecutionFacade.class);
    private final WorkspaceKnowledgeBaseFacade workspaceKnowledgeBaseFacade = mock(WorkspaceKnowledgeBaseFacade.class);
    private final WorkspaceMcpServerFacade workspaceMcpServerFacade = mock(WorkspaceMcpServerFacade.class);

    private final OpenResourceTabToolCallbacksFactory openResourceTabToolCallbacksFactory =
        new OpenResourceTabToolCallbacksFactory(
            provider(A2aServerFacade.class, a2aServerFacade),
            provider(ApiCollectionFacade.class, apiCollectionFacade),
            provider(ApiConnectorFacade.class, apiConnectorFacade),
            provider(AppFacade.class, appFacade),
            provider(AssetFileFacade.class, assetFileFacade),
            provider(ComponentRuleFacade.class, componentRuleFacade),
            provider(DataSyncFacade.class, dataSyncFacade),
            provider(ProjectDeploymentFacade.class, projectDeploymentFacade),
            provider(ProjectFacade.class, projectFacade),
            provider(ProjectWorkflowExecutionFacade.class, projectWorkflowExecutionFacade),
            provider(WorkspaceKnowledgeBaseFacade.class, workspaceKnowledgeBaseFacade),
            provider(WorkspaceMcpServerFacade.class, workspaceMcpServerFacade));

    @BeforeEach
    void beforeEach() {
        A2aServer a2aServer = mock(A2aServer.class);
        ApiCollectionDTO apiCollection = apiCollection(WORKSPACE_ID);
        ApiCollectionDTO otherWorkspaceApiCollection = apiCollection(8L);
        ApiConnectorDTO apiConnector = mock(ApiConnectorDTO.class);
        ComponentRule componentRule = mock(ComponentRule.class);
        DataSync dataSync = mock(DataSync.class);
        DataSyncDTO dataSyncDTO = mock(DataSyncDTO.class);
        KnowledgeBase knowledgeBase = mock(KnowledgeBase.class);
        McpServer mcpServer = mock(McpServer.class);
        ProjectDeploymentDTO projectDeployment = projectDeployment(WORKSPACE_ID);
        ProjectDeploymentDTO otherWorkspaceProjectDeployment = projectDeployment(8L);

        when(a2aServer.getId()).thenReturn(12L);
        when(apiConnector.id()).thenReturn(12L);
        when(componentRule.getId()).thenReturn(12L);
        when(dataSync.getId()).thenReturn(12L);
        when(dataSyncDTO.dataSync()).thenReturn(dataSync);
        when(knowledgeBase.getId()).thenReturn(12L);
        when(mcpServer.getId()).thenReturn(12L);

        when(a2aServerFacade.getWorkspaceA2aServers(WORKSPACE_ID)).thenReturn(List.of(a2aServer));
        when(apiCollectionFacade.getApiCollection(12L)).thenReturn(apiCollection);
        when(apiCollectionFacade.getApiCollection(13L)).thenReturn(otherWorkspaceApiCollection);
        when(apiCollectionFacade.getApiCollection(14L)).thenThrow(new NoSuchElementException("missing"));
        when(apiConnectorFacade.getApiConnectors()).thenReturn(List.of(apiConnector));
        when(assetFileFacade.findByIdInWorkspace(12L, WORKSPACE_ID)).thenReturn(mock(AssetFile.class));
        when(assetFileFacade.findByIdInWorkspace(13L, WORKSPACE_ID)).thenThrow(new AccessDeniedException("denied"));
        when(assetFileFacade.findByIdInWorkspace(14L, WORKSPACE_ID)).thenThrow(
            new AssetFileNotFoundException("missing"));
        when(componentRuleFacade.getComponentRules(null, WORKSPACE_ID)).thenReturn(List.of(componentRule));
        when(dataSyncFacade.getDataSyncs(WORKSPACE_ID)).thenReturn(List.of(dataSyncDTO));
        when(projectDeploymentFacade.getProjectDeployment(12L)).thenReturn(projectDeployment);
        when(projectDeploymentFacade.getProjectDeployment(13L)).thenReturn(otherWorkspaceProjectDeployment);
        when(projectDeploymentFacade.getProjectDeployment(14L)).thenThrow(new NoSuchElementException("missing"));
        when(projectWorkflowExecutionFacade.getWorkspaceWorkflowExecution(WORKSPACE_ID, ENVIRONMENT_ID, 12L))
            .thenReturn(mock(WorkflowExecutionDTO.class));
        when(projectWorkflowExecutionFacade.getWorkspaceWorkflowExecution(WORKSPACE_ID, ENVIRONMENT_ID, 13L))
            .thenThrow(new AccessDeniedException("denied"));
        when(projectWorkflowExecutionFacade.getWorkspaceWorkflowExecution(WORKSPACE_ID, ENVIRONMENT_ID, 14L))
            .thenThrow(
                new NotFoundException("missing", ProjectWorkflowExecutionErrorType.GET_WORKFLOW_EXECUTION));
        when(workspaceKnowledgeBaseFacade.getWorkspaceKnowledgeBases(WORKSPACE_ID, ENVIRONMENT_ID))
            .thenReturn(List.of(knowledgeBase));
        when(workspaceMcpServerFacade.getWorkspaceMcpServers(WORKSPACE_ID)).thenReturn(List.of(mcpServer));

        authenticate(AuthorityConstants.ADMIN);
    }

    @AfterEach
    void afterEach() {
        SecurityContextHolder.clearContext();
    }

    @ParameterizedTest
    @CsvSource({
        "openA2aServerTab, a2aServerId, A2A_SERVER",
        "openApiCollectionTab, apiCollectionId, API_COLLECTION",
        "openApiConnectorTab, apiConnectorId, API_CONNECTOR",
        "openComponentRuleTab, componentRuleId, COMPONENT_RULE",
        "openDataSyncTab, dataSyncId, DATA_SYNC",
        "openFileTab, assetFileId, FILE",
        "openKnowledgeBaseTab, knowledgeBaseId, KNOWLEDGE_BASE",
        "openMcpServerTab, mcpServerId, MCP_SERVER",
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
        "openA2aServerTab, a2aServerId", "openApiCollectionTab, apiCollectionId",
        "openApiConnectorTab, apiConnectorId", "openComponentRuleTab, componentRuleId", "openFileTab, assetFileId",
        "openKnowledgeBaseTab, knowledgeBaseId", "openProjectDeploymentTab, projectDeploymentId",
        "openWorkflowExecutionTab, workflowExecutionId"
    })
    void testCallRefusesAHiddenMissingOrMalformedResource(String toolName, String idName) {
        assertErrorWithoutRecord(
            toolName, "{\"%s\":\"13\",\"name\":\"Hidden\"}".formatted(idName), "13 was not found");
        assertErrorWithoutRecord(
            toolName, "{\"%s\":\"14\",\"name\":\"Missing\"}".formatted(idName), "14 was not found");
        assertErrorWithoutRecord(
            toolName, "{\"%s\":\"abc\",\"name\":\"Malformed\"}".formatted(idName), idName + " must be a number");
        assertErrorWithoutRecord(toolName, "{\"name\":\"No id\"}", idName + " is required");
        assertErrorWithoutRecord(toolName, "{\"%s\":\"12\"}".formatted(idName), "name is required");
        assertErrorWithoutRecord(toolName, "not-json", "");
    }

    @Test
    void testCallRefusesAnApiConnectorForAUserWhoIsNotAnAdministrator() {
        authenticate(AuthorityConstants.USER);

        assertErrorWithoutRecord(
            "openApiConnectorTab", "{\"apiConnectorId\":\"12\",\"name\":\"Orders\"}", "12 was not found");
    }

    @Test
    void testCallRefusesAnAgentRuleTheUserMayNotRead() {
        when(componentRuleFacade.getComponentRules(null, WORKSPACE_ID)).thenThrow(new AccessDeniedException("denied"));

        assertErrorWithoutRecord(
            "openComponentRuleTab", "{\"componentRuleId\":\"12\",\"name\":\"Slack\"}", "12 was not found");
    }

    @Test
    void testCallOpensAProjectInDevelopment() {
        mockWorkspaceProject(12L);

        ToolCallback toolCallback = toolCallback("openProjectTab", artifactRecorder);

        JsonNode resultJsonNode = jsonMapper.readTree(
            toolCallback.call("{\"projectId\":\"12\",\"name\":\"Orders\"}", DEVELOPMENT_TOOL_CONTEXT));

        assertThat(resultJsonNode.get("opened")
            .asBoolean()).isTrue();
        assertThat(resultJsonNode.get("projectId")
            .asString()).isEqualTo("12");

        verify(artifactRecorder).recordReference("thread-9", 42L, "PROJECT", "12", "Orders");
    }

    @Test
    void testCallRefusesAProjectTheWorkspaceDoesNotList() {
        mockWorkspaceProject(12L);

        ToolCallback toolCallback = toolCallback("openProjectTab", artifactRecorder);

        JsonNode resultJsonNode = jsonMapper.readTree(
            toolCallback.call("{\"projectId\":\"13\",\"name\":\"Hidden\"}", DEVELOPMENT_TOOL_CONTEXT));

        assertThat(resultJsonNode.get("error")
            .asString()).contains("13 was not found");

        verifyNoInteractions(artifactRecorder);
    }

    @Test
    void testCallPointsToTheDeploymentForAProjectOutsideDevelopment() {
        assertErrorWithoutRecord(
            "openProjectTab", "{\"projectId\":\"12\",\"name\":\"Orders\"}", "openProjectDeploymentTab");

        verifyNoInteractions(projectFacade);
    }

    @Test
    void testCallOpensAnAppInDevelopment() {
        mockWorkspaceApps();

        JsonNode resultJsonNode = callInDevelopment("openByteChefAppTab", "{\"appId\":\"12\",\"name\":\"Orders\"}");

        assertThat(resultJsonNode.get("opened")
            .asBoolean()).isTrue();
        assertThat(resultJsonNode.get("appId")
            .asString()).isEqualTo("12");
        assertThat(resultJsonNode.get("name")
            .asString()).isEqualTo("Orders");

        verify(artifactRecorder).recordReference("thread-9", 42L, "APP", "12", "Orders");
    }

    @Test
    void testCallAnswersTheSameForAStandaloneAForeignAndAnUnknownApp() {
        mockWorkspaceApps();

        for (long appId : List.of(13L, 14L, 15L)) {
            JsonNode resultJsonNode = callInDevelopment(
                "openByteChefAppTab", "{\"appId\":\"%s\",\"name\":\"Orders\"}".formatted(appId));

            assertThat(resultJsonNode.has("opened")).isFalse();
            assertThat(resultJsonNode.get("error")
                .asString()).isEqualTo("App %s was not found. Check the id.".formatted(appId));
        }

        verifyNoInteractions(artifactRecorder);
    }

    @Test
    void testCallRefusesAnAppTheUserMayNotSee() {
        when(appFacade.getApps(WORKSPACE_ID)).thenThrow(new AccessDeniedException("denied"));

        JsonNode resultJsonNode = callInDevelopment("openByteChefAppTab", "{\"appId\":\"12\",\"name\":\"Orders\"}");

        assertThat(resultJsonNode.get("error")
            .asString()).isEqualTo("App 12 was not found. Check the id.");

        verifyNoInteractions(artifactRecorder);
    }

    @ParameterizedTest
    @ValueSource(longs = {
        1L, 2L
    })
    void testCallRefusesAnAppOutsideDevelopment(long environmentId) {
        mockWorkspaceApps();

        ToolCallback toolCallback = toolCallback("openByteChefAppTab", artifactRecorder);

        JsonNode resultJsonNode = jsonMapper.readTree(
            toolCallback.call("{\"appId\":\"12\",\"name\":\"Orders\"}", toolContext(environmentId)));

        assertThat(resultJsonNode.has("opened")).isFalse();
        assertThat(resultJsonNode.get("error")
            .asString()).contains("Apps can be opened only in the Development environment");

        verifyNoInteractions(appFacade, artifactRecorder);
    }

    @Test
    void testCallDoesNotReportAnInternalFailureAsNotFound() {
        when(projectDeploymentFacade.getProjectDeployment(15L)).thenThrow(new IllegalArgumentException("broken"));

        JsonNode resultJsonNode = call(
            "openProjectDeploymentTab", "{\"projectDeploymentId\":\"15\",\"name\":\"Broken\"}");

        assertThat(resultJsonNode.get("error")
            .asString()).doesNotContain("was not found");

        verifyNoInteractions(artifactRecorder);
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
            provider(ApiConnectorFacade.class, null), provider(AppFacade.class, null),
            provider(AssetFileFacade.class, null), provider(ComponentRuleFacade.class, null),
            provider(DataSyncFacade.class, null),
            provider(ProjectDeploymentFacade.class, projectDeploymentFacade),
            provider(ProjectFacade.class, null), provider(ProjectWorkflowExecutionFacade.class, null),
            provider(WorkspaceKnowledgeBaseFacade.class, null), provider(WorkspaceMcpServerFacade.class, null));

        assertThat(onlyDeploymentsFactory.getToolCallbacks(null))
            .extracting(OpenResourceTabToolCallbackTest::toolName)
            .containsExactly("openProjectDeploymentTab");
    }

    private static AppDTO app(long appId, AppKind kind) {
        AppDTO app = mock(AppDTO.class);

        when(app.id()).thenReturn(appId);
        when(app.kind()).thenReturn(kind);

        return app;
    }

    private static ApiCollectionDTO apiCollection(long workspaceId) {
        ApiCollectionDTO apiCollection = mock(ApiCollectionDTO.class);
        Project project = project(workspaceId);

        when(apiCollection.project()).thenReturn(project);

        return apiCollection;
    }

    private void assertErrorWithoutRecord(String toolName, String toolInput, String expectedError) {
        JsonNode resultJsonNode = call(toolName, toolInput);

        assertThat(resultJsonNode.get("error")
            .asString()).contains(expectedError);
        assertThat(resultJsonNode.has("opened")).isFalse();

        verify(artifactRecorder, never()).recordReference(anyString(), any(), anyString(), anyString(), anyString());
    }

    private static void authenticate(String authority) {
        SecurityContext securityContext = SecurityContextHolder.createEmptyContext();

        securityContext.setAuthentication(new TestingAuthenticationToken("login", "", authority));

        SecurityContextHolder.setContext(securityContext);
    }

    private JsonNode call(String toolName, String toolInput) {
        ToolCallback toolCallback = toolCallback(toolName, artifactRecorder);

        return jsonMapper.readTree(toolCallback.call(toolInput, TOOL_CONTEXT));
    }

    private JsonNode callInDevelopment(String toolName, String toolInput) {
        ToolCallback toolCallback = toolCallback(toolName, artifactRecorder);

        return jsonMapper.readTree(toolCallback.call(toolInput, DEVELOPMENT_TOOL_CONTEXT));
    }

    private void mockWorkspaceApps() {
        AppDTO byteChefApp = app(12L, AppKind.BYTECHEF);
        AppDTO standaloneApp = app(13L, AppKind.STANDALONE);
        AppDTO otherWorkspaceApp = app(14L, AppKind.BYTECHEF);

        when(appFacade.getApps(WORKSPACE_ID)).thenReturn(List.of(byteChefApp, standaloneApp));
        when(appFacade.getApps(8L)).thenReturn(List.of(otherWorkspaceApp));
    }

    private void mockWorkspaceProject(long projectId) {
        ProjectDTO projectDTO = mock(ProjectDTO.class);

        when(projectDTO.id()).thenReturn(projectId);
        when(projectFacade.getWorkspaceProjects(null, null, false, null, null, null, WORKSPACE_ID))
            .thenReturn(List.of(projectDTO));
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

    private static ToolContext toolContext(long environmentId) {
        return new ToolContext(
            AgentToolInvocationContext.builder()
                .workspaceId(WORKSPACE_ID)
                .userId(42L)
                .environmentId(environmentId)
                .conversationId("thread-9")
                .build()
                .toToolContext());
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
