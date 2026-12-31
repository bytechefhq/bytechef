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

package com.bytechef.ai.mcp.server.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.bytechef.ai.mcp.server.configuration.facade.ManagementMcpServerFacade;
import com.bytechef.ai.mcp.server.domain.ManagementMcpTool;
import com.bytechef.ai.mcp.server.domain.ManagementMcpToolArea;
import com.bytechef.ai.mcp.server.service.ManagementMcpToolService;
import com.bytechef.atlas.configuration.domain.WorkflowTask;
import com.bytechef.atlas.execution.domain.Context;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.atlas.execution.repository.JobRepository;
import com.bytechef.atlas.execution.repository.TaskExecutionRepository;
import com.bytechef.atlas.execution.service.ContextService;
import com.bytechef.atlas.file.storage.TaskFileStorage;
import com.bytechef.automation.configuration.domain.Workspace;
import com.bytechef.automation.configuration.dto.ProjectDTO;
import com.bytechef.automation.configuration.facade.ProjectFacade;
import com.bytechef.automation.configuration.facade.ProjectWorkflowFacade;
import com.bytechef.automation.configuration.facade.WorkspaceConnectionFacade;
import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.component.definition.Authorization.AuthorizationType;
import com.bytechef.component.definition.ComponentDsl;
import com.bytechef.ee.automation.apiplatform.configuration.facade.ApiCollectionFacade;
import com.bytechef.ee.automation.app.dto.ByteChefAppBuilderStateDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO;
import com.bytechef.ee.automation.app.facade.AppDraftFacade;
import com.bytechef.ee.automation.app.facade.ByteChefAppBuilderFacade;
import com.bytechef.ee.automation.app.needs.AppNeeds;
import com.bytechef.ee.automation.configuration.facade.WorkspaceUserFacade;
import com.bytechef.ee.automation.configuration.security.constant.WorkspaceRole;
import com.bytechef.ee.automation.configuration.service.WorkspaceService;
import com.bytechef.error.ExecutionError;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.platform.component.domain.Option;
import com.bytechef.platform.component.facade.ActionDefinitionFacade;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.connection.dto.ConnectionDTO;
import com.bytechef.platform.file.storage.EditorTempFileStorage;
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.dto.AdminUserDTO;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.platform.workflow.validator.WorkflowValidatorFacade;
import com.bytechef.server.ServerApplication;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import io.modelcontextprotocol.server.McpServerFeatures;
import io.modelcontextprotocol.server.McpSyncServerExchange;
import io.modelcontextprotocol.spec.McpSchema;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.mcp.McpToolUtils;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Import;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

/**
 * @author Ivica Cardic
 */
@SpringBootTest(
    classes = ServerApplication.class,
    properties = {
        "bytechef.ai.mcp.server.enabled=true", "bytechef.ai.copilot.enabled=false", "bytechef.ai.hub.enabled=true",
        "bytechef.ai.vectorstore.pgvector.dimensions=768"
    })
@Import(PostgreSQLContainerConfiguration.class)
class ManagementMcpWorkflowAuthoringIntTest {

    private static final List<String> AGENT_TOOL_NAMES = List.of(
        "buildWorkflow", "importWorkflow", "authorSkill", "debugWorkflowExecution", "configureMcpServer",
        "buildAiAgent", "buildCodeWorkflow", "buildCustomComponent");

    private static final String SETUP_LOGIN = "admin";
    private static final String SLACK_CHANNEL_ID = "C0123456789";
    private static final String SLACK_NODE_NAME = "sendChannelMessage_1";

    @MockitoSpyBean
    private ActionDefinitionFacade actionDefinitionFacade;

    @Autowired
    private ApiCollectionFacade apiCollectionFacade;

    @Autowired
    private ApplicationContext applicationContext;

    @Autowired
    private AppDraftFacade appDraftFacade;

    @Autowired
    private ByteChefAppBuilderFacade byteChefAppBuilderFacade;

    @Autowired
    private ContextService contextService;

    @Autowired
    private JobRepository jobRepository;

    @Autowired
    private ManagementMcpServerConfiguration managementMcpServerConfiguration;

    @Autowired
    private ManagementMcpServerFacade managementMcpServerFacade;

    @Autowired
    private ManagementMcpToolService managementMcpToolService;

    @Autowired
    private TaskExecutionRepository taskExecutionRepository;

    @Autowired
    private TaskFileStorage taskFileStorage;

    @Autowired
    private PermissionService permissionService;

    @Autowired
    private EditorTempFileStorage editorTempFileStorage;

    @Autowired
    private ProjectFacade projectFacade;

    @Autowired
    private ProjectWorkflowFacade projectWorkflowFacade;

    @Autowired
    private UserService userService;

    @Autowired
    private WorkspaceConnectionFacade workspaceConnectionFacade;

    @Autowired
    private WorkspaceService workspaceService;

    @Autowired
    private WorkspaceUserFacade workspaceUserFacade;

    private String authorLogin;
    private long connectionId;
    private String connectionName;
    private long projectId;
    private Map<String, ToolCallback> toolCallbacks;
    private long workspaceId;

    @BeforeEach
    void beforeEach() {
        toolCallbacks = new LinkedHashMap<>();

        ToolCallbackProvider toolCallbackProvider = managementMcpServerConfiguration.toolCallbackProvider();

        for (ToolCallback toolCallback : toolCallbackProvider.getToolCallbacks()) {
            ToolDefinition toolDefinition = toolCallback.getToolDefinition();

            toolCallbacks.put(toolDefinition.name(), toolCallback);
        }

        authenticate(SETUP_LOGIN, AuthorityConstants.ADMIN);

        authorLogin = createUser(AuthorityConstants.ADMIN);

        workspaceId = createWorkspace();

        projectId = projectFacade.createProject(
            ProjectDTO.builder()
                .name("MCP Authoring " + UUID.randomUUID())
                .workspaceId(workspaceId)
                .build());

        connectionName = "Slack " + UUID.randomUUID();

        connectionId = createSlackConnection(workspaceId, connectionName);

        authenticate(authorLogin, AuthorityConstants.ADMIN);
    }

    @AfterEach
    void afterEach() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void testCopilotDisabledServerHasNoAgentToolsAndInstructionsDoNotNameThem() {
        Set<String> toolNames = toolCallbacks.keySet();

        assertThat(toolNames)
            .doesNotContainAnyElementsOf(AGENT_TOOL_NAMES)
            .contains(
                "createProjectWorkflow", "updateWorkflow", "getWorkflow", "getWorkflowBuildInstructions",
                "listConnections", "lookupPropertyOptions", "saveWorkflowTestConnection", "publishProject");

        assertThat(applicationContext.containsBean("mcpAsyncServer")).isTrue();
        assertThat(applicationContext.containsBean("canonicalMcpAsyncServer")).isTrue();

        String instructions = managementMcpServerConfiguration.instructions();

        assertThat(instructions).contains("To author a workflow yourself", "lookupPropertyOptions");

        for (String agentToolName : AGENT_TOOL_NAMES) {
            assertThat(instructions).doesNotContain(agentToolName);
        }
    }

    @Test
    void testEachAreaHoldsItsOwnTools() {
        Map<String, ManagementMcpToolArea> toolAreas = managementMcpToolService.getTools()
            .stream()
            .collect(Collectors.toMap(ManagementMcpTool::name, ManagementMcpTool::area));

        assertThat(toolAreas).containsAllEntriesOf(
            Map.ofEntries(
                Map.entry("listProjects", ManagementMcpToolArea.CORE),
                Map.entry("createProjectWorkflow", ManagementMcpToolArea.CORE),
                Map.entry("listAiAgents", ManagementMcpToolArea.AI_AGENTS),
                Map.entry("listApiCollections", ManagementMcpToolArea.API_PLATFORM),
                Map.entry("listApps", ManagementMcpToolArea.BYTECHEF_APPS),
                Map.entry("getAppSelection", ManagementMcpToolArea.BYTECHEF_APPS),
                Map.entry("saveAppSource", ManagementMcpToolArea.BYTECHEF_APPS),
                Map.entry("createApp", ManagementMcpToolArea.BYTECHEF_APPS),
                Map.entry("proposeAppNeeds", ManagementMcpToolArea.BYTECHEF_APPS),
                Map.entry("listAssetFiles", ManagementMcpToolArea.ASSET_FILES),
                Map.entry("listDataTables", ManagementMcpToolArea.DATA_TABLES),
                Map.entry("listDataSyncs", ManagementMcpToolArea.DATA_SYNCS),
                Map.entry("listMcpServers", ManagementMcpToolArea.MCP_AND_A2A_SERVERS),
                Map.entry("listA2aServers", ManagementMcpToolArea.MCP_AND_A2A_SERVERS),
                Map.entry("listCustomComponents", ManagementMcpToolArea.CUSTOM_COMPONENTS)));
    }

    @Test
    void testASwitchedOffToolAndAreaAreNotServedUntilSwitchedOn() {
        try {
            managementMcpServerFacade.updateManagementMcpToolEnabled("deleteProject", false);
            managementMcpServerFacade.updateManagementMcpToolAreaEnabled(ManagementMcpToolArea.DATA_TABLES, false);

            assertThat(getServedToolNames())
                .contains("listProjects", "listAssetFiles")
                .doesNotContain("deleteProject", "listDataTables", "queryDataTable");
        } finally {
            managementMcpServerFacade.updateManagementMcpToolAreaEnabled(ManagementMcpToolArea.DATA_TABLES, true);
            managementMcpServerFacade.updateManagementMcpToolEnabled("deleteProject", true);
        }

        assertThat(getServedToolNames()).contains("deleteProject", "listDataTables", "queryDataTable");
    }

    @Test
    void testInAppAppIsReadSavedAndUndoneButNotPublishedUnread() {
        assertThat(toolCallbacks).doesNotContainKey("publishProjectWithApps");

        ByteChefAppBuilderStateDTO state = createByteChefApp();

        long appId = state.appId();

        assertThat(callToolSuccessfully("listApps", Map.of("workspaceId", workspaceId)))
            .contains("\"appId\":" + appId);
        assertThat(callToolSuccessfully("getApp", Map.of("appId", appId, "workspaceId", workspaceId)))
            .contains("/app-viewer.html?instance=" + state.previewInstanceId() + "&mode=preview");

        String firstSha256 = saveAppSource(appId, "export default function App() { return <p>First</p>; }", null);
        String secondSha256 = saveAppSource(
            appId, "export default function App() { return <p>Second</p>; }", firstSha256);

        ToolResult staleSaveResult = callTool(
            "saveAppSource",
            Map.of(
                "appId", appId, "expectedSha256", firstSha256, "source",
                "export default function App() { return <p>Third</p>; }", "workspaceId", workspaceId));

        assertThat(staleSaveResult.error()).isTrue();
        assertThat(staleSaveResult.text()).contains("Read it again with getAppSource.");

        assertThat(callToolSuccessfully("getAppSource", Map.of("appId", appId, "workspaceId", workspaceId)))
            .contains("Second", secondSha256);

        callToolSuccessfully(
            "undoAppSource", Map.of("appId", appId, "expectedSha256", secondSha256, "workspaceId", workspaceId));

        assertThat(callToolSuccessfully("getAppSource", Map.of("appId", appId, "workspaceId", workspaceId)))
            .contains("First", firstSha256);

        ToolResult publishResult = callTool("publishProject", Map.of("projectId", state.projectId()));

        assertThat(publishResult.error()).isTrue();
        assertThat(publishResult.text()).contains("Nobody has read the accepted source");

        ProjectDTO project = projectFacade.getProject(state.projectId());

        assertThat(project.lastProjectVersion()).isEqualTo(1);
    }

    @Test
    void testProposedAppAndItsProposalWaitForAPerson() {
        ByteChefAppBuilderStateDTO state = createByteChefApp();

        Map<String, ?> createdApp = JsonUtils.readMap(
            callToolSuccessfully(
                "createApp",
                Map.of("name", "Proposed app", "projectId", state.projectId(), "workspaceId", workspaceId)));

        long appId = Long.parseLong(String.valueOf(createdApp.get("appId")));

        assertThat(createdApp.get("waitsForPerson")).isEqualTo(true);

        ToolResult saveResult = callTool(
            "saveAppSource",
            Map.of(
                "appId", appId, "source", "export default function App() { return null; }", "workspaceId",
                workspaceId));

        assertThat(saveResult.error()).isTrue();
        assertThat(saveResult.text()).contains("Ask the person to decide about the proposed needs first.");

        Map<String, ?> app = JsonUtils.readMap(
            callToolSuccessfully("getApp", Map.of("appId", appId, "workspaceId", workspaceId)));

        assertThat(app.get("needsAccepted")).isEqualTo(false);
        assertThat(app.get("proposal")).isNotNull();

        appDraftFacade.updateNeeds(appId, AppNeeds.empty(), String.valueOf(app.get("needsSha256")));

        saveAppSource(appId, "export default function App() { return null; }", null);

        Map<String, Object> proposal = Map.of(
            "agents", List.of(), "appId", appId, "expectedNeedsSha256", app.get("needsSha256"), "expectedPlanSha256",
            app.get("planSha256"), "tables", List.of(), "workflows", List.of(), "workspaceId", workspaceId);

        ToolResult unchangedResult = callTool("proposeAppNeeds", proposal);

        assertThat(unchangedResult.error()).isTrue();
        assertThat(unchangedResult.text()).contains("has these needs already");
    }

    @Test
    void testInAppAppIsRefusedOutsideDevelopmentAndWithoutTheRight() {
        ByteChefAppBuilderStateDTO state = createByteChefApp();

        long appId = state.appId();

        ToolResult stagingResult = callToolAsIs(
            "getAppSource",
            Map.of("appId", appId, "environment", Environment.STAGING.name(), "workspaceId", workspaceId));

        assertThat(stagingResult.error()).isTrue();
        assertThat(stagingResult.text()).contains("DEVELOPMENT only");

        ToolResult otherWorkspaceResult = callTool(
            "getAppSource", Map.of("appId", appId, "workspaceId", createWorkspace()));

        assertThat(otherWorkspaceResult.error()).isTrue();
        assertThat(otherWorkspaceResult.text()).contains("not found in the current workspace");

        String viewerLogin = createUser(AuthorityConstants.USER);

        User viewer = userService.getUser(viewerLogin);

        workspaceUserFacade.addWorkspaceUser(viewer.getId(), workspaceId, WorkspaceRole.VIEWER, null);

        authenticate(viewerLogin, AuthorityConstants.USER);

        for (String toolName : List.of("getAppSource", "saveAppSource")) {
            ToolResult viewerResult = callTool(
                toolName, Map.of("appId", appId, "source", "export default null;", "workspaceId", workspaceId));

            assertThat(viewerResult.error()).as(toolName)
                .isTrue();
        }

        authenticate(authorLogin, AuthorityConstants.ADMIN);

        assertThat(callToolSuccessfully("getAppSource", Map.of("appId", appId, "workspaceId", workspaceId)))
            .contains("\"source\":null");
    }

    private ByteChefAppBuilderStateDTO createByteChefApp() {
        return byteChefAppBuilderFacade.createApp(
            workspaceId,
            new ByteChefAppPlanDTO(
                "MCP app " + UUID.randomUUID(), null, null, List.of("A greeting"), List.of(), List.of()));
    }

    private String saveAppSource(long appId, String source, @Nullable String expectedSha256) {
        Map<String, Object> input = new HashMap<>(
            Map.of("appId", appId, "source", source, "workspaceId", workspaceId));

        if (expectedSha256 != null) {
            input.put("expectedSha256", expectedSha256);
        }

        Map<String, ?> savedSource = JsonUtils.readMap(callToolSuccessfully("saveAppSource", input));

        return String.valueOf(savedSource.get("sourceSha256"));
    }

    private Set<String> getServedToolNames() {
        SecurityContext securityContext = SecurityContextHolder.getContext();

        return managementMcpServerConfiguration.toolSpecificationsResolver()
            .apply(securityContext.getAuthentication())
            .stream()
            .map(McpServerFeatures.AsyncToolSpecification::tool)
            .map(McpSchema.Tool::name)
            .collect(Collectors.toSet());
    }

    @Test
    void testCopilotDisabledServerServesTheViewerReadToolsReadOnlyWithTheirViewers() {
        Map<String, McpSchema.Tool> tools = managementMcpServerConfiguration.toolSpecifications()
            .stream()
            .map(McpServerFeatures.AsyncToolSpecification::tool)
            .filter(tool -> List.of(
                "queryDataTable", "getAssetFileContent", "getAiAgent", "getWorkflowExecution", "getApiCollection")
                .contains(tool.name()))
            .collect(Collectors.toMap(McpSchema.Tool::name, Function.identity()));

        assertThat(tools).containsOnlyKeys(
            "queryDataTable", "getAssetFileContent", "getAiAgent", "getWorkflowExecution", "getApiCollection");
        assertThat(tools.values()).allSatisfy(tool -> {
            assertThat(tool.meta()).containsKey("ui");
            assertThat(tool.annotations()
                .readOnlyHint()).isTrue();
        });
    }

    @Test
    void testDataSyncToolsThatCanLoseOrMoveDataAreMarkedDestructive() {
        Set<String> destructiveToolNames = managementMcpServerConfiguration.toolSpecifications()
            .stream()
            .map(McpServerFeatures.AsyncToolSpecification::tool)
            .filter(tool -> tool.name()
                .contains("DataSync"))
            .filter(tool -> Boolean.TRUE.equals(
                tool.annotations()
                    .destructiveHint()))
            .map(McpSchema.Tool::name)
            .collect(Collectors.toSet());

        assertThat(destructiveToolNames)
            .containsExactlyInAnyOrder("deleteDataSync", "runDataSyncDeployment", "setDataSyncElement");
    }

    @Test
    @SuppressWarnings("unchecked")
    void testBuildsDeploysAndRunsADataSync() {
        FileEntry fileEntry = editorTempFileStorage.storeFileContent("contacts.csv", "id,email\n1,jane@example.com\n");

        Map<String, ?> dataSyncMap = JsonUtils.readMap(
            callToolSuccessfully(
                "createDataSync", Map.of("workspaceId", workspaceId, "title", "Contacts " + UUID.randomUUID())));

        Object dataSyncId = dataSyncMap.get("id");
        long connectionId = createPostgreSqlConnection();

        assertThat(callToolSuccessfully("searchDataSyncOperations", Map.of("kind", "SOURCE", "query", "csv file")))
            .startsWith("[{\"componentName\":\"csvFile\"")
            .contains("\"operationName\":\"reader\"", "\"connectionRequired\":false");
        assertThat(
            callToolSuccessfully("searchDataSyncOperations", Map.of("kind", "DESTINATION", "query", "postgresql")))
                .startsWith("[{\"componentName\":\"postgresql\"")
                .contains("\"operationName\":\"writer\"", "\"connectionRequired\":true");

        callToolSuccessfully(
            "setDataSyncElement",
            Map.of(
                "dataSyncId", dataSyncId, "kind", "SOURCE", "componentName", "csvFile", "componentVersion", 1,
                "operationName", "reader", "parameters", Map.of("fileEntry", fileEntry)));
        callToolSuccessfully(
            "setDataSyncElement",
            Map.of(
                "dataSyncId", dataSyncId, "kind", "DESTINATION", "componentName", "postgresql", "componentVersion", 1,
                "operationName", "writer", "parameters",
                Map.of(
                    "schema", "public", "table", "contact", "columns",
                    List.of(Map.of("name", "contact_email", "type", "STRING"))),
                "connectionId", connectionId));

        assertThat(callToolSuccessfully("listDataSyncFields", Map.of("dataSyncId", dataSyncId, "kind", "SOURCE")))
            .contains("\"name\":\"id\"", "\"name\":\"email\"");
        assertThat(
            callToolSuccessfully("listDataSyncFields", Map.of("dataSyncId", dataSyncId, "kind", "DESTINATION")))
                .contains("\"name\":\"contact_email\"");

        callToolSuccessfully(
            "setDataSyncMapping",
            Map.of(
                "dataSyncId", dataSyncId, "mappings",
                List.of(Map.of("sourceField", "email", "destinationField", "contact_email"))));
        callToolSuccessfully(
            "setDataSyncTrigger",
            Map.of("dataSyncId", dataSyncId, "triggerType", "SCHEDULE", "expression", "0 9 ? * MON-FRI"));
        callToolSuccessfully("publishProject", Map.of("projectId", dataSyncMap.get("projectId")));

        assertThat(callToolSuccessfully("getDataSync", Map.of("dataSyncId", dataSyncId)))
            .contains("\"lastPublishedVersion\":1", "0 9 ? * MON-FRI");
        assertThat(managementMcpServerConfiguration.instructions()).contains("use the Data Sync tools");

        Map<String, ?> projectDeploymentMap = JsonUtils.readMap(
            callToolSuccessfully(
                "createProjectDeployment",
                Map.of(
                    "projectId", dataSyncMap.get("projectId"), "projectVersion", 1, "environment", "DEVELOPMENT",
                    "name", "Contacts")));

        Object projectDeploymentId = projectDeploymentMap.get("projectDeploymentId");

        Map<String, ?> settingsMap = JsonUtils.readMap(
            callToolSuccessfully(
                "getProjectDeployment",
                Map.of("workspaceId", workspaceId, "projectDeploymentId", projectDeploymentId)));

        Map<String, ?> workflowMap = ((List<Map<String, ?>>) settingsMap.get("workflows")).getFirst();

        Map<String, ?> connectionMap = ((List<Map<String, ?>>) workflowMap.get("connections")).stream()
            .filter(curConnectionMap -> "postgresql".equals(curConnectionMap.get("componentName")))
            .findFirst()
            .orElseThrow();

        callToolSuccessfully(
            "updateProjectDeploymentWorkflow",
            Map.of(
                "workspaceId", workspaceId, "projectDeploymentId", projectDeploymentId, "workflowId",
                workflowMap.get("workflowId"), "enabled", true, "connections",
                List.of(
                    Map.of(
                        "workflowNodeName", connectionMap.get("workflowNodeName"), "workflowConnectionKey",
                        connectionMap.get("workflowConnectionKey"), "connectionId", connectionId))));
        callToolSuccessfully(
            "toggleProjectDeployment",
            Map.of("workspaceId", workspaceId, "projectDeploymentId", projectDeploymentId, "enabled", true));

        ToolResult otherEnvironmentResult = callToolAsIs(
            "deleteProjectDeployment",
            Map.of(
                "workspaceId", workspaceId, "environment", "PRODUCTION", "projectDeploymentId", projectDeploymentId));

        assertThat(otherEnvironmentResult.error()).isTrue();
        assertThat(otherEnvironmentResult.text()).contains("DEVELOPMENT", "PRODUCTION");

        ToolResult noEnvironmentResult = callToolAsIs(
            "deleteProjectDeployment",
            Map.of("workspaceId", workspaceId, "projectDeploymentId", projectDeploymentId));

        assertThat(noEnvironmentResult.error()).isTrue();
        assertThat(noEnvironmentResult.text()).contains("environment is required");

        assertThat(
            callToolSuccessfully(
                "runDataSyncDeployment",
                Map.of("dataSyncId", dataSyncId, "projectDeploymentId", projectDeploymentId)))
                    .contains("\"started\":true");
    }

    @Test
    @SuppressWarnings("unchecked")
    void testGetWorkflowExecutionReadsARunOfTheRequestedWorkspaceOnly() {
        ToolResult createResult = callTool(
            "createProjectWorkflow", Map.of("projectId", projectId, "name", "Executed workflow"));

        assertThat(createResult.error()).as(createResult.text())
            .isFalse();

        String workflowId = (String) JsonUtils.readMap(createResult.text())
            .get("workflow_id");

        Instant startDate = Instant.parse("2026-12-01T10:00:00Z");
        Instant endDate = Instant.parse("2026-12-01T10:00:03Z");

        Job job = new Job();

        job.setStartDate(startDate);
        job.setEndDate(endDate);
        job.setStatus(Job.Status.FAILED);
        job.setWorkflowId(workflowId);

        job = jobRepository.save(job);

        long jobId = Objects.requireNonNull(job.getId());

        TaskExecution taskExecution = taskExecutionRepository.save(
            TaskExecution.builder()
                .jobId(jobId)
                .startDate(startDate.plusSeconds(1))
                .status(TaskExecution.Status.FAILED)
                .error(new ExecutionError("404 Not Found", List.of()))
                .workflowTask(
                    new WorkflowTask(
                        Map.of(
                            "name", "httpClient_1", "type", "httpClient/v1/get", "parameters",
                            Map.of("uri", "https://example.com/users/42"))))
                .build());

        long taskExecutionId = Objects.requireNonNull(taskExecution.getId());

        contextService.push(
            taskExecutionId, Context.Classname.TASK_EXECUTION,
            taskFileStorage.storeContextValue(taskExecutionId, Context.Classname.TASK_EXECUTION, Map.of()));

        taskExecution.setEndDate(endDate);
        taskExecution.setOutput(
            taskFileStorage.storeTaskExecutionOutput(jobId, taskExecutionId, Map.of("status", 404)));

        taskExecutionRepository.save(taskExecution);

        ToolResult result = callTool(
            "getWorkflowExecution", Map.of("workspaceId", workspaceId, "workflowExecutionId", jobId));

        assertThat(result.error()).as(result.text())
            .isFalse();

        Map<String, ?> execution = JsonUtils.readMap(result.text());

        assertThat(execution.get("status")).isEqualTo("FAILED");
        assertThat(execution.get("startDate")).isEqualTo("2026-12-01T10:00:00Z");
        assertThat(execution.get("endDate")).isEqualTo("2026-12-01T10:00:03Z");

        List<Map<String, Object>> taskExecutions = (List<Map<String, Object>>) execution.get("taskExecutions");

        assertThat(taskExecutions).hasSize(1);
        assertThat(taskExecutions.getFirst())
            .containsEntry("type", "httpClient/v1/get")
            .containsEntry("status", "FAILED")
            .containsEntry("startDate", "2026-12-01T10:00:01Z")
            .containsEntry("endDate", "2026-12-01T10:00:03Z")
            .containsEntry("executionTime", 2000)
            .containsEntry("input", Map.of("uri", "https://example.com/users/42"))
            .containsEntry("output", Map.of("status", 404))
            .containsEntry("error", "404 Not Found");

        long otherWorkspaceId = createWorkspace();

        ToolResult otherWorkspaceResult = callTool(
            "getWorkflowExecution", Map.of("workspaceId", otherWorkspaceId, "workflowExecutionId", jobId));

        assertThat(otherWorkspaceResult.error()).as(otherWorkspaceResult.text())
            .isTrue();
        assertThat(otherWorkspaceResult.text()).contains("Workflow execution " + jobId + " not found");
    }

    @Test
    void testAuthorsAWorkflowWithoutAnAiModel() {
        ToolResult createResult = callTool(
            "createProjectWorkflow", Map.of("projectId", projectId, "name", "Notify Slack"));

        assertThat(createResult.error()).as(createResult.text())
            .isFalse();

        String workflowId = (String) JsonUtils.readMap(createResult.text())
            .get("workflow_id");

        assertThat(workflowId).isNotBlank();

        int createdVersion = getWorkflowVersion(workflowId);

        ToolResult invalidResult = callTool(
            "updateWorkflow",
            Map.of(
                "workflowId", workflowId, "definition", definition("slack/v1/doSomething"),
                "version", createdVersion));

        assertThat(invalidResult.error()).as(invalidResult.text())
            .isTrue();
        assertThat(invalidResult.text()).startsWith("Nothing was saved");
        assertThat(getWorkflowTasks(workflowId)).isEmpty();
        assertThat(getWorkflowVersion(workflowId)).isEqualTo(createdVersion);

        ToolResult validResult = callTool(
            "updateWorkflow",
            Map.of(
                "workflowId", workflowId, "definition", definition("slack/v1/sendChannelMessage"),
                "version", createdVersion));

        assertThat(validResult.error()).as(validResult.text())
            .isFalse();

        Map<String, ?> validResultMap = JsonUtils.readMap(validResult.text());

        assertThat(String.valueOf(validResultMap.get("warnings"))).contains("Missing required connection");
        assertThat(getWorkflowTasks(workflowId)).hasSize(1);

        ToolResult staleResult = callTool(
            "updateWorkflow",
            Map.of(
                "workflowId", workflowId, "definition", definition("slack/v1/sendChannelMessage"),
                "version", createdVersion));

        assertThat(staleResult.error()).as(staleResult.text())
            .isTrue();
        assertThat(staleResult.text()).contains("was modified after version");

        ToolResult listResult = callTool(
            "listConnections", Map.of("workspaceId", workspaceId, "componentName", "slack"));

        assertThat(listResult.error()).as(listResult.text())
            .isFalse();

        List<?> connections = JsonUtils.readList(listResult.text());

        assertThat(connections)
            .singleElement()
            .satisfies(connection -> {
                Map<?, ?> connectionMap = (Map<?, ?>) connection;

                assertThat(((Number) connectionMap.get("id")).longValue()).isEqualTo(connectionId);
                assertThat(connectionMap.get("name")).isEqualTo(connectionName);
                assertThat(connectionMap.get("environment")).isEqualTo(Environment.DEVELOPMENT.name());
            });

        ToolResult bindResult = callTool(
            "saveWorkflowTestConnection",
            Map.of(
                "workflowId", workflowId, "workflowNodeName", SLACK_NODE_NAME, "connectionKey", "slack",
                "connectionId", connectionId));

        assertThat(bindResult.error()).as(bindResult.text())
            .isFalse();
        assertThat(bindResult.text()).contains("has been bound to node '" + SLACK_NODE_NAME + "'");

        ToolResult publishResult = callTool("publishProject", Map.of("projectId", projectId));

        assertThat(publishResult.error()).as(publishResult.text())
            .isFalse();
        assertThat(((Number) JsonUtils.readMap(publishResult.text())
            .get("published_version")).intValue()).isPositive();
    }

    @Test
    void testApplyPathFirstAndLaterApply() {
        ToolResult projectResult = callTool(
            "createProject", Map.of("name", "Apply Path " + UUID.randomUUID(), "workspaceId", workspaceId));

        assertThat(projectResult.error()).as(projectResult.text())
            .isFalse();

        Map<String, ?> projectMap = JsonUtils.readMap(projectResult.text());

        long appliedProjectId = ((Number) projectMap.get("id")).longValue();

        String workflowId = createWorkflow(appliedProjectId, "Apply Path");

        int createdVersion = getWorkflowVersion(workflowId);

        ToolResult firstApplyResult = callTool(
            "updateWorkflow",
            Map.of(
                "workflowId", workflowId, "definition", definitionWithoutTasks("Apply Path", "first"),
                "version", createdVersion));

        assertThat(firstApplyResult.error()).as(firstApplyResult.text())
            .isFalse();

        int firstAppliedVersion = getSavedVersion(firstApplyResult);

        assertThat(firstAppliedVersion).isEqualTo(createdVersion + 1);

        ToolResult publishResult = callTool("publishProject", Map.of("projectId", appliedProjectId));

        assertThat(publishResult.error()).as(publishResult.text())
            .isFalse();

        Map<String, ?> publishedWorkflow = getWorkflow(workflowId);

        String workflowUuid = (String) publishedWorkflow.get("workflow_uuid");

        ToolResult listResult = callTool("listWorkflows", Map.of("projectId", appliedProjectId));

        assertThat(listResult.error()).as(listResult.text())
            .isFalse();

        List<?> workflows = JsonUtils.readList(listResult.text());

        Map<?, ?> draftWorkflow = workflows.stream()
            .map(workflow -> (Map<?, ?>) workflow)
            .filter(workflow -> workflowUuid.equals(workflow.get("workflow_uuid")))
            .findFirst()
            .orElseThrow();

        String draftWorkflowId = (String) draftWorkflow.get("id");
        int draftVersion = ((Number) draftWorkflow.get("version")).intValue();

        assertThat(draftWorkflowId).isNotEqualTo(workflowId);

        ToolResult publishedApplyResult = callTool(
            "updateWorkflow",
            Map.of(
                "workflowId", workflowId, "definition", definitionWithoutTasks("Apply Path", "stale id"),
                "version", firstAppliedVersion));

        assertThat(publishedApplyResult.error()).as(publishedApplyResult.text())
            .isTrue();
        assertThat(publishedApplyResult.text()).contains("edit the DRAFT workflow " + draftWorkflowId);

        ToolResult laterApplyResult = callTool(
            "updateWorkflow",
            Map.of(
                "workflowId", draftWorkflowId, "definition", definitionWithoutTasks("Apply Path", "second"),
                "version", draftVersion));

        assertThat(laterApplyResult.error()).as(laterApplyResult.text())
            .isFalse();
        assertThat(getSavedVersion(laterApplyResult)).isEqualTo(draftVersion + 1);

        Map<String, ?> savedWorkflow = getWorkflow(draftWorkflowId);

        assertThat(savedWorkflow.get("description")).isEqualTo("second");
    }

    @Test
    void testRevertedFileAppliesWithoutRefusal() {
        String workflowId = createWorkflow(projectId, "Reverted File");

        String definitionA = definitionWithoutTasks("Reverted File", "A");
        String definitionB = definitionWithoutTasks("Reverted File", "B");

        ToolResult applyAResult = callTool(
            "updateWorkflow",
            Map.of("workflowId", workflowId, "definition", definitionA, "version", getWorkflowVersion(workflowId)));

        assertThat(applyAResult.error()).as(applyAResult.text())
            .isFalse();

        ToolResult applyBResult = callTool(
            "updateWorkflow",
            Map.of("workflowId", workflowId, "definition", definitionB, "version", getSavedVersion(applyAResult)));

        assertThat(applyBResult.error()).as(applyBResult.text())
            .isFalse();

        int versionAfterB = getSavedVersion(applyBResult);

        ToolResult revertResult = callTool(
            "updateWorkflow", Map.of("workflowId", workflowId, "definition", definitionA, "version", versionAfterB));

        assertThat(revertResult.error()).as(revertResult.text())
            .isFalse();
        assertThat(getSavedVersion(revertResult)).isEqualTo(versionAfterB + 1);

        Map<String, ?> savedWorkflow = getWorkflow(workflowId);

        assertThat(savedWorkflow.get("description")).isEqualTo("A");
    }

    @Test
    void testEditorEditBetweenReadAndApplyIsRefused() {
        String workflowId = createWorkflow(projectId, "Editor Edit");

        int readVersion = getWorkflowVersion(workflowId);

        projectWorkflowFacade.updateWorkflow(workflowId, definitionWithoutTasks("Editor Edit", "editor"), readVersion);

        ToolResult applyResult = callTool(
            "updateWorkflow",
            Map.of(
                "workflowId", workflowId, "definition", definitionWithoutTasks("Editor Edit", "agent"),
                "version", readVersion));

        assertThat(applyResult.error()).as(applyResult.text())
            .isTrue();
        assertThat(applyResult.text()).contains("was modified after version " + readVersion);

        Map<String, ?> savedWorkflow = getWorkflow(workflowId);

        assertThat(savedWorkflow.get("description")).isEqualTo("editor");
    }

    @Test
    void testCreatesAWorkflowFromAValidatedDefinition() {
        int workflowCount = countProjectWorkflows();

        ToolResult invalidResult = callTool(
            "createProjectWorkflow",
            Map.of(
                "projectId", projectId, "name", "Notify Slack", "definition", definition("slack/v1/doSomething")));

        assertThat(invalidResult.error()).as(invalidResult.text())
            .isTrue();
        assertThat(invalidResult.text()).startsWith("Nothing was saved");
        assertThat(countProjectWorkflows()).isEqualTo(workflowCount);

        ToolResult validResult = callTool(
            "createProjectWorkflow",
            Map.of(
                "projectId", projectId, "name", "Notify Slack",
                "definition", definition("slack/v1/sendChannelMessage")));

        assertThat(validResult.error()).as(validResult.text())
            .isFalse();

        String workflowId = (String) JsonUtils.readMap(validResult.text())
            .get("workflow_id");

        assertThat(getWorkflowTasks(workflowId)).hasSize(1);
        assertThat(countProjectWorkflows()).isEqualTo(workflowCount + 1);
    }

    @Test
    void testRemovesANodeOnlyTogetherWithItsReferences() {
        String definition = definition("slack/v1/sendChannelMessage").replace(
            "\"tasks\":[",
            "\"tasks\":[{\"label\":\"Read\",\"name\":\"slack_1\",\"type\":\"slack/v1/sendChannelMessage\"," +
                "\"parameters\":{\"channel\":\"" + SLACK_CHANNEL_ID + "\",\"text\":\"First\"}},");

        String referencingDefinition = definition.replace("Hello from an MCP client", "Sent ${slack_1.ts}");

        ToolResult createResult = callTool(
            "createProjectWorkflow",
            Map.of("projectId", projectId, "name", "Notify Slack", "definition", referencingDefinition));

        assertThat(createResult.error()).as(createResult.text())
            .isFalse();

        String workflowId = (String) JsonUtils.readMap(createResult.text())
            .get("workflow_id");

        int version = getWorkflowVersion(workflowId);
        Map<String, ?> removeOperation = Map.of("op", "REMOVE_NODE", "node", "slack_1");

        ToolResult refusedResult = callTool(
            "updateWorkflow",
            Map.of("workflowId", workflowId, "version", version, "operations", List.of(removeOperation)));

        assertThat(refusedResult.error()).as(refusedResult.text())
            .isTrue();
        assertThat(refusedResult.text()).startsWith("Nothing was saved")
            .contains("Task 'slack_1' doesn't exist");
        assertThat(getWorkflowTasks(workflowId)).hasSize(2);
        assertThat(getWorkflowVersion(workflowId)).isEqualTo(version);

        ToolResult savedResult = callTool(
            "updateWorkflow",
            Map.of(
                "workflowId", workflowId, "version", version, "operations",
                List.of(
                    removeOperation,
                    Map.of("op", "SET_PARAMETERS", "node", SLACK_NODE_NAME, "values", Map.of("text", "Sent")))));

        assertThat(savedResult.error()).as(savedResult.text())
            .isFalse();

        Map<String, ?> savedResultMap = JsonUtils.readMap(savedResult.text());

        assertThat(savedResultMap.get("removed")).isEqualTo(List.of("slack_1"));
        assertThat(savedResultMap.get("changed")).isEqualTo(List.of(SLACK_NODE_NAME));
        assertThat(getWorkflowTasks(workflowId)).hasSize(1);
        assertThat(getWorkflowVersion(workflowId)).isEqualTo(version + 1);
    }

    @Test
    void testAddsAndReplacesATaskWithOperations() {
        ToolResult createResult = callTool(
            "createProjectWorkflow",
            Map.of(
                "projectId", projectId, "name", "Notify Slack", "definition",
                definition("slack/v1/sendChannelMessage")));

        assertThat(createResult.error()).as(createResult.text())
            .isFalse();

        String workflowId = (String) JsonUtils.readMap(createResult.text())
            .get("workflow_id");

        int version = getWorkflowVersion(workflowId);

        Map<String, ?> task = Map.of(
            "type", "slack/v1/sendChannelMessage", "parameters",
            Map.of("channel", SLACK_CHANNEL_ID, "text", "First"));

        ToolResult addResult = callTool(
            "updateWorkflow",
            Map.of(
                "workflowId", workflowId, "version", version, "operations",
                List.of(Map.of("op", "PUT_TASK", "task", task, "position", Map.of("before", SLACK_NODE_NAME)))));

        assertThat(addResult.error()).as(addResult.text())
            .isFalse();

        List<?> created = (List<?>) JsonUtils.readMap(addResult.text())
            .get("created");

        assertThat(created).hasSize(1);
        assertThat(getWorkflowTasks(workflowId)).hasSize(2);

        String createdName = (String) created.getFirst();

        ToolResult refusedResult = callTool(
            "updateWorkflow",
            Map.of(
                "workflowId", workflowId, "version", version + 1, "operations",
                List.of(
                    Map.of(
                        "op", "PUT_TASK", "task",
                        Map.of(
                            "name", createdName, "type", "slack/v1/sendChannelMessage", "parameters",
                            Map.of("chanel", "x"))))));

        assertThat(refusedResult.error()).as(refusedResult.text())
            .isTrue();
        assertThat(refusedResult.text()).startsWith(
            "Nothing was saved: operations[0]: '" + createdName + "' has no parameter 'chanel'");

        ToolResult replaceResult = callTool(
            "updateWorkflow",
            Map.of(
                "workflowId", workflowId, "version", version + 1, "operations",
                List.of(
                    Map.of(
                        "op", "PUT_TASK", "task",
                        Map.of(
                            "name", createdName, "type", "slack/v1/sendChannelMessage", "parameters",
                            Map.of("channel", SLACK_CHANNEL_ID, "text", "Second"))))));

        assertThat(replaceResult.error()).as(replaceResult.text())
            .isFalse();
        assertThat(JsonUtils.readMap(replaceResult.text())
            .get("changed")).isEqualTo(List.of(createdName));
        assertThat(getWorkflowTasks(workflowId)).hasSize(2);
        assertThat(getWorkflowVersion(workflowId)).isEqualTo(version + 2);
    }

    @Test
    void testUpdateWorkflowPutsClusterElements() {
        ToolResult createResult = callTool(
            "createProjectWorkflow",
            Map.of(
                "projectId", projectId, "name", "Agent", "definition", definition("slack/v1/sendChannelMessage")));

        assertThat(createResult.error()).as(createResult.text())
            .isFalse();

        String workflowId = (String) JsonUtils.readMap(createResult.text())
            .get("workflow_id");

        int version = getWorkflowVersion(workflowId);

        ToolResult addResult = callTool(
            "updateWorkflow",
            Map.of(
                "workflowId", workflowId, "version", version, "operations",
                List.of(
                    Map.of(
                        "op", "PUT_TASK", "task",
                        Map.of(
                            "name", "aiAgent_1", "type", "aiAgent/v1/chat", "parameters",
                            Map.of(
                                "format", "SIMPLE", "userPrompt", "Hi", "response", Map.of("responseFormat", "TEXT")))),
                    putClusterElement(
                        "model",
                        Map.of(
                            "name", "model_1", "type", "openAi/v1/model", "parameters", Map.of("model", "gpt-5.1"))),
                    putClusterElement(
                        "tools", Map.of(
                            "type", "aiAgentUtils/v1/approvalToolGate", "name", "gate_1", "parameters",
                            Map.of("name", "Approval"))))));

        assertThat(addResult.error()).as(addResult.text())
            .isFalse();
        assertThat((List<?>) JsonUtils.readMap(addResult.text())
            .get("created")).isEqualTo(List.of("aiAgent_1", "model_1", "gate_1"));

        ToolResult refusedResult = callTool(
            "updateWorkflow",
            Map.of(
                "workflowId", workflowId, "version", version + 1, "operations",
                List.of(putClusterElement("model", Map.of("type", "anthropic/v1/model")))));

        assertThat(refusedResult.error()).as(refusedResult.text())
            .isTrue();
        assertThat(refusedResult.text()).startsWith(
            "Nothing was saved: operations[0]: 'model' of 'aiAgent_1' already holds 'model_1'");

        ToolResult replaceResult = callTool(
            "updateWorkflow",
            Map.of(
                "workflowId", workflowId, "version", version + 1, "operations",
                List.of(
                    putClusterElement(
                        "model",
                        Map.of(
                            "name", "model_1", "type", "anthropic/v1/model", "parameters",
                            Map.of("model", "claude-opus-5-6", "maxTokens", 1024))))));

        assertThat(replaceResult.error()).as(replaceResult.text())
            .isFalse();
        assertThat(JsonUtils.readMap(replaceResult.text())
            .get("changed")).isEqualTo(List.of("model_1"));
        assertThat(getWorkflowVersion(workflowId)).isEqualTo(version + 2);
    }

    private static Map<String, Object> putClusterElement(String clusterElementType, Map<String, Object> element) {
        return Map.of(
            "op", "PUT_CLUSTER_ELEMENT", "node", "aiAgent_1", "clusterElementType", clusterElementType, "element",
            element);
    }

    @Test
    void testLookupPropertyOptionsResolvesOptionsWithAConnectionOfTheCallersWorkspace() {
        doReturn(List.of(new Option(ComponentDsl.option("general", SLACK_CHANNEL_ID))))
            .when(actionDefinitionFacade)
            .executeOptions(
                eq("slack"), anyInt(), eq("sendChannelMessage"), eq("channel"), anyMap(), anyList(), anyString(),
                eq(connectionId));

        ToolResult lookupResult = callTool("lookupPropertyOptions", slackChannelLookupInput(connectionId));

        assertThat(lookupResult.error()).as(lookupResult.text())
            .isFalse();
        assertThat(lookupResult.text()).contains(SLACK_CHANNEL_ID);

        verify(actionDefinitionFacade).executeOptions(
            eq("slack"), anyInt(), eq("sendChannelMessage"), eq("channel"), anyMap(), anyList(), anyString(),
            eq(connectionId));
    }

    @Test
    void testLookupPropertyOptionsRefusesAConnectionOfAnotherWorkspace() {
        authenticate(SETUP_LOGIN, AuthorityConstants.ADMIN);

        long otherWorkspaceId = createWorkspace();

        long foreignConnectionId = createSlackConnection(otherWorkspaceId, "Foreign Slack " + UUID.randomUUID());

        authenticate(authorLogin, AuthorityConstants.ADMIN);

        ToolResult lookupResult = callTool("lookupPropertyOptions", slackChannelLookupInput(foreignConnectionId));

        assertThat(lookupResult.error()).as(lookupResult.text())
            .isTrue();
        assertThat(lookupResult.text()).contains(
            "Connection " + foreignConnectionId + " is not a slack connection of workspace " + workspaceId,
            "listConnections");

        verify(actionDefinitionFacade, never()).executeOptions(
            anyString(), anyInt(), anyString(), anyString(), anyMap(), anyList(), anyString(), nullable(Long.class));
    }

    @Test
    void testValidatorIsWired() {
        assertThat(applicationContext.getBeanProvider(WorkflowValidatorFacade.class)
            .getIfAvailable()).isNotNull();
    }

    private String callToolSuccessfully(String name, Map<String, ?> input) {
        ToolResult toolResult = callTool(name, input);

        assertThat(toolResult.error()).as(toolResult.text())
            .isFalse();

        return toolResult.text();
    }

    private ToolResult callTool(String name, Map<String, ?> input) {
        ToolCallback toolCallback = toolCallbacks.get(name);

        assertThat(toolCallback).as(name)
            .isNotNull();

        ToolDefinition toolDefinition = toolCallback.getToolDefinition();

        Map<String, ?> inputSchemaMap = JsonUtils.readMap(toolDefinition.inputSchema());

        Object propertiesValue = inputSchemaMap.get("properties");

        if (propertiesValue instanceof Map<?, ?> propertiesMap && propertiesMap.containsKey("environment") &&
            !input.containsKey("environment")) {

            Map<String, Object> inputWithEnvironment = new HashMap<>(input);

            inputWithEnvironment.put("environment", Environment.DEVELOPMENT.name());

            return callToolAsIs(name, inputWithEnvironment);
        }

        return callToolAsIs(name, input);
    }

    private ToolResult callToolAsIs(String name, Map<String, ?> input) {
        ToolCallback toolCallback = toolCallbacks.get(name);

        assertThat(toolCallback).as(name)
            .isNotNull();

        String text;

        try {
            text = toolCallback.call(
                JsonUtils.write(input),
                new ToolContext(
                    Map.of(McpToolUtils.TOOL_CONTEXT_MCP_EXCHANGE_KEY, mock(McpSyncServerExchange.class))));
        } catch (Exception exception) {
            return new ToolResult(exception.getMessage(), true);
        }

        if (isErrorEnvelope(text)) {
            Map<String, ?> errorMap = JsonUtils.readMap(text);

            return new ToolResult(String.valueOf(errorMap.get("error")), true);
        }

        return new ToolResult(text, false);
    }

    private long createPostgreSqlConnection() {
        return workspaceConnectionFacade.create(
            workspaceId,
            ConnectionDTO.builder()
                .componentName("postgresql")
                .connectionVersion(1)
                .environmentId(Environment.DEVELOPMENT.ordinal())
                .name("PostgreSQL " + UUID.randomUUID())
                .parameters(Map.of("host", "localhost", "port", 5432, "database", "contacts"))
                .build());
    }

    private long createSlackConnection(long workspaceId, String name) {
        return workspaceConnectionFacade.create(
            workspaceId,
            ConnectionDTO.builder()
                .authorizationType(AuthorizationType.OAUTH2_AUTHORIZATION_CODE)
                .componentName("slack")
                .connectionVersion(1)
                .environmentId(Environment.DEVELOPMENT.ordinal())
                .name(name)
                .parameters(Map.of("access_token", "test-token"))
                .build());
    }

    private Map<String, ?> slackChannelLookupInput(long lookupConnectionId) {
        return Map.of(
            "workspaceId", workspaceId, "kind", "ACTION", "componentName", "slack", "operationName",
            "sendChannelMessage", "propertyName", "channel", "connectionId", lookupConnectionId);
    }

    private String createUser(String authority) {
        String login = "mcp-" + UUID.randomUUID();

        AdminUserDTO adminUserDTO = new AdminUserDTO();

        adminUserDTO.setAuthorities(Set.of(authority));
        adminUserDTO.setEmail(login + "@example.com");
        adminUserDTO.setFirstName("Mcp");
        adminUserDTO.setLastName("Author");
        adminUserDTO.setLogin(login);

        User user = userService.create(adminUserDTO);

        return user.getLogin();
    }

    private String createWorkflow(long workflowProjectId, String name) {
        ToolResult createResult = callTool(
            "createProjectWorkflow", Map.of("projectId", workflowProjectId, "name", name));

        assertThat(createResult.error()).as(createResult.text())
            .isFalse();

        Map<String, ?> createResultMap = JsonUtils.readMap(createResult.text());

        return (String) createResultMap.get("workflow_id");
    }

    private long createWorkspace() {
        Workspace workspace = workspaceService.create(new Workspace("MCP Workspace " + UUID.randomUUID()));

        return workspace.getId();
    }

    private Map<String, ?> getWorkflow(String workflowId) {
        ToolResult workflowResult = callTool("getWorkflow", Map.of("workflowId", workflowId));

        assertThat(workflowResult.error()).as(workflowResult.text())
            .isFalse();

        return JsonUtils.readMap(workflowResult.text());
    }

    private int countProjectWorkflows() {
        ToolResult listResult = callTool("listWorkflows", Map.of("projectId", projectId));

        assertThat(listResult.error()).as(listResult.text())
            .isFalse();

        return JsonUtils.readList(listResult.text())
            .size();
    }

    private List<?> getWorkflowTasks(String workflowId) {
        Map<String, ?> workflow = getWorkflow(workflowId);

        Map<String, ?> definition = JsonUtils.readMap((String) workflow.get("definition"));

        Object tasks = definition.get("tasks");

        return tasks == null ? List.of() : (List<?>) tasks;
    }

    private int getWorkflowVersion(String workflowId) {
        Map<String, ?> workflow = getWorkflow(workflowId);

        return ((Number) workflow.get("version")).intValue();
    }

    private static void authenticate(String login, String authority) {
        SecurityContextHolder.getContext()
            .setAuthentication(
                new UsernamePasswordAuthenticationToken(login, "n/a", List.of(new SimpleGrantedAuthority(authority))));
    }

    private static String definition(String taskType) {
        Map<String, Object> parameters = new HashMap<>();

        parameters.put("channel", SLACK_CHANNEL_ID);
        parameters.put("text", "Hello from an MCP client");

        Map<String, Object> task = new LinkedHashMap<>();

        task.put("label", "Send Channel Message");
        task.put("name", SLACK_NODE_NAME);
        task.put("parameters", parameters);
        task.put("type", taskType);

        Map<String, Object> definition = new LinkedHashMap<>();

        definition.put("label", "Notify Slack");
        definition.put("description", "");
        definition.put("inputs", List.of());
        definition.put(
            "triggers", List.of(Map.of("label", "Manual", "name", "trigger_1", "type", "manual/v1/manual")));
        definition.put("tasks", new ArrayList<>(List.of(task)));

        return JsonUtils.write(definition);
    }

    private static String definitionWithoutTasks(String label, String description) {
        Map<String, Object> definition = new LinkedHashMap<>();

        definition.put("label", label);
        definition.put("description", description);
        definition.put("inputs", List.of());
        definition.put(
            "triggers", List.of(Map.of("label", "Manual", "name", "trigger_1", "type", "manual/v1/manual")));
        definition.put("tasks", List.of());

        return JsonUtils.write(definition);
    }

    private static int getSavedVersion(ToolResult saveResult) {
        Map<String, ?> saveResultMap = JsonUtils.readMap(saveResult.text());

        return ((Number) saveResultMap.get("version")).intValue();
    }

    private static boolean isErrorEnvelope(String text) {
        if (text == null || !text.startsWith("{")) {
            return false;
        }

        Map<String, ?> map = JsonUtils.readMap(text);

        return map.size() == 1 && map.get("error") instanceof String;
    }

    private record ToolResult(String text, boolean error) {
    }
}
