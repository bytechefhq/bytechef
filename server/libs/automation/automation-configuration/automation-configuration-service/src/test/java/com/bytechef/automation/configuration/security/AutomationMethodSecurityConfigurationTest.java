/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.bytechef.automation.configuration.security;

import static org.assertj.core.api.Assertions.assertThat;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.hierarchicalroles.RoleHierarchy;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

@SuppressFBWarnings(
    value = "REDOS",
    justification = "The patterns scan this repository's own source files, and their only quantified groups are "
        + "optional (?), which cannot backtrack catastrophically.")
class AutomationMethodSecurityConfigurationTest {

    private static final String AUTOMATION_PUBLIC_KEY_PREFIX = "automation-v1:";
    private static final String AUTOMATION_PUBLIC_REST_ROOT =
        "ee/libs/automation/automation-configuration/automation-configuration-public-rest";
    private static final String EMBEDDED_INTERNAL_KEY_PREFIX = "embedded:";

    private static final String EMBEDDED_PATH_SCOPED =
        "connected-user scoped by the external user in the path, which the tenant's API key may act for";

    private static final String EMBEDDED_PRINCIPAL_SCOPED =
        "connected-user scoped by principal: the connected user is resolved from the caller's login";

    private static final String EMBEDDED_PUBLIC_KEY_PREFIX = "embedded-v1:";
    private static final String EMBEDDED_ROOT = "ee/libs/embedded";

    private static final List<String> SCANNED_ROOTS = List.of(
        "libs/ai", "libs/automation", "libs/platform", "ee/libs/ai", "ee/libs/automation", EMBEDDED_ROOT,
        "ee/libs/platform");

    private static final Map<String, String> GATED_DELEGATES = Map.ofEntries(
        Map.entry("AiAgentEvalGraphQlController#cancelAiAgentEvalRun", "AiAgentEvalFacadeImpl#cancelRun"),
        Map.entry("AiAgentEvalGraphQlController#createAiAgentEvalScenario", "AiAgentEvalFacadeImpl#createScenarios"),
        Map.entry("AiAgentEvalGraphQlController#createAiAgentEvalTest", "AiAgentEvalFacadeImpl#createTest"),
        Map.entry("AiAgentEvalGraphQlController#createAiAgentJudge", "AiAgentEvalFacadeImpl#createAgentJudge"),
        Map.entry("AiAgentEvalGraphQlController#createAiAgentScenarioJudge",
            "AiAgentEvalFacadeImpl#createScenarioJudge"),
        Map.entry("AiAgentEvalGraphQlController#createAiAgentScenarioToolSimulation",
            "AiAgentEvalFacadeImpl#saveToolSimulation"),
        Map.entry("AiAgentEvalGraphQlController#deleteAiAgentEvalScenario", "AiAgentEvalFacadeImpl#deleteScenario"),
        Map.entry("AiAgentEvalGraphQlController#deleteAiAgentEvalTest", "AiAgentEvalFacadeImpl#deleteTest"),
        Map.entry("AiAgentEvalGraphQlController#deleteAiAgentJudge", "AiAgentEvalFacadeImpl#deleteAgentJudge"),
        Map.entry("AiAgentEvalGraphQlController#deleteAiAgentScenarioJudge",
            "AiAgentEvalFacadeImpl#deleteScenarioJudge"),
        Map.entry("AiAgentEvalGraphQlController#deleteAiAgentScenarioToolSimulation",
            "AiAgentEvalFacadeImpl#deleteToolSimulation"),
        Map.entry("AiAgentEvalGraphQlController#startAiAgentEvalRun", "AiAgentEvalFacadeImpl#startRun"),
        Map.entry("AiAgentEvalGraphQlController#updateAiAgentEvalScenario", "AiAgentEvalFacadeImpl#updateScenario"),
        Map.entry("AiAgentEvalGraphQlController#updateAiAgentEvalTest", "AiAgentEvalFacadeImpl#updateTest"),
        Map.entry("AiAgentEvalGraphQlController#updateAiAgentJudge", "AiAgentEvalFacadeImpl#updateAgentJudge"),
        Map.entry("AiAgentEvalGraphQlController#updateAiAgentScenarioJudge",
            "AiAgentEvalFacadeImpl#updateScenarioJudge"),
        Map.entry("AiAgentEvalGraphQlController#updateAiAgentScenarioToolSimulation",
            "AiAgentEvalFacadeImpl#updateToolSimulation"),
        Map.entry("AiProviderApiController#deleteAiProvider", "AiProviderFacadeImpl#deleteAiProvider"),
        Map.entry("AiProviderApiController#enableAiProvider", "AiProviderFacadeImpl#updateAiProvider"),
        Map.entry("AiProviderApiController#updateAiProvider", "AiProviderFacadeImpl#updateAiProvider"),
        Map.entry("ApiCollectionApiController#createApiCollection", "ApiCollectionFacadeImpl#createApiCollection"),
        Map.entry("ApiCollectionApiController#deleteApiCollection", "ApiCollectionFacadeImpl#deleteApiCollection"),
        Map.entry("ApiCollectionApiController#updateApiCollection", "ApiCollectionFacadeImpl#updateApiCollection"),
        Map.entry("ApiCollectionEndpointApiController#createApiCollectionEndpoint",
            "ApiCollectionFacadeImpl#createApiCollectionEndpoint"),
        Map.entry("ApiCollectionEndpointApiController#deleteApiCollectionEndpoint",
            "ApiCollectionFacadeImpl#deleteApiCollectionEndpoint"),
        Map.entry("ApiCollectionEndpointApiController#updateApiCollectionEndpoint",
            "ApiCollectionFacadeImpl#updateApiCollectionEndpoint"),
        Map.entry("ApiCollectionTagApiController#updateApiCollectionTags",
            "ApiCollectionFacadeImpl#updateApiCollectionTags"),
        Map.entry("BillingApiController#cancelSubscription", "BillingSubscriptionFacadeImpl#cancelSubscription"),
        Map.entry("BillingApiController#createCheckoutSession",
            "BillingSubscriptionFacadeImpl#createCheckoutSession"),
        Map.entry("BillingApiController#reactivateSubscription",
            "BillingSubscriptionFacadeImpl#reactivateSubscription"),
        Map.entry("BillingApiController#upgradeSubscription", "BillingSubscriptionFacadeImpl#updateSubscription"),
        Map.entry("ConnectionApiController#createConnection", "WorkspaceConnectionFacadeImpl#create"),
        Map.entry("ConnectionApiController#deleteConnection", "WorkspaceConnectionFacadeImpl#delete"),
        Map.entry("ConnectionApiController#updateConnection", "WorkspaceConnectionFacadeImpl#update"),
        Map.entry("ConnectionGraphQlController#disconnectConnection",
            "WorkspaceConnectionFacadeImpl#disconnectConnection"),
        Map.entry("ConnectionReassignmentGraphQlController#markConnectionsPendingReassignment",
            "ConnectionReassignmentFacadeImpl#markConnectionsPendingReassignment"),
        Map.entry("ConnectionReassignmentGraphQlController#reassignAllConnections",
            "ConnectionReassignmentFacadeImpl#reassignAllConnections"),
        Map.entry("ConnectionReassignmentGraphQlController#reassignConnection",
            "ConnectionReassignmentFacadeImpl#reassignConnection"),
        Map.entry("ConnectionSharingGraphQlController#grantConnectionAccess",
            "WorkspaceConnectionSharingFacadeImpl#grantConnectionAccess"),
        Map.entry("ConnectionSharingGraphQlController#revokeConnectionAccess",
            "WorkspaceConnectionSharingFacadeImpl#revokeConnectionAccess"),
        Map.entry("ConnectionSharingGraphQlController#setConnectionVisibility",
            "WorkspaceConnectionSharingFacadeImpl#setConnectionVisibility"),
        Map.entry("ConnectionTagApiController#updateConnectionTags",
            "WorkspaceConnectionFacadeImpl#updateConnectionTags"),
        Map.entry("CustomComponentApiController#deployCustomComponent", "CustomComponentFacadeImpl#save"),
        Map.entry("CustomComponentGraphQlController#deleteCustomComponent", "CustomComponentFacadeImpl#delete"),
        Map.entry("GitConfigurationApiController#updateGitConfiguration", "GitConfigurationFacadeImpl#save"),
        Map.entry("IdentityProviderGraphQlController#createIdentityProvider", "IdentityProviderFacadeImpl#create"),
        Map.entry("IdentityProviderGraphQlController#deleteIdentityProvider", "IdentityProviderFacadeImpl#delete"),
        Map.entry("IdentityProviderGraphQlController#updateIdentityProvider", "IdentityProviderFacadeImpl#update"),
        Map.entry("KnowledgeBaseGraphQlController#createKnowledgeBase",
            "WorkspaceKnowledgeBaseFacadeImpl#createWorkspaceKnowledgeBase"),
        Map.entry("KnowledgeBaseGraphQlController#deleteKnowledgeBase",
            "WorkspaceKnowledgeBaseFacadeImpl#deleteWorkspaceKnowledgeBase"),
        Map.entry("LogFileGraphQlController#deleteJobFileLogs", "LogFileFacadeImpl#deleteLogEntries"),
        Map.entry("McpComponentGraphQlController#createMcpComponent", "McpServerFacadeImpl#createMcpComponent"),
        Map.entry("McpComponentGraphQlController#createMcpComponentWithTools", "McpServerFacadeImpl#create"),
        Map.entry("McpComponentGraphQlController#deleteMcpComponent", "McpServerFacadeImpl#deleteMcpComponent"),
        Map.entry("McpComponentGraphQlController#updateMcpComponentWithTools", "McpServerFacadeImpl#update"),
        Map.entry("McpProjectGraphQlController#createMcpProject", "McpProjectFacadeImpl#createMcpProject"),
        Map.entry("McpProjectGraphQlController#deleteMcpProject", "McpProjectFacadeImpl#deleteMcpProject"),
        Map.entry("McpProjectWorkflowGraphQlController#createMcpProjectWorkflow",
            "McpProjectWorkflowFacadeImpl#createMcpProjectWorkflow"),
        Map.entry("McpProjectWorkflowGraphQlController#deleteMcpProjectWorkflow",
            "McpProjectWorkflowFacadeImpl#deleteMcpProjectWorkflow"),
        Map.entry("McpProjectWorkflowGraphQlController#updateMcpProjectWorkflow",
            "McpProjectWorkflowFacadeImpl#updateMcpProjectWorkflow"),
        Map.entry("McpServerGraphQlController#deleteMcpServer", "McpServerFacadeImpl#deleteMcpServer"),
        Map.entry("McpServerGraphQlController#updateMcpServer", "McpServerFacadeImpl#updateMcpServer"),
        Map.entry("McpServerGraphQlController#updateMcpServerTags", "McpServerFacadeImpl#updateMcpServerTags"),
        Map.entry("McpToolGraphQlController#createMcpTool", "McpServerFacadeImpl#createMcpTool"),
        Map.entry("McpToolGraphQlController#deleteMcpTool", "McpServerFacadeImpl#deleteMcpTool"),
        Map.entry("McpToolGraphQlController#updateMcpTool", "McpServerFacadeImpl#updateMcpTool"),
        Map.entry("OrganizationConnectionGraphQlController#createOrganizationConnection",
            "OrganizationConnectionFacadeImpl#create"),
        Map.entry("OrganizationConnectionGraphQlController#deleteOrganizationConnection",
            "OrganizationConnectionFacadeImpl#delete"),
        Map.entry("OrganizationConnectionGraphQlController#updateOrganizationConnection",
            "OrganizationConnectionFacadeImpl#update"),
        Map.entry("ProjectApiController#createProject", "ProjectFacadeImpl#createProject"),
        Map.entry("ProjectApiController#deleteProject", "ProjectFacadeImpl#deleteProject"),
        Map.entry("ProjectApiController#duplicateProject", "ProjectFacadeImpl#duplicateProject"),
        Map.entry("ProjectApiController#importProject", "ProjectFacadeImpl#importProject"),
        Map.entry("ProjectApiController#publishProject", "ProjectFacadeImpl#publishProject"),
        Map.entry("ProjectApiController#updateProject", "ProjectFacadeImpl#updateProject"),
        Map.entry("ProjectCodeWorkflowApiController#deployProject", "ProjectCodeWorkflowFacadeImpl#save"),
        Map.entry("ProjectDeploymentApiController#createProjectDeployment",
            "ProjectDeploymentFacadeImpl#createProjectDeployment"),
        Map.entry("ProjectDeploymentApiController#createProjectDeploymentWorkflowJob",
            "ProjectDeploymentFacadeImpl#createProjectDeploymentWorkflowJob"),
        Map.entry("ProjectDeploymentApiController#deleteProjectDeployment",
            "ProjectDeploymentFacadeImpl#deleteProjectDeployment"),
        Map.entry("ProjectDeploymentApiController#enableProjectDeployment",
            "ProjectDeploymentFacadeImpl#enableProjectDeployment"),
        Map.entry("ProjectDeploymentApiController#enableProjectDeploymentWorkflow",
            "ProjectDeploymentFacadeImpl#enableProjectDeploymentWorkflow"),
        Map.entry("ProjectDeploymentApiController#updateProjectDeployment",
            "ProjectDeploymentFacadeImpl#updateProjectDeployment"),
        Map.entry("ProjectDeploymentApiController#updateProjectDeploymentWorkflow",
            "ProjectDeploymentFacadeImpl#updateProjectDeploymentWorkflow"),
        Map.entry("ProjectDeploymentTagApiController#updateProjectDeploymentTags",
            "ProjectDeploymentFacadeImpl#updateProjectDeploymentTags"),
        Map.entry("ProjectGitApiController#pullProjectFromGit", "ProjectGitFacadeImpl#pullProjectFromGit"),
        Map.entry("ProjectGraphQlController#deleteSharedProject", "ProjectFacadeImpl#deleteSharedProject"),
        Map.entry("ProjectGraphQlController#exportSharedProject", "ProjectFacadeImpl#exportSharedProject"),
        Map.entry("ProjectGraphQlController#importProjectTemplate", "ProjectFacadeImpl#importProjectTemplate"),
        Map.entry("ProjectWorkflowGraphQlController#deleteSharedWorkflow",
            "ProjectWorkflowFacadeImpl#deleteSharedWorkflow"),
        Map.entry("ProjectWorkflowGraphQlController#exportSharedWorkflow",
            "ProjectWorkflowFacadeImpl#exportSharedWorkflow"),
        Map.entry("ProjectWorkflowGraphQlController#importWorkflowTemplate",
            "ProjectWorkflowFacadeImpl#importWorkflowTemplate"),
        Map.entry("UserGraphQlController#deleteUser", "UserManagementFacadeImpl#deleteUser"),
        Map.entry("UserGraphQlController#inviteUser", "UserManagementFacadeImpl#inviteUser"),
        Map.entry("UserGraphQlController#updateUser", "UserManagementFacadeImpl#updateUserRole"),
        Map.entry("WebhookTriggerTestApiController#startWebhookTriggerTest",
            "ProjectWebhookTriggerTestFacadeImpl#startWebhookTriggerTest"),
        Map.entry("WebhookTriggerTestApiController#stopWebhookTriggerTest",
            "ProjectWebhookTriggerTestFacadeImpl#stopWebhookTriggerTest"),
        Map.entry("WorkflowApiController#createProjectWorkflow", "ProjectWorkflowFacadeImpl#addWorkflow"),
        Map.entry("WorkflowApiController#deleteWorkflow", "ProjectWorkflowFacadeImpl#deleteWorkflow"),
        Map.entry("WorkflowApiController#duplicateWorkflow", "ProjectWorkflowFacadeImpl#duplicateWorkflow"),
        Map.entry("WorkflowApiController#updateWorkflow", "ProjectWorkflowFacadeImpl#updateWorkflow"),
        Map.entry("WorkflowNodeParameterApiController#deleteClusterElementParameter",
            "WorkflowNodeParameterFacadeImpl#deleteClusterElementParameter"),
        Map.entry("WorkflowNodeParameterApiController#deleteWorkflowNodeParameter",
            "WorkflowNodeParameterFacadeImpl#deleteWorkflowNodeParameter"),
        Map.entry("WorkflowNodeParameterApiController#updateClusterElementParameter",
            "WorkflowNodeParameterFacadeImpl#updateClusterElementParameter"),
        Map.entry("WorkflowNodeParameterApiController#updateWorkflowNodeParameter",
            "WorkflowNodeParameterFacadeImpl#updateWorkflowNodeParameter"),
        Map.entry("WorkflowNodeScriptGraphQlController#testClusterElementScript",
            "WorkflowNodeScriptFacadeImpl#testClusterElementScript"),
        Map.entry("WorkflowNodeScriptGraphQlController#testWorkflowNodeScript",
            "WorkflowNodeScriptFacadeImpl#testWorkflowNodeScript"),
        Map.entry("WorkflowNodeTestOutputApiController#deleteWorkflowNodeTestOutput",
            "WorkflowNodeTestOutputFacadeImpl#deleteWorkflowNodeTestOutput"),
        Map.entry("WorkflowNodeTestOutputApiController#saveWorkflowNodeTestOutput",
            "WorkflowNodeTestOutputFacadeImpl#saveWorkflowNodeTestOutput"),
        Map.entry("WorkflowNodeTestOutputApiController#uploadWorkflowNodeSampleOutput",
            "WorkflowNodeTestOutputFacadeImpl#saveWorkflowNodeSampleOutput"),
        Map.entry("WorkflowNodeTestOutputGraphQlController#saveClusterElementTestOutput",
            "WorkflowNodeTestOutputFacadeImpl#saveClusterElementTestOutput"),
        Map.entry("WorkflowTestApiController#startWorkflowTest", "TestWorkflowExecutorImpl#executeAsync"),
        Map.entry("WorkflowTestApiController#stopWorkflowTest", "TestWorkflowExecutorImpl#stop"),
        Map.entry("WorkflowTestConfigurationApiController#deleteWorkflowTestConfigurationConnection",
            "WorkflowTestConfigurationFacadeImpl#deleteWorkflowTestConfigurationConnection"),
        Map.entry("WorkflowTestConfigurationApiController#saveWorkflowTestConfiguration",
            "WorkflowTestConfigurationFacadeImpl#saveWorkflowTestConfiguration"),
        Map.entry("WorkflowTestConfigurationApiController#saveWorkflowTestConfigurationInputs",
            "WorkflowTestConfigurationFacadeImpl#saveWorkflowTestConfigurationInputs"),
        Map.entry("WorkflowTestConfigurationGraphQlController#saveClusterElementTestConfigurationConnection",
            "WorkflowTestConfigurationFacadeImpl#saveClusterElementTestConfigurationConnection"),
        Map.entry("WorkflowTestConfigurationGraphQlController#saveWorkflowTestConfigurationConnection",
            "WorkflowTestConfigurationFacadeImpl#saveWorkflowTestConfigurationConnection"),
        Map.entry("WorkspaceApiController#createWorkspace", "WorkspaceFacadeImpl#createWorkspace"),
        Map.entry("WorkspaceApiController#deleteWorkspace", "WorkspaceFacadeImpl#deleteWorkspace"),
        Map.entry("WorkspaceApiController#updateWorkspace", "WorkspaceFacadeImpl#updateWorkspace"),
        Map.entry("WorkspaceApiKeyGraphQlController#deleteWorkspaceApiKey", "WorkspaceApiKeyFacadeImpl#delete"),
        Map.entry("WorkspaceMcpServerGraphQlController#createWorkspaceMcpServer",
            "WorkspaceMcpServerFacadeImpl#createWorkspaceMcpServer"),
        Map.entry("WorkspaceMcpServerGraphQlController#deleteWorkspaceMcpServer",
            "WorkspaceMcpServerFacadeImpl#deleteWorkspaceMcpServer"),
        Map.entry("embedded:ConnectionApiController#createConnection", "ConnectionFacadeImpl#createConnection"),
        Map.entry("embedded:ConnectionApiController#deleteConnection", "ConnectionFacadeImpl#deleteConnection"),
        Map.entry("embedded:ConnectionApiController#updateConnection", "ConnectionFacadeImpl#updateConnection"),
        Map.entry(
            "embedded:ConnectionTagApiController#updateConnectionTags",
            "ConnectionFacadeImpl#updateConnectionTags"));

    private static final Map<String, String> AUTHORIZED_OTHERWISE = Map.ofEntries(
        Map.entry(
            "A2AServerController#handleJsonRpc",
            "permit-all agent endpoint addressed by the A2A server's secret key"),
        Map.entry(
            "AccountController#acceptInvitation", "pre-login invitation acceptance, authorized by the activation key"),
        Map.entry("AccountController#changePassword", "acts on the signed-in account only"),
        Map.entry("AccountController#disableMfa", "acts on the signed-in account only"),
        Map.entry("AccountController#enableMfa", "acts on the signed-in account only"),
        Map.entry("AccountController#finishPasswordReset", "pre-login password reset, authorized by the reset key"),
        Map.entry("AccountController#invalidateSession", "acts on the signed-in account only"),
        Map.entry("AccountController#registerAccount", "pre-login self-registration"),
        Map.entry("AccountController#requestPasswordReset", "pre-login password reset request"),
        Map.entry("AccountController#saveAccount", "acts on the signed-in account only"),
        Map.entry("AccountController#sendActivationEmail", "pre-login activation mail"),
        Map.entry("AccountController#setupMfa", "acts on the signed-in account only"),
        Map.entry("AccountController#unlinkProvider", "acts on the signed-in account only"),
        Map.entry("AiAgentTestApiController#stopAiAgentTest", "addressed by the random test id handed to the caller"),
        Map.entry("AiSkillGraphQlController#createAdditionalFilesInSkill",
            "AiSkillFacadeImpl checks the skill owner"),
        Map.entry("AiSkillGraphQlController#createAiSkill", "creates a skill owned by the caller"),
        Map.entry("AiSkillGraphQlController#createAiSkillFromInstructions", "creates a skill owned by the caller"),
        Map.entry("AiSkillGraphQlController#deleteAiSkill", "AiSkillFacadeImpl checks the skill owner"),
        Map.entry("AiSkillGraphQlController#removeFileInSkill", "AiSkillFacadeImpl checks the skill owner"),
        Map.entry("AiSkillGraphQlController#updateAiSkill", "AiSkillFacadeImpl checks the skill owner"),
        Map.entry("AiSkillGraphQlController#updateAiSkillContent", "AiSkillFacadeImpl checks the skill owner"),
        Map.entry("AiSkillGraphQlController#updateAiSkillTags", "AiSkillFacadeImpl checks the skill owner"),
        Map.entry("ApiKeyGraphQlController#createApiKey", "ApiKeyFacadeImpl requires a tenant admin"),
        Map.entry("ApiKeyGraphQlController#deleteApiKey", "ApiKeyFacadeImpl checks the caller owns the key"),
        Map.entry("ApiKeyGraphQlController#updateApiKey", "ApiKeyFacadeImpl checks the caller owns the key"),
        Map.entry(
            "ApiPlatformHandlerController#getBasePath",
            "template hook of AbstractApiPlatformEndpointController, not an endpoint"),
        Map.entry(
            "ApiPlatformHandlerController#getEnvironment",
            "template hook of AbstractApiPlatformEndpointController, not an endpoint"),
        Map.entry(
            "ApiPlatformHandlerController#getSearchableApiCollections",
            "template hook of AbstractApiPlatformEndpointController, not an endpoint"),
        Map.entry(
            "AppApiEndpointController#doHandle",
            "app runtime, authenticated by the app secret key and confined to the calling app's own bindings"),
        Map.entry(
            "AppApiEndpointController#executeEndpoint",
            "app runtime, authenticated by the app secret key and confined to the calling app's own bindings"),
        Map.entry(
            "AppApiEndpointController#executeWorkflowSync",
            "app runtime, authenticated by the app secret key and confined to the calling app's own bindings"),
        Map.entry(
            "AppApiEndpointController#getBasePath",
            "template hook of AbstractApiPlatformEndpointController, not an endpoint"),
        Map.entry(
            "AppApiEndpointController#getEnvironment",
            "template hook of AbstractApiPlatformEndpointController, not an endpoint"),
        Map.entry(
            "AppApiEndpointController#getSearchableApiCollections",
            "template hook of AbstractApiPlatformEndpointController, not an endpoint"),
        Map.entry(
            "AppApiEndpointController#notFound",
            "template hook of AbstractApiPlatformEndpointController, not an endpoint"),
        Map.entry(
            "AppApiEndpointController#unavailable",
            "template hook of AbstractApiPlatformEndpointController, not an endpoint"),
        Map.entry(
            "AppConnectionApiController#executeAction",
            "app runtime, authenticated by the app secret key and confined to the calling app's own bindings"),
        Map.entry(
            "AppProxyApiController#proxy",
            "app runtime, authenticated by the app secret key and confined to the calling app's own bindings"),
        Map.entry(
            "AppToolApiController#executeTool",
            "app runtime, authenticated by the app secret key and confined to the calling app's own bindings"),
        Map.entry(
            "AppWorkflowApiController#executeWorkflow",
            "app runtime, authenticated by the app secret key and confined to the calling app's own bindings"),
        Map.entry(
            "AppConversationApiController#answerRequest",
            "app runtime, authenticated by the app secret key and confined to the agents the app's accepted needs name"),
        Map.entry(
            "AppConversationApiController#deleteConversation",
            "app runtime, authenticated by the app secret key and confined to the agents the app's accepted needs name"),
        Map.entry(
            "AppConversationApiController#deleteFile",
            "app runtime, authenticated by the app secret key and confined to the agents the app's accepted needs name"),
        Map.entry(
            "AppConversationApiController#handleConfigurationException",
            "error answer of the app runtime, not an endpoint"),
        Map.entry(
            "AppConversationApiController#handleExecutionException",
            "error answer of the app runtime, not an endpoint"),
        Map.entry(
            "AppConversationApiController#handleIllegalArgumentException",
            "error answer of the app runtime, not an endpoint"),
        Map.entry(
            "AppConversationApiController#handleOtherMethodOfGetPaths",
            "app runtime, only answers that the path or method does not exist"),
        Map.entry(
            "AppConversationApiController#handleOtherMethodOfItemPaths",
            "app runtime, only answers that the path or method does not exist"),
        Map.entry(
            "AppConversationApiController#handleOtherMethodOfPostPaths",
            "app runtime, only answers that the path or method does not exist"),
        Map.entry(
            "AppConversationApiController#handleUnknownPath",
            "app runtime, only answers that the path or method does not exist"),
        Map.entry(
            "AppConversationApiController#sendMessage",
            "app runtime, authenticated by the app secret key and confined to the agents the app's accepted needs name"),
        Map.entry(
            "AppConversationApiController#stopAnswer",
            "app runtime, authenticated by the app secret key and confined to the agents the app's accepted needs name"),
        Map.entry(
            "AppConversationApiController#uploadFile",
            "app runtime, authenticated by the app secret key and confined to the agents the app's accepted needs name"),
        Map.entry(
            "ByteChefAppConversationApiController#answerRequest",
            "ByteChefAppCallAuthorizerImpl requires APP_USE on the instance, and APP_MANAGE in Development"),
        Map.entry(
            "ByteChefAppConversationApiController#deleteConversation",
            "ByteChefAppCallAuthorizerImpl requires APP_USE on the instance, and APP_MANAGE in Development"),
        Map.entry(
            "ByteChefAppConversationApiController#sendMessage",
            "ByteChefAppCallAuthorizerImpl requires APP_USE on the instance, and APP_MANAGE in Development"),
        Map.entry(
            "ByteChefAppConversationApiController#stopAnswer",
            "ByteChefAppCallAuthorizerImpl requires APP_USE on the instance, and APP_MANAGE in Development"),
        Map.entry(
            "ByteChefAppFileApiController#deleteChatFile",
            "ByteChefAppCallAuthorizerImpl requires APP_USE on the instance, and APP_MANAGE in Development"),
        Map.entry(
            "ByteChefAppFileApiController#uploadChatFile",
            "ByteChefAppCallAuthorizerImpl requires APP_USE on the instance, and APP_MANAGE in Development"),
        Map.entry(
            "ByteChefAppCallApiController#call",
            "ByteChefAppCallAuthorizerImpl requires APP_USE on the instance, and APP_MANAGE in Development"),
        Map.entry(
            "AppApiEndpointController#isEndpointCallable",
            "template hook of AbstractApiPlatformEndpointController, not an endpoint"),
        Map.entry(
            "AppTableApiController#deleteRow",
            "app runtime, authenticated by the app secret key and confined to the tables the app's accepted needs name"),
        Map.entry(
            "AppTableApiController#handleConfigurationException",
            "error answer of the app runtime, not an endpoint"),
        Map.entry(
            "AppTableApiController#handleExecutionException",
            "error answer of the app runtime, not an endpoint"),
        Map.entry(
            "AppTableApiController#handleIllegalArgumentException",
            "error answer of the app runtime, not an endpoint"),
        Map.entry(
            "AppTableApiController#handleOtherMethodOfPostPaths",
            "app runtime, only answers that the path or method does not exist"),
        Map.entry(
            "AppTableApiController#handleOtherMethodOfRowPath",
            "app runtime, only answers that the path or method does not exist"),
        Map.entry(
            "AppTableApiController#handleOtherMethodOfTablesPath",
            "app runtime, only answers that the path or method does not exist"),
        Map.entry(
            "AppTableApiController#handleUnknownPath",
            "app runtime, only answers that the path or method does not exist"),
        Map.entry(
            "AppTableApiController#insertRow",
            "app runtime, authenticated by the app secret key and confined to the tables the app's accepted needs name"),
        Map.entry(
            "AppTableApiController#options",
            "app runtime, authenticated by the app secret key and confined to the tables the app's accepted needs name"),
        Map.entry(
            "AppTableApiController#queryRows",
            "app runtime, authenticated by the app secret key and confined to the tables the app's accepted needs name"),
        Map.entry(
            "AppTableApiController#summarize",
            "app runtime, authenticated by the app secret key and confined to the tables the app's accepted needs name"),
        Map.entry(
            "AppTableApiController#updateRow",
            "app runtime, authenticated by the app secret key and confined to the tables the app's accepted needs name"),
        Map.entry(
            "AppTableApiController#getFile",
            "app runtime, authenticated by the app secret key and confined to the tables the app's accepted needs name"),
        Map.entry(
            "AppTableApiController#uploadFile",
            "app runtime, authenticated by the app secret key and confined to the tables the app's accepted needs name, "
                + "and to a signed-in person"),
        Map.entry(
            "ByteChefAppFileApiController#getFile",
            "ByteChefAppCallAuthorizerImpl requires APP_USE on the instance, and APP_MANAGE in Development"),
        Map.entry(
            "ByteChefAppFileApiController#uploadFile",
            "ByteChefAppCallAuthorizerImpl requires APP_USE on the instance, and APP_MANAGE in Development"),
        Map.entry("ApprovalController#approve", "permit-all inbound callback addressed by an approval id"),
        Map.entry(
            "ApprovalController#approveFromConfirmationPage",
            "permit-all inbound callback addressed by an approval id, posted from its confirmation page"),
        Map.entry(
            "ApprovalShortTokenController#mint",
            "permit-all, shortens an approval token the caller already holds and reads no stored resource"),
        Map.entry(
            "ApprovalFormApiController#submitApprovalFormResponse",
            "JobResumeFacadeImpl accepts only a signed-in account listed as a respondent"),
        Map.entry("BillingWebhookApiController#handleWebhook", "Stripe webhook, verified by its signature"),
        Map.entry("CopilotApiController#chat", "checks the workflow scope in its body"),
        Map.entry(
            "EnvironmentPromotionGraphQlController#linkEnvironmentPromotionTarget",
            "EnvironmentPromotionFacadeImpl dispatches to the contributor of the resource type, and the only one that "
                + "supports linking carries its own gate"),
        Map.entry(
            "EnvironmentPromotionGraphQlController#promoteToEnvironment",
            "EnvironmentPromotionFacadeImpl dispatches to the contributor of the resource type, and each contributor "
                + "carries its own gate"),
        Map.entry("JobResumeController#resume", "permit-all inbound callback addressed by a resume id"),
        Map.entry(
            "JobResumeController#resumeStreaming",
            "permit-all inbound callback addressed by a resume id, streaming its events"),
        Map.entry(
            "McpProjectGraphQlController#updateMcpProject",
            "McpProjectService and McpProjectWorkflowService gate MCP_VIEW and MCP_EDIT inside the transaction"),
        Map.entry("OAuth2ApiController#getOAuth2AuthorizationParameters",
            "computes parameters, reads no stored resource"),
        Map.entry("ProjectTagApiController#updateProjectTags", "ProjectServiceImpl.update gates WORKFLOW_EDIT"),
        Map.entry("ScimGroupController#createGroup", "SCIM, authenticated by the SCIM bearer token"),
        Map.entry("ScimGroupController#deleteGroup", "SCIM, authenticated by the SCIM bearer token"),
        Map.entry("ScimGroupController#patchGroup", "SCIM, authenticated by the SCIM bearer token"),
        Map.entry("ScimGroupController#replaceGroup", "SCIM, authenticated by the SCIM bearer token"),
        Map.entry("ScimUserController#createUser", "SCIM, authenticated by the SCIM bearer token"),
        Map.entry("ScimUserController#deleteUser", "SCIM, authenticated by the SCIM bearer token"),
        Map.entry("ScimUserController#patchUser", "SCIM, authenticated by the SCIM bearer token"),
        Map.entry("ScimUserController#replaceUser", "SCIM, authenticated by the SCIM bearer token"),
        Map.entry("SlackInteractivityController#handleInteractivity", "Slack callback, verified by its signature"),
        Map.entry(
            "TelegramInteractivityController#handleInteractivity",
            "Telegram callback, authenticated by the secret-token header"),
        Map.entry("WebhookTriggerController#executeWorkflow",
            "permit-all inbound webhook addressed by an execution id"),
        Map.entry("WebhookTriggerController#sseStreamWorkflow",
            "permit-all inbound webhook addressed by an execution id"),
        Map.entry("WebhookTriggerTestController#executeWorkflow",
            "permit-all inbound webhook addressed by an execution id"),
        Map.entry("WhatsAppInteractivityController#handleInteractivity", "Meta callback, verified by its signature"),
        Map.entry(
            "WorkflowNodeScriptGraphQlController#stopScriptTest",
            "WorkflowNodeScriptFacadeImpl stops only a script test the caller started"),
        Map.entry("WorkflowSchemaGeneratorApiController#generateSchema",
            "computes a schema from the request body only"),
        Map.entry("WorkspaceApiKeyGraphQlController#updateWorkspaceApiKey",
            "ApiKeyFacadeImpl checks the caller owns the key"),
        Map.entry(
            "automation-v1:ProjectDeploymentApiController#disableProjectDeployment",
            "EnvironmentProjectDeploymentFacadeImpl.enableProjectDeployment gates DEPLOYMENT_PUSH, called through a "
                + "private method"),
        Map.entry(
            "automation-v1:ProjectDeploymentApiController#enableProjectDeployment",
            "EnvironmentProjectDeploymentFacadeImpl.enableProjectDeployment gates DEPLOYMENT_PUSH, called through a "
                + "private method"),
        Map.entry("embedded-v1:AccountingAccountApiController#createAccount", EMBEDDED_PRINCIPAL_SCOPED),
        Map.entry("embedded-v1:AccountingAccountApiController#getAccount", EMBEDDED_PRINCIPAL_SCOPED),
        Map.entry("embedded-v1:AccountingAccountApiController#listAccounts", EMBEDDED_PRINCIPAL_SCOPED),
        Map.entry("embedded-v1:AccountingAccountApiController#updateAccount", EMBEDDED_PRINCIPAL_SCOPED),
        Map.entry("embedded-v1:ActionApiController#executeAction", EMBEDDED_PATH_SCOPED),
        Map.entry("embedded-v1:AppEventTriggerApiController#fireAppEvent", EMBEDDED_PATH_SCOPED),
        Map.entry("embedded-v1:AppEventTriggerApiController#fireFrontendAppEvent", EMBEDDED_PRINCIPAL_SCOPED),
        Map.entry("embedded-v1:ConnectedUserApiController#updateConnectedUser", EMBEDDED_PATH_SCOPED),
        Map.entry("embedded-v1:ConnectedUserApiController#updateFrontendConnectedUser", EMBEDDED_PRINCIPAL_SCOPED),
        Map.entry("embedded-v1:ConnectedUserCopilotApiController#copilotChat", EMBEDDED_PRINCIPAL_SCOPED),
        Map.entry(
            "embedded-v1:ConnectedUserProjectWorkflowApiController#copyFrontendWorkflowTemplate",
            EMBEDDED_PRINCIPAL_SCOPED),
        Map.entry("embedded-v1:ConnectedUserProjectWorkflowApiController#copyWorkflowTemplate", EMBEDDED_PATH_SCOPED),
        Map.entry(
            "embedded-v1:ConnectedUserProjectWorkflowApiController#createFrontendProjectWorkflow",
            EMBEDDED_PRINCIPAL_SCOPED),
        Map.entry(
            "embedded-v1:ConnectedUserProjectWorkflowApiController#createFrontendProjectWorkflowFromPrompt",
            EMBEDDED_PRINCIPAL_SCOPED),
        Map.entry("embedded-v1:ConnectedUserProjectWorkflowApiController#createProjectWorkflow", EMBEDDED_PATH_SCOPED),
        Map.entry(
            "embedded-v1:ConnectedUserProjectWorkflowApiController#createProjectWorkflowFromPrompt",
            EMBEDDED_PATH_SCOPED),
        Map.entry(
            "embedded-v1:ConnectedUserProjectWorkflowApiController#deleteFrontendProjectWorkflow",
            EMBEDDED_PRINCIPAL_SCOPED),
        Map.entry("embedded-v1:ConnectedUserProjectWorkflowApiController#deleteProjectWorkflow", EMBEDDED_PATH_SCOPED),
        Map.entry(
            "embedded-v1:ConnectedUserProjectWorkflowApiController#deprovisionFrontendWorkflowReference",
            EMBEDDED_PRINCIPAL_SCOPED),
        Map.entry(
            "embedded-v1:ConnectedUserProjectWorkflowApiController#deprovisionWorkflowReference",
            EMBEDDED_PATH_SCOPED),
        Map.entry(
            "embedded-v1:ConnectedUserProjectWorkflowApiController#disableFrontendProjectWorkflow",
            EMBEDDED_PRINCIPAL_SCOPED),
        Map.entry(
            "embedded-v1:ConnectedUserProjectWorkflowApiController#disableProjectWorkflow",
            EMBEDDED_PRINCIPAL_SCOPED),
        Map.entry(
            "embedded-v1:ConnectedUserProjectWorkflowApiController#enableFrontendProjectWorkflow",
            EMBEDDED_PRINCIPAL_SCOPED),
        Map.entry(
            "embedded-v1:ConnectedUserProjectWorkflowApiController#enableProjectWorkflow",
            EMBEDDED_PRINCIPAL_SCOPED),
        Map.entry(
            "embedded-v1:ConnectedUserProjectWorkflowApiController#getFrontendAutomationComponentInputOptions",
            EMBEDDED_PRINCIPAL_SCOPED),
        Map.entry(
            "embedded-v1:ConnectedUserProjectWorkflowApiController#provisionFrontendWorkflowReference",
            EMBEDDED_PRINCIPAL_SCOPED),
        Map.entry(
            "embedded-v1:ConnectedUserProjectWorkflowApiController#provisionWorkflowReference",
            EMBEDDED_PATH_SCOPED),
        Map.entry(
            "embedded-v1:ConnectedUserProjectWorkflowApiController#publishFrontendProjectWorkflow",
            EMBEDDED_PRINCIPAL_SCOPED),
        Map.entry("embedded-v1:ConnectedUserProjectWorkflowApiController#publishProjectWorkflow", EMBEDDED_PATH_SCOPED),
        Map.entry(
            "embedded-v1:ConnectedUserProjectWorkflowApiController#updateFrontendProjectWorkflow",
            EMBEDDED_PRINCIPAL_SCOPED),
        Map.entry(
            "embedded-v1:ConnectedUserProjectWorkflowApiController#updateFrontendProjectWorkflowFromPrompt",
            EMBEDDED_PRINCIPAL_SCOPED),
        Map.entry(
            "embedded-v1:ConnectedUserProjectWorkflowApiController#updateFrontendProjectWorkflowInputs",
            EMBEDDED_PRINCIPAL_SCOPED),
        Map.entry(
            "embedded-v1:ConnectedUserProjectWorkflowApiController#updateFrontendWorkflowConfigurationConnection",
            EMBEDDED_PRINCIPAL_SCOPED),
        Map.entry("embedded-v1:ConnectedUserProjectWorkflowApiController#updateProjectWorkflow", EMBEDDED_PATH_SCOPED),
        Map.entry(
            "embedded-v1:ConnectedUserProjectWorkflowApiController#updateProjectWorkflowFromPrompt",
            EMBEDDED_PATH_SCOPED),
        Map.entry(
            "embedded-v1:ConnectedUserProjectWorkflowApiController#updateProjectWorkflowInputs",
            EMBEDDED_PATH_SCOPED),
        Map.entry(
            "embedded-v1:ConnectedUserProjectWorkflowApiController#updateWorkflowConfigurationConnection",
            EMBEDDED_PATH_SCOPED),
        Map.entry("embedded-v1:CrmAccountApiController#createAccount", EMBEDDED_PRINCIPAL_SCOPED),
        Map.entry("embedded-v1:CrmAccountApiController#getAccount", EMBEDDED_PRINCIPAL_SCOPED),
        Map.entry("embedded-v1:CrmAccountApiController#listAccounts", EMBEDDED_PRINCIPAL_SCOPED),
        Map.entry("embedded-v1:CrmAccountApiController#updateAccount", EMBEDDED_PRINCIPAL_SCOPED),
        Map.entry(
            "embedded-v1:IntegrationInstanceApiController#createFrontendIntegrationInstance",
            EMBEDDED_PRINCIPAL_SCOPED),
        Map.entry("embedded-v1:IntegrationInstanceApiController#createIntegrationInstance", EMBEDDED_PATH_SCOPED),
        Map.entry(
            "embedded-v1:IntegrationInstanceApiController#deleteFrontendIntegrationInstance",
            EMBEDDED_PRINCIPAL_SCOPED),
        Map.entry("embedded-v1:IntegrationInstanceApiController#deleteIntegrationInstance", EMBEDDED_PATH_SCOPED),
        Map.entry(
            "embedded-v1:IntegrationInstanceWorkflowApiController#disableFrontendIntegrationInstanceWorkflow",
            EMBEDDED_PRINCIPAL_SCOPED),
        Map.entry(
            "embedded-v1:IntegrationInstanceWorkflowApiController#disableIntegrationInstanceWorkflow",
            EMBEDDED_PATH_SCOPED),
        Map.entry(
            "embedded-v1:IntegrationInstanceWorkflowApiController#enableFrontendIntegrationInstanceWorkflow",
            EMBEDDED_PRINCIPAL_SCOPED),
        Map.entry(
            "embedded-v1:IntegrationInstanceWorkflowApiController#enableIntegrationInstanceWorkflow",
            EMBEDDED_PATH_SCOPED),
        Map.entry(
            "embedded-v1:IntegrationInstanceWorkflowApiController#getComponentInputOptions",
            EMBEDDED_PATH_SCOPED),
        Map.entry(
            "embedded-v1:IntegrationInstanceWorkflowApiController#getFrontendComponentInputOptions",
            EMBEDDED_PRINCIPAL_SCOPED),
        Map.entry(
            "embedded-v1:IntegrationInstanceWorkflowApiController#updateFrontendIntegrationInstanceWorkflow",
            EMBEDDED_PRINCIPAL_SCOPED),
        Map.entry(
            "embedded-v1:IntegrationInstanceWorkflowApiController#updateIntegrationInstanceWorkflow",
            EMBEDDED_PATH_SCOPED),
        Map.entry(
            "embedded-v1:McpAutomationWorkflowApiController#disableFrontendMcpAutomationWorkflow",
            EMBEDDED_PRINCIPAL_SCOPED),
        Map.entry(
            "embedded-v1:McpAutomationWorkflowApiController#disableMcpAutomationWorkflow",
            EMBEDDED_PATH_SCOPED),
        Map.entry(
            "embedded-v1:McpAutomationWorkflowApiController#enableFrontendMcpAutomationWorkflow",
            EMBEDDED_PRINCIPAL_SCOPED),
        Map.entry(
            "embedded-v1:McpAutomationWorkflowApiController#enableMcpAutomationWorkflow",
            EMBEDDED_PATH_SCOPED),
        Map.entry(
            "embedded-v1:McpIntegrationInstanceToolApiController#disableFrontendMcpIntegrationInstanceTool",
            EMBEDDED_PRINCIPAL_SCOPED),
        Map.entry(
            "embedded-v1:McpIntegrationInstanceToolApiController#disableMcpIntegrationInstanceTool",
            EMBEDDED_PATH_SCOPED),
        Map.entry(
            "embedded-v1:McpIntegrationInstanceToolApiController#enableFrontendMcpIntegrationInstanceTool",
            EMBEDDED_PRINCIPAL_SCOPED),
        Map.entry(
            "embedded-v1:McpIntegrationInstanceToolApiController#enableMcpIntegrationInstanceTool",
            EMBEDDED_PATH_SCOPED),
        Map.entry(
            "embedded-v1:McpIntegrationInstanceWorkflowApiController#disableFrontendMcpIntegrationInstanceWorkflow",
            EMBEDDED_PRINCIPAL_SCOPED),
        Map.entry(
            "embedded-v1:McpIntegrationInstanceWorkflowApiController#disableMcpIntegrationInstanceWorkflow",
            EMBEDDED_PATH_SCOPED),
        Map.entry(
            "embedded-v1:McpIntegrationInstanceWorkflowApiController#enableFrontendMcpIntegrationInstanceWorkflow",
            EMBEDDED_PRINCIPAL_SCOPED),
        Map.entry(
            "embedded-v1:McpIntegrationInstanceWorkflowApiController#enableMcpIntegrationInstanceWorkflow",
            EMBEDDED_PATH_SCOPED),
        Map.entry(
            "embedded-v1:McpIntegrationInstanceWorkflowApiController#updateFrontendMcpIntegrationInstanceWorkflow",
            EMBEDDED_PRINCIPAL_SCOPED),
        Map.entry("embedded-v1:RequestTriggerApiController#executeFrontendWorkflow", EMBEDDED_PRINCIPAL_SCOPED),
        Map.entry("embedded-v1:RequestTriggerApiController#executeWorkflow", EMBEDDED_PATH_SCOPED),
        Map.entry("embedded-v1:ToolApiController#executeTool", EMBEDDED_PATH_SCOPED),
        Map.entry("embedded-v1:WorkflowExecutionApiController#restartWorkflowExecution", EMBEDDED_PATH_SCOPED),
        Map.entry(
            "embedded:ConnectedUserProjectWorkflowApiController#enableConnectedUserProjectWorkflow",
            EMBEDDED_PRINCIPAL_SCOPED),
        Map.entry(
            "embedded:ConnectedUserProjectWorkflowApiController#publishConnectedUserProjectWorkflow",
            EMBEDDED_PRINCIPAL_SCOPED),
        Map.entry(
            "embedded:ConnectionApiController#createConnectedUserConnection",
            "ConnectedUserConnectionFacadeImpl checks the caller is the connected user or a tenant admin"));

    private static final Map<String, String> KNOWN_UNGATED_WRITES = Map.of();

    private static final Set<String> READ_GATED_CONTROLLERS = Set.of(
        "ApiClientApiController", "ApiConnectorGraphQlController", "ApprovalTaskGraphQlController",
        "embedded:AppEventApiController", "embedded:AutomationProjectGraphQlController",
        "embedded:CategoryApiController", "embedded:ConnectedUserApiController",
        "embedded:ConnectedUserGraphQlController", "embedded:ConnectedUserMcpServerGraphQlController",
        "embedded:ConnectedUserProjectGraphQlController", "embedded:ConnectionTagApiController",
        "embedded:EmbeddedMcpServerGraphQlController",
        "embedded:IntegrationApiController", "embedded:IntegrationInstanceApiController",
        "embedded:IntegrationInstanceConfigurationApiController",
        "embedded:IntegrationInstanceConfigurationTagApiController", "embedded:IntegrationTagApiController",
        "embedded:IntegrationWorkflowGraphQlController",
        "embedded:McpIntegrationInstanceConfigurationGraphQlController",
        "embedded:McpIntegrationInstanceConfigurationWorkflowGraphQlController", "embedded:SigningKeyApiController",
        "embedded:WorkflowApiController", "embedded:WorkflowExecutionApiController");

    private static final Set<String> SKIPPED_DIRECTORY_NAMES =
        Set.of(".git", ".gradle", "bin", "build", "node_modules", "src");

    private static final Pattern CLASS_DECLARATION = Pattern.compile("\\b(class|interface|record|enum)\\s+(\\w+)");

    private static final Pattern FIELD_DECLARATION = Pattern.compile(
        "(?:private|protected)\\s+(?:final\\s+)?([\\w.]+)(?:<[^;=()]*>)?\\s+(\\w+)\\s*;");

    private static final Pattern HTTP_METHOD_KEY =
        Pattern.compile("^\\s+(get|post|put|patch|delete|head|options):\\s*$");

    private static final Pattern IMPLEMENTS_CLAUSE = Pattern.compile("\\bimplements\\s+(.+)$", Pattern.DOTALL);
    private static final Pattern MEMBER_NAME = Pattern.compile("(\\w+)\\s*$");
    private static final Pattern OPERATION_ID = Pattern.compile("^\\s+operationId:\\s*\"?(\\w+)\"?");
    private static final Pattern REQUEST_METHOD = Pattern.compile("RequestMethod\\.(\\w+)");
    private static final Pattern WHITESPACE = Pattern.compile("\\s");
    private static final Set<String> READ_HTTP_METHODS = Set.of("GET", "HEAD", "OPTIONS");

    private static final Map<String, String> WRITE_MAPPING_ANNOTATIONS = Map.of(
        "DeleteMapping", "DELETE", "MutationMapping", "MUTATION", "PatchMapping", "PATCH", "PostMapping", "POST",
        "PutMapping", "PUT");

    private static Map<String, List<Endpoint>> readEndpointsByKey;
    private static Map<String, List<Endpoint>> writeEndpointsByKey;
    private static Map<String, List<SourceType>> sourceTypesByName;
    private final RoleHierarchy roleHierarchy = AutomationMethodSecurityConfiguration.roleHierarchy();

    @Test
    void testAdminReachesUserAuthority() {
        Collection<? extends GrantedAuthority> reachable = roleHierarchy.getReachableGrantedAuthorities(
            List.of(new SimpleGrantedAuthority("ROLE_ADMIN")));

        assertThat(reachable)
            .extracting(GrantedAuthority::getAuthority)
            .contains("ROLE_ADMIN", "ROLE_USER");
    }

    @Test
    void testUserDoesNotReachAdminAuthority() {
        Collection<? extends GrantedAuthority> reachable = roleHierarchy.getReachableGrantedAuthorities(
            List.of(new SimpleGrantedAuthority("ROLE_USER")));

        assertThat(reachable)
            .extracting(GrantedAuthority::getAuthority)
            .containsExactly("ROLE_USER");
    }

    @BeforeAll
    static void scanTheTree() {
        Path serverRoot = MainSourceScan.serverRoot();

        List<Path> mainSourceFiles = MainSourceScan.collectMainSourceFiles(serverRoot);
        Map<String, Set<String>> httpMethodsByOperationId = collectHttpMethodsByOperationId(serverRoot);

        sourceTypesByName = new HashMap<>();
        readEndpointsByKey = new TreeMap<>();
        writeEndpointsByKey = new TreeMap<>();

        for (Path sourceFile : mainSourceFiles) {
            String source = MainSourceScan.readSource(sourceFile);
            String fileName = MainSourceScan.fileName(sourceFile);

            String typeName = fileName.substring(0, fileName.length() - ".java".length());

            if (!isGatedSource(source) && !isScannedController(serverRoot, sourceFile, source)) {
                continue;
            }

            SourceType sourceType = parseSourceType(typeName, MainSourceScan.stripComments(source));

            List<SourceType> sourceTypes = sourceTypesByName.computeIfAbsent(typeName, name -> new ArrayList<>());

            sourceTypes.add(sourceType);

            String controllerKeyName = controllerKeyName(serverRoot, sourceFile, typeName);

            if (isScannedController(serverRoot, sourceFile, source)) {
                collectWriteEndpoints(controllerKeyName, sourceType, httpMethodsByOperationId);
            }

            if (READ_GATED_CONTROLLERS.contains(controllerKeyName)) {
                collectReadEndpoints(controllerKeyName, sourceType, httpMethodsByOperationId);
            }
        }
    }

    @Test
    void testTheScanFoundTheEndpoints() {
        Map<String, Integer> endpointCountsByKind = new TreeMap<>();

        for (List<Endpoint> endpoints : writeEndpointsByKey.values()) {
            for (Endpoint endpoint : endpoints) {
                endpointCountsByKind.merge(endpoint.kind(), 1, Integer::sum);
            }
        }

        assertThat(endpointCountsByKind.getOrDefault("MUTATION", 0))
            .as("the scan found implausibly few GraphQL mutations, so it is broken: %s", endpointCountsByKind)
            .isGreaterThan(100);
        assertThat(endpointCountsByKind.getOrDefault("POST", 0))
            .as("the scan found implausibly few REST POST endpoints, so it is broken: %s", endpointCountsByKind)
            .isGreaterThan(30);
    }

    @Test
    void testEveryWriteEndpointIsGatedOrListed() {
        Set<String> unlistedUngatedEndpoints = new TreeSet<>();

        for (Map.Entry<String, List<Endpoint>> entry : writeEndpointsByKey.entrySet()) {
            String key = entry.getKey();

            boolean listed = GATED_DELEGATES.containsKey(key) || AUTHORIZED_OTHERWISE.containsKey(key) ||
                KNOWN_UNGATED_WRITES.containsKey(key);

            for (Endpoint endpoint : entry.getValue()) {
                if (!endpoint.gated() && !listed && !delegatesToGatedMethod(endpoint, false)) {
                    unlistedUngatedEndpoints.add(key + " (" + endpoint.kind() + ")");
                }
            }
        }

        assertThat(unlistedUngatedEndpoints)
            .as(
                "these write endpoints carry no @PreAuthorize of their own, call no @PreAuthorize-gated method of a "
                    + "facade or service field, and are not listed: gate them, or add them to GATED_DELEGATES with the "
                    + "gated bean method they call, to AUTHORIZED_OTHERWISE with how it is authorized, or to "
                    + "KNOWN_UNGATED_WRITES")
            .isEmpty();
    }

    @Test
    void testEveryReadEndpointOfAReadGatedControllerIsGated() {
        Set<String> controllerNamesWithReads = new TreeSet<>();
        Set<String> ungatedReadEndpoints = new TreeSet<>();

        for (Map.Entry<String, List<Endpoint>> entry : readEndpointsByKey.entrySet()) {
            String key = entry.getKey();

            controllerNamesWithReads.add(key.substring(0, key.indexOf('#')));

            for (Endpoint endpoint : entry.getValue()) {
                if (!endpoint.gated() && !delegatesToGatedMethod(endpoint, true)) {
                    ungatedReadEndpoints.add(entry.getKey() + " (" + endpoint.kind() + ")");
                }
            }
        }

        assertThat(controllerNamesWithReads)
            .as("every READ_GATED_CONTROLLERS entry must name a scanned controller with at least one read endpoint")
            .isEqualTo(new TreeSet<>(READ_GATED_CONTROLLERS));

        assertThat(ungatedReadEndpoints)
            .as(
                "these read endpoints of a READ_GATED_CONTROLLERS controller carry no @PreAuthorize or @PostFilter, "
                    + "and call no gated method of a facade or service field")
            .isEmpty();
    }

    @Test
    void testEveryGatedDelegateIsCalledAndGated() {
        Map<String, String> brokenDelegates = new TreeMap<>();

        for (Map.Entry<String, String> entry : GATED_DELEGATES.entrySet()) {
            String problem = findDelegateProblem(entry.getKey(), entry.getValue());

            if (problem != null) {
                brokenDelegates.put(entry.getKey(), problem);
            }
        }

        assertThat(brokenDelegates)
            .as("these GATED_DELEGATES entries no longer hold, so the endpoint may be ungated")
            .isEmpty();
    }

    @Test
    void testEveryListedEndpointStillExistsUngated() {
        Map<String, String> staleEntries = new TreeMap<>();

        for (Map<String, String> listing : List.of(GATED_DELEGATES, AUTHORIZED_OTHERWISE, KNOWN_UNGATED_WRITES)) {
            for (String key : listing.keySet()) {
                List<Endpoint> endpoints = writeEndpointsByKey.get(key);

                if (endpoints == null) {
                    staleEntries.put(key, "no scanned write endpoint has this name any more");
                } else if (endpoints.stream()
                    .allMatch(Endpoint::gated)) {

                    staleEntries.put(key, "the endpoint now carries its own @PreAuthorize");
                }
            }
        }

        assertThat(staleEntries)
            .as("remove these entries, they describe endpoints that are gone or gated in place")
            .isEmpty();
    }

    @Test
    void testNoEndpointIsListedTwice() {
        Set<String> listedTwice = new TreeSet<>();
        Set<String> listed = new TreeSet<>();

        for (Map<String, String> listing : List.of(GATED_DELEGATES, AUTHORIZED_OTHERWISE, KNOWN_UNGATED_WRITES)) {
            for (String key : listing.keySet()) {
                if (!listed.add(key)) {
                    listedTwice.add(key);
                }
            }
        }

        assertThat(listedTwice).isEmpty();
    }

    private static String findDelegateProblem(String endpointKey, String delegate) {
        List<Endpoint> endpoints = writeEndpointsByKey.get(endpointKey);

        if (endpoints == null) {
            return "no scanned write endpoint has this name";
        }

        String[] delegateParts = delegate.split("#");

        String delegateTypeName = delegateParts[0];
        String delegateMethodName = delegateParts[1];

        List<SourceType> delegateTypes = sourceTypesByName.getOrDefault(delegateTypeName, List.of())
            .stream()
            .filter(sourceType -> declaresMethod(sourceType, delegateMethodName))
            .toList();

        if (delegateTypes.isEmpty()) {
            return "no scanned type " + delegateTypeName + " carries a @PreAuthorize";
        }

        Set<String> receiverTypeNames = new TreeSet<>();
        boolean declared = false;

        // Two types can share a simple name, the EE facade extending its CE namesake. One that does not declare the
        // method inherits it, and with it the parent's guard, so only the declaring types are checked.
        for (SourceType delegateType : delegateTypes) {
            Set<String> gatedMethodNames = delegateType.gatedMethodNames();

            if (delegateType.classGated()) {
                declared = true;
            } else if (declaresMember(delegateType, delegateMethodName)) {
                declared = true;

                if (!gatedMethodNames.contains(delegateMethodName)) {
                    return delegateTypeName + "." + delegateMethodName + " carries no @PreAuthorize";
                }
            }

            receiverTypeNames.add(delegateType.name());
            receiverTypeNames.addAll(delegateType.implementedTypeNames());
        }

        if (!declared) {
            return delegateTypeName + "." + delegateMethodName + " carries no @PreAuthorize";
        }

        for (Endpoint endpoint : endpoints) {
            if (!callsDelegate(endpoint, receiverTypeNames, delegateMethodName)) {
                SourceType controller = endpoint.controller();

                return controller.name() + "." + endpoint.name() + " does not call " + delegateMethodName +
                    " on a field of type " + receiverTypeNames;
            }
        }

        return null;
    }

    private static boolean declaresMethod(SourceType sourceType, String methodName) {
        return sourceType.members()
            .stream()
            .anyMatch(member -> methodName.equals(member.name()));
    }

    /**
     * Whether the endpoint calls, on one of its controller's fields, a method that a scanned implementation of the
     * field's type gates. This is how most endpoints are authorized: the controller only translates, and the facade or
     * service it calls carries the gate. A write counts only a {@code @PreAuthorize}, which refuses before the method
     * runs; a read also counts a {@code @PostAuthorize} or {@code @PostFilter}, which withhold what it returns.
     */
    private static boolean delegatesToGatedMethod(Endpoint endpoint, boolean read) {
        SourceType controller = endpoint.controller();

        for (Map.Entry<String, String> field : controller.fieldTypeNamesByName()
            .entrySet()) {

            for (SourceType gatedType : findImplementations(field.getValue())) {
                if (gatedType.classGated()) {
                    Pattern anyCallPattern = Pattern.compile(
                        "\\b" + Pattern.quote(field.getKey()) + "\\s*\\.\\s*\\w+\\s*\\(");

                    if (anyCallPattern.matcher(endpoint.body())
                        .find()) {

                        return true;
                    }

                    continue;
                }

                Set<String> gatedMethodNames = read ? gatedType.readGatedMethodNames() : gatedType.gatedMethodNames();

                for (String gatedMethodName : gatedMethodNames) {
                    if (callsDelegate(endpoint, Set.of(field.getValue()), gatedMethodName)) {
                        return true;
                    }
                }
            }
        }

        return false;
    }

    private static List<SourceType> findImplementations(String typeName) {
        List<SourceType> implementations = new ArrayList<>();

        for (List<SourceType> sourceTypes : sourceTypesByName.values()) {
            for (SourceType sourceType : sourceTypes) {
                if (sourceType.name()
                    .equals(typeName) ||
                    sourceType.implementedTypeNames()
                        .contains(typeName)) {

                    implementations.add(sourceType);
                }
            }
        }

        return implementations;
    }

    private static boolean isGatedSource(String source) {
        return source.contains("@PreAuthorize") || source.contains("@PostAuthorize") ||
            source.contains("@PostFilter");
    }

    private static boolean declaresMember(SourceType sourceType, String methodName) {
        for (Member member : sourceType.members()) {
            if (methodName.equals(member.name())) {
                return true;
            }
        }

        return false;
    }

    private static boolean callsDelegate(Endpoint endpoint, Set<String> receiverTypeNames, String methodName) {
        SourceType controller = endpoint.controller();
        Map<String, String> fieldTypeNamesByName = controller.fieldTypeNamesByName();

        for (Map.Entry<String, String> field : fieldTypeNamesByName.entrySet()) {

            if (!receiverTypeNames.contains(field.getValue())) {
                continue;
            }

            Pattern callPattern = Pattern.compile(
                "\\b" + Pattern.quote(field.getKey()) + "\\s*\\.\\s*" + Pattern.quote(methodName) + "\\s*\\(");

            Matcher callMatcher = callPattern.matcher(endpoint.body());

            if (callMatcher.find()) {
                return true;
            }
        }

        return false;
    }

    private static boolean isScannedController(Path serverRoot, Path sourceFile, String source) {
        if (!source.contains("@Controller") && !source.contains("@RestController")) {
            return false;
        }

        Path relativePath = serverRoot.relativize(sourceFile);

        String relativePathString = relativePath.toString()
            .replace(File.separatorChar, '/');

        if (relativePathString.contains("/remote/")) {
            return false;
        }

        for (String scannedRoot : SCANNED_ROOTS) {
            if (relativePathString.startsWith(scannedRoot + "/")) {
                return true;
            }
        }

        return false;
    }

    private static String controllerKeyName(Path serverRoot, Path sourceFile, String typeName) {
        Path relativePath = serverRoot.relativize(sourceFile);

        String relativePathString = relativePath.toString()
            .replace(File.separatorChar, '/');

        if (relativePathString.startsWith(AUTOMATION_PUBLIC_REST_ROOT + "/")) {
            return AUTOMATION_PUBLIC_KEY_PREFIX + typeName;
        }

        if (!relativePathString.startsWith(EMBEDDED_ROOT + "/")) {
            return typeName;
        }

        if (relativePathString.contains("/public_/") || relativePathString.contains("/unified/")) {
            return EMBEDDED_PUBLIC_KEY_PREFIX + typeName;
        }

        return EMBEDDED_INTERNAL_KEY_PREFIX + typeName;
    }

    private static void collectWriteEndpoints(
        String controllerKeyName, SourceType controller, Map<String, Set<String>> httpMethodsByOperationId) {

        Map<String, String> classAnnotations = controller.classAnnotations();

        Set<String> classAnnotationNames = classAnnotations.keySet();

        if (!classAnnotationNames.contains("Controller") && !classAnnotationNames.contains("RestController")) {
            return;
        }

        boolean restController = classAnnotationNames.contains("RestController");

        for (Member member : controller.members()) {
            String kind = writeKind(member, restController, httpMethodsByOperationId);

            if (kind == null) {
                continue;
            }

            Map<String, String> memberAnnotations = member.annotations();

            boolean gated = controller.classGated() || memberAnnotations.containsKey("PreAuthorize");

            List<Endpoint> endpoints = writeEndpointsByKey.computeIfAbsent(
                controllerKeyName + "#" + member.name(), key -> new ArrayList<>());

            endpoints.add(new Endpoint(controller, member.name(), kind, gated, member.body()));
        }
    }

    private static void collectReadEndpoints(
        String controllerKeyName, SourceType controller, Map<String, Set<String>> httpMethodsByOperationId) {

        Set<String> classAnnotationNames = controller.classAnnotations()
            .keySet();

        boolean restController = classAnnotationNames.contains("RestController");

        for (Member member : controller.members()) {
            String kind = readKind(member, restController, httpMethodsByOperationId);

            if (kind == null) {
                continue;
            }

            Map<String, String> memberAnnotations = member.annotations();

            boolean gated = controller.classGated() || memberAnnotations.containsKey("PreAuthorize") ||
                memberAnnotations.containsKey("PostFilter");

            List<Endpoint> endpoints = readEndpointsByKey.computeIfAbsent(
                controllerKeyName + "#" + member.name(), key -> new ArrayList<>());

            endpoints.add(new Endpoint(controller, member.name(), kind, gated, member.body()));
        }
    }

    private static String readKind(
        Member member, boolean restController, Map<String, Set<String>> httpMethodsByOperationId) {

        Map<String, String> annotations = member.annotations();

        if (annotations.containsKey("QueryMapping")) {
            return "QUERY";
        }

        if (annotations.containsKey("GetMapping")) {
            return "GET";
        }

        if (restController && annotations.containsKey("Override")) {
            Set<String> httpMethods = httpMethodsByOperationId.getOrDefault(member.name(), Set.of());

            return httpMethods.contains("GET") ? "GET" : null;
        }

        return null;
    }

    private static String writeKind(
        Member member, boolean restController, Map<String, Set<String>> httpMethodsByOperationId) {

        Map<String, String> annotations = member.annotations();

        for (Map.Entry<String, String> entry : WRITE_MAPPING_ANNOTATIONS.entrySet()) {
            if (annotations.containsKey(entry.getKey())) {
                return entry.getValue();
            }
        }

        if (annotations.containsKey("RequestMapping")) {
            Set<String> httpMethods = new TreeSet<>();

            Matcher requestMethodMatcher = REQUEST_METHOD.matcher(annotations.get("RequestMapping"));

            while (requestMethodMatcher.find()) {
                httpMethods.add(requestMethodMatcher.group(1));
            }

            return writeKind(httpMethods.isEmpty() ? Set.of("ANY") : httpMethods);
        }

        if (restController && annotations.containsKey("Override") && !hasReadMapping(annotations)) {
            Set<String> httpMethods = httpMethodsByOperationId.get(member.name());

            return writeKind(httpMethods == null ? Set.of("UNKNOWN") : httpMethods);
        }

        return null;
    }

    private static boolean hasReadMapping(Map<String, String> annotations) {
        return annotations.containsKey("GetMapping") || annotations.containsKey("QueryMapping") ||
            annotations.containsKey("SchemaMapping") || annotations.containsKey("BatchMapping");
    }

    private static String writeKind(Set<String> httpMethods) {
        Set<String> writeHttpMethods = new TreeSet<>(httpMethods);

        writeHttpMethods.removeAll(READ_HTTP_METHODS);

        return writeHttpMethods.isEmpty() ? null : String.join("/", writeHttpMethods);
    }

    private static Map<String, Set<String>> collectHttpMethodsByOperationId(Path serverRoot) {
        Map<String, Set<String>> httpMethodsByOperationId = new HashMap<>();

        for (Path specificationFile : collectOpenApiSpecifications(serverRoot)) {
            String currentHttpMethod = null;

            for (String line : readLines(specificationFile)) {
                Matcher httpMethodMatcher = HTTP_METHOD_KEY.matcher(line);

                if (httpMethodMatcher.matches()) {
                    currentHttpMethod = httpMethodMatcher.group(1)
                        .toUpperCase();

                    continue;
                }

                Matcher operationIdMatcher = OPERATION_ID.matcher(line);

                if (operationIdMatcher.find() && currentHttpMethod != null) {
                    Set<String> httpMethods = httpMethodsByOperationId.computeIfAbsent(
                        operationIdMatcher.group(1), operationId -> new TreeSet<>());

                    httpMethods.add(currentHttpMethod);
                }
            }
        }

        assertThat(httpMethodsByOperationId)
            .as("no OpenAPI operation was found, so the specification scan is broken")
            .hasSizeGreaterThan(100);

        return httpMethodsByOperationId;
    }

    private static List<Path> collectOpenApiSpecifications(Path serverRoot) {
        List<Path> specificationFiles = new ArrayList<>();

        try {
            Files.walkFileTree(serverRoot, new SimpleFileVisitor<>() {

                @Override
                public FileVisitResult preVisitDirectory(Path directory, BasicFileAttributes attributes) {
                    Path name = directory.getFileName();

                    if (name != null && SKIPPED_DIRECTORY_NAMES.contains(name.toString())) {
                        return FileVisitResult.SKIP_SUBTREE;
                    }

                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) {
                    String fileName = MainSourceScan.fileName(file);

                    if (fileName.startsWith("openapi") && fileName.endsWith(".yaml")) {
                        specificationFiles.add(file);
                    }

                    return FileVisitResult.CONTINUE;
                }
            });
        } catch (IOException ioException) {
            throw new UncheckedIOException("Could not walk " + serverRoot, ioException);
        }

        return specificationFiles;
    }

    private static List<String> readLines(Path file) {
        try {
            return Files.readAllLines(file);
        } catch (IOException ioException) {
            throw new UncheckedIOException("Could not read " + file, ioException);
        }
    }

    private static SourceType parseSourceType(String typeName, String strippedSource) {
        Map<String, String> classAnnotations = new HashMap<>();
        Set<String> implementedTypeNames = new TreeSet<>();
        List<Member> members = new ArrayList<>();

        int depth = 0;
        int index = 0;
        boolean topLevelTypeSeen = false;

        while (index < strippedSource.length()) {
            char character = strippedSource.charAt(index);

            if (character == '"' || character == '\'') {
                index = skipLiteral(strippedSource, index);

                continue;
            }

            if (character == '{') {
                depth++;
            } else if (character == '}') {
                depth--;
            }

            if (character != '@' || !isAnnotationStart(strippedSource, index)) {
                index++;

                continue;
            }

            Map<String, String> annotations = new HashMap<>();

            index = parseAnnotationBlock(strippedSource, index, annotations);

            int terminatorIndex = findDeclarationTerminator(strippedSource, index);

            if (terminatorIndex < 0) {
                break;
            }

            String head = strippedSource.substring(index, terminatorIndex);
            char terminator = strippedSource.charAt(terminatorIndex);

            Matcher classMatcher = CLASS_DECLARATION.matcher(head);

            if (terminator == '{' && classMatcher.find() && depth == 0 && !topLevelTypeSeen) {
                topLevelTypeSeen = true;

                classAnnotations.putAll(annotations);
            } else if (terminator == '(' && depth == 1 && !classMatcher.find(0)) {

                Matcher memberNameMatcher = MEMBER_NAME.matcher(head);

                Matcher whitespaceMatcher = WHITESPACE.matcher(head.strip());

                if (memberNameMatcher.find() && whitespaceMatcher.find()) {

                    members.add(new Member(
                        memberNameMatcher.group(1), annotations, extractBody(strippedSource, terminatorIndex)));
                }
            }
        }

        Matcher typeDeclarationMatcher = Pattern.compile("\\bclass\\s+" + Pattern.quote(typeName) + "\\b([^{]*)\\{")
            .matcher(strippedSource);

        if (typeDeclarationMatcher.find()) {
            String typeDeclaration = typeDeclarationMatcher.group(1);

            Matcher implementsMatcher = IMPLEMENTS_CLAUSE.matcher(typeDeclaration.replaceAll("<[^<>]*>", ""));

            if (implementsMatcher.find()) {
                for (String implementedTypeName : implementsMatcher.group(1)
                    .split("[,\\s]+")) {

                    if (!implementedTypeName.isBlank()) {
                        implementedTypeNames.add(implementedTypeName);
                    }
                }
            }
        }

        Map<String, String> fieldTypeNamesByName = new HashMap<>();

        Matcher fieldMatcher = FIELD_DECLARATION.matcher(strippedSource);

        while (fieldMatcher.find()) {
            String fieldTypeName = fieldMatcher.group(1);

            fieldTypeNamesByName.put(
                fieldMatcher.group(2), fieldTypeName.substring(fieldTypeName.lastIndexOf('.') + 1));
        }

        Set<String> gatedMethodNames = new TreeSet<>();
        Set<String> readGatedMethodNames = new TreeSet<>();

        for (Member member : members) {
            Map<String, String> memberAnnotations = member.annotations();

            if (memberAnnotations.containsKey("PreAuthorize")) {
                gatedMethodNames.add(member.name());
                readGatedMethodNames.add(member.name());
            }

            if (memberAnnotations.containsKey("PostAuthorize") || memberAnnotations.containsKey("PostFilter")) {
                readGatedMethodNames.add(member.name());
            }
        }

        return new SourceType(
            typeName, classAnnotations, classAnnotations.containsKey("PreAuthorize"), implementedTypeNames,
            fieldTypeNamesByName, members, gatedMethodNames, readGatedMethodNames);
    }

    private static boolean isAnnotationStart(String source, int index) {
        return index + 1 < source.length() && Character.isLetter(source.charAt(index + 1)) &&
            !source.startsWith("@interface", index);
    }

    private static int parseAnnotationBlock(String source, int startIndex, Map<String, String> annotations) {
        int index = startIndex;

        while (index < source.length() && source.charAt(index) == '@' && isAnnotationStart(source, index)) {
            int nameEnd = index + 1;

            while (nameEnd < source.length() &&
                (Character.isLetterOrDigit(source.charAt(nameEnd)) || source.charAt(nameEnd) == '.' ||
                    source.charAt(nameEnd) == '_')) {

                nameEnd++;
            }

            String qualifiedName = source.substring(index + 1, nameEnd);

            int argumentStart = skipWhitespace(source, nameEnd);
            int annotationEnd = nameEnd;

            if (argumentStart < source.length() && source.charAt(argumentStart) == '(') {
                annotationEnd = skipBalanced(source, argumentStart, '(', ')');
            }

            annotations.put(
                qualifiedName.substring(qualifiedName.lastIndexOf('.') + 1),
                source.substring(nameEnd, annotationEnd));

            index = skipWhitespace(source, annotationEnd);
        }

        return index;
    }

    private static int findDeclarationTerminator(String source, int startIndex) {
        int index = startIndex;

        while (index < source.length()) {
            char character = source.charAt(index);

            if ("(){};=,".indexOf(character) >= 0) {
                return index;
            }

            index++;
        }

        return -1;
    }

    private static String extractBody(String source, int parameterListStart) {
        int index = skipBalanced(source, parameterListStart, '(', ')');

        while (index < source.length() && source.charAt(index) != '{' && source.charAt(index) != ';') {
            index++;
        }

        if (index >= source.length() || source.charAt(index) == ';') {
            return "";
        }

        return source.substring(index, skipBalanced(source, index, '{', '}'));
    }

    private static int skipBalanced(String source, int openIndex, char open, char close) {
        int depth = 0;
        int index = openIndex;

        while (index < source.length()) {
            char character = source.charAt(index);

            if (character == '"' || character == '\'') {
                index = skipLiteral(source, index);

                continue;
            }

            if (character == open) {
                depth++;
            } else if (character == close) {
                depth--;

                if (depth == 0) {
                    return index + 1;
                }
            }

            index++;
        }

        return index;
    }

    private static int skipLiteral(String source, int startIndex) {
        if (source.startsWith("\"\"\"", startIndex)) {
            int endIndex = source.indexOf("\"\"\"", startIndex + 3);

            return endIndex < 0 ? source.length() : endIndex + 3;
        }

        char quote = source.charAt(startIndex);
        int index = startIndex + 1;

        while (index < source.length() && source.charAt(index) != quote) {
            if (source.charAt(index) == '\\') {
                index++;
            }

            index++;
        }

        return index + 1;
    }

    private static int skipWhitespace(String source, int startIndex) {
        int index = startIndex;

        while (index < source.length() && Character.isWhitespace(source.charAt(index))) {
            index++;
        }

        return index;
    }

    private record Endpoint(SourceType controller, String name, String kind, boolean gated, String body) {
    }

    private record Member(String name, Map<String, String> annotations, String body) {
    }

    private record SourceType(
        String name, Map<String, String> classAnnotations, boolean classGated, Set<String> implementedTypeNames,
        Map<String, String> fieldTypeNamesByName, List<Member> members, Set<String> gatedMethodNames,
        Set<String> readGatedMethodNames) {
    }
}
