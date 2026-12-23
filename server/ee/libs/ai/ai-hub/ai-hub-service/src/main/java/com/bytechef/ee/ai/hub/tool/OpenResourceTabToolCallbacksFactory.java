/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.tool;

import com.bytechef.ai.tool.artifact.ToolArtifactRecorder;
import com.bytechef.automation.ai.a2a.facade.A2aServerFacade;
import com.bytechef.automation.ai.mcp.facade.WorkspaceMcpServerFacade;
import com.bytechef.automation.assetfile.facade.AssetFileFacade;
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.dto.ProjectDeploymentDTO;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade;
import com.bytechef.automation.configuration.facade.ProjectFacade;
import com.bytechef.automation.datasync.dto.DataSyncDTO;
import com.bytechef.automation.datasync.facade.DataSyncFacade;
import com.bytechef.automation.knowledgebase.facade.WorkspaceKnowledgeBaseFacade;
import com.bytechef.automation.workflow.execution.facade.ProjectWorkflowExecutionFacade;
import com.bytechef.ee.ai.hub.config.ConditionalOnAiHub;
import com.bytechef.ee.ai.hub.domain.AiHubChatArtifactType;
import com.bytechef.ee.ai.hub.tool.OpenResourceTabToolCallback.ResourceTab;
import com.bytechef.ee.automation.apiplatform.configuration.dto.ApiCollectionDTO;
import com.bytechef.ee.automation.apiplatform.configuration.facade.ApiCollectionFacade;
import com.bytechef.ee.automation.app.domain.AppKind;
import com.bytechef.ee.automation.app.facade.AppFacade;
import com.bytechef.ee.platform.apiconnector.configuration.facade.ApiConnectorFacade;
import com.bytechef.ee.platform.component.rule.facade.ComponentRuleFacade;
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.platform.security.util.SecurityUtils;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnAiHub
public final class OpenResourceTabToolCallbacksFactory {

    private final List<ResourceTab> resourceTabs;

    @SuppressFBWarnings("EI")
    public OpenResourceTabToolCallbacksFactory(
        ObjectProvider<A2aServerFacade> a2aServerFacadeProvider,
        ObjectProvider<ApiCollectionFacade> apiCollectionFacadeProvider,
        ObjectProvider<ApiConnectorFacade> apiConnectorFacadeProvider,
        ObjectProvider<AppFacade> appFacadeProvider,
        ObjectProvider<AssetFileFacade> assetFileFacadeProvider,
        ObjectProvider<ComponentRuleFacade> componentRuleFacadeProvider,
        ObjectProvider<DataSyncFacade> dataSyncFacadeProvider,
        ObjectProvider<ProjectDeploymentFacade> projectDeploymentFacadeProvider,
        ObjectProvider<ProjectFacade> projectFacadeProvider,
        ObjectProvider<ProjectWorkflowExecutionFacade> projectWorkflowExecutionFacadeProvider,
        ObjectProvider<WorkspaceKnowledgeBaseFacade> workspaceKnowledgeBaseFacadeProvider,
        ObjectProvider<WorkspaceMcpServerFacade> workspaceMcpServerFacadeProvider) {

        this.resourceTabs = Stream
            .of(
                resourceTab(projectFacadeProvider, OpenResourceTabToolCallbacksFactory::projectResourceTab),
                resourceTab(
                    projectWorkflowExecutionFacadeProvider,
                    OpenResourceTabToolCallbacksFactory::workflowExecutionResourceTab),
                resourceTab(
                    projectDeploymentFacadeProvider, OpenResourceTabToolCallbacksFactory::projectDeploymentResourceTab),
                resourceTab(
                    apiCollectionFacadeProvider, OpenResourceTabToolCallbacksFactory::apiCollectionResourceTab),
                resourceTab(apiConnectorFacadeProvider, OpenResourceTabToolCallbacksFactory::apiConnectorResourceTab),
                resourceTab(appFacadeProvider, OpenResourceTabToolCallbacksFactory::byteChefAppResourceTab),
                resourceTab(
                    componentRuleFacadeProvider, OpenResourceTabToolCallbacksFactory::componentRuleResourceTab),
                resourceTab(a2aServerFacadeProvider, OpenResourceTabToolCallbacksFactory::a2aServerResourceTab),
                resourceTab(
                    workspaceMcpServerFacadeProvider, OpenResourceTabToolCallbacksFactory::mcpServerResourceTab),
                resourceTab(dataSyncFacadeProvider, OpenResourceTabToolCallbacksFactory::dataSyncResourceTab),
                resourceTab(
                    workspaceKnowledgeBaseFacadeProvider,
                    OpenResourceTabToolCallbacksFactory::knowledgeBaseResourceTab),
                resourceTab(assetFileFacadeProvider, OpenResourceTabToolCallbacksFactory::fileResourceTab))
            .flatMap(Function.identity())
            .toList();
    }

    public List<ToolCallback> getToolCallbacks(@Nullable ToolArtifactRecorder artifactRecorder) {
        return resourceTabs.stream()
            .<ToolCallback>map(resourceTab -> new OpenResourceTabToolCallback(resourceTab, artifactRecorder))
            .toList();
    }

    private static <T> Stream<ResourceTab> resourceTab(
        ObjectProvider<T> facadeProvider, Function<T, ResourceTab> resourceTabFunction) {

        return Stream.ofNullable(facadeProvider.getIfAvailable())
            .map(resourceTabFunction);
    }

    private static ResourceTab a2aServerResourceTab(A2aServerFacade a2aServerFacade) {
        return new ResourceTab(
            "openA2aServerTab", "a2aServerId", "A2A server",
            """
                Open an A2A server in the AI Hub resource panel so the user can see its projects, skills and connection
                details. Use the id returned from listA2aServers or getA2aServer - never invent ids.""",
            AiHubChatArtifactType.A2A_SERVER,
            (id, workspaceId, environmentId) -> a2aServerFacade.getWorkspaceA2aServers(workspaceId)
                .stream()
                .anyMatch(a2aServer -> Objects.equals(a2aServer.getId(), id)));
    }

    private static ResourceTab apiCollectionResourceTab(ApiCollectionFacade apiCollectionFacade) {
        return new ResourceTab(
            "openApiCollectionTab", "apiCollectionId", "API collection",
            """
                Open an API collection in the AI Hub resource panel so the user can see its endpoints. Use the id
                returned from createApiCollection or listApiCollections - never invent ids.""",
            AiHubChatArtifactType.API_COLLECTION,
            (id, workspaceId, environmentId) -> {
                ApiCollectionDTO apiCollection = apiCollectionFacade.getApiCollection(id);

                return isInWorkspace(apiCollection.project(), workspaceId);
            });
    }

    private static ResourceTab apiConnectorResourceTab(ApiConnectorFacade apiConnectorFacade) {
        return new ResourceTab(
            "openApiConnectorTab", "apiConnectorId", "API connector",
            """
                Open an API connector in the AI Hub resource panel so the user can see its endpoints and switch it on
                or off. Only an administrator can open one. Use the id returned from createApiConnector or
                listApiConnectors - never invent ids.""",
            AiHubChatArtifactType.API_CONNECTOR,
            (id, workspaceId, environmentId) -> SecurityUtils.hasCurrentUserThisAuthority(AuthorityConstants.ADMIN) &&
                apiConnectorFacade.getApiConnectors()
                    .stream()
                    .anyMatch(apiConnector -> Objects.equals(apiConnector.id(), id)));
    }

    private static ResourceTab byteChefAppResourceTab(AppFacade appFacade) {
        return new ResourceTab(
            "openByteChefAppTab", "appId", "App",
            """
                Open an app run by ByteChef in the AI Hub resource panel so the user can see and try its preview. Works
                only in the Development environment. Use the id returned from createByteChefApp, listByteChefApps or
                getByteChefApp - never invent ids.""",
            AiHubChatArtifactType.APP,
            (id, workspaceId, environmentId) -> appFacade.getApps(workspaceId)
                .stream()
                .anyMatch(app -> Objects.equals(app.id(), id) && app.kind() == AppKind.BYTECHEF),
            true);
    }

    private static ResourceTab componentRuleResourceTab(ComponentRuleFacade componentRuleFacade) {
        return new ResourceTab(
            "openComponentRuleTab", "componentRuleId", "Agent rule",
            """
                Open an agent rule in the AI Hub resource panel so the user can see its condition and action, and edit
                it. Only an administrator can open one. Use the id returned from createComponentRule or
                listComponentRules - never invent ids.""",
            AiHubChatArtifactType.COMPONENT_RULE,
            (id, workspaceId, environmentId) -> componentRuleFacade.getComponentRules(null, workspaceId)
                .stream()
                .anyMatch(componentRule -> Objects.equals(componentRule.getId(), id)));
    }

    private static ResourceTab dataSyncResourceTab(DataSyncFacade dataSyncFacade) {
        return new ResourceTab(
            "openDataSyncTab", "dataSyncId", "Data sync",
            """
                Open a data sync in the AI Hub resource panel so the user can see and change its source, destination,
                field mapping and trigger. Use the id returned from listDataSyncs or getDataSync - never invent
                ids.""",
            AiHubChatArtifactType.DATA_SYNC,
            (id, workspaceId, environmentId) -> dataSyncFacade.getDataSyncs(workspaceId)
                .stream()
                .map(DataSyncDTO::dataSync)
                .anyMatch(dataSync -> Objects.equals(dataSync.getId(), id)));
    }

    private static ResourceTab fileResourceTab(AssetFileFacade assetFileFacade) {
        return new ResourceTab(
            "openFileTab", "assetFileId", "File",
            """
                Open a workspace file in the AI Hub resource panel so the user can see its content. Use the id returned
                from listAssetFiles or from the tool that created the file - never invent ids.""",
            AiHubChatArtifactType.FILE,
            (id, workspaceId, environmentId) -> assetFileFacade.findByIdInWorkspace(id, workspaceId) != null);
    }

    private static ResourceTab knowledgeBaseResourceTab(WorkspaceKnowledgeBaseFacade workspaceKnowledgeBaseFacade) {
        return new ResourceTab(
            "openKnowledgeBaseTab", "knowledgeBaseId", "Knowledge base",
            """
                Open a knowledge base in the AI Hub resource panel so the user can see and search its documents. Use
                the id returned from createKnowledgeBase or listKnowledgeBases - never invent ids.""",
            AiHubChatArtifactType.KNOWLEDGE_BASE,
            (id, workspaceId, environmentId) -> workspaceKnowledgeBaseFacade
                .getWorkspaceKnowledgeBases(workspaceId, environmentId)
                .stream()
                .anyMatch(knowledgeBase -> Objects.equals(knowledgeBase.getId(), id)));
    }

    private static ResourceTab mcpServerResourceTab(WorkspaceMcpServerFacade workspaceMcpServerFacade) {
        return new ResourceTab(
            "openMcpServerTab", "mcpServerId", "MCP server",
            """
                Open an MCP server in the AI Hub resource panel so the user can see its tools and connection details.
                Use the id returned from listMcpServers - never invent ids.""",
            AiHubChatArtifactType.MCP_SERVER,
            (id, workspaceId, environmentId) -> workspaceMcpServerFacade.getWorkspaceMcpServers(workspaceId)
                .stream()
                .anyMatch(mcpServer -> Objects.equals(mcpServer.getId(), id)));
    }

    private static ResourceTab projectDeploymentResourceTab(ProjectDeploymentFacade projectDeploymentFacade) {
        return new ResourceTab(
            "openProjectDeploymentTab", "projectDeploymentId", "Project deployment",
            """
                Open a project deployment in the AI Hub resource panel so the user can see its workflows and whether
                they are enabled. Use the id returned from createProjectDeployment or listProjectDeployments - never
                invent ids.""",
            AiHubChatArtifactType.PROJECT_DEPLOYMENT,
            (id, workspaceId, environmentId) -> {
                ProjectDeploymentDTO projectDeployment = projectDeploymentFacade.getProjectDeployment(id);

                return isInWorkspace(projectDeployment.project(), workspaceId);
            });
    }

    private static ResourceTab projectResourceTab(ProjectFacade projectFacade) {
        return new ResourceTab(
            "openProjectTab", "projectId", "Project",
            """
                Open a project in the AI Hub resource panel so the user can see its version and its workflows, and open
                any of them. Works only in the Development environment. Use the id returned from createProject or
                listProjects - never invent ids.""",
            AiHubChatArtifactType.PROJECT,
            (id, workspaceId, environmentId) -> projectFacade
                .getWorkspaceProjects(null, null, false, null, null, null, workspaceId)
                .stream()
                .anyMatch(project -> Objects.equals(project.id(), id)),
            true);
    }

    private static ResourceTab workflowExecutionResourceTab(
        ProjectWorkflowExecutionFacade projectWorkflowExecutionFacade) {

        return new ResourceTab(
            "openWorkflowExecutionTab", "workflowExecutionId", "Workflow execution",
            """
                Open a workflow execution in the AI Hub resource panel so the user can see every task with its input,
                output and error. Use the id returned from listWorkflowExecutions or getWorkflowExecution - never
                invent ids. An entry without an id is a trigger that failed before a run started; there is nothing to
                open for it.""",
            AiHubChatArtifactType.WORKFLOW_EXECUTION,
            (id, workspaceId, environmentId) -> projectWorkflowExecutionFacade.getWorkspaceWorkflowExecution(
                workspaceId, environmentId, id) != null);
    }

    private static boolean isInWorkspace(@Nullable Project project, long workspaceId) {
        return project != null && Objects.equals(project.getWorkspaceId(), workspaceId);
    }
}
