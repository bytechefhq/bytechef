/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.ee.automation.configuration.facade.CustomRoleFacade;
import com.bytechef.platform.configuration.domain.Environment;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.prepost.PreAuthorize;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class PreAuthorizeAnnotationTest {

    @Test
    void testServiceImplementationsCarryNoAuthorizationChecks() throws Exception {
        for (String className : new String[] {
            "com.bytechef.automation.configuration.service.ProjectDeploymentServiceImpl",
            "com.bytechef.automation.configuration.service.ProjectServiceImpl",
            "com.bytechef.automation.configuration.service.ProjectWorkflowServiceImpl",
            "com.bytechef.ee.automation.configuration.service.CustomRoleServiceImpl",
            "com.bytechef.ee.automation.configuration.service.EmbeddedUserServiceImpl",
            "com.bytechef.ee.automation.configuration.service.ProjectGitConfigurationServiceImpl",
            "com.bytechef.ee.automation.configuration.service.ScimGroupWorkspaceRoleServiceImpl",
            "com.bytechef.ee.automation.configuration.service.WorkspaceServiceImpl",
            "com.bytechef.ee.automation.configuration.service.WorkspaceUserServiceImpl"
        }) {
            Class<?> clazz = Class.forName(className);

            for (Method method : clazz.getDeclaredMethods()) {
                assertThat(method.isAnnotationPresent(PreAuthorize.class))
                    .as(clazz.getSimpleName() + "." + method.getName() + " must not carry @PreAuthorize")
                    .isFalse();
            }
        }
    }

    @Test
    void testEePermissionServiceMyScopeReadsRequireAuthentication() throws Exception {
        // getMyWorkspaceScopes / getMyWorkspaceRole replaced the deleted getMyProjectScopes lookup. Both are
        // self-scoped reads gated only by isAuthenticated() — they expose the caller's own membership, so no
        // workspace-admin check is required, but an unauthenticated caller must not reach them.
        Class<?> clazz = Class.forName(
            "com.bytechef.ee.automation.configuration.service.PermissionServiceImpl");

        assertEveryPublicOverloadIsGated(clazz, "getMyWorkspaceScopes", "isAuthenticated()");
        assertEveryPublicOverloadIsGated(clazz, "getMyWorkspaceRole", "isAuthenticated()");
    }

    @Test
    void testWorkspaceUserFacadeMembershipChangesAreProtected() throws Exception {
        // Workspace-wide changes grant or revoke a role in every environment at once, so they need the scope in every
        // environment; the per-environment writes need it only where they apply. Left unguarded, any member could
        // grant themselves ADMIN.
        Class<?> clazz = Class.forName("com.bytechef.ee.automation.configuration.facade.WorkspaceUserFacadeImpl");
        Class<?> workspaceRoleClass = Class.forName(
            "com.bytechef.ee.automation.configuration.security.constant.WorkspaceRole");
        Class<?> environmentClass = Class.forName("com.bytechef.platform.configuration.domain.Environment");

        String memberManage = "hasWorkspaceScopeInEveryEnvironment(#workspaceId, 'WORKSPACE_MEMBER_MANAGE')";
        String environmentMemberManage =
            "hasWorkspaceScopeInEnvironment(#workspaceId, 'WORKSPACE_MEMBER_MANAGE', #environment)";

        assertOverloadPreAuthorize(
            clazz, "addWorkspaceUser", new Class<?>[] {
                long.class, long.class, workspaceRoleClass, Long.class
            }, memberManage);
        assertOverloadPreAuthorize(
            clazz, "assignCustomRole", new Class<?>[] {
                long.class, long.class, long.class
            }, memberManage);
        assertOverloadPreAuthorize(
            clazz, "inviteWorkspaceUser", new Class<?>[] {
                long.class, String.class, workspaceRoleClass, Long.class
            }, memberManage);
        assertOverloadPreAuthorize(
            clazz, "removeWorkspaceUser", new Class<?>[] {
                long.class, long.class
            }, memberManage);
        assertOverloadPreAuthorize(
            clazz, "updateWorkspaceUserRole", new Class<?>[] {
                long.class, long.class, workspaceRoleClass
            }, memberManage);
        assertOverloadPreAuthorize(
            clazz, "setEnvironmentRole", new Class<?>[] {
                long.class, long.class, environmentClass, workspaceRoleClass, Long.class
            }, environmentMemberManage);
        assertOverloadPreAuthorize(
            clazz, "removeEnvironmentRole", new Class<?>[] {
                long.class, long.class, environmentClass
            }, environmentMemberManage);
        assertOverloadPreAuthorize(
            clazz, "setManagedByGroup", new Class<?>[] {
                long.class, List.class, boolean.class
            }, memberManage);
        assertOverloadPreAuthorize(
            clazz, "getWorkspaceScimGroups", new Class<?>[] {
                long.class
            }, "hasPermission(#workspaceId, 'Workspace', 'WORKSPACE_VIEW')");
        assertOverloadPreAuthorize(
            clazz, "getWorkspaceWorkspaceUsers", new Class<?>[] {
                long.class
            }, "hasPermission(#workspaceId, 'Workspace', 'WORKSPACE_VIEW')");
    }

    @Test
    void testScimGroupLinksAreReservedForTenantAdmins() throws Exception {
        Class<?> clazz = Class.forName(
            "com.bytechef.ee.automation.configuration.facade.ScimGroupWorkspaceRoleFacadeImpl");

        assertEveryPublicOverloadIsGated(clazz, "getLinks", "hasAuthority(\"ROLE_ADMIN\")");
        assertEveryPublicOverloadIsGated(clazz, "saveLinks", "hasAuthority(\"ROLE_ADMIN\")");
    }

    @Test
    void testEmbeddedUserFacadeMembershipChangesAreProtected() throws Exception {
        Class<?> clazz = Class.forName("com.bytechef.ee.automation.configuration.facade.EmbeddedUserFacadeImpl");

        String everyEnvironment = "hasEmbeddedScopeInEveryEnvironment('EMBEDDED_MEMBER_MANAGE')";
        String inEnvironment = "hasEmbeddedScopeInEnvironment('EMBEDDED_MEMBER_MANAGE', #environment)";

        assertEveryPublicOverloadIsGated(clazz, "addEmbeddedUser", everyEnvironment);
        assertEveryPublicOverloadIsGated(clazz, "addEmbeddedUserByEmail", everyEnvironment);
        assertEveryPublicOverloadIsGated(clazz, "getEmbeddedUsers", "hasEmbeddedScope('EMBEDDED_VIEW')");
        assertEveryPublicOverloadIsGated(clazz, "updateEmbeddedUserRole", everyEnvironment);
        assertEveryPublicOverloadIsGated(clazz, "removeEmbeddedUser", everyEnvironment);
        assertEveryPublicOverloadIsGated(clazz, "setEnvironmentRole", inEnvironment);
        assertEveryPublicOverloadIsGated(clazz, "removeEnvironmentRole", inEnvironment);
    }

    @Test
    void testEmbeddedExecutionGates() throws Exception {
        Class<?> executionFacade = Class.forName(
            "com.bytechef.ee.embedded.workflow.execution.facade.IntegrationWorkflowExecutionFacadeImpl");

        String jobView = "hasPermission(#id, 'Job', 'EXECUTION_VIEW')";

        assertEveryPublicOverloadIsGated(executionFacade, "getWorkflowExecution", jobView);
        assertEveryPublicOverloadIsGated(executionFacade, "getWorkflowExecutionTaskExecution", jobView);
        assertEveryPublicOverloadIsGated(
            executionFacade, "getWorkflowExecutions",
            "hasEmbeddedScopeInEnvironmentId('EXECUTION_VIEW', #environmentId)");
    }

    @Test
    void testEmbeddedIntegrationGates() throws Exception {
        String base = "com.bytechef.ee.embedded.configuration.facade.";
        Class<?> integrationFacade = Class.forName(base + "IntegrationFacadeImpl");
        Class<?> categoryFacade = Class.forName(base + "IntegrationCategoryFacadeImpl");
        Class<?> tagFacade = Class.forName(base + "IntegrationTagFacadeImpl");
        Class<?> workflowFacade = Class.forName(base + "IntegrationWorkflowFacadeImpl");
        Class<?> webhookFacade = Class.forName(base + "WebhookTriggerTestFacadeImpl");

        String development = "T(com.bytechef.platform.configuration.domain.Environment).DEVELOPMENT";
        String workflowView = "hasEmbeddedScope('WORKFLOW_VIEW')";
        String integrationView = "hasPermission(#id, 'Integration', 'WORKFLOW_VIEW')";
        String integrationEdit = "hasPermission(#id, 'Integration', 'WORKFLOW_EDIT')";

        assertEveryPublicOverloadIsGated(integrationFacade, "createIntegration",
            "hasEmbeddedScope('INTEGRATION_CREATE')");
        assertEveryPublicOverloadIsGated(
            integrationFacade, "deleteIntegration", "hasPermission(#id, 'Integration', 'INTEGRATION_DELETE')");
        assertEveryPublicOverloadIsGated(integrationFacade, "getIntegration", integrationView);
        assertEveryPublicOverloadIsGated(integrationFacade, "getIntegrationVersions", integrationView);
        assertEveryPublicOverloadIsGated(integrationFacade, "getIntegrations", workflowView);
        assertEveryPublicOverloadIsGated(
            integrationFacade, "publishIntegration",
            "hasPermission(#id, 'Integration', 'WORKFLOW_EDIT') and "
                + "hasPermission(#id, 'Integration', 'INTEGRATION_PUBLISH')");
        assertEveryPublicOverloadIsGated(
            integrationFacade, "updateIntegration",
            "hasPermission(#integrationDTO.id, 'Integration', 'WORKFLOW_EDIT')");

        assertEveryPublicOverloadIsGated(categoryFacade, "getIntegrationCategories", workflowView);

        assertEveryPublicOverloadIsGated(tagFacade, "getIntegrationTags", workflowView);
        assertEveryPublicOverloadIsGated(tagFacade, "updateIntegrationTags", integrationEdit);

        assertEveryPublicOverloadIsGated(
            workflowFacade, "addWorkflow",
            "hasResourceScopeInEnvironment(#integrationId, 'Integration', 'WORKFLOW_CREATE', " + development + ")");
        assertEveryPublicOverloadIsGated(
            workflowFacade, "deleteWorkflow",
            "hasWorkflowScopeInEnvironment(#workflowId, 'WORKFLOW_DELETE', " + development + ")");
        assertEveryPublicOverloadIsGated(
            workflowFacade, "updateWorkflow",
            "hasWorkflowScopeInEnvironment(#workflowId, 'WORKFLOW_EDIT', " + development + ")");
        assertEveryPublicOverloadIsGated(
            workflowFacade, "updatePermissionExpression",
            "hasPermission(#integrationWorkflowId, 'IntegrationWorkflow', 'INTEGRATION_SETTINGS')");
        assertOverloadPreAuthorize(
            workflowFacade, "getIntegrationWorkflow", new Class<?>[] {
                String.class
            },
            "hasWorkflowScope(#workflowId, 'WORKFLOW_VIEW')");
        assertOverloadPreAuthorize(
            workflowFacade, "getIntegrationWorkflow", new Class<?>[] {
                long.class
            },
            "hasPermission(#integrationWorkflowId, 'IntegrationWorkflow', 'WORKFLOW_VIEW')");
        assertOverloadPreAuthorize(workflowFacade, "getIntegrationWorkflows", new Class<?>[0], workflowView);
        assertOverloadPreAuthorize(
            workflowFacade, "getIntegrationWorkflows", new Class<?>[] {
                long.class
            },
            "hasPermission(#integrationId, 'Integration', 'WORKFLOW_VIEW')");
        assertEveryPublicOverloadIsGated(workflowFacade, "getIntegrationVersionWorkflows", integrationView);

        String webhookGate =
            "hasWorkflowScopeIfProjectWorkflowInEnvironmentId(#workflowId, 'WORKFLOW_EDIT', #environmentId)";

        assertEveryPublicOverloadIsGated(webhookFacade, "startWebhookTriggerTest", webhookGate);
        assertEveryPublicOverloadIsGated(webhookFacade, "stopWebhookTriggerTest", webhookGate);
    }

    @Test
    void testEmbeddedHubGates() throws Exception {
        Class<?> hubFacade = Class.forName(
            "com.bytechef.ee.embedded.configuration.facade.AutomationProjectFacadeImpl");

        String development = "T(com.bytechef.platform.configuration.domain.Environment).DEVELOPMENT";
        String workflowView = "hasEmbeddedScope('WORKFLOW_VIEW')";
        String permissionExpressionUnset = "#permissionExpression == null or #permissionExpression.isBlank()";
        String projectType = "'AutomationProject'";
        String workflowType = "'AutomationProjectWorkflow'";

        assertEveryPublicOverloadIsGated(
            hubFacade, "createProject",
            "hasEmbeddedScope('INTEGRATION_CREATE') and (" + permissionExpressionUnset
                + " or hasEmbeddedScope('INTEGRATION_SETTINGS'))");
        assertEveryPublicOverloadIsGated(
            hubFacade, "createProjectWorkflow",
            "hasResourceScopeInEnvironment(#projectId, " + projectType + ", 'WORKFLOW_CREATE', " + development
                + ") and (" + permissionExpressionUnset + " or hasPermission(#projectId, " + projectType
                + ", 'INTEGRATION_SETTINGS'))");
        assertEveryPublicOverloadIsGated(
            hubFacade, "deleteProject", "hasPermission(#projectId, " + projectType + ", 'INTEGRATION_DELETE')");
        assertEveryPublicOverloadIsGated(
            hubFacade, "deleteProjectWorkflow",
            "hasResourceScopeInEnvironment(#workflowUuid, " + workflowType + ", 'WORKFLOW_DELETE', " + development
                + ")");
        assertEveryPublicOverloadIsGated(
            hubFacade, "duplicateProject",
            "hasPermission(#projectId, " + projectType
                + ", 'WORKFLOW_VIEW') and hasEmbeddedScope('INTEGRATION_CREATE')");
        assertEveryPublicOverloadIsGated(
            hubFacade, "duplicateProjectWorkflow",
            "hasResourceScopeInEnvironment(#workflowUuid, " + workflowType + ", 'WORKFLOW_CREATE', " + development
                + ")");
        assertEveryPublicOverloadIsGated(hubFacade, "getCategories", workflowView);
        assertEveryPublicOverloadIsGated(
            hubFacade, "getProjectVersions", "hasPermission(#projectId, " + projectType + ", 'WORKFLOW_VIEW')");
        assertEveryPublicOverloadIsGated(hubFacade, "getProjects", workflowView);
        assertEveryPublicOverloadIsGated(hubFacade, "getTags", workflowView);
        assertEveryPublicOverloadIsGated(
            hubFacade, "publishProject",
            "hasPermission(#projectId, " + projectType + ", 'WORKFLOW_EDIT') and hasPermission(#projectId, "
                + projectType + ", 'INTEGRATION_PUBLISH')");
        assertEveryPublicOverloadIsGated(
            hubFacade, "updateProject", "hasPermission(#projectId, " + projectType + ", 'INTEGRATION_SETTINGS')");
        assertEveryPublicOverloadIsGated(
            hubFacade, "updateProjectWorkflow",
            "hasResourceScopeInEnvironment(#workflowUuid, " + workflowType + ", 'WORKFLOW_EDIT', " + development
                + ")");
        assertEveryPublicOverloadIsGated(
            hubFacade, "updateProjectWorkflowPermissionExpression",
            "hasPermission(#workflowUuid, " + workflowType + ", 'INTEGRATION_SETTINGS')");
    }

    @Test
    void testEmbeddedInstanceGates() throws Exception {
        String base = "com.bytechef.ee.embedded.configuration.facade.";
        Class<?> configurationFacade = Class.forName(base + "IntegrationInstanceConfigurationFacadeImpl");
        Class<?> instanceFacade = Class.forName(base + "IntegrationInstanceFacadeImpl");
        Class<?> appEventFacade = Class.forName(base + "AppEventFacadeImpl");

        String configurationType = "'IntegrationInstanceConfiguration', ";
        String configurationView =
            "hasPermission(#id, " + configurationType + "'INTEGRATION_INSTANCE_CONFIGURATION_VIEW')";
        String configurationEdit =
            "hasPermission(#id, " + configurationType + "'INTEGRATION_INSTANCE_CONFIGURATION_EDIT')";
        String configurationIdEdit =
            "hasPermission(#integrationInstanceConfigurationId, " + configurationType
                + "'INTEGRATION_INSTANCE_CONFIGURATION_EDIT')";
        String instanceManage =
            "hasPermission(#integrationInstanceId, 'IntegrationInstance', 'CONNECTED_USER_MANAGE')";

        assertEveryPublicOverloadIsGated(
            configurationFacade, "createIntegrationInstanceConfiguration",
            "hasEmbeddedScopeInEnvironment('INTEGRATION_INSTANCE_CONFIGURATION_CREATE', "
                + "#integrationInstanceConfigurationDTO.environment)");
        assertEveryPublicOverloadIsGated(
            configurationFacade, "deleteIntegrationInstanceConfiguration",
            "hasPermission(#id, " + configurationType + "'INTEGRATION_INSTANCE_CONFIGURATION_DELETE')");
        assertEveryPublicOverloadIsGated(
            configurationFacade, "enableIntegrationInstanceConfiguration", configurationIdEdit);
        assertEveryPublicOverloadIsGated(
            configurationFacade, "enableIntegrationInstanceConfigurationWorkflow", configurationIdEdit);
        assertEveryPublicOverloadIsGated(
            configurationFacade, "getIntegrationInstanceConfiguration", configurationView);
        assertEveryPublicOverloadIsGated(
            configurationFacade, "getIntegrationInstanceConfigurationTags",
            "hasEmbeddedScope('INTEGRATION_INSTANCE_CONFIGURATION_VIEW')");
        assertEveryPublicOverloadIsGated(
            configurationFacade, "getIntegrationInstanceConfigurations",
            "hasEmbeddedScopeInEnvironmentId('INTEGRATION_INSTANCE_CONFIGURATION_VIEW', #environmentId)");
        assertEveryPublicOverloadIsGated(
            configurationFacade, "getIntegrationInstanceConfigurationIntegrations", "isAuthenticated()");
        assertEveryPublicOverloadIsGated(
            configurationFacade, "updateIntegrationInstanceConfiguration",
            "hasPermission(#integrationInstanceConfigurationDTO.id, " + configurationType
                + "'INTEGRATION_INSTANCE_CONFIGURATION_EDIT')");
        assertEveryPublicOverloadIsGated(
            configurationFacade, "updateIntegrationInstanceConfigurationTags", configurationEdit);
        assertEveryPublicOverloadIsGated(
            configurationFacade, "updateIntegrationInstanceConfigurationWorkflow",
            "hasPermission(#integrationInstanceConfigurationWorkflow.integrationInstanceConfigurationId, "
                + configurationType + "'INTEGRATION_INSTANCE_CONFIGURATION_EDIT')");

        assertEveryPublicOverloadIsGated(
            instanceFacade, "deleteIntegrationInstance",
            "hasPermission(#integrationInstanceId, 'IntegrationInstance', 'CONNECTED_USER_DELETE')");
        assertEveryPublicOverloadIsGated(instanceFacade, "enableIntegrationInstance", instanceManage);
        assertEveryPublicOverloadIsGated(
            instanceFacade, "enableIntegrationInstanceWorkflow", instanceManage + " or isConnectedUser()");
        assertEveryPublicOverloadIsGated(instanceFacade, "enableIntegrationInstanceWorkflowTriggers", instanceManage);
        assertEveryPublicOverloadIsGated(
            instanceFacade, "getIntegrationInstance",
            "hasPermission(#id, 'IntegrationInstance', 'CONNECTED_USER_VIEW')");
        assertEveryPublicOverloadIsGated(
            instanceFacade, "updateIntegrationInstanceWorkflow", instanceManage + " or isConnectedUser()");

        assertEveryPublicOverloadIsGated(appEventFacade, "create", "hasEmbeddedScope('APP_EVENT_CREATE')");
        assertEveryPublicOverloadIsGated(appEventFacade, "update", "hasEmbeddedScope('APP_EVENT_EDIT')");
        assertEveryPublicOverloadIsGated(appEventFacade, "delete", "hasEmbeddedScope('APP_EVENT_DELETE')");
        assertEveryPublicOverloadIsGated(appEventFacade, "getAppEvent", "hasEmbeddedScope('APP_EVENT_VIEW')");
        assertEveryPublicOverloadIsGated(appEventFacade, "getAppEvents", "hasEmbeddedScope('APP_EVENT_VIEW')");
    }

    @Test
    void testEmbeddedConnectedUserAndConnectionGates() throws Exception {
        String base = "com.bytechef.ee.embedded.configuration.facade.";
        Class<?> connectedUserFacade =
            Class.forName("com.bytechef.ee.embedded.connected.user.facade.ConnectedUserFacadeImpl");
        Class<?> projectAdminFacade = Class.forName(base + "ConnectedUserProjectFacadeImpl");
        Class<?> referenceAdminFacade = Class.forName(base + "ConnectedUserWorkflowReferenceFacadeImpl");
        Class<?> connectedUserConnectionFacade = Class.forName(base + "ConnectedUserConnectionFacadeImpl");
        Class<?> connectionAdminFacade = Class.forName(base + "ConnectionFacadeImpl");

        String userType = "'ConnectedUser', ";
        String userView = "hasPermission(#id, " + userType + "'CONNECTED_USER_VIEW')";
        String connectionUserView =
            "hasPermission(#connectedUserId, " + userType + "'CONNECTED_USER_VIEW') "
                + "or isCurrentConnectedUser(#connectedUserId)";
        String connectionUserManage =
            "hasPermission(#connectedUserId, " + userType + "'CONNECTED_USER_MANAGE') "
                + "or isCurrentConnectedUser(#connectedUserId)";
        String userListView = "hasEmbeddedScopeInEnvironmentId('CONNECTED_USER_VIEW', #environmentId)";
        String connectionView = "hasPermission(#id, 'Connection', 'CONNECTION_VIEW')";
        String connectionEdit = "hasPermission(#id, 'Connection', 'CONNECTION_EDIT')";

        assertEveryPublicOverloadIsGated(
            connectedUserFacade, "deleteConnectedUser", "hasPermission(#id, " + userType + "'CONNECTED_USER_DELETE')");
        assertEveryPublicOverloadIsGated(
            connectedUserFacade, "enableConnectedUser", "hasPermission(#id, " + userType + "'CONNECTED_USER_MANAGE')");
        assertEveryPublicOverloadIsGated(connectedUserFacade, "getConnectedUser", userView);
        assertEveryPublicOverloadIsGated(connectedUserFacade, "getConnectedUserDTO", userView);
        assertEveryPublicOverloadIsGated(connectedUserFacade, "getConnectedUsers", userListView);
        assertEveryPublicOverloadIsGated(connectedUserFacade, "getConnectedUserDTOs", userListView);

        assertOverloadPreAuthorize(
            projectAdminFacade, "deleteProjectWorkflow", new Class<?>[] {
                long.class
            }, "hasPermission(#connectedUserProjectWorkflowId, 'ConnectedUserProjectWorkflow', "
                + "'CONNECTED_USER_DELETE')");
        assertOverloadPreAuthorize(
            projectAdminFacade, "enableProjectWorkflow", new Class<?>[] {
                long.class, boolean.class
            }, "hasPermission(#connectedUserProjectWorkflowId, 'ConnectedUserProjectWorkflow', "
                + "'CONNECTED_USER_MANAGE')");
        assertOverloadPreAuthorize(
            projectAdminFacade, "getConnectedUserProjects", new Class<?>[] {
                Long.class, Environment.class
            }, "#connectedUserId == null ? hasEmbeddedScopeInEnvironment('CONNECTED_USER_VIEW', #environment) : "
                + "hasPermission(#connectedUserId, " + userType + "'CONNECTED_USER_VIEW')");
        assertEveryPublicOverloadIsGated(
            referenceAdminFacade, "getReferences", "hasEmbeddedScope('CONNECTED_USER_VIEW')");

        assertEveryPublicOverloadIsGated(
            connectedUserConnectionFacade, "createConnectedUserConnection",
            "hasPermission(#connectedUserId, " + userType + "'CONNECTED_USER_MANAGE') "
                + "or (isCurrentConnectedUser(#connectedUserId) and isConnectionDialogAllowed())");
        assertEveryPublicOverloadIsGated(
            connectedUserConnectionFacade, "deleteConnectedUserConnection", connectionUserManage);
        assertEveryPublicOverloadIsGated(
            connectedUserConnectionFacade, "reauthorizeConnectedUserConnection", connectionUserManage);
        assertEveryPublicOverloadIsGated(
            connectedUserConnectionFacade, "getConnectedUserConnections", connectionUserView);
        assertEveryPublicOverloadIsGated(connectedUserConnectionFacade, "getConnections", connectionUserView);
        assertEveryPublicOverloadIsGated(connectedUserConnectionFacade, "getOwnedConnectionIds", connectionUserView);
        assertEveryPublicOverloadIsGated(
            connectedUserConnectionFacade, "getSharedConnectionIds",
            "hasEmbeddedScope('CONNECTION_VIEW') or isConnectedUser()");

        assertEveryPublicOverloadIsGated(
            connectionAdminFacade, "createConnection",
            "hasEmbeddedScopeInEnvironmentId('CONNECTION_CREATE', #connectionDTO.environmentId)");
        assertEveryPublicOverloadIsGated(
            connectionAdminFacade, "deleteConnection", "hasPermission(#id, 'Connection', 'CONNECTION_DELETE')");
        assertEveryPublicOverloadIsGated(connectionAdminFacade, "getConnection", connectionView);
        assertEveryPublicOverloadIsGated(
            connectionAdminFacade, "getConnectionTags", "hasEmbeddedScope('CONNECTION_VIEW')");
        assertEveryPublicOverloadIsGated(
            connectionAdminFacade, "getConnections",
            "hasEmbeddedScopeInEnvironmentId('CONNECTION_VIEW', #environmentId)");
        assertEveryPublicOverloadIsGated(
            connectionAdminFacade, "getSharedConnectionIds", "hasEmbeddedScope('CONNECTION_VIEW')");
        assertEveryPublicOverloadIsGated(connectionAdminFacade, "updateConnection", connectionEdit);
        assertEveryPublicOverloadIsGated(connectionAdminFacade, "updateConnectionTags", connectionEdit);
    }

    @Test
    void testEmbeddedMcpGates() throws Exception {
        String base = "com.bytechef.ee.embedded.ai.mcp.facade.";
        Class<?> serverFacade = Class.forName(base + "EmbeddedMcpServerFacadeImpl");
        Class<?> configurationFacade = Class.forName(base + "McpIntegrationInstanceConfigurationFacadeImpl");
        Class<?> workflowFacade = Class.forName(base + "McpIntegrationInstanceConfigurationWorkflowFacadeImpl");
        Class<?> toolFacade = Class.forName(base + "McpIntegrationInstanceToolFacadeImpl");
        Class<?> instanceWorkflowFacade = Class.forName(base + "McpIntegrationInstanceWorkflowFacadeImpl");
        Class<?> connectedUserFacade = Class.forName(base + "ConnectedUserMcpServerFacadeImpl");

        String mcpView = "hasEmbeddedScope('MCP_VIEW')";
        String serverEdit = "hasPermission(#mcpServerId, 'McpServer', 'MCP_EDIT')";
        String serverView = "hasPermission(#mcpServerId, 'McpServer', 'MCP_VIEW')";
        String componentEdit = "hasPermission(#mcpComponentId, 'McpComponent', 'MCP_EDIT')";
        String toolEdit = "hasPermission(#mcpToolId, 'McpTool', 'MCP_EDIT')";
        String configurationType = "'McpIntegrationInstanceConfiguration', ";
        String configurationEdit = "hasPermission(#mcpIntegrationInstanceConfigurationId, " + configurationType
            + "'INTEGRATION_INSTANCE_CONFIGURATION_EDIT')";
        String configurationView = "hasPermission(#mcpIntegrationInstanceConfigurationId, " + configurationType
            + "'INTEGRATION_INSTANCE_CONFIGURATION_VIEW')";
        String instanceConfigurationView = "hasEmbeddedScope('INTEGRATION_INSTANCE_CONFIGURATION_VIEW')";
        String workflowType = "'McpIntegrationInstanceConfigurationWorkflow', ";
        String instanceManage =
            "hasPermission(#integrationInstanceId, 'IntegrationInstance', 'CONNECTED_USER_MANAGE') "
                + "or isConnectedUser()";

        assertEveryPublicOverloadIsGated(
            serverFacade, "createEmbeddedMcpComponent",
            "hasPermission(#mcpComponent.mcpServerId, 'McpServer', 'MCP_EDIT')");
        assertEveryPublicOverloadIsGated(
            serverFacade, "createEmbeddedMcpServer", "hasEmbeddedScopeInEnvironment('MCP_CREATE', #environment)");
        assertEveryPublicOverloadIsGated(serverFacade, "deleteEmbeddedMcpComponent", componentEdit);
        assertEveryPublicOverloadIsGated(
            serverFacade, "deleteEmbeddedMcpServer", "hasPermission(#mcpServerId, 'McpServer', 'MCP_DELETE')");
        assertEveryPublicOverloadIsGated(serverFacade, "deleteEmbeddedMcpTool", toolEdit);
        assertEveryPublicOverloadIsGated(
            serverFacade, "getEmbeddedMcpComponentMcpTools",
            "hasPermission(#mcpComponentId, 'McpComponent', 'MCP_VIEW')");
        assertEveryPublicOverloadIsGated(serverFacade, "getEmbeddedMcpServerMcpComponents", serverView);
        assertEveryPublicOverloadIsGated(serverFacade, "getEmbeddedMcpServers", mcpView);
        assertEveryPublicOverloadIsGated(serverFacade, "getEmbeddedMcpServerTags", mcpView);
        assertEveryPublicOverloadIsGated(serverFacade, "getMcpComponentDefinitions", mcpView);
        assertEveryPublicOverloadIsGated(
            serverFacade, "updateEmbeddedMcpComponent",
            "hasPermission(#mcpComponent.id, 'McpComponent', 'MCP_EDIT')");
        assertEveryPublicOverloadIsGated(serverFacade, "updateEmbeddedMcpServer", serverEdit);
        assertEveryPublicOverloadIsGated(serverFacade, "updateEmbeddedMcpServerSecretKey", "isTenantAdmin()");
        assertEveryPublicOverloadIsGated(
            Class.forName("com.bytechef.platform.mcp.service.McpServerServiceImpl"), "getEditableMcpServerSecretKey",
            serverEdit);
        assertEveryPublicOverloadIsGated(serverFacade, "updateEmbeddedMcpServerTags", serverEdit);
        assertEveryPublicOverloadIsGated(
            serverFacade, "updateEmbeddedMcpTool",
            "hasPermission(#mcpTool.id, 'McpTool', 'MCP_EDIT') and "
                + "hasPermission(#mcpTool.mcpComponentId, 'McpComponent', 'MCP_EDIT')");
        assertEveryPublicOverloadIsGated(serverFacade, "updateEmbeddedMcpToolEnabled", toolEdit);

        assertEveryPublicOverloadIsGated(
            configurationFacade, "createMcpIntegrationInstanceConfiguration",
            serverEdit + " and hasPermission(#integrationInstanceConfigurationId, "
                + "'IntegrationInstanceConfiguration', 'INTEGRATION_INSTANCE_CONFIGURATION_CREATE')");
        assertEveryPublicOverloadIsGated(
            configurationFacade, "deleteMcpIntegrationInstanceConfiguration",
            "hasPermission(#mcpIntegrationInstanceConfigurationId, " + configurationType
                + "'INTEGRATION_INSTANCE_CONFIGURATION_DELETE')");
        assertEveryPublicOverloadIsGated(
            configurationFacade, "updateMcpIntegrationInstanceConfiguration", configurationEdit);
        assertEveryPublicOverloadIsGated(
            configurationFacade, "getMcpIntegrationInstanceConfiguration",
            "hasPermission(#id, " + configurationType + "'INTEGRATION_INSTANCE_CONFIGURATION_VIEW')");
        assertEveryPublicOverloadIsGated(
            configurationFacade, "getMcpIntegrationInstanceConfigurations", instanceConfigurationView);
        assertEveryPublicOverloadIsGated(
            configurationFacade, "getMcpServerMcpIntegrationInstanceConfigurations",
            "hasPermission(#mcpServerId, 'McpServer', 'INTEGRATION_INSTANCE_CONFIGURATION_VIEW')");

        assertEveryPublicOverloadIsGated(
            workflowFacade, "deleteMcpIntegrationInstanceConfigurationWorkflow",
            "hasPermission(#mcpIntegrationInstanceConfigurationWorkflowId, " + workflowType
                + "'INTEGRATION_INSTANCE_CONFIGURATION_DELETE')");
        assertEveryPublicOverloadIsGated(
            workflowFacade, "createMcpIntegrationInstanceConfigurationWorkflow", configurationEdit);
        assertEveryPublicOverloadIsGated(
            workflowFacade, "updateMcpIntegrationInstanceConfigurationWorkflow",
            "hasPermission(#id, " + workflowType + "'INTEGRATION_INSTANCE_CONFIGURATION_EDIT')");
        assertEveryPublicOverloadIsGated(
            workflowFacade, "updateMcpIntegrationInstanceConfigurationWorkflowParameters",
            "hasPermission(#id, " + workflowType + "'INTEGRATION_INSTANCE_CONFIGURATION_EDIT')");
        assertEveryPublicOverloadIsGated(
            workflowFacade, "getMcpIntegrationInstanceConfigurationWorkflow",
            "hasPermission(#id, " + workflowType + "'INTEGRATION_INSTANCE_CONFIGURATION_VIEW')");
        assertEveryPublicOverloadIsGated(
            workflowFacade, "getMcpIntegrationInstanceConfigurationWorkflows", instanceConfigurationView);
        assertEveryPublicOverloadIsGated(
            workflowFacade, "getMcpIntegrationInstanceConfigurationMcpIntegrationInstanceConfigurationWorkflows",
            configurationView);
        assertEveryPublicOverloadIsGated(
            workflowFacade, "getToolEligibleIntegrationVersionWorkflows",
            "hasPermission(#integrationId, 'Integration', 'WORKFLOW_VIEW')");
        assertEveryPublicOverloadIsGated(
            workflowFacade, "getToolEligibleIntegrationInstanceConfigurationWorkflows",
            "hasPermission(#integrationInstanceConfigurationId, 'IntegrationInstanceConfiguration', "
                + "'INTEGRATION_INSTANCE_CONFIGURATION_VIEW')");

        assertEveryPublicOverloadIsGated(toolFacade, "enableMcpIntegrationInstanceTool", instanceManage);
        assertEveryPublicOverloadIsGated(instanceWorkflowFacade, "enableMcpIntegrationInstanceWorkflow",
            instanceManage);
        assertEveryPublicOverloadIsGated(instanceWorkflowFacade, "updateMcpIntegrationInstanceWorkflow",
            instanceManage);

        assertEveryPublicOverloadIsGated(
            connectedUserFacade, "deleteConnectedUserMcpServer",
            "hasPermission(#mcpServerId, 'McpServer', 'MCP_DELETE')");
        assertEveryPublicOverloadIsGated(connectedUserFacade, "enableConnectedUserMcpServer", serverEdit);
        assertEveryPublicOverloadIsGated(
            connectedUserFacade, "enableMcpTool",
            "hasPermission(#mcpIntegrationInstanceToolId, 'McpIntegrationInstanceTool', 'MCP_EDIT')");
        assertEveryPublicOverloadIsGated(
            connectedUserFacade, "getConnectedUserMcpServers",
            "hasPermission(#connectedUserId, 'ConnectedUser', 'MCP_VIEW')");
    }

    @Test
    void testEmbeddedApiKeyGates() throws Exception {
        Class<?> apiKeyFacade = Class.forName("com.bytechef.ee.embedded.security.facade.EmbeddedApiKeyFacadeImpl");

        assertEveryPublicOverloadIsGated(
            apiKeyFacade, "createApiKey", "hasEmbeddedScopeInEnvironment('API_KEY_CREATE', #apiKey.environment)");
        assertEveryPublicOverloadIsGated(
            apiKeyFacade, "deleteApiKey", "hasPermission(#id, 'ApiKey', 'API_KEY_DELETE')");
        assertEveryPublicOverloadIsGated(apiKeyFacade, "getApiKey", "hasPermission(#id, 'ApiKey', 'API_KEY_VIEW')");
        assertEveryPublicOverloadIsGated(
            apiKeyFacade, "getApiKeys", "hasEmbeddedScopeInEnvironmentId('API_KEY_VIEW', #environmentId)");
        assertEveryPublicOverloadIsGated(
            apiKeyFacade, "updateApiKey", "hasPermission(#apiKey.id, 'ApiKey', 'API_KEY_CREATE')");
    }

    @Test
    void testSigningKeyGates() throws Exception {
        Class<?> signingKeyFacade = Class.forName("com.bytechef.ee.embedded.security.facade.SigningKeyFacadeImpl");

        String embeddedType = "#type == T(com.bytechef.platform.constant.PlatformType).EMBEDDED ? ";
        String manage = "hasPermission(#id, 'SigningKey', 'EMBEDDED_SETTINGS_MANAGE')";

        assertEveryPublicOverloadIsGated(
            signingKeyFacade, "create",
            embeddedType + "hasEmbeddedScopeInEnvironment('EMBEDDED_SETTINGS_MANAGE', #signingKey.environment) "
                + ": isTenantAdmin()");
        assertEveryPublicOverloadIsGated(signingKeyFacade, "delete", manage);
        assertEveryPublicOverloadIsGated(signingKeyFacade, "getSigningKey", manage);
        assertEveryPublicOverloadIsGated(
            signingKeyFacade, "getSigningKeys",
            embeddedType + "hasEmbeddedScopeInEnvironmentId('EMBEDDED_SETTINGS_MANAGE', #environmentId) "
                + ": isTenantAdmin()");
        assertEveryPublicOverloadIsGated(
            signingKeyFacade, "update", "hasPermission(#signingKey.id, 'SigningKey', 'EMBEDDED_SETTINGS_MANAGE')");
    }

    @Test
    void testCeProjectFacadeCreateMutationsAreProtected() throws Exception {
        Class<?> clazz = Class.forName(
            "com.bytechef.automation.configuration.facade.ProjectFacadeImpl");

        // createProject / importProject / importProjectTemplate all require the PROJECT_CREATE scope in the owning
        // workspace. Asserted per name rather than per overload, but every public overload of each name must be gated:
        // an ungated new overload of a gated entry point is a hole that reads as a harmless convenience method.
        assertEveryPublicOverloadIsGated(
            clazz, "createProject", "hasPermission(#projectDTO.workspaceId, 'Workspace', 'PROJECT_CREATE')");
        assertEveryPublicOverloadIsGated(
            clazz, "importProject", "hasPermission(#workspaceId, 'Workspace', 'PROJECT_CREATE')");
        assertEveryPublicOverloadIsGated(
            clazz, "importProjectTemplate", "hasPermission(#workspaceId, 'Workspace', 'PROJECT_CREATE')");
    }

    @Test
    void testCeProjectFacadeMutatingMethodsAreProtected() throws Exception {
        // Every mutating facade method must enforce authorization at the facade layer BEFORE any non-transactional
        // side effect runs (file-storage deletes, project-deployment cleanup, zip streaming). Deeper service-layer
        // @PreAuthorize provides defense-in-depth but fires too late to stop external state from being mutated.
        Class<?> clazz = Class.forName(
            "com.bytechef.automation.configuration.facade.ProjectFacadeImpl");

        assertEveryPublicOverloadIsGated(
            clazz, "deleteProject", "hasPermission(#id, 'Project', 'PROJECT_DELETE')");
        assertEveryPublicOverloadIsGated(
            clazz, "deleteSharedProject", "hasPermission(#id, 'Project', 'PROJECT_SETTINGS')");
        // duplicateProject writes: it creates a project and its workflows, and ProjectServiceImpl.create has no gate.
        // Pinned as the full conjunction so that neither half can be dropped — WORKFLOW_VIEW alone was the privilege
        // escalation this replaced, and PROJECT_CREATE alone would let a caller copy a project they cannot read.
        assertEveryPublicOverloadIsGated(
            clazz, "duplicateProject",
            "hasPermission(#id, 'Project', 'WORKFLOW_VIEW') and hasPermission(#id, 'Project', 'PROJECT_CREATE')");
        assertEveryPublicOverloadIsGated(
            clazz, "exportProject", "hasPermission(#id, 'Project', 'WORKFLOW_VIEW')");
        assertEveryPublicOverloadIsGated(
            clazz, "exportSharedProject", "hasPermission(#id, 'Project', 'PROJECT_SETTINGS')");
        // Publishing needs its own scope on top of editing, so a custom role can let a member edit without releasing.
        assertEveryPublicOverloadIsGated(
            clazz, "publishProject",
            "hasPermission(#id, 'Project', 'WORKFLOW_EDIT') and hasPermission(#id, 'Project', 'PROJECT_PUBLISH')");
        assertEveryPublicOverloadIsGated(
            clazz, "updateProject", "hasPermission(#projectDTO.id, 'Project', 'WORKFLOW_EDIT')");
    }

    @Test
    void testCeProjectFacadeReadMethodsAreProtected() throws Exception {
        Class<?> clazz = Class.forName(
            "com.bytechef.automation.configuration.facade.ProjectFacadeImpl");

        // Read methods on the facade must be gated independently of the underlying service — the facade is a public
        // API surface (REST/GraphQL) and an unauthenticated cross-workspace enumeration is a security hole even if
        // the service eventually filters.
        assertEveryPublicOverloadIsGated(
            clazz, "getProject", "hasPermission(#id, 'Project', 'WORKFLOW_VIEW')");
        assertEveryPublicOverloadIsGated(
            clazz, "getProjectEntity", "hasPermission(#id, 'Project', 'WORKFLOW_VIEW')");
        assertEveryPublicOverloadIsGated(
            clazz, "getWorkspaceProjects", "hasPermission(#workspaceId, 'Workspace', 'WORKFLOW_VIEW')");
        assertEveryPublicOverloadIsGated(
            clazz, "getWorkspaceProjectWorkflows", "hasPermission(#workspaceId, 'Workspace', 'WORKFLOW_VIEW')");
        // Tenant-wide listing without a workspaceId is admin-only.
        assertEveryPublicOverloadIsGated(clazz, "getProjects", "isTenantAdmin()");
        assertEveryPublicOverloadIsGated(clazz, "getNonSystemProjects", "isTenantAdmin()");
    }

    @Test
    void testCeProjectWorkflowFacadeExportIsProtected() throws Exception {
        Class<?> clazz = Class.forName(
            "com.bytechef.automation.configuration.facade.ProjectWorkflowFacadeImpl");

        // Downloading a workflow hands over its whole definition, so it needs the same view scope as reading it.
        assertEveryPublicOverloadIsGated(clazz, "exportWorkflow", "hasWorkflowScope(#workflowId, 'WORKFLOW_VIEW')");
    }

    @Test
    void testEmbeddedRunsNeedTheEmbeddedExecutionScope() throws Exception {
        Class<?> clazz = Class.forName(
            "com.bytechef.automation.workflow.execution.facade.ProjectWorkflowExecutionFacadeImpl");

        assertOverloadPreAuthorize(
            clazz, "getWorkflowExecutions", new Class<?>[] {
                Boolean.class, Long.class, Class.forName("com.bytechef.atlas.execution.domain.Job$Status"),
                java.time.Instant.class, java.time.Instant.class, Long.class, Long.class, Long.class, String.class,
                Integer.class, long.class, int.class
            },
            "#connectedUserId != null ? " +
                "(hasEmbeddedScopeInEnvironmentId('EXECUTION_VIEW', #environmentId) and " +
                "hasPermission(#connectedUserId, 'ConnectedUser', 'CONNECTED_USER_VIEW')) : " +
                "(#embedded == true ? (hasEmbeddedScopeInEnvironmentId('EXECUTION_VIEW', #environmentId) and " +
                "hasEmbeddedScopeInEnvironmentId('CONNECTED_USER_VIEW', #environmentId)) : " +
                "hasWorkspaceScopeInEnvironmentId(#workspaceId, 'EXECUTION_VIEW', #environmentId))");
    }

    @Test
    void testShortWorkflowExecutionsOverloadCarriesTheSameGate() throws Exception {
        Class<?> clazz = Class.forName(
            "com.bytechef.automation.workflow.execution.facade.ProjectWorkflowExecutionFacadeImpl");

        assertOverloadPreAuthorize(
            clazz, "getWorkflowExecutions", new Class<?>[] {
                Boolean.class, Long.class, Class.forName("com.bytechef.atlas.execution.domain.Job$Status"),
                java.time.Instant.class, java.time.Instant.class, Long.class, Long.class, String.class,
                Integer.class, long.class, int.class
            },
            "#embedded == true ? (hasEmbeddedScopeInEnvironmentId('EXECUTION_VIEW', #environmentId) and " +
                "hasEmbeddedScopeInEnvironmentId('CONNECTED_USER_VIEW', #environmentId)) : " +
                "hasWorkspaceScopeInEnvironmentId(#workspaceId, 'EXECUTION_VIEW', #environmentId)");
    }

    @Test
    void testCeProjectDeploymentFacadeWorkspaceDeploymentsAreProtected() throws Exception {
        Class<?> clazz = Class.forName(
            "com.bytechef.automation.configuration.facade.ProjectDeploymentFacadeImpl");

        assertEveryPublicOverloadIsGated(
            clazz, "getProjectDeployments",
            "hasWorkspaceScopeInEnvironment(#workspaceId, 'DEPLOYMENT_VIEW', #environment)");
    }

    /**
     * Both Git operations were entirely unguarded: no annotation on the facade, no class-level gate, and neither of the
     * two {@code ProjectGitApiController} classes adds one. {@code PROJECT_PULL} had no call site anywhere in the tree
     * before the pull guard, so this is the pin that keeps a catalogued scope enforced by something.
     */
    @Test
    void testEeProjectGitFacadeMutationsAreProtected() throws Exception {
        Class<?> clazz = Class.forName(
            "com.bytechef.ee.automation.configuration.facade.ProjectGitFacadeImpl");

        assertEveryPublicOverloadIsGated(
            clazz, "pullProjectFromGit", "hasPermission(#projectId, 'Project', 'PROJECT_PULL')");
        assertEveryPublicOverloadIsGated(
            clazz, "pushProjectToGit", "hasPermission(#projectId, 'Project', 'PROJECT_PUSH')");
    }

    /**
     * Creating a deployment was authorized; repointing, deleting or running one was not. The guards are keyed on the
     * deployment id rather than on a DTO so that both the owning workspace and the environment come from the stored row
     * — see {@code ProjectDeploymentOwnershipResolver}, without which the {@code 'ProjectDeployment'} token would deny
     * every non-tenant-admin instead of checking anything.
     * <p>
     * Pinned by exact parameter types, not by name: {@code updateProjectDeployment} has three overloads and only one is
     * guarded, so a name-based assertion would stay green if the guard migrated to the wrong overload.
     */
    @Test
    void testCeProjectDeploymentFacadeMutationsAreProtected() throws Exception {
        Class<?> clazz = Class.forName(
            "com.bytechef.automation.configuration.facade.ProjectDeploymentFacadeImpl");

        assertOverloadPreAuthorize(
            clazz, "deleteProjectDeployment", new Class<?>[] {
                long.class
            }, "hasPermission(#id, 'ProjectDeployment', 'DEPLOYMENT_DELETE')");

        assertOverloadPreAuthorize(
            clazz, "createProjectDeploymentWorkflowJob", new Class<?>[] {
                Long.class, String.class
            }, "hasPermission(#id, 'ProjectDeployment', 'DEPLOYMENT_EDIT')");

        assertOverloadPreAuthorize(
            clazz, "updateProjectDeploymentTags", new Class<?>[] {
                long.class, List.class
            }, "hasPermission(#id, 'ProjectDeployment', 'DEPLOYMENT_EDIT')");

        // Keyed on the row's own id, which is what ProjectDeploymentWorkflowServiceImpl.update selects by. The REST
        // path supplies the deployment id and the row id independently, so a guard keyed on the argument's
        // projectDeploymentId would check a deployment the write never touches — pinned so it cannot drift back.
        assertOverloadPreAuthorize(
            clazz, "updateProjectDeploymentWorkflow", new Class<?>[] {
                com.bytechef.automation.configuration.domain.ProjectDeploymentWorkflow.class
            },
            "hasPermission(#projectDeploymentWorkflow.id, 'ProjectDeploymentWorkflow', 'DEPLOYMENT_EDIT')");

        // Enabling installs the deployment's triggers with its own connections, so leaving it open would have made the
        // job guard above bypassable — unattended repeated execution instead of one on-demand run. Disabling is the
        // first half of deleteProjectDeployment's tear-down and stops running jobs, so leaving it open would have made
        // half the delete guard bypassable too.
        assertOverloadPreAuthorize(
            clazz, "enableProjectDeployment", new Class<?>[] {
                long.class, boolean.class
            }, "hasPermission(#projectDeploymentId, 'ProjectDeployment', 'DEPLOYMENT_EDIT')");

        assertOverloadPreAuthorize(
            clazz, "enableProjectDeploymentWorkflow", new Class<?>[] {
                long.class, String.class, boolean.class
            }, "hasPermission(#projectDeploymentId, 'ProjectDeployment', 'DEPLOYMENT_EDIT')");

        // The four-argument overload carries its own annotation because it reaches the three-argument one by
        // self-invocation, which does not cross the proxy. It takes a projectId, so its check names 'Project' and is
        // environment-blind; its only production caller runs under skip-checks.
        assertOverloadPreAuthorize(
            clazz, "enableProjectDeploymentWorkflow", new Class<?>[] {
                long.class, String.class, boolean.class,
                Class.forName("com.bytechef.platform.configuration.domain.Environment")
            }, "hasPermission(#projectId, 'Project', 'DEPLOYMENT_EDIT')");

        assertOverloadPreAuthorize(
            clazz, "updateProjectDeployment", new Class<?>[] {
                com.bytechef.automation.configuration.dto.ProjectDeploymentDTO.class
            }, "hasPermission(#projectDeploymentDTO.id, 'ProjectDeployment', 'DEPLOYMENT_CREATE')");

        // The DTO-form guard on createProjectDeployment must survive: on create the DTO's environment IS the
        // environment the row lands in, so the promotion branch is the correct route there even though it is the wrong
        // one for update.
        assertOverloadPreAuthorize(
            clazz, "createProjectDeployment", new Class<?>[] {
                com.bytechef.automation.configuration.dto.ProjectDeploymentDTO.class
            }, "hasPermission(#projectDeploymentDTO, 'DEPLOYMENT_CREATE')");
    }

    @Test
    void testEeWorkspaceFacadeGetUserWorkspacesIsGated() throws Exception {
        // getUserWorkspaces(long id) was previously ungated — any authenticated user could enumerate another user's
        // workspace memberships by passing their id. The annotation pins the self-or-admin check. Pair with
        // PermissionService.isCurrentUser(long) which backs the SpEL expression.
        Class<?> clazz = Class.forName(
            "com.bytechef.ee.automation.configuration.facade.UserWorkspaceFacadeImpl");

        assertEveryPublicOverloadIsGated(
            clazz, "getUserWorkspaces",
            "isTenantAdmin() or isCurrentUser(#id)");
    }

    // NOTE: controller-level delegation is documented in each GraphQL controller's class-level Javadoc. The
    // controllers live in a sibling module (automation-configuration-graphql) and are not on this test's classpath,
    // so their existence is enforced at build time by module wiring rather than at runtime reflection. The delegation
    // itself is not covered by PreAuthorizeProxyEnforcementIntTest, which invokes the guarded services directly and
    // never goes through a controller: what that test proves is that the guards fire once reached, not that every
    // controller reaches them.

    /**
     * The scope catalogue is static metadata about what the server was built with — identical for every tenant, and
     * nobody's data. Gating it harder than authentication would stop a role editor listing what it may compose from.
     */
    @Test
    void testPermissionScopeGroupsRequiresOnlyAuthentication() throws NoSuchMethodException {
        assertPreAuthorize(
            CustomRoleFacade.class.getMethod("getPermissionScopeGroups"),
            "isAuthenticated()");
    }

    /**
     * The built-in tiers are the same kind of static metadata: what the server grants each role, identical for every
     * tenant and nobody's assignments.
     */
    @Test
    void testBuiltInRolesRequiresOnlyAuthentication() throws NoSuchMethodException {
        assertPreAuthorize(
            CustomRoleFacade.class.getMethod("getBuiltInRoles"),
            "isAuthenticated()");
    }

    /**
     * Mutations are tenant-admin-only: a custom role is tenant-global and assignable everywhere, so defining one is a
     * tenant-wide act. Pinned in full so a workspace-tier branch cannot quietly reappear.
     */
    @Test
    void testCustomRoleMutationsRequireTenantAdmin() throws NoSuchMethodException {
        assertPreAuthorize(
            CustomRoleFacade.class.getMethod(
                "createCustomRole", String.class, String.class, java.util.Set.class),
            "isTenantAdmin()");

        assertPreAuthorize(
            CustomRoleFacade.class.getMethod(
                "updateCustomRole", long.class, String.class, String.class, java.util.Set.class),
            "isTenantAdmin()");

        assertPreAuthorize(
            CustomRoleFacade.class.getMethod("deleteCustomRole", long.class),
            "isTenantAdmin()");
    }

    /**
     * The read is the deliberate remnant of the old two-tier model: it has two audiences — tenant admins managing
     * roles, and workspace member managers populating the assignment picker. The workspaceId argument is authorization
     * context only; the body returns every role either way.
     */
    @Test
    void testGetCustomRolesIsTieredForAssignmentReads() throws NoSuchMethodException {
        assertPreAuthorize(
            CustomRoleFacade.class.getMethod("getCustomRoles", Long.class),
            "(#workspaceId == null and isTenantAdmin()) or " +
                "(#workspaceId != null and hasPermission(#workspaceId, 'Workspace', 'WORKSPACE_MEMBER_MANAGE'))");
    }

    private void assertPreAuthorize(Method interfaceMethod, String expectedExpression) {
        // The annotation lives on the implementation, not the interface, so resolve through the impl class: the
        // class in the same package named after the interface with an Impl suffix.
        Method implMethod = findImplMethod(interfaceMethod);

        PreAuthorize preAuthorize = implMethod.getAnnotation(PreAuthorize.class);

        assertThat(preAuthorize)
            .as(
                "Method " + implMethod.getDeclaringClass()
                    .getSimpleName() + "." + implMethod.getName() + " must be @PreAuthorize-protected")
            .isNotNull();

        assertThat(preAuthorize.value())
            .as(
                "Method " + implMethod.getDeclaringClass()
                    .getSimpleName() + "." + implMethod.getName() + " must use the documented SpEL expression")
            .isEqualTo(expectedExpression);
    }

    /**
     * Asserts the {@code @PreAuthorize} on one specific overload, identified by its parameter types. Prefer this over
     * {@link #assertEveryPublicOverloadIsGated} when one specific overload's expression is what matters: that helper
     * requires every public overload to be gated but accepts the expected expression on any one of them, so it cannot
     * say which overload carries which guard.
     * <p>
     * Resolves the signature with {@code getDeclaredMethod} on {@code clazz} alone. A guard that moved onto the
     * interface would therefore read as absent even though Spring honours it -- a false failure rather than a false
     * pass, which is the safe direction for a pin.
     */
    private void assertOverloadPreAuthorize(
        Class<?> clazz, String methodName, Class<?>[] parameterTypes, String expectedExpression) {

        Method method;

        try {
            method = clazz.getDeclaredMethod(methodName, parameterTypes);
        } catch (NoSuchMethodException noSuchMethodException) {
            throw new AssertionError(
                clazz.getSimpleName() + " has no overload " + methodName + Arrays.toString(parameterTypes),
                noSuchMethodException);
        }

        PreAuthorize preAuthorize = method.getAnnotation(PreAuthorize.class);

        assertThat(preAuthorize)
            .as(
                "Method " + clazz.getSimpleName() + "." + methodName + Arrays.toString(parameterTypes)
                    + " must be @PreAuthorize-protected")
            .isNotNull();

        assertThat(preAuthorize.value())
            .as(
                "Method " + clazz.getSimpleName() + "." + methodName + Arrays.toString(parameterTypes)
                    + " must use the documented SpEL expression")
            .isEqualTo(expectedExpression);
    }

    /**
     * Asserts that <em>every</em> public overload of {@code methodName} on {@code clazz} carries a
     * {@code @PreAuthorize}, and that at least one of them carries {@code expectedExpression}. Used when several
     * overloads exist (e.g., import-from-file vs. import-from-url) and the exact expression differs between them or is
     * not worth restating per overload — {@link #assertOverloadPreAuthorize} remains the stronger choice when one
     * specific overload's expression matters.
     * <p>
     * The "every public overload" half is the part that earns its keep. An assertion that only looked for <em>some</em>
     * annotated overload would be satisfied by the existing ones and so could not see a newly added, entirely ungated
     * overload of an already-gated entry point — which is exactly how a public API surface loses its guard without any
     * test noticing.
     * <p>
     * Private and package-private overloads are excluded because they are internal helpers that the Spring proxy never
     * intercepts; synthetic and bridge methods are excluded because javac generates them without annotations.
     * <p>
     * The search spans the whole type hierarchy — {@code clazz}, its superclasses and every interface it implements,
     * transitively — not just {@code clazz.getDeclaredMethods()}. A declared-methods-only scan cannot see an overload
     * that is not declared on the implementation, and the cheapest way to lose a guard is exactly that: add a
     * {@code default} overload to the interface delegating to the gated method, or move an overload onto an abstract
     * base. Spring proxies the public interface method, no annotation exists anywhere on it, and the entry point is
     * ungated. Each distinct signature is therefore resolved across the hierarchy and passes only if <em>some</em>
     * declaration of it carries a {@code @PreAuthorize} — which is also how Spring itself resolves the annotation, so a
     * guard living on the interface rather than the implementation is accepted.
     */
    private void assertEveryPublicOverloadIsGated(Class<?> clazz, String methodName, String expectedExpression) {
        Map<List<Class<?>>, List<Method>> declarationsBySignature = new LinkedHashMap<>();

        collectPublicOverloads(clazz, methodName, declarationsBySignature);

        boolean expectedExpressionFound = false;

        for (Map.Entry<List<Class<?>>, List<Method>> entry : declarationsBySignature.entrySet()) {
            PreAuthorize preAuthorize = null;

            for (Method declaration : entry.getValue()) {
                PreAuthorize declaredPreAuthorize = declaration.getAnnotation(PreAuthorize.class);

                if (declaredPreAuthorize != null) {
                    preAuthorize = declaredPreAuthorize;

                    if (declaredPreAuthorize.value()
                        .equals(expectedExpression)) {

                        expectedExpressionFound = true;

                        break;
                    }
                }
            }

            assertThat(preAuthorize)
                .as(
                    "Every public overload of " + methodName + " reachable through " + clazz.getSimpleName()
                        + " must be @PreAuthorize-protected, but " + describeSignature(entry.getValue(), methodName)
                        + " carries no annotation anywhere in the type hierarchy")
                .isNotNull();
        }

        assertThat(declarationsBySignature)
            .as(clazz.getSimpleName() + " must declare a public method named " + methodName)
            .isNotEmpty();

        assertThat(expectedExpressionFound)
            .as(
                clazz.getSimpleName() + " has no public overload of " + methodName
                    + " annotated with @PreAuthorize(" + expectedExpression + ")")
            .isTrue();
    }

    /**
     * Collects every public, non-synthetic, non-bridge declaration of {@code methodName} found on {@code type}, its
     * superclasses and its interfaces, keyed by erased parameter types so that an implementation and the interface
     * declaration it overrides land in the same bucket.
     */
    private void collectPublicOverloads(
        Class<?> type, String methodName, Map<List<Class<?>>, List<Method>> declarationsBySignature) {

        if (type == null || type == Object.class) {
            return;
        }

        for (Method method : type.getDeclaredMethods()) {
            if (!method.getName()
                .equals(methodName)) {
                continue;
            }

            if (method.isSynthetic() || method.isBridge() || !Modifier.isPublic(method.getModifiers())) {
                continue;
            }

            List<Class<?>> signature = Arrays.asList(method.getParameterTypes());

            declarationsBySignature.computeIfAbsent(signature, key -> new ArrayList<>())
                .add(method);
        }

        collectPublicOverloads(type.getSuperclass(), methodName, declarationsBySignature);

        for (Class<?> interfaceType : type.getInterfaces()) {
            collectPublicOverloads(interfaceType, methodName, declarationsBySignature);
        }
    }

    private String describeSignature(List<Method> declarations, String methodName) {
        Method declaration = declarations.getFirst();

        return declaration.getDeclaringClass()
            .getSimpleName() + "." + methodName + Arrays.toString(declaration.getParameterTypes());
    }

    private Method findImplMethod(Method interfaceMethod) {
        String interfaceName = interfaceMethod.getDeclaringClass()
            .getName();
        // e.g. com.bytechef.ee.automation.configuration.service.WorkspaceUserService
        // -> com.bytechef.ee.automation.configuration.service.WorkspaceUserServiceImpl
        String implName = interfaceName + "Impl";

        try {
            Class<?> implClass = Class.forName(implName);

            return implClass.getMethod(interfaceMethod.getName(), interfaceMethod.getParameterTypes());
        } catch (ClassNotFoundException | NoSuchMethodException exception) {
            throw new AssertionError(
                "Could not resolve implementation method for " + interfaceMethod, exception);
        }
    }
}
