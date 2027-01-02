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

package com.bytechef.server;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.ai.mcp.server.spi.McpServerToolCallbackContributor;
import com.bytechef.ai.tool.AgentToolCallbackContributor;
import com.bytechef.ai.tool.AgentToolScope;
import com.bytechef.ai.tool.ContributedToolCallback;
import com.bytechef.ai.tool.context.AgentToolInvocationContext;
import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.automation.ai.tool.AutomationToolInvocationContext;
import com.bytechef.automation.ai.tool.WorkspaceScopedSubAgentToolCallback;
import com.bytechef.automation.configuration.domain.Workspace;
import com.bytechef.automation.configuration.dto.ProjectDTO;
import com.bytechef.automation.configuration.dto.ProjectWorkflowDTO;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade;
import com.bytechef.automation.configuration.facade.ProjectFacade;
import com.bytechef.automation.configuration.facade.ProjectWorkflowFacade;
import com.bytechef.automation.configuration.facade.WorkspaceFacade;
import com.bytechef.automation.configuration.tool.ProjectTools;
import com.bytechef.automation.configuration.tool.ProjectWorkflowTools;
import com.bytechef.automation.configuration.tool.model.ProjectDetailInfo;
import com.bytechef.automation.configuration.tool.model.ProjectInfo;
import com.bytechef.automation.configuration.tool.model.ProjectVersionInfo;
import com.bytechef.automation.configuration.tool.model.WorkflowInfo;
import com.bytechef.automation.configuration.tool.model.WorkflowSummaryInfo;
import com.bytechef.automation.configuration.workflow.CallableWorkflowChecker;
import com.bytechef.automation.configuration.workflow.WorkflowKindChecker;
import com.bytechef.ee.automation.ai.tool.AppLoopTools;
import com.bytechef.ee.automation.ai.tool.AppLoopTools.DeployProjectResult;
import com.bytechef.ee.automation.ai.tool.AppLoopTools.DeployedWorkflow;
import com.bytechef.ee.automation.apiplatform.configuration.domain.ApiCollectionEndpoint.HttpMethod;
import com.bytechef.ee.automation.apiplatform.configuration.dto.ApiCollectionEndpointDTO;
import com.bytechef.ee.automation.apiplatform.configuration.facade.ApiCollectionFacade;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.domain.AppKind;
import com.bytechef.ee.automation.app.domain.AppUserAuthMode;
import com.bytechef.ee.automation.app.dto.AppDTO;
import com.bytechef.ee.automation.app.dto.AppSecretKeyDTO;
import com.bytechef.ee.automation.app.dto.AppWorkflowBindingDTO;
import com.bytechef.ee.automation.app.facade.AppAgentFacade;
import com.bytechef.ee.automation.app.facade.AppConfirmedNeedsFacade;
import com.bytechef.ee.automation.app.facade.AppDraftFacade;
import com.bytechef.ee.automation.app.facade.AppFacade;
import com.bytechef.ee.automation.app.facade.AppInstanceFacade;
import com.bytechef.ee.automation.app.facade.AppWorkflowFacade;
import com.bytechef.ee.automation.app.needs.AppNeedChoices;
import com.bytechef.ee.automation.app.needs.AppNeeds;
import com.bytechef.ee.automation.app.needs.AppNeeds.ApiCollectionNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.WorkflowNeed;
import com.bytechef.ee.automation.app.service.AppInstanceService;
import com.bytechef.ee.automation.configuration.facade.ProjectCodeWorkflowFacade;
import com.bytechef.ee.platform.codeworkflow.configuration.domain.CodeWorkflowContainer.Language;
import com.bytechef.exception.ConflictException;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.graphql.ExecutionGraphQlResponse;
import org.springframework.graphql.ExecutionGraphQlService;
import org.springframework.graphql.ResponseError;
import org.springframework.graphql.support.DefaultExecutionGraphQlRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.client.RestClient;
import reactor.core.publisher.Mono;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * @author Ivica Cardic
 */
@SpringBootTest(
    properties = "bytechef.ai.mcp.server.enabled=true", webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import({
    PostgreSQLContainerConfiguration.class, ServerApplicationIntTest.ServerApplicationIntTestConfiguration.class
})
class AppLoopToolsIntTest {

    private static final String CALLABLE_DEFINITION =
        """
            {
              "label": "Greet",
              "description": "Greets the caller",
              "inputs": [],
              "triggers": [
                {
                  "name": "trigger_1",
                  "type": "workflow/v1/newWorkflowCall",
                  "parameters": {
                    "inputSchema": "{\\"type\\": \\"object\\", \\"properties\\": {\\"name\\": {\\"type\\": \\"string\\"}}}"
                  }
                }
              ],
              "tasks": [
                {
                  "name": "responseToWorkflowCall_1",
                  "type": "workflow/v1/responseToWorkflowCall",
                  "parameters": {
                    "outputSchema": "{\\"type\\": \\"object\\", \\"properties\\": {\\"greeting\\": {\\"type\\": \\"string\\"}}}",
                    "response": {"greeting": "%s"}
                  }
                }
              ]
            }
            """;
    private static final String CODE_PROJECT =
        """
            ({
                name: "%s",
                version: "1",
                workflows: [
                    {
                        name: "listOrders",
                        label: "List Orders",
                        triggers: [{name: "request", type: "apiPlatform/v1/newApiRequest", parameters: {request: {}}}],
                        tasks: [
                            {
                                name: "fetchOrders",
                                perform: function (input, context) {
                                    const orders = [{id: 1, total: 42}, {id: 2, total: 17}];

                                    return {orders: orders, count: orders.length};
                                }
                            },
                            {
                                name: "respond",
                                type: "apiPlatform/v1/responseToAPIRequest",
                                parameters: {responseType: "SUCCESS", response: {success: "${fetchOrders}"}}
                            }
                        ]
                    }
                ]
            })
            """;
    private static final String API_WITHOUT_RESPONSE_DEFINITION =
        """
            {"label": "Orders", "inputs": [],
             "triggers": [{"label": "API", "name": "trigger_1", "type": "apiPlatform/v1/newApiRequest",
                           "parameters": {"request": {}}}], "tasks": []}""";
    private static final String MANUAL_DEFINITION = """
        {"label": "Greet", "inputs": [],
         "triggers": [{"label": "Manual", "name": "trigger_1", "type": "manual/v1/manual"}], "tasks": []}""";
    private static final String WORKFLOW_KEY = "greet";

    @Autowired
    private ApiCollectionFacade apiCollectionFacade;

    @Autowired
    private AppConfirmedNeedsFacade appConfirmedNeedsFacade;

    @Autowired
    private AppDraftFacade appDraftFacade;

    @Autowired
    private AppAgentFacade appAgentFacade;

    @Autowired
    private AppFacade appFacade;

    @Autowired
    private AppInstanceFacade appInstanceFacade;

    @Autowired
    private AppInstanceService appInstanceService;

    @Autowired
    @Qualifier("appLoopMcpContributor")
    private McpServerToolCallbackContributor appLoopMcpContributor;

    @Autowired
    private AppWorkflowFacade appWorkflowFacade;

    @Autowired
    @Qualifier("byteChefAppAgentToolCallbackContributor")
    private AgentToolCallbackContributor byteChefAppAgentToolCallbackContributor;

    @Autowired
    private CallableWorkflowChecker callableWorkflowChecker;

    @Autowired
    private ExecutionGraphQlService executionGraphQlService;

    @Autowired
    private List<WorkflowKindChecker> workflowKindCheckers;

    private final JsonMapper jsonMapper = new JsonMapper();

    @LocalServerPort
    private int port;

    @Autowired
    private ProjectCodeWorkflowFacade projectCodeWorkflowFacade;

    @Autowired
    private ProjectDeploymentFacade projectDeploymentFacade;

    @Autowired
    private ProjectFacade projectFacade;

    @Autowired
    private ProjectTools projectTools;

    @Autowired
    private ProjectWorkflowFacade projectWorkflowFacade;

    @Autowired
    private ProjectWorkflowTools projectWorkflowTools;

    @Autowired
    private WorkspaceFacade workspaceFacade;

    @BeforeEach
    void beforeEach() {
        SecurityContextHolder.getContext()
            .setAuthentication(
                new UsernamePasswordAuthenticationToken(
                    "admin", null, List.of(new SimpleGrantedAuthority(AuthorityConstants.ADMIN))));
    }

    @AfterEach
    void afterEach() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void testBuildPublishDeployConfirmCallAndARebuildKeepsTheConfirmedNeed() {
        long projectId = projectFacade.createProject(
            ProjectDTO.builder()
                .name("App loop " + UUID.randomUUID())
                .workspaceId(Workspace.DEFAULT_WORKSPACE_ID)
                .build());

        String workflowId = projectWorkflowFacade.addWorkflow(projectId, MANUAL_DEFINITION)
            .getWorkflowId();

        FakeWorkflowSpecialist fakeWorkflowSpecialist = new FakeWorkflowSpecialist(projectWorkflowTools);

        WorkspaceScopedSubAgentToolCallback buildWorkflow = new WorkspaceScopedSubAgentToolCallback(
            fakeWorkflowSpecialist, workspaceFacade, workflowKindCheckers);

        fakeWorkflowSpecialist.target(workflowId, callableDefinition("v1"));

        assertThat(buildWorkflow.call(buildWorkflowInput(workflowId)))
            .contains("App-callable: " + workflowId);

        long appId = createApp(projectId, workflowNeeds(projectId, workflowId));

        projectFacade.publishProject(projectId, "v1", false);

        AppLoopTools appLoopTools = new AppLoopTools(
            appAgentFacade, appFacade, appWorkflowFacade, callableWorkflowChecker, projectDeploymentFacade,
            projectFacade, projectWorkflowFacade);

        DeployProjectResult firstDeployment = appLoopTools.deployProject(
            projectId, null, null, null, null, developmentToolContext());

        assertThat(firstDeployment.status()).isEqualTo("deployed");
        assertThat(firstDeployment.enabled()).isTrue();

        DeployedWorkflow deployedWorkflow = firstDeployment.workflows()
            .getFirst();

        assertThat(deployedWorkflow.appCallable()).isTrue();
        assertThat(firstDeployment.message()).contains("bytechef automation app preview set");

        long projectDeploymentId = Objects.requireNonNull(firstDeployment.projectDeploymentId());

        CreatedAppInstance createdAppInstance = switchOnApp(appId, projectDeploymentId);

        long appInstanceId = Objects.requireNonNull(createdAppInstance.appInstance()
            .getId());

        RestClient restClient = appRestClient(createdAppInstance.secretKey());

        assertThat(isAvailable(restClient)).isTrue();
        assertThat(runGreeting(restClient)).isEqualTo("v1");

        String draftWorkflowId = Objects.requireNonNull(deployedWorkflow.draftWorkflowId());

        fakeWorkflowSpecialist.target(draftWorkflowId, callableDefinition("v2"));

        assertThat(buildWorkflow.call(buildWorkflowInput(draftWorkflowId)))
            .contains("App-callable: " + draftWorkflowId);

        projectFacade.publishProject(projectId, "v2", false);

        DeployProjectResult secondDeployment = appLoopTools.deployProject(
            projectId, null, null, null, null, developmentToolContext());

        assertThat(secondDeployment.status()).isEqualTo("deployed");
        assertThat(secondDeployment.projectDeploymentId()).isEqualTo(projectDeploymentId);
        assertThat(appWorkflowFacade.getWorkflowBindings(appInstanceId))
            .singleElement()
            .extracting(AppWorkflowBindingDTO::available)
            .isEqualTo(true);
        assertThat(isAvailable(restClient)).isTrue();
        assertThat(runGreeting(restClient)).isEqualTo("v2");
    }

    @Test
    void testPlanValuesThatWouldChangeAreRefusedWithTheMapperOfTheApplication() {
        List<ContributedToolCallback> contributedToolCallbacks =
            byteChefAppAgentToolCallbackContributor.getToolCallbacks(AgentToolScope.AI_HUB);

        ToolCallback toolCallback = contributedToolCallbacks.stream()
            .filter(contributedToolCallback -> "reviewByteChefAppPlan".equals(contributedToolCallback.name()))
            .map(ContributedToolCallback::toolCallback)
            .findFirst()
            .orElseThrow();

        Map<String, String> messages = Map.of(
            "{\"projectId\": \"\"}", "The plan is not valid at projectId",
            "{\"projectId\": \"null\"}", "The plan is not valid at projectId",
            "{\"projectId\": 40.7}", "The plan is not valid at projectId",
            "{\"tables\": [{\"operations\": [3]}]}", "The plan is not valid at tables[0].operations[0]",
            "{\"tables\": [{\"ownerColum\": \"a\"}]}", "The plan has an unknown field at tables[0].ownerColum");

        for (Map.Entry<String, String> entry : messages.entrySet()) {
            assertPlanRefusedByTool(toolCallback, entry.getKey(), entry.getValue());
            assertPlanRefusedByGraphQl(entry.getKey(), entry.getValue());
        }

        assertThat(
            toolCallback.call("{\"plan\": {\"name\": 7, \"projectId\": \"987654\"}}", agentToolContext()))
                .contains("Project 987654 not found");
    }

    @Test
    void testCreateAppApiEndpointAcceptsACodeWorkflowEndpoint() {
        String projectName = "App loop code " + UUID.randomUUID();
        String projectSource = CODE_PROJECT.replace("%s", projectName);

        projectCodeWorkflowFacade.save(
            Workspace.DEFAULT_WORKSPACE_ID, projectSource.getBytes(StandardCharsets.UTF_8), Language.JAVASCRIPT,
            Environment.DEVELOPMENT, false);

        ToolContext toolContext = developmentToolContext();

        List<ProjectInfo> projectInfos = projectTools.listProjects(Workspace.DEFAULT_WORKSPACE_ID, null, toolContext);

        long projectId = projectInfos.stream()
            .filter(projectInfo -> projectName.equals(projectInfo.name()))
            .map(ProjectInfo::id)
            .findFirst()
            .orElseThrow();

        ProjectDetailInfo projectDetailInfo = projectTools.getProject(projectId, toolContext);

        List<ProjectVersionInfo> projectVersionInfos = projectDetailInfo.versions();

        int projectVersion = projectVersionInfos.stream()
            .filter(projectVersionInfo -> "PUBLISHED".equals(projectVersionInfo.status()))
            .mapToInt(ProjectVersionInfo::version)
            .max()
            .orElseThrow();

        List<WorkflowSummaryInfo> workflowInfos = projectWorkflowTools.listWorkflows(projectId, null, toolContext);

        WorkflowSummaryInfo workflowInfo = workflowInfos.stream()
            .filter(curWorkflowInfo -> "List Orders".equals(curWorkflowInfo.name()))
            .findFirst()
            .orElseThrow();

        String contextPath = "orders-" + UUID.randomUUID();

        JsonNode apiCollectionNode = callAppLoopTool(
            "createAppApiCollection",
            Map.of(
                "projectId", projectId, "projectVersion", projectVersion, "name", "Orders " + contextPath,
                "contextPath", contextPath));

        assertThat(textField(apiCollectionNode, "status")).isEqualTo("deployed");

        JsonNode apiCollectionIdNode = apiCollectionNode.get("apiCollectionId");

        long apiCollectionId = apiCollectionIdNode.asLong();

        JsonNode apiEndpointNode = callAppLoopTool(
            "createAppApiEndpoint",
            Map.of(
                "apiCollectionId", apiCollectionId, "name", "listOrders", "httpMethod", "GET", "path", "/orders",
                "workflowUuid", workflowInfo.workflowUuid()));

        assertThat(textField(apiEndpointNode, "status")).isEqualTo("deployed");

        AppNeeds apiCollectionNeeds = new AppNeeds(
            Map.of(), Map.of(), Map.of(), Map.of("orders", new ApiCollectionNeed("orders", List.of("listOrders"))));

        long appId = createApp(projectId, apiCollectionNeeds);

        projectFacade.publishProject(projectId, "with app", false);

        DeployProjectResult deployment = newAppLoopTools().deployProject(
            projectId, null, null, null, null, toolContext);

        assertThat(deployment.status()).isEqualTo("deployed");

        CreatedAppInstance createdAppInstance = switchOnApp(
            appId, Objects.requireNonNull(deployment.projectDeploymentId()),
            new AppNeedChoices(Map.of(), Map.of(), Map.of(), Map.of("orders", apiCollectionId)));

        RestClient restClient = appRestClient(createdAppInstance.secretKey());

        String body = restClient.get()
            .uri("/api/app/v1/api/v1/" + contextPath + "/orders")
            .retrieve()
            .body(String.class);

        JsonNode ordersNode = jsonMapper.readTree(body);

        JsonNode countNode = ordersNode.get("count");

        assertThat(countNode.asInt()).isEqualTo(2);
    }

    @Test
    void testTheRegisteredContributorOffersTheAppLoopTools() {
        assertThat(appLoopMcpContributor.getToolCallbacks())
            .extracting(toolCallback -> toolCallback.getToolDefinition()
                .name())
            .containsExactlyInAnyOrder(
                "deployProject", "listAppAgents", "listAppConnections", "listAppCallableWorkflows",
                "createAppApiCollection", "createAppApiEndpoint", "updateAppApiCollectionVersion",
                "listAppApiCollections",
                "createAppDataTable");
    }

    @Test
    void testAnAppCannotNeedAWorkflowThatIsNotAppCallable() {
        long projectId = projectFacade.createProject(
            ProjectDTO.builder()
                .name("App loop need " + UUID.randomUUID())
                .workspaceId(Workspace.DEFAULT_WORKSPACE_ID)
                .build());

        String workflowId = projectWorkflowFacade.addWorkflow(projectId, MANUAL_DEFINITION)
            .getWorkflowId();

        long appId = createApp(projectId);

        AppNeeds workflowNeeds = workflowNeeds(projectId, workflowId);

        assertThatThrownBy(() -> appDraftFacade.updateNeeds(appId, workflowNeeds))
            .hasMessageContaining("cannot be called by an app");
    }

    @Test
    void testCreateAppApiEndpointRefusesWorkflowWithoutResponseToApiRequest() {
        long projectId = projectFacade.createProject(
            ProjectDTO.builder()
                .name("App loop endpoint " + UUID.randomUUID())
                .workspaceId(Workspace.DEFAULT_WORKSPACE_ID)
                .build());

        projectWorkflowFacade.addWorkflow(projectId, API_WITHOUT_RESPONSE_DEFINITION);

        projectFacade.publishProject(projectId, "v1", false);

        ToolContext toolContext = developmentToolContext();

        List<WorkflowSummaryInfo> workflowInfos = projectWorkflowTools.listWorkflows(projectId, null, toolContext);

        String workflowUuid = workflowInfos.getFirst()
            .workflowUuid();

        String contextPath = "orders-" + UUID.randomUUID();

        JsonNode apiCollectionNode = callAppLoopTool(
            "createAppApiCollection",
            Map.of(
                "projectId", projectId, "projectVersion", 1, "name", "Orders " + contextPath,
                "contextPath", contextPath));

        assertThat(textField(apiCollectionNode, "status")).isEqualTo("deployed");

        long apiCollectionId = apiCollectionNode.get("apiCollectionId")
            .asLong();

        JsonNode apiEndpointNode = callAppLoopTool(
            "createAppApiEndpoint",
            Map.of(
                "apiCollectionId", apiCollectionId, "name", "listOrders", "httpMethod", "GET", "path", "/orders",
                "workflowUuid", workflowUuid));

        assertThat(textField(apiEndpointNode, "status")).isEqualTo("refused");
        assertThat(textField(apiEndpointNode, "message")).contains("API_ENDPOINT")
            .contains("no responseToAPIRequest task");

        assertThatThrownBy(
            () -> apiCollectionFacade.createApiCollectionEndpoint(
                new ApiCollectionEndpointDTO(
                    apiCollectionId, null, null, false, HttpMethod.GET, null, null, null, "listOrdersDirect",
                    "/orders-direct", 0L, 0, workflowUuid)))
                        .hasMessageContaining("API_ENDPOINT")
                        .hasMessageContaining("no responseToAPIRequest task");
    }

    @Test
    void testPublishingAVersionThatBreaksANeededWorkflowIsRefusedAndTheDeployedVersionStaysAvailable() {
        long projectId = projectFacade.createProject(
            ProjectDTO.builder()
                .name("App loop deploy " + UUID.randomUUID())
                .workspaceId(Workspace.DEFAULT_WORKSPACE_ID)
                .build());

        String workflowId = projectWorkflowFacade.addWorkflow(projectId, callableDefinition("v1"))
            .getWorkflowId();

        long appId = createApp(projectId, workflowNeeds(projectId, workflowId));

        projectFacade.publishProject(projectId, "v1", false);

        AppLoopTools appLoopTools = newAppLoopTools();

        DeployProjectResult firstDeployment = appLoopTools.deployProject(
            projectId, null, null, null, null, developmentToolContext());

        assertThat(firstDeployment.status()).isEqualTo("deployed");

        DeployedWorkflow deployedWorkflow = firstDeployment.workflows()
            .getFirst();

        assertThat(deployedWorkflow.appCallable()).isTrue();

        long projectDeploymentId = Objects.requireNonNull(firstDeployment.projectDeploymentId());

        CreatedAppInstance createdAppInstance = switchOnApp(appId, projectDeploymentId);

        long appInstanceId = Objects.requireNonNull(createdAppInstance.appInstance()
            .getId());

        String draftWorkflowId = Objects.requireNonNull(deployedWorkflow.draftWorkflowId());

        ProjectWorkflowDTO draftProjectWorkflow = projectWorkflowFacade.getProjectWorkflow(draftWorkflowId);

        Workflow draftWorkflow = draftProjectWorkflow.getWorkflow();

        projectWorkflowFacade.updateWorkflow(draftWorkflowId, MANUAL_DEFINITION, draftWorkflow.getVersion());

        assertThatThrownBy(() -> projectFacade.publishProject(projectId, "v2", false))
            .isInstanceOf(ConflictException.class)
            .hasMessageContaining("cannot be called");

        assertThat(appWorkflowFacade.getWorkflowBindings(appInstanceId))
            .singleElement()
            .extracting(AppWorkflowBindingDTO::available)
            .isEqualTo(true);
        assertThat(isAvailable(appRestClient(createdAppInstance.secretKey()))).isTrue();
    }

    private static ToolContext agentToolContext() {
        AgentToolInvocationContext invocationContext = AgentToolInvocationContext.builder()
            .environmentId((long) Environment.DEVELOPMENT.ordinal())
            .workspaceId(Workspace.DEFAULT_WORKSPACE_ID)
            .build();

        return new ToolContext(invocationContext.toToolContext());
    }

    private static void assertPlanRefusedByTool(ToolCallback toolCallback, String planJson, String message) {
        assertThatThrownBy(() -> toolCallback.call("{\"plan\": %s}".formatted(planJson), agentToolContext()))
            .hasMessageContaining(message);
    }

    private void assertPlanRefusedByGraphQl(String planJson, String message) {
        Map<String, Object> variables = jsonMapper.readValue(
            "{\"workspaceId\": %s, \"plan\": %s}".formatted(Workspace.DEFAULT_WORKSPACE_ID, planJson),
            new TypeReference<>() {});

        Mono<ExecutionGraphQlResponse> responseMono = executionGraphQlService.execute(
            new DefaultExecutionGraphQlRequest(
                "query($workspaceId: ID!, $plan: Map!) { byteChefAppPlanReview(workspaceId: $workspaceId, plan: $plan) "
                    + "{ problems } }",
                null, variables, null, "plan-review", null));

        ExecutionGraphQlResponse response = Objects.requireNonNull(responseMono.block());

        assertThat(response.getErrors()).singleElement()
            .extracting(ResponseError::getMessage)
            .isEqualTo(message);
    }

    private JsonNode callAppLoopTool(String toolName, Map<String, Object> arguments) {
        List<ToolCallback> toolCallbacks = appLoopMcpContributor.getToolCallbacks();

        ToolCallback toolCallback = toolCallbacks.stream()
            .filter(curToolCallback -> {
                ToolDefinition toolDefinition = curToolCallback.getToolDefinition();

                return toolName.equals(toolDefinition.name());
            })
            .findFirst()
            .orElseThrow();

        Map<String, Object> toolInput = new HashMap<>(arguments);

        toolInput.put("environment", Environment.DEVELOPMENT.name());
        toolInput.put("workspaceId", Workspace.DEFAULT_WORKSPACE_ID);

        String result = toolCallback.call(jsonMapper.writeValueAsString(toolInput), null);

        return jsonMapper.readTree(result);
    }

    private AppLoopTools newAppLoopTools() {
        return new AppLoopTools(
            appAgentFacade, appFacade, appWorkflowFacade, callableWorkflowChecker, projectDeploymentFacade,
            projectFacade,
            projectWorkflowFacade);
    }

    private static String textField(JsonNode jsonNode, String fieldName) {
        JsonNode fieldNode = jsonNode.get(fieldName);

        return fieldNode.asString();
    }

    private static String callableDefinition(String greeting) {
        return CALLABLE_DEFINITION.replace("%s", greeting);
    }

    private RestClient appRestClient(String secretKey) {
        return RestClient.builder()
            .baseUrl("http://localhost:" + port)
            .defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + secretKey)
            .build();
    }

    private static String buildWorkflowInput(String workflowId) {
        return """
            {"request": "Make workflow %s greet the caller", "workspaceId": %d, "environment": "DEVELOPMENT", \
            "kind": "APP_CALLABLE"}"""
            .formatted(workflowId, Workspace.DEFAULT_WORKSPACE_ID);
    }

    private static ToolContext developmentToolContext() {
        return new ToolContext(
            Map.of(
                AutomationToolInvocationContext.TOOL_CONTEXT_WORKSPACE_ID_KEY, Workspace.DEFAULT_WORKSPACE_ID,
                AutomationToolInvocationContext.TOOL_CONTEXT_ENVIRONMENT_ID_KEY,
                (long) Environment.DEVELOPMENT.ordinal()));
    }

    private boolean isAvailable(RestClient restClient) {
        String body = restClient.get()
            .uri("/api/app/v1/workflows")
            .retrieve()
            .body(String.class);

        for (JsonNode workflowNode : jsonMapper.readTree(body)) {
            if (WORKFLOW_KEY.equals(
                workflowNode.get("workflowKey")
                    .asString())) {

                return workflowNode.get("available")
                    .asBoolean();
            }
        }

        return false;
    }

    private long createApp(long projectId) {
        return createApp(projectId, AppNeeds.empty());
    }

    private long createApp(long projectId, AppNeeds needs) {
        AppDTO app = appFacade.createApp(
            projectId, "agent-loop-" + UUID.randomUUID(), null, AppKind.STANDALONE, null, false);

        appDraftFacade.updateNeeds(app.id(), needs);

        return app.id();
    }

    private AppNeeds workflowNeeds(long projectId, String workflowId) {
        ProjectDTO project = projectFacade.getProject(projectId);
        ProjectWorkflowDTO projectWorkflow = projectWorkflowFacade.getProjectWorkflow(workflowId);

        WorkflowNeed workflowNeed = new WorkflowNeed(
            UUID.fromString(project.uuid()), projectWorkflow.getWorkflowUuid(), null, null);

        return new AppNeeds(Map.of(WORKFLOW_KEY, workflowNeed), Map.of(), Map.of(), Map.of());
    }

    private CreatedAppInstance switchOnApp(long appId, long projectDeploymentId) {
        return switchOnApp(appId, projectDeploymentId, AppNeedChoices.empty());
    }

    private CreatedAppInstance switchOnApp(long appId, long projectDeploymentId, AppNeedChoices appNeedChoices) {
        AppInstance appInstance = appInstanceService.fetchAppInstance(appId, projectDeploymentId)
            .orElseThrow();

        long appInstanceId = Objects.requireNonNull(appInstance.getId());

        appConfirmedNeedsFacade.confirm(
            appInstanceId, Objects.requireNonNull(appInstance.getProjectVersion()), appNeedChoices);

        appInstanceFacade.updateAppInstanceUserAuth(appInstanceId, AppUserAuthMode.NONE);

        AppSecretKeyDTO appSecretKey = appInstanceFacade.rotateSecretKey(appInstanceId);

        appInstanceFacade.enableAppInstance(appInstanceId, true);

        return new CreatedAppInstance(appInstanceService.getAppInstance(appInstanceId), appSecretKey.secretKey());
    }

    private String runGreeting(RestClient restClient) {
        String body = restClient.post()
            .uri("/api/app/v1/workflows/" + WORKFLOW_KEY)
            .contentType(MediaType.APPLICATION_JSON)
            .body("{\"input\": {\"name\": \"Ada\"}, \"waitSeconds\": 20}")
            .retrieve()
            .body(String.class);

        JsonNode workflowRunNode = jsonMapper.readTree(body);

        assertThat(
            workflowRunNode.get("status")
                .asString()).isEqualTo("COMPLETED");

        return workflowRunNode.get("result")
            .get("greeting")
            .asString();
    }

    private static final class FakeWorkflowSpecialist implements ToolCallback {

        private final ProjectWorkflowTools projectWorkflowTools;

        private String definition;
        private String workflowId;

        private FakeWorkflowSpecialist(ProjectWorkflowTools projectWorkflowTools) {
            this.projectWorkflowTools = projectWorkflowTools;
        }

        @Override
        public ToolDefinition getToolDefinition() {
            return ToolDefinition.builder()
                .name("buildWorkflow")
                .description("Builds workflows.")
                .inputSchema(
                    "{\"type\": \"object\", \"properties\": {\"request\": {\"type\": \"string\"}}, " +
                        "\"required\": [\"request\"]}")
                .build();
        }

        @Override
        public String call(String toolInput) {
            return call(toolInput, null);
        }

        @Override
        public String call(String toolInput, ToolContext toolContext) {
            WorkflowInfo workflowInfo = projectWorkflowTools.getWorkflow(workflowId, toolContext);

            projectWorkflowTools.updateWorkflow(
                workflowId, definition, workflowInfo.version(), null, null, toolContext);

            return "Built the workflow.";
        }

        private void target(String workflowId, String definition) {
            this.definition = definition;
            this.workflowId = workflowId;
        }
    }

    private record CreatedAppInstance(AppInstance appInstance, String secretKey) {
    }
}
