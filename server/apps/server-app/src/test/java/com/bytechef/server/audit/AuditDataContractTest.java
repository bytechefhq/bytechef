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

package com.bytechef.server.audit;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.platform.audit.AuditData;
import com.bytechef.platform.audit.AuditMapper;
import com.bytechef.platform.audit.Audited;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.mcp.audit.McpServerAuditMapper;
import com.bytechef.platform.mcp.domain.McpServer;
import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Parameter;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import org.apache.commons.lang3.StringUtils;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.core.type.AnnotationMetadata;
import org.springframework.core.type.classreading.MetadataReader;
import org.springframework.core.type.classreading.SimpleMetadataReaderFactory;
import org.springframework.expression.spel.SpelNode;
import org.springframework.expression.spel.ast.Assign;
import org.springframework.expression.spel.ast.BeanReference;
import org.springframework.expression.spel.ast.CompoundExpression;
import org.springframework.expression.spel.ast.ConstructorReference;
import org.springframework.expression.spel.ast.FunctionReference;
import org.springframework.expression.spel.ast.Indexer;
import org.springframework.expression.spel.ast.MethodReference;
import org.springframework.expression.spel.ast.PropertyOrFieldReference;
import org.springframework.expression.spel.ast.TypeReference;
import org.springframework.expression.spel.ast.VariableReference;
import org.springframework.expression.spel.standard.SpelExpression;
import org.springframework.expression.spel.standard.SpelExpressionParser;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Component;

/**
 * @author Ivica Cardic
 */
class AuditDataContractTest {

    private static final String AUDIT_EVENTS_CLASS_PATTERN = "classpath*:com/bytechef/**/*AuditEvents.class";
    private static final Path AUDIT_EVENTS_DOCUMENT = Path.of(
        "docs", "content", "docs", "platform", "settings", "audit-events.mdx");
    private static final String CLASS_PATTERN = "classpath*:com/bytechef/**/*.class";
    private static final int EVENT_TYPE_COLUMN_MAX_LENGTH = 256;
    private static final String COMPONENT_PACKAGE_PATH = "/com/bytechef/component/";
    private static final String RESULT_VARIABLE = "result";
    private static final List<String> READ_METHOD_PREFIXES = List.of(
        "count", "exists", "fetch", "find", "get", "has", "is", "list", "load", "read", "search");
    private static final String APP_AUDIT_PUBLISHER = "recorded by AppAuditPublisher once the change is made";
    private static final String AGENT_EVALUATION =
        "agent evaluation tests, scenarios, judges, tool simulations and runs are test data and are not recorded";
    private static final String CHAT_ARTIFACT = "chat artifact references are chat content and are not recorded";
    private static final String CHAT_METADATA = "chat title, pin and archive changes are not recorded";
    private static final String CHAT_TOOLS =
        "the component tools a user turns on or off for their own chats are not recorded";
    private static final String CHAT_TURN = "chat messages, turns and runs are not recorded";
    private static final String CHUNK_DATA = "knowledge base chunks are document data and are not recorded";
    private static final String CONTENT_READ = "reads a file's content without changing it";
    private static final String DEFINITION_EDIT = "workflow definition edit";
    private static final String DELEGATES = "delegates to an audited method";
    private static final String DRAFT_CHECK = "read-only check that a workflow belongs to the DRAFT project version";
    private static final String SUGGESTION = "generates a suggestion without saving it";
    private static final String OUTPUT_PREVIEW = "computes a task output without saving it";
    private static final String CONNECTION_LIFECYCLE =
        "connection create and delete have no audit event, in the UI either";
    private static final String CONNECTIVITY_CHECK = "connectivity check that saves nothing";
    private static final String EXPORT_READ = "reads data for an export";
    private static final String NO_AUDIT_EVENT = "no audit event is defined for this change yet";
    private static final String EDITOR_TEST = "editor-time test run";
    private static final String EDITOR_TEST_DATA = "editor-time test output or configuration";
    private static final String EXECUTION_LOGS = "execution log data";
    private static final String EXISTENCE_CHECK = "read-only existence check";
    private static final String RUNTIME_APPROVAL = "approval task opened by a workflow run";
    private static final String TAGS = "tag assignment";
    private static final String TEST_OUTPUT = "editor test or sample output of a workflow node";
    private static final String JOB_STATUS = "job status change recorded by the job status listener";
    private static final String PORTAL_BOOKKEEPING =
        "per-user App Portal bookkeeping, not a change to a governed resource";
    private static final String PROMOTION_DISMISSAL =
        "hides the notice of a failed promotion, whose failure is already recorded";
    private static final String PROMOTION_PREVIEW = "read-only promotion preview";
    private static final String RECORDED_BY_CALLER = "called only from audited methods";
    private static final String ROW_DATA = "data table rows are data and are not recorded";
    private static final String TOOL_SETTING = "parameter or skill edit of a tool of an audited MCP or A2A server";
    private static final String TRIGGER_INTERNAL = "trigger bookkeeping of an audited enable";
    private static final String VALIDATION = "read-only validation";
    private static final String VERSION_LABEL = "version label; the deployment that names it is recorded";
    private static final String WEBHOOK_TRIGGER_TEST = "editor-time webhook trigger test";
    private static final String WORKFLOW_INPUTS = "workflow input or connection values";
    private static final Map<String, String> UNAUDITED_GUARDED_CLASSES = Map.of(
        "ProjectWebhookTriggerTestFacadeImpl", WEBHOOK_TRIGGER_TEST,
        "TestWorkflowExecutorImpl", EDITOR_TEST,
        "WorkflowNodeParameterFacadeImpl", DEFINITION_EDIT,
        "WorkflowNodeScriptFacadeImpl", EDITOR_TEST,
        "WorkflowNodeTestOutputFacadeImpl", EDITOR_TEST_DATA,
        "WorkflowTestConfigurationFacadeImpl", EDITOR_TEST_DATA,
        "com.bytechef.ee.embedded.configuration.facade.WebhookTriggerTestFacadeImpl", WEBHOOK_TRIGGER_TEST,
        "com.bytechef.ee.platform.ai.agent.eval.facade.AiAgentEvalFacadeImpl", AGENT_EVALUATION);
    private static final Map<String, String> UNAUDITED_GUARDED_METHODS = Map.ofEntries(
        Map.entry("A2aProjectWorkflowFacadeImpl.updateA2aProjectWorkflowSkill", TOOL_SETTING),
        Map.entry("A2aServerFacadeImpl.updateA2aServerTags", TAGS),
        Map.entry("A2aServerPromotionContributor.preview", PROMOTION_PREVIEW),
        Map.entry("A2aServerPromotionContributor.promote", RECORDED_BY_CALLER),
        Map.entry("AiAgentFacadeImpl.copyProjectAgents", RECORDED_BY_CALLER),
        Map.entry("AiAgentFacadeImpl.deleteProjectAgents", RECORDED_BY_CALLER),
        Map.entry("AiAgentFacadeImpl.exportAgent", EXPORT_READ),
        Map.entry("AiAgentFacadeImpl.exportProjectAgentVersions", EXPORT_READ),
        Map.entry("AiAgentFacadeImpl.prepareProjectPublish", RECORDED_BY_CALLER),
        Map.entry("AiAgentFacadeImpl.restoreProjectAgent", RECORDED_BY_CALLER),
        Map.entry("AiAgentFacadeImpl.restoreProjectAgents", RECORDED_BY_CALLER),
        Map.entry("AiAgentTestFacadeImpl.executeAiAgentAction", EDITOR_TEST),
        Map.entry("AiAgentTestFacadeImpl.startAiAgentTest", EDITOR_TEST),
        Map.entry("AiHubChatArtifactFacadeImpl.deleteArtifact", CHAT_ARTIFACT),
        Map.entry("AiHubChatArtifactFacadeImpl.recordReferencedArtifact", CHAT_ARTIFACT),
        Map.entry("AiHubChatFacadeImpl.attachTurn", CHAT_TURN),
        Map.entry("AiHubChatFacadeImpl.bulkArchiveWorkflowChats", CHAT_METADATA),
        Map.entry("AiHubChatFacadeImpl.cancelRun", CHAT_TURN),
        Map.entry("AiHubChatFacadeImpl.cancelWorkflowChatTurn", CHAT_TURN),
        Map.entry("AiHubChatFacadeImpl.createChat", DELEGATES),
        Map.entry("AiHubChatFacadeImpl.createWorkflowChat", DELEGATES),
        Map.entry("AiHubChatFacadeImpl.decideWorkflowChatApproval", CHAT_TURN),
        Map.entry("AiHubChatFacadeImpl.deleteChat", DELEGATES),
        Map.entry("AiHubChatFacadeImpl.generateChatTitle", CHAT_METADATA),
        Map.entry("AiHubChatFacadeImpl.startTurn", CHAT_TURN),
        Map.entry("AiHubChatFacadeImpl.truncateChatMessages", CHAT_TURN),
        Map.entry("AiHubChatFacadeImpl.updateChat", CHAT_METADATA),
        Map.entry("AiHubDisabledToolFacadeImpl.updateEnabled", CHAT_TOOLS),
        Map.entry("AiSkillFacadeImpl.updateAiSkillTags", TAGS),
        Map.entry("ApiCollectionFacadeImpl.enableApiCollection", DELEGATES),
        Map.entry("ApiCollectionFacadeImpl.enableApiCollectionEndpoint", DELEGATES),
        Map.entry("ApiCollectionFacadeImpl.updateApiCollectionEndpointWorkflow", WORKFLOW_INPUTS),
        Map.entry("ApiCollectionFacadeImpl.updateApiCollectionTags", TAGS),
        Map.entry("ApiCollectionPromotionContributor.preview", PROMOTION_PREVIEW),
        Map.entry("ApiCollectionPromotionContributor.promote", RECORDED_BY_CALLER),
        Map.entry("ApiConnectorFacadeImpl.cancelGenerationJob", SUGGESTION),
        Map.entry("ApiConnectorFacadeImpl.generateSpecification", SUGGESTION),
        Map.entry("ApiConnectorFacadeImpl.startGenerateFromDocumentationPreview", SUGGESTION),
        Map.entry("AppApiCollectionFacadeImpl.bindApiCollection", APP_AUDIT_PUBLISHER),
        Map.entry("AppApiCollectionFacadeImpl.unbindApiCollection", APP_AUDIT_PUBLISHER),
        Map.entry("AppDataTableFacadeImpl.bind", APP_AUDIT_PUBLISHER),
        Map.entry("AppDataTableFacadeImpl.unbind", APP_AUDIT_PUBLISHER),
        Map.entry("AppDeploymentFacadeImpl.cancel", APP_AUDIT_PUBLISHER),
        Map.entry("AppDeploymentFacadeImpl.createVersion", VERSION_LABEL),
        Map.entry("AppDeploymentFacadeImpl.deploy", APP_AUDIT_PUBLISHER),
        Map.entry("AppDeploymentFacadeImpl.recordDeployment", APP_AUDIT_PUBLISHER),
        Map.entry("AppDeploymentFacadeImpl.rollback", APP_AUDIT_PUBLISHER),
        Map.entry("AppFacadeImpl.createApp", APP_AUDIT_PUBLISHER),
        Map.entry("AppFacadeImpl.deleteApp", APP_AUDIT_PUBLISHER),
        Map.entry("AppFacadeImpl.deleteAppIcon", APP_AUDIT_PUBLISHER),
        Map.entry("AppFacadeImpl.updateApp", APP_AUDIT_PUBLISHER),
        Map.entry("AppFacadeImpl.updateAppIcon", APP_AUDIT_PUBLISHER),
        Map.entry("AppFacadeImpl.updateAppStatus", APP_AUDIT_PUBLISHER),
        Map.entry("AppFacadeImpl.updateAppTags", APP_AUDIT_PUBLISHER),
        Map.entry("AppInstanceFacadeImpl.bindConnection", APP_AUDIT_PUBLISHER),
        Map.entry("AppInstanceFacadeImpl.createAppInstance", APP_AUDIT_PUBLISHER),
        Map.entry("AppInstanceFacadeImpl.deleteAppInstance", APP_AUDIT_PUBLISHER),
        Map.entry("AppInstanceFacadeImpl.dismissPromotion", PROMOTION_DISMISSAL),
        Map.entry("AppInstanceFacadeImpl.dropPendingPromotion", APP_AUDIT_PUBLISHER),
        Map.entry("AppInstanceFacadeImpl.linkPromotionTarget", APP_AUDIT_PUBLISHER),
        Map.entry("AppInstanceFacadeImpl.rotateSecretKey", APP_AUDIT_PUBLISHER),
        Map.entry("AppInstanceFacadeImpl.unlinkPromotionTarget", APP_AUDIT_PUBLISHER),
        Map.entry("AppInstanceFacadeImpl.unbindConnection", APP_AUDIT_PUBLISHER),
        Map.entry("AppInstanceFacadeImpl.updateAppInstance", APP_AUDIT_PUBLISHER),
        Map.entry("AppInstanceFacadeImpl.updateAppInstanceConfiguration", APP_AUDIT_PUBLISHER),
        Map.entry("AppInstanceFacadeImpl.updateAppInstanceDeploymentSettings", APP_AUDIT_PUBLISHER),
        Map.entry("AppInstanceFacadeImpl.updateAppInstanceStatus", APP_AUDIT_PUBLISHER),
        Map.entry("AppInstancePromotionContributor.preview", PROMOTION_PREVIEW),
        Map.entry("AppInstancePromotionContributor.promote", RECORDED_BY_CALLER),
        Map.entry("AppInstanceFacadeImpl.updateAppInstanceUserAuth", APP_AUDIT_PUBLISHER),
        Map.entry("AppPortalFacadeImpl.recordAppLaunch", PORTAL_BOOKKEEPING),
        Map.entry("AppPortalFacadeImpl.setAppFavorite", PORTAL_BOOKKEEPING),
        Map.entry("AppSharingFacadeImpl.grantAppAccess", APP_AUDIT_PUBLISHER),
        Map.entry("AppSharingFacadeImpl.grantAppInstanceAccess", APP_AUDIT_PUBLISHER),
        Map.entry("AppSharingFacadeImpl.revokeAppAccess", APP_AUDIT_PUBLISHER),
        Map.entry("AppSharingFacadeImpl.revokeAppInstanceAccess", APP_AUDIT_PUBLISHER),
        Map.entry("AppSharingFacadeImpl.setAppInstanceVisibility", APP_AUDIT_PUBLISHER),
        Map.entry("AppSharingFacadeImpl.setAppVisibility", APP_AUDIT_PUBLISHER),
        Map.entry("AppWorkflowFacadeImpl.bindWorkflow", APP_AUDIT_PUBLISHER),
        Map.entry("AppWorkflowFacadeImpl.unbindWorkflow", APP_AUDIT_PUBLISHER),
        Map.entry("ApprovalTaskFacadeImpl.createApprovalTask", RUNTIME_APPROVAL),
        Map.entry("AssetFileFacadeImpl.downloadContent", CONTENT_READ),
        Map.entry("AssetFileFacadeImpl.downloadVersionContent", CONTENT_READ),
        Map.entry("AssetFileFacadeImpl.updateTags", TAGS),
        Map.entry("AssetFileFacadeImpl.updateDescription", NO_AUDIT_EVENT),
        Map.entry("AutomationConfigurationPromotionContributor.preview", PROMOTION_PREVIEW),
        Map.entry("AutomationConfigurationPromotionContributor.promote", RECORDED_BY_CALLER),
        Map.entry("AutomationProjectFacadeImpl.updateProjectWorkflow", DEFINITION_EDIT),
        Map.entry("AutomationProjectCodeWorkflowFacadeImpl.createEmptyCodeWorkflow", DELEGATES),
        Map.entry("AutomationProjectCodeWorkflowFacadeImpl.save", DEFINITION_EDIT),
        Map.entry("AutomationProjectCodeWorkflowFacadeImpl.updateCodeWorkflowSource", DEFINITION_EDIT),
        Map.entry("AutomationProjectConfigurationFacadeImpl.updateConfigurationWorkflow", WORKFLOW_INPUTS),
        Map.entry("AutomationProjectConfigurationFacadeImpl.validateVersionChange", VALIDATION),
        Map.entry("ByteChefAppPublishFacadeImpl.publish", APP_AUDIT_PUBLISHER),
        Map.entry("ByteChefAppSourceFacadeImpl.accept", APP_AUDIT_PUBLISHER),
        Map.entry("ByteChefAppSourceFacadeImpl.setDraft", APP_AUDIT_PUBLISHER),
        Map.entry("ConnectedUserConnectionFacadeImpl.updateConnectedUserConnectionTags", TAGS),
        Map.entry("ConnectedUserConnectionFacadeImpl.updateIntegrationInstanceConnectionCredentials",
            RECORDED_BY_CALLER),
        Map.entry("com.bytechef.ee.embedded.configuration.facade.ConnectionFacadeImpl.updateConnectionTags", TAGS),
        Map.entry("ConnectionReassignmentFacadeImpl.markConnectionsPendingReassignment", DELEGATES),
        Map.entry("CustomComponentFacadeImpl.updateCustomComponentSource", DEFINITION_EDIT),
        Map.entry("CustomComponentServiceImpl.publishCustomComponent", RECORDED_BY_CALLER),
        Map.entry("CustomRoleFacadeImpl.createCustomRole", DELEGATES),
        Map.entry("CustomRoleFacadeImpl.deleteCustomRole", DELEGATES),
        Map.entry("CustomRoleFacadeImpl.updateCustomRole", DELEGATES),
        Map.entry("DataSyncFacadeImpl.copyProjectDataSyncs", RECORDED_BY_CALLER),
        Map.entry("DataSyncFacadeImpl.deleteProjectDataSyncs", RECORDED_BY_CALLER),
        Map.entry("DataSyncFacadeImpl.exportDataSync", EXPORT_READ),
        Map.entry("DataSyncFacadeImpl.prepareProjectPublish", RECORDED_BY_CALLER),
        Map.entry("DataSyncFacadeImpl.runDataSyncDeployment", DELEGATES),
        Map.entry("DataTablePromotionContributor.preview", PROMOTION_PREVIEW),
        Map.entry("DataTablePromotionContributor.promote", RECORDED_BY_CALLER),
        Map.entry("EditorLogFileStorageImpl.deleteLogEntries", EDITOR_TEST_DATA),
        Map.entry("EditorLogFileStorageImpl.logsExist", EXISTENCE_CHECK),
        Map.entry("EmbeddedApiKeyFacadeImpl.createApiKey", DELEGATES),
        Map.entry("EmbeddedApiKeyFacadeImpl.deleteApiKey", DELEGATES),
        Map.entry("EmbeddedApiKeyFacadeImpl.updateApiKey", DELEGATES),
        Map.entry("EmbeddedMcpServerFacadeImpl.createEmbeddedMcpComponent", DELEGATES),
        Map.entry("EmbeddedMcpServerFacadeImpl.createEmbeddedMcpServer", DELEGATES),
        Map.entry("EmbeddedMcpServerFacadeImpl.deleteEmbeddedMcpComponent", DELEGATES),
        Map.entry("EmbeddedMcpServerFacadeImpl.deleteEmbeddedMcpServer", DELEGATES),
        Map.entry("EmbeddedMcpServerFacadeImpl.deleteEmbeddedMcpTool", DELEGATES),
        Map.entry("EmbeddedMcpServerFacadeImpl.updateEmbeddedMcpComponent", DELEGATES),
        Map.entry("EmbeddedMcpServerFacadeImpl.updateEmbeddedMcpServer", DELEGATES),
        Map.entry("EmbeddedMcpServerFacadeImpl.updateEmbeddedMcpServerSecretKey", DELEGATES),
        Map.entry("EmbeddedMcpServerFacadeImpl.updateEmbeddedMcpServerTags", TAGS),
        Map.entry("EmbeddedMcpServerFacadeImpl.updateEmbeddedMcpTool", DELEGATES),
        Map.entry("EnvironmentConnectionFacadeImpl.createConnection", CONNECTION_LIFECYCLE),
        Map.entry("EnvironmentConnectionFacadeImpl.deleteConnection", CONNECTION_LIFECYCLE),
        Map.entry("EnvironmentProjectDeploymentFacadeImpl.createProjectDeployment", DELEGATES),
        Map.entry("EnvironmentProjectDeploymentFacadeImpl.createWorkflowExecution", DELEGATES),
        Map.entry("EnvironmentProjectDeploymentFacadeImpl.deleteProjectDeployment", DELEGATES),
        Map.entry("EnvironmentProjectDeploymentFacadeImpl.enableProjectDeployment", DELEGATES),
        Map.entry("EnvironmentProjectDeploymentFacadeImpl.updateProjectDeploymentVersion", DELEGATES),
        Map.entry("EnvironmentProjectFacadeImpl.deleteProject", DELEGATES),
        Map.entry("EnvironmentProjectFacadeImpl.deleteWorkflow", DELEGATES),
        Map.entry("IntegrationCodeWorkflowFacadeImpl.renameCodeWorkflowSource", RECORDED_BY_CALLER),
        Map.entry("IntegrationCodeWorkflowFacadeImpl.restoreCodeWorkflowSource", RECORDED_BY_CALLER),
        Map.entry("IntegrationCodeWorkflowFacadeImpl.save", DEFINITION_EDIT),
        Map.entry("IntegrationCodeWorkflowFacadeImpl.updateCodeWorkflowSource", DEFINITION_EDIT),
        Map.entry("IntegrationInstanceConfigurationFacadeImpl.updateIntegrationInstanceConfigurationTags", TAGS),
        Map.entry("IntegrationInstanceConfigurationPromotionContributor.preview", PROMOTION_PREVIEW),
        Map.entry("IntegrationInstanceConfigurationPromotionContributor.promote", RECORDED_BY_CALLER),
        Map.entry("IntegrationInstanceFacadeImpl.enableIntegrationInstanceWorkflowTriggers", TRIGGER_INTERNAL),
        Map.entry("IntegrationInstanceFacadeImpl.provisionIntegrationInstance", DELEGATES),
        Map.entry("IntegrationInstanceFacadeImpl.updateIntegrationInstanceConfigurationWorkflowTriggers",
            TRIGGER_INTERNAL),
        Map.entry("IntegrationInstanceFacadeImpl.updateIntegrationInstanceCredentials", DELEGATES),
        Map.entry("IntegrationInstanceFacadeImpl.updateIntegrationInstanceWorkflow", WORKFLOW_INPUTS),
        Map.entry("IntegrationTagFacadeImpl.updateIntegrationTags", TAGS),
        Map.entry("IntegrationWorkflowFacadeImpl.saveWorkflowNodeSampleOutput", TEST_OUTPUT),
        Map.entry("IntegrationWorkflowFacadeImpl.updateWorkflow", DEFINITION_EDIT),
        Map.entry("JobFacadeImpl.resumeJob", JOB_STATUS),
        Map.entry("JobFacadeImpl.stopJob", JOB_STATUS),
        Map.entry("JobResumeFacadeImpl.cancelSubflowWait", JOB_STATUS),
        Map.entry("JobResumeFacadeImpl.cancelSuspendedJob", JOB_STATUS),
        Map.entry("JobResumeFacadeImpl.restartJob", JOB_STATUS),
        Map.entry("LogFileStorageImpl.deleteLogEntries", EXECUTION_LOGS),
        Map.entry("LogFileStorageImpl.logsExist", EXISTENCE_CHECK),
        Map.entry("KnowledgeBasePromotionContributor.preview", PROMOTION_PREVIEW),
        Map.entry("KnowledgeBasePromotionContributor.promote", RECORDED_BY_CALLER),
        Map.entry(
            "McpIntegrationInstanceConfigurationWorkflowFacadeImpl.updateMcpIntegrationInstanceConfigurationWorkflow",
            TOOL_SETTING),
        Map.entry(
            "McpIntegrationInstanceConfigurationWorkflowFacadeImpl.updateMcpIntegrationInstanceConfigurationWorkflowParameters",
            TOOL_SETTING),
        Map.entry("McpIntegrationInstanceWorkflowFacadeImpl.updateMcpIntegrationInstanceWorkflow", TOOL_SETTING),
        Map.entry("McpProjectWorkflowFacadeImpl.updateMcpProjectWorkflow", TOOL_SETTING),
        Map.entry("McpProjectWorkflowFacadeImpl.updateMcpProjectWorkflowParameters", TOOL_SETTING),
        Map.entry("McpProjectWorkflowServiceImpl.create", RECORDED_BY_CALLER),
        Map.entry("McpProjectWorkflowServiceImpl.delete", RECORDED_BY_CALLER),
        Map.entry("McpProjectWorkflowServiceImpl.update", TOOL_SETTING),
        Map.entry("McpProjectWorkflowServiceImpl.updateEnabled", RECORDED_BY_CALLER),
        Map.entry("McpProjectWorkflowServiceImpl.updateParameters", TOOL_SETTING),
        Map.entry("McpServerFacadeImpl.create", DELEGATES),
        Map.entry("McpServerFacadeImpl.createMcpComponent", DELEGATES),
        Map.entry("McpServerFacadeImpl.createMcpTool", DELEGATES),
        Map.entry("McpServerFacadeImpl.deleteMcpComponent", DELEGATES),
        Map.entry("McpServerFacadeImpl.deleteMcpServer", DELEGATES),
        Map.entry("McpServerFacadeImpl.deleteMcpTool", DELEGATES),
        Map.entry("McpServerFacadeImpl.rotateMcpServerSecretKey", DELEGATES),
        Map.entry("McpServerFacadeImpl.update", DELEGATES),
        Map.entry("McpServerFacadeImpl.updateMcpServer", DELEGATES),
        Map.entry("McpServerFacadeImpl.updateMcpServerTags", TAGS),
        Map.entry("McpServerFacadeImpl.updateMcpTool", DELEGATES),
        Map.entry("McpServerPromotionContributor.preview", PROMOTION_PREVIEW),
        Map.entry("McpServerPromotionContributor.promote", RECORDED_BY_CALLER),
        Map.entry("ProjectCodeWorkflowFacadeImpl.deployCodeWorkflowSource", RECORDED_BY_CALLER),
        Map.entry("ProjectCodeWorkflowFacadeImpl.renameCodeWorkflowSource", RECORDED_BY_CALLER),
        Map.entry("ProjectCodeWorkflowFacadeImpl.restoreCodeWorkflowSource", RECORDED_BY_CALLER),
        Map.entry("ProjectCodeWorkflowFacadeImpl.save", DEFINITION_EDIT),
        Map.entry("ProjectCodeWorkflowFacadeImpl.updateCodeWorkflowSource", DEFINITION_EDIT),
        Map.entry("ProjectDeploymentFacadeImpl.resolveProjectDeploymentLineage", PROMOTION_PREVIEW),
        Map.entry("ProjectDeploymentFacadeImpl.updateProjectDeploymentTags", TAGS),
        Map.entry("ProjectDeploymentPromotionContributor.dependencies", PROMOTION_PREVIEW),
        Map.entry("ProjectDeploymentPromotionContributor.link", RECORDED_BY_CALLER),
        Map.entry("ProjectDeploymentPromotionContributor.linkCandidates", PROMOTION_PREVIEW),
        Map.entry("ProjectDeploymentPromotionContributor.preview", PROMOTION_PREVIEW),
        Map.entry("ProjectDeploymentPromotionContributor.promote", RECORDED_BY_CALLER),
        Map.entry("ProjectTagFacadeImpl.updateProjectTags", TAGS),
        Map.entry("ProjectWorkflowFacadeImpl.applyWorkflow", DEFINITION_EDIT),
        Map.entry("ProjectWorkflowFacadeImpl.checkDraft", DRAFT_CHECK),
        Map.entry("ProjectWorkflowFacadeImpl.saveWorkflowNodeSampleOutput", TEST_OUTPUT),
        Map.entry("ProjectWorkflowFacadeImpl.saveWorkflowTestConnection", WORKFLOW_INPUTS),
        Map.entry("ProjectWorkflowTestFacadeImpl.testWorkflow", TEST_OUTPUT),
        Map.entry("PropertyCopilotFacadeImpl.explainPropertyValue", SUGGESTION),
        Map.entry("ProjectWorkflowFacadeImpl.updateWorkflow", DEFINITION_EDIT),
        Map.entry("PropertyCopilotFacadeImpl.generatePropertyValue", SUGGESTION),
        Map.entry("TaskDispatcherDefinitionFacadeImpl.executeOutput", OUTPUT_PREVIEW),
        Map.entry("TranscribeServiceImpl.transcribe", "turns speech into text without saving it"),
        Map.entry("TriggerLogFileStorageImpl.deleteLogEntries", EXECUTION_LOGS),
        Map.entry("TriggerLogFileStorageImpl.logsExist", EXISTENCE_CHECK),
        Map.entry("TriggerSubscriptionFacadeImpl.deleteConnectedUserTriggerSubscriptions", RECORDED_BY_CALLER),
        Map.entry("TriggerSubscriptionFacadeImpl.disableConnectedUserTriggerSubscriptions", RECORDED_BY_CALLER),
        Map.entry("WebSearchProviderFacadeImpl.testWebSearchProvider", CONNECTIVITY_CHECK),
        Map.entry("WorkflowDescriptionCopilotFacadeImpl.generateWorkflowDescription", SUGGESTION),
        Map.entry("WorkflowNodeOutputFacadeImpl.checkWorkflowCache", EDITOR_TEST_DATA),
        Map.entry("WorkspaceApiKeyFacadeImpl.create", DELEGATES),
        Map.entry("WorkspaceApiKeyFacadeImpl.delete", DELEGATES),
        Map.entry("WorkspaceConnectionFacadeImpl.updateConnectionTags", TAGS),
        Map.entry("WorkspaceDataTableFacadeImpl.clearRows", ROW_DATA),
        Map.entry("WorkspaceDataTableFacadeImpl.deleteRow", ROW_DATA),
        Map.entry("WorkspaceDataTableFacadeImpl.deleteRowByExternalId", ROW_DATA),
        Map.entry("WorkspaceDataTableFacadeImpl.deleteRows", ROW_DATA),
        Map.entry("WorkspaceDataTableFacadeImpl.importCsv", ROW_DATA),
        Map.entry("WorkspaceDataTableFacadeImpl.insertRow", ROW_DATA),
        Map.entry("WorkspaceDataTableFacadeImpl.insertRows", ROW_DATA),
        Map.entry("WorkspaceDataTableFacadeImpl.updateDescription", "table description edit"),
        Map.entry("WorkspaceDataTableFacadeImpl.updateRow", ROW_DATA),
        Map.entry("WorkspaceDataTableFacadeImpl.updateTags", TAGS),
        Map.entry("WorkspaceDataTableFacadeImpl.upsertRow", ROW_DATA),
        Map.entry("WorkspaceKnowledgeBaseDocumentFacadeImpl.deleteKnowledgeBaseDocument", DELEGATES),
        Map.entry("WorkspaceKnowledgeBaseDocumentFacadeImpl.deleteKnowledgeBaseDocumentChunk", CHUNK_DATA),
        Map.entry("WorkspaceKnowledgeBaseDocumentFacadeImpl.updateKnowledgeBaseDocumentChunk", CHUNK_DATA),
        Map.entry("WorkspaceKnowledgeBaseDocumentFacadeImpl.updateKnowledgeBaseDocumentTags", TAGS),
        Map.entry("WorkspaceKnowledgeBaseFacadeImpl.updateKnowledgeBase", DELEGATES),
        Map.entry("WorkspaceKnowledgeBaseFacadeImpl.updateKnowledgeBaseTags", TAGS),
        Map.entry("WorkspaceMcpServerFacadeImpl.createWorkspaceMcpServer", DELEGATES),
        Map.entry("WorkspaceMcpServerFacadeImpl.deleteWorkspaceMcpServer", DELEGATES),
        Map.entry("WorkspaceMcpServerFacadeImpl.updateWorkspaceMcpServer", DELEGATES));
    private static final List<String> NON_SECRET_NAME_SUFFIXES = List.of(
        "count", "id", "ids", "name", "names", "type");
    private static final List<String> SECRET_NAME_FRAGMENTS = List.of(
        "apikey", "credential", "parameters", "password", "privatekey", "secret", "token");

    private static final SpelExpressionParser SPEL_EXPRESSION_PARSER = new SpelExpressionParser();

    private static List<Method> auditedMethods;
    private static Map<String, List<String>> componentNamesBySupertypeName;
    private static List<Method> guardedMethods;

    @BeforeAll
    static void beforeAll() throws IOException, ClassNotFoundException {
        auditedMethods = findAuditedMethods();
        componentNamesBySupertypeName = findComponentNamesBySupertypeName();
        guardedMethods = findGuardedMethods();
    }

    @Test
    void testAuditedMethodsAreFound() {
        assertThat(auditedMethods).hasSizeGreaterThan(150);
    }

    @Test
    void testEveryGuardedWriteIsAuditedOrDeliberatelySkipped() {
        assertThat(guardedMethods).hasSizeGreaterThan(250);

        Set<String> unauditedMethods = new TreeSet<>();
        Set<String> usedSkips = new HashSet<>();

        for (Method method : guardedMethods) {
            String methodName = method.getName();

            if (isReadMethod(methodName) || method.isAnnotationPresent(Audited.class)) {
                continue;
            }

            Class<?> declaringClass = method.getDeclaringClass();

            String className = declaringClass.getSimpleName();
            String qualifiedClassName = declaringClass.getName();

            if (UNAUDITED_GUARDED_CLASSES.containsKey(qualifiedClassName)) {
                usedSkips.add(qualifiedClassName);

                continue;
            }

            String fullyQualifiedMethodName = qualifiedClassName + "." + methodName;

            if (UNAUDITED_GUARDED_METHODS.containsKey(fullyQualifiedMethodName)) {
                usedSkips.add(fullyQualifiedMethodName);

                continue;
            }

            if (UNAUDITED_GUARDED_CLASSES.containsKey(className)) {
                usedSkips.add(className);

                continue;
            }

            String qualifiedMethodName = className + "." + methodName;

            if (UNAUDITED_GUARDED_METHODS.containsKey(qualifiedMethodName)) {
                usedSkips.add(qualifiedMethodName);

                continue;
            }

            unauditedMethods.add(qualifiedMethodName);
        }

        Set<String> staleSkips = new TreeSet<>(UNAUDITED_GUARDED_CLASSES.keySet());

        staleSkips.addAll(UNAUDITED_GUARDED_METHODS.keySet());
        staleSkips.removeAll(usedSkips);

        assertThat(unauditedMethods).isEmpty();
        assertThat(staleSkips).isEmpty();
    }

    @Test
    void testNoAuditedMethodNamesAParameterResult() {
        List<String> violations = new ArrayList<>();

        for (Method method : auditedMethods) {
            for (Parameter parameter : method.getParameters()) {
                if (RESULT_VARIABLE.equals(parameter.getName())) {
                    Class<?> declaringClass = method.getDeclaringClass();

                    violations.add(declaringClass.getName() + "." + method.getName());
                }
            }
        }

        assertThat(violations).isEmpty();
    }

    @Test
    void testEveryAuditedEventIsDocumented() throws IOException {
        String document = Files.readString(findAuditEventsDocument());

        Set<String> undocumentedEvents = new TreeSet<>();

        for (Method method : auditedMethods) {
            Audited audited = method.getAnnotation(Audited.class);

            String event = audited.event();

            if (!document.contains("`" + event + "`")) {
                undocumentedEvents.add(event);
            }
        }

        assertThat(undocumentedEvents).isEmpty();
    }

    @Test
    void testEveryDeclaredAuditEventIsAudited() throws IOException, ClassNotFoundException, IllegalAccessException {
        Set<String> auditedEvents = new HashSet<>();

        for (Method method : auditedMethods) {
            Audited audited = method.getAnnotation(Audited.class);

            auditedEvents.add(audited.event());
        }

        List<Class<?>> auditEventsClasses = findAuditEventsClasses();

        assertThat(auditEventsClasses).isNotEmpty();

        List<String> unusedEvents = new ArrayList<>();

        for (Class<?> auditEventsClass : auditEventsClasses) {
            for (Field field : auditEventsClass.getDeclaredFields()) {
                int modifiers = field.getModifiers();

                if (!Modifier.isStatic(modifiers) || !String.class.equals(field.getType())) {
                    continue;
                }

                String event = (String) field.get(null);

                if (!auditedEvents.contains(event)) {
                    unusedEvents.add(auditEventsClass.getName() + "." + field.getName());
                }
            }
        }

        assertThat(unusedEvents).isEmpty();
    }

    @Test
    void testEveryAuditDataExpressionReadsADeclaredVariableAndProperty() {
        List<String> violations = new ArrayList<>();

        for (Method method : auditedMethods) {
            Audited audited = method.getAnnotation(Audited.class);

            for (AuditData auditData : audited.data()) {
                checkExpression(method, auditData, violations);
            }
        }

        assertThat(violations).isEmpty();
    }

    @Test
    void testNoAuditDataExpressionCallsMethodsOrReachesOutsideItsVariables() {
        List<String> violations = new ArrayList<>();

        for (Method method : auditedMethods) {
            Audited audited = method.getAnnotation(Audited.class);

            for (AuditData auditData : audited.data()) {
                collectForbiddenNodes(method, auditData, parse(auditData.value()), violations);
            }
        }

        assertThat(violations).isEmpty();
    }

    @Test
    void testEveryAuditDataKeyIsUsable() {
        List<String> violations = new ArrayList<>();

        for (Method method : auditedMethods) {
            Audited audited = method.getAnnotation(Audited.class);

            Set<String> keys = new HashSet<>();

            for (AuditData auditData : audited.data()) {
                String key = auditData.key();

                if (key.isBlank()) {
                    violations.add(describe(method, auditData) + " has a blank key");
                } else if (AuditData.RESERVED_KEYS.contains(key)) {
                    violations.add(describe(method, auditData) + " uses the reserved key '" + key + "'");
                } else if (!keys.add(key)) {
                    violations.add(describe(method, auditData) + " declares the key '" + key + "' more than once");
                }
            }
        }

        assertThat(violations).isEmpty();
    }

    @Test
    void testEveryAuditedMethodDeclaresAtMostOnePlatform() {
        List<String> violations = new ArrayList<>();

        for (Method method : auditedMethods) {
            Audited audited = method.getAnnotation(Audited.class);

            PlatformType[] platforms = audited.platform();

            if (platforms.length > 1) {
                violations.add(
                    method.getDeclaringClass()
                        .getName() + "#" + method.getName() + " declares " + platforms.length + " platforms");
            }
        }

        assertThat(violations).isEmpty();
    }

    @Test
    void testNoAuditedMethodIsDeclaredOnAnInterface() {
        List<String> violations = new ArrayList<>();

        for (Method method : auditedMethods) {
            Class<?> declaringClass = method.getDeclaringClass();

            if (declaringClass.isInterface()) {
                violations.add(declaringClass.getName() + "#" + method.getName());
            }
        }

        assertThat(violations).isEmpty();
    }

    @Test
    void testEveryAuditedMethodCanBeAdvised() {
        List<String> violations = new ArrayList<>();

        for (Method method : auditedMethods) {
            Class<?> declaringClass = method.getDeclaringClass();

            String methodName = declaringClass.getName() + "#" + method.getName();

            int modifiers = method.getModifiers();

            if (Modifier.isPrivate(modifiers)) {
                violations.add(methodName + " is private");
            }

            if (Modifier.isFinal(modifiers)) {
                violations.add(methodName + " is final");
            }

            if (Modifier.isStatic(modifiers)) {
                violations.add(methodName + " is static");
            }

            if (Modifier.isFinal(declaringClass.getModifiers())) {
                violations.add(methodName + " is declared in a final class");
            }
        }

        assertThat(violations).isEmpty();
    }

    @Test
    void testEveryAuditedEventFitsTheEventTypeColumn() {
        List<String> violations = new ArrayList<>();

        for (Method method : auditedMethods) {
            Audited audited = method.getAnnotation(Audited.class);

            String event = audited.event();

            if (event.isBlank() || event.length() > EVENT_TYPE_COLUMN_MAX_LENGTH) {
                violations.add(
                    method.getDeclaringClass()
                        .getName() + "#" + method.getName() + " declares event '" + event + "'");
            }
        }

        assertThat(violations).isEmpty();
    }

    @Test
    void testEveryAuditedMapperIsAConcreteComponent() {
        List<String> violations = new ArrayList<>();

        for (Method method : auditedMethods) {
            Audited audited = method.getAnnotation(Audited.class);

            Class<? extends AuditMapper> mapperClass = audited.mapper();

            if (mapperClass == AuditMapper.None.class) {
                continue;
            }

            if (mapperClass.isInterface() || Modifier.isAbstract(mapperClass.getModifiers())) {
                List<String> componentNames =
                    componentNamesBySupertypeName.getOrDefault(mapperClass.getName(), List.of());

                if (componentNames.size() != 1) {
                    violations.add(
                        method.getDeclaringClass()
                            .getName() + "#" + method.getName() + " names mapper " + mapperClass.getName() +
                            " implemented by the components " + componentNames);
                }
            } else if (!AnnotatedElementUtils.hasAnnotation(mapperClass, Component.class)) {
                violations.add(
                    method.getDeclaringClass()
                        .getName() + "#" + method.getName() + " names mapper " + mapperClass.getName());
            }
        }

        assertThat(violations).isEmpty();
    }

    @Test
    void testEveryMcpServerAuditedMethodExposesTheMcpServer() {
        List<String> violations = new ArrayList<>();

        for (Method method : auditedMethods) {
            Audited audited = method.getAnnotation(Audited.class);

            if (audited.mapper() != McpServerAuditMapper.class || McpServer.class.equals(method.getReturnType())) {
                continue;
            }

            boolean exposesMcpServer = false;

            for (Parameter parameter : method.getParameters()) {
                String name = parameter.getName();
                Class<?> type = parameter.getType();

                boolean mcpServerIdParameter = (name.equals("mcpServerId") || name.equals("id")) &&
                    (type.equals(Long.class) || type.equals(long.class));
                boolean mcpServerParameter = name.equals("mcpServer") && McpServer.class.equals(type);

                if (mcpServerIdParameter || mcpServerParameter) {
                    exposesMcpServer = true;
                }
            }

            if (!exposesMcpServer) {
                violations.add(
                    method.getDeclaringClass()
                        .getName() + "#" + method.getName() +
                        " neither returns an McpServer nor takes an mcpServerId, id or mcpServer argument");
            }
        }

        assertThat(violations).isEmpty();
    }

    @Test
    void testNoAuditDataExpressionReadsASecret() {
        List<String> violations = new ArrayList<>();

        for (Method method : auditedMethods) {
            Audited audited = method.getAnnotation(Audited.class);

            for (AuditData auditData : audited.data()) {
                SpelNode rootNode = parse(auditData.value());

                List<String> names = new ArrayList<>();

                collectNames(rootNode, names);

                for (String name : names) {
                    String lowerCaseName = name.toLowerCase(Locale.ENGLISH);

                    if (isSecretName(lowerCaseName)) {
                        violations.add(describe(method, auditData) + " reads the secret '" + name + "'");
                    }
                }

                Class<?> returnType = method.getReturnType();

                if (rootNode instanceof VariableReference && isVariable(rootNode, RESULT_VARIABLE) &&
                    !isScalar(returnType) && !isStringId(returnType, auditData.key())) {

                    violations.add(
                        describe(method, auditData) + " records a whole " + returnType.getSimpleName() +
                            " result, which may hold a secret");
                }
            }
        }

        assertThat(violations).isEmpty();
    }

    private static boolean isReadMethod(String methodName) {
        for (String readMethodPrefix : READ_METHOD_PREFIXES) {
            if (methodName.equals(readMethodPrefix)) {
                return true;
            }

            if (methodName.startsWith(readMethodPrefix) &&
                Character.isUpperCase(methodName.charAt(readMethodPrefix.length()))) {

                return true;
            }
        }

        return false;
    }

    private static boolean isScalar(Class<?> type) {
        return type.isPrimitive() || type.isEnum() || Number.class.isAssignableFrom(type) || type == Boolean.class;
    }

    private static boolean isStringId(Class<?> type, String key) {
        return type == String.class && (key.endsWith("Id") || key.endsWith("Uuid"));
    }

    private static boolean isSecretName(String lowerCaseName) {
        for (String nonSecretNameSuffix : NON_SECRET_NAME_SUFFIXES) {
            if (lowerCaseName.endsWith(nonSecretNameSuffix)) {
                return false;
            }
        }

        for (String secretNameFragment : SECRET_NAME_FRAGMENTS) {
            if (lowerCaseName.contains(secretNameFragment)) {
                return true;
            }
        }

        return false;
    }

    private static void checkExpression(Method method, AuditData auditData, List<String> violations) {
        Map<String, Class<?>> variableTypes = getVariableTypes(method);

        SpelNode rootNode = parse(auditData.value());

        List<String> variableNames = new ArrayList<>();

        collectVariableNames(rootNode, variableNames);

        for (String variableName : variableNames) {
            if (!variableTypes.containsKey(variableName)) {
                violations.add(describe(method, auditData) + " names the undeclared variable #" + variableName);
            }
        }

        if (!(rootNode instanceof CompoundExpression) || rootNode.getChildCount() < 2) {
            return;
        }

        SpelNode variableNode = rootNode.getChild(0);
        SpelNode propertyNode = rootNode.getChild(1);

        if (!(variableNode instanceof VariableReference) ||
            !(propertyNode instanceof PropertyOrFieldReference propertyOrFieldReference)) {

            return;
        }

        String variableReference = variableNode.toStringAST();

        Class<?> variableType = variableTypes.get(variableReference.substring(1));

        if (variableType == null || variableType == Object.class || Map.class.isAssignableFrom(variableType)) {
            return;
        }

        String propertyName = propertyOrFieldReference.getName();

        if (!hasReadableProperty(variableType, propertyName)) {
            violations.add(
                describe(method, auditData) + " reads '" + propertyName + "', which " + variableType.getName() +
                    " does not expose");
        }
    }

    private static void collectForbiddenNodes(
        Method method, AuditData auditData, SpelNode spelNode, List<String> violations) {

        if (spelNode instanceof Assign || spelNode instanceof BeanReference ||
            spelNode instanceof ConstructorReference || spelNode instanceof FunctionReference ||
            spelNode instanceof Indexer || spelNode instanceof MethodReference || spelNode instanceof TypeReference) {

            Class<? extends SpelNode> nodeClass = spelNode.getClass();

            violations.add(
                describe(method, auditData) + " uses " + nodeClass.getSimpleName() + " '" + spelNode.toStringAST() +
                    "'");
        }

        for (int index = 0; index < spelNode.getChildCount(); index++) {
            collectForbiddenNodes(method, auditData, spelNode.getChild(index), violations);
        }
    }

    private static void collectNames(SpelNode spelNode, List<String> names) {
        if (spelNode instanceof VariableReference) {
            String variableReference = spelNode.toStringAST();

            names.add(variableReference.substring(1));
        }

        if (spelNode instanceof PropertyOrFieldReference propertyOrFieldReference) {
            names.add(propertyOrFieldReference.getName());
        }

        for (int index = 0; index < spelNode.getChildCount(); index++) {
            collectNames(spelNode.getChild(index), names);
        }
    }

    private static void collectVariableNames(SpelNode spelNode, List<String> variableNames) {
        if (spelNode instanceof VariableReference) {
            String variableReference = spelNode.toStringAST();

            variableNames.add(variableReference.substring(1));
        }

        for (int index = 0; index < spelNode.getChildCount(); index++) {
            collectVariableNames(spelNode.getChild(index), variableNames);
        }
    }

    private static String describe(Method method, AuditData auditData) {
        Class<?> declaringClass = method.getDeclaringClass();

        return declaringClass.getName() + "." + method.getName() + " data '" + auditData.key() + "' = '" +
            auditData.value() + "'";
    }

    private static List<Class<?>> findAuditEventsClasses() throws IOException, ClassNotFoundException {
        PathMatchingResourcePatternResolver pathMatchingResourcePatternResolver =
            new PathMatchingResourcePatternResolver();
        SimpleMetadataReaderFactory simpleMetadataReaderFactory = new SimpleMetadataReaderFactory();

        ClassLoader classLoader = AuditDataContractTest.class.getClassLoader();

        List<Class<?>> auditEventsClasses = new ArrayList<>();

        for (Resource resource : pathMatchingResourcePatternResolver.getResources(AUDIT_EVENTS_CLASS_PATTERN)) {
            MetadataReader metadataReader = simpleMetadataReaderFactory.getMetadataReader(resource);

            AnnotationMetadata annotationMetadata = metadataReader.getAnnotationMetadata();

            Class<?> auditEventsClass = Class.forName(annotationMetadata.getClassName(), false, classLoader);

            auditEventsClasses.add(auditEventsClass);
        }

        return auditEventsClasses;
    }

    private static Path findAuditEventsDocument() {
        Path directory = Path.of("")
            .toAbsolutePath();

        while (directory != null) {
            Path document = directory.resolve(AUDIT_EVENTS_DOCUMENT);

            if (Files.isRegularFile(document)) {
                return document;
            }

            directory = directory.getParent();
        }

        throw new IllegalStateException("Cannot find " + AUDIT_EVENTS_DOCUMENT + " above the working directory");
    }

    private static List<Method> findAuditedMethods() throws IOException, ClassNotFoundException {
        PathMatchingResourcePatternResolver pathMatchingResourcePatternResolver =
            new PathMatchingResourcePatternResolver();
        SimpleMetadataReaderFactory simpleMetadataReaderFactory = new SimpleMetadataReaderFactory();

        ClassLoader classLoader = AuditDataContractTest.class.getClassLoader();

        List<Method> methods = new ArrayList<>();

        for (Resource resource : pathMatchingResourcePatternResolver.getResources(CLASS_PATTERN)) {
            URL url = resource.getURL();

            String externalForm = url.toExternalForm();

            if (externalForm.contains(COMPONENT_PACKAGE_PATH)) {
                continue;
            }

            MetadataReader metadataReader = simpleMetadataReaderFactory.getMetadataReader(resource);

            AnnotationMetadata annotationMetadata = metadataReader.getAnnotationMetadata();

            if (!annotationMetadata.hasAnnotatedMethods(Audited.class.getName())) {
                continue;
            }

            Class<?> auditedClass = Class.forName(annotationMetadata.getClassName(), false, classLoader);

            for (Method method : auditedClass.getDeclaredMethods()) {
                if (!method.isSynthetic() && method.isAnnotationPresent(Audited.class)) {
                    methods.add(method);
                }
            }
        }

        return methods;
    }

    private static Map<String, List<String>> findComponentNamesBySupertypeName() throws IOException {
        PathMatchingResourcePatternResolver pathMatchingResourcePatternResolver =
            new PathMatchingResourcePatternResolver();
        SimpleMetadataReaderFactory simpleMetadataReaderFactory = new SimpleMetadataReaderFactory();

        String componentName = Component.class.getName();

        Map<String, List<String>> componentNamesBySupertypeName = new HashMap<>();

        for (Resource resource : pathMatchingResourcePatternResolver.getResources(CLASS_PATTERN)) {
            URL url = resource.getURL();

            String externalForm = url.toExternalForm();

            if (externalForm.contains(COMPONENT_PACKAGE_PATH)) {
                continue;
            }

            MetadataReader metadataReader = simpleMetadataReaderFactory.getMetadataReader(resource);

            AnnotationMetadata annotationMetadata = metadataReader.getAnnotationMetadata();

            if (!annotationMetadata.isConcrete() || !annotationMetadata.isAnnotated(componentName)) {
                continue;
            }

            List<String> supertypeNames = new ArrayList<>(List.of(annotationMetadata.getInterfaceNames()));

            if (annotationMetadata.hasSuperClass()) {
                supertypeNames.add(annotationMetadata.getSuperClassName());
            }

            for (String supertypeName : supertypeNames) {
                List<String> componentNames =
                    componentNamesBySupertypeName.computeIfAbsent(supertypeName, name -> new ArrayList<>());

                componentNames.add(annotationMetadata.getClassName());
            }
        }

        return componentNamesBySupertypeName;
    }

    private static List<Method> findGuardedMethods() throws IOException, ClassNotFoundException {
        PathMatchingResourcePatternResolver pathMatchingResourcePatternResolver =
            new PathMatchingResourcePatternResolver();
        SimpleMetadataReaderFactory simpleMetadataReaderFactory = new SimpleMetadataReaderFactory();

        ClassLoader classLoader = AuditDataContractTest.class.getClassLoader();

        String preAuthorizeName = PreAuthorize.class.getName();

        List<Method> methods = new ArrayList<>();

        for (Resource resource : pathMatchingResourcePatternResolver.getResources(CLASS_PATTERN)) {
            URL url = resource.getURL();

            String externalForm = url.toExternalForm();

            if (externalForm.contains(COMPONENT_PACKAGE_PATH)) {
                continue;
            }

            MetadataReader metadataReader = simpleMetadataReaderFactory.getMetadataReader(resource);

            AnnotationMetadata annotationMetadata = metadataReader.getAnnotationMetadata();

            boolean classGuarded = annotationMetadata.hasAnnotation(preAuthorizeName);

            if (annotationMetadata.isInterface() ||
                !(classGuarded || annotationMetadata.hasAnnotatedMethods(preAuthorizeName))) {

                continue;
            }

            String className = annotationMetadata.getClassName();

            if (className.endsWith("Controller")) {
                continue;
            }

            Class<?> guardedClass = Class.forName(className, false, classLoader);

            for (Method method : guardedClass.getDeclaredMethods()) {
                int modifiers = method.getModifiers();

                if (method.isSynthetic() || !Modifier.isPublic(modifiers) || Modifier.isStatic(modifiers)) {
                    continue;
                }

                if (classGuarded || method.isAnnotationPresent(PreAuthorize.class)) {
                    methods.add(method);
                }
            }
        }

        return methods;
    }

    private static Map<String, Class<?>> getVariableTypes(Method method) {
        Map<String, Class<?>> variableTypes = new HashMap<>();

        for (Parameter parameter : method.getParameters()) {
            variableTypes.put(parameter.getName(), parameter.getType());
        }

        Class<?> returnType = method.getReturnType();

        if (returnType != void.class) {
            variableTypes.put(RESULT_VARIABLE, returnType);
        }

        return variableTypes;
    }

    private static boolean hasReadableProperty(Class<?> type, String propertyName) {
        String capitalizedName = StringUtils.capitalize(propertyName);

        Set<String> accessorNames = Set.of("get" + capitalizedName, "is" + capitalizedName, propertyName);

        for (Method method : type.getMethods()) {
            if (method.getParameterCount() == 0 && accessorNames.contains(method.getName())) {
                return true;
            }
        }

        Field field;

        try {
            field = type.getField(propertyName);
        } catch (NoSuchFieldException _) {
            return false;
        }

        return Modifier.isPublic(field.getModifiers());
    }

    private static boolean isVariable(SpelNode spelNode, String variableName) {
        String variableReference = spelNode.toStringAST();

        return variableReference.equals("#" + variableName);
    }

    private static SpelNode parse(String expressionString) {
        SpelExpression spelExpression = SPEL_EXPRESSION_PARSER.parseRaw(expressionString.strip());

        return spelExpression.getAST();
    }
}
