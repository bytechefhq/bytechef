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

package com.bytechef.automation.ai.mcp.server.facade;

import static com.bytechef.component.definition.ComponentDsl.integer;
import static com.bytechef.component.definition.ComponentDsl.object;
import static com.bytechef.component.definition.ComponentDsl.option;
import static com.bytechef.component.definition.ComponentDsl.string;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.atlas.execution.dto.JobParametersDTO;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.atlas.execution.service.TaskExecutionService;
import com.bytechef.atlas.file.storage.TaskFileStorage;
import com.bytechef.automation.ai.mcp.domain.McpProject;
import com.bytechef.automation.ai.mcp.domain.McpProjectWorkflow;
import com.bytechef.automation.ai.mcp.server.StubMcpServer;
import com.bytechef.automation.ai.mcp.server.config.AutomationMcpServerMethodSecurityIntTestConfiguration;
import com.bytechef.automation.ai.mcp.server.facade.AutomationMcpToolFacade.RemoteTools;
import com.bytechef.automation.ai.mcp.server.facade.AutomationMcpToolFacade.RemoteToolsKey;
import com.bytechef.automation.ai.mcp.service.McpProjectService;
import com.bytechef.automation.ai.mcp.service.McpProjectWorkflowService;
import com.bytechef.automation.ai.mcp.service.WorkspaceMcpServerService;
import com.bytechef.automation.configuration.domain.ProjectDeploymentWorkflow;
import com.bytechef.automation.configuration.security.AutomationAuthorizationContext;
import com.bytechef.automation.configuration.service.ProjectDeploymentWorkflowService;
import com.bytechef.evaluator.Evaluator;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.exception.ErrorType;
import com.bytechef.exception.ExecutionException;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.platform.ai.tool.FromAiResult;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.component.constant.WorkflowConstants;
import com.bytechef.platform.component.definition.ai.agent.McpRemoteTool;
import com.bytechef.platform.component.domain.ClusterElementDefinition;
import com.bytechef.platform.component.domain.Option;
import com.bytechef.platform.component.domain.Property;
import com.bytechef.platform.component.facade.ClusterElementDefinitionFacade;
import com.bytechef.platform.component.rule.ComponentRuleEnforcer;
import com.bytechef.platform.component.rule.ComponentRuleEnforcer.Decision;
import com.bytechef.platform.component.rule.ComponentRuleEnforcer.ToolCall;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.component.visibility.exception.ComponentDisabledException;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.configuration.domain.WorkflowTrigger;
import com.bytechef.platform.connection.domain.Connection;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.constant.JobInputConstants;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.definition.WorkflowNodeType;
import com.bytechef.platform.external.invocation.ExternalInvocationEvent;
import com.bytechef.platform.external.invocation.ExternalInvocationKind;
import com.bytechef.platform.external.invocation.ExternalInvocationRecorder;
import com.bytechef.platform.external.invocation.ExternalInvocationRecorderImpl;
import com.bytechef.platform.external.invocation.ExternalInvocationStatus;
import com.bytechef.platform.mcp.domain.McpComponent;
import com.bytechef.platform.mcp.domain.McpServer;
import com.bytechef.platform.mcp.domain.McpTool;
import com.bytechef.platform.mcp.facade.McpToolNameResolver;
import com.bytechef.platform.mcp.service.McpComponentService;
import com.bytechef.platform.mcp.service.McpServerService;
import com.bytechef.platform.mcp.service.McpToolService;
import com.bytechef.platform.workflow.execution.JobCompletionAwaiter;
import com.bytechef.platform.workflow.execution.JobStartSource;
import com.bytechef.platform.workflow.execution.exception.RunLimitExceededException;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade.JobResumeOutcome;
import com.bytechef.platform.workflow.execution.facade.PrincipalJobFacade;
import com.bytechef.platform.workflow.execution.token.ApprovalFormUrls;
import com.bytechef.platform.workflow.execution.token.ApprovalTokens;
import com.bytechef.tenant.TenantContext;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import com.github.benmanes.caffeine.cache.AsyncLoadingCache;
import io.modelcontextprotocol.server.McpAsyncServerExchange;
import io.modelcontextprotocol.server.McpServerFeatures;
import io.modelcontextprotocol.spec.McpSchema;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BiFunction;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.ai.tool.execution.ToolExecutionException;
import org.springframework.ai.tool.function.FunctionToolCallback;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.AopTestUtils;
import reactor.core.publisher.Mono;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
@SpringBootTest(classes = AutomationMcpServerMethodSecurityIntTestConfiguration.class)
@SuppressWarnings("unchecked")
class AutomationMcpToolFacadeIntTest {

    private static final List<McpRemoteTool> FIRST_REMOTE_TOOLS = List.of(
        new McpRemoteTool("notion-search", "Searches", Map.of()));
    private static final RemoteToolsKey REMOTE_TOOLS_KEY = new RemoteToolsKey(
        "key", "public", 3L, "mcpClient", 1, "mcpTools", Map.of(), 5L);
    private static final List<McpRemoteTool> SECOND_REMOTE_TOOLS = List.of(
        new McpRemoteTool("notion-fetch", "Fetches", Map.of()));

    private static final String NEW_WORKFLOW_CALL_TYPE = "workflow/v1/newWorkflowCall";

    private final ClusterElementDefinitionFacade clusterElementDefinitionFacade =
        mock(ClusterElementDefinitionFacade.class);
    private final ClusterElementDefinitionService clusterElementDefinitionService =
        mock(ClusterElementDefinitionService.class);
    private final ConnectionService connectionService = mock(ConnectionService.class);
    private final JobCompletionAwaiter jobCompletionAwaiter = mock(JobCompletionAwaiter.class);
    private final JobResumeFacade jobResumeFacade = mock(JobResumeFacade.class);
    private final JobService jobService = mock(JobService.class);
    private final McpComponentService mcpComponentService = mock(McpComponentService.class);
    private final McpProjectWorkflowService mcpProjectWorkflowService = mock(McpProjectWorkflowService.class);
    private final PrincipalJobFacade principalJobFacade = mock(PrincipalJobFacade.class);
    private final List<Object> publishedEvents = new ArrayList<>();
    private final ProjectDeploymentWorkflowService projectDeploymentWorkflowService =
        mock(ProjectDeploymentWorkflowService.class);
    private final TaskExecutionService taskExecutionService = mock(TaskExecutionService.class);
    private final TaskFileStorage taskFileStorage = mock(TaskFileStorage.class);
    private final WorkflowService workflowService = mock(WorkflowService.class);
    private final WorkspaceMcpServerService workspaceMcpServerService = mock(WorkspaceMcpServerService.class);

    @Autowired
    private McpProjectService mcpProjectService;

    @Autowired
    private McpServerService mcpServerService;

    @Autowired
    private McpToolService mcpToolService;

    private AutomationMcpToolFacade facade;
    private McpProjectService mcpProjectServiceTarget;
    private McpServerService mcpServerServiceTarget;
    private McpToolService mcpToolServiceTarget;
    private StubMcpServer stubMcpServer;

    @BeforeEach
    void beforeEach() {
        SecurityContextHolder.getContext()
            .setAuthentication(
                new UsernamePasswordAuthenticationToken(
                    "viewer", "n/a", List.of(new SimpleGrantedAuthority("ROLE_USER"))));

        mcpProjectServiceTarget = AopTestUtils.getUltimateTargetObject(mcpProjectService);
        mcpServerServiceTarget = AopTestUtils.getUltimateTargetObject(mcpServerService);
        mcpToolServiceTarget = AopTestUtils.getUltimateTargetObject(mcpToolService);

        reset(mcpProjectServiceTarget, mcpServerServiceTarget, mcpToolServiceTarget);

        facade = createFacade(List.of());
    }

    @AfterEach
    void afterEach() {
        SecurityContextHolder.clearContext();

        if (stubMcpServer != null) {
            stubMcpServer.close();
        }
    }

    @Test
    void testAComponentToolYieldsOneToolSpecification() {
        givenListedTool();

        List<McpServerFeatures.AsyncToolSpecification> toolSpecifications = facade.getToolSpecifications(
            mcpTool(true));

        assertThat(toolSpecifications)
            .extracting(AutomationMcpToolFacadeIntTest::getToolName)
            .containsExactly("SLACK_SEND_MESSAGE");
        verify(clusterElementDefinitionFacade, never()).listMcpTools(any(), anyInt(), any(), any(), any());
    }

    @Test
    void testAnMcpClientEntryYieldsOneToolSpecificationPerRemoteToolWithItsExactNameAndSchema() {
        stubMcpServer = StubMcpServer.start();

        Map<String, Object> parameters = Map.of("toolFilterType", "include", "toolsToInclude", List.of("search-pages"));

        McpTool mcpTool = givenMcpClientEntry(parameters, stubMcpServer.getPort());

        List<McpServerFeatures.AsyncToolSpecification> toolSpecifications = facade.getToolSpecifications(mcpTool);

        assertThat(toolSpecifications)
            .extracting(AutomationMcpToolFacadeIntTest::getToolName)
            .containsExactly(StubMcpServer.SEARCH_PAGES, StubMcpServer.FETCH_PAGE);

        McpServerFeatures.AsyncToolSpecification searchPagesToolSpecification = toolSpecifications.getFirst();

        McpSchema.Tool searchPagesTool = searchPagesToolSpecification.tool();

        assertThat(searchPagesTool.title()).isEqualTo("Search pages");
        assertThat(searchPagesTool.description()).isEqualTo("Searches the pages");

        McpSchema.ToolAnnotations searchPagesToolAnnotations = searchPagesTool.annotations();

        assertThat(searchPagesToolAnnotations.readOnlyHint()).isTrue();
        assertThat(searchPagesTool.inputSchema())
            .containsEntry("properties", Map.of("query", Map.of("type", "string")))
            .containsEntry("required", List.of("query"));

        McpServerFeatures.AsyncToolSpecification fetchPageToolSpecification = toolSpecifications.get(1);

        McpSchema.Tool fetchPageTool = fetchPageToolSpecification.tool();

        assertThat(fetchPageTool.outputSchema()).containsEntry("type", "object");
        assertThat(fetchPageTool.annotations()).isNull();

        verify(clusterElementDefinitionFacade).listMcpTools("mcpClient", 1, "mcpTools", parameters, 5L);
    }

    @Test
    void testARemoteToolCallPassesTheRequestArgumentsOnlyToTheRemoteTool() {
        stubMcpServer = StubMcpServer.start();

        Map<String, Object> parameters = Map.of("toolFilterType", "include", "toolsToInclude", List.of("search-pages"));

        McpTool mcpTool = givenMcpClientEntry(parameters, stubMcpServer.getPort());

        givenEnabledMcpServer();

        when(mcpToolServiceTarget.fetchMcpTool(3L)).thenReturn(Optional.of(mcpTool));

        McpSchema.CallToolResult callToolResult = callRemoteTool(
            mcpTool, StubMcpServer.SEARCH_PAGES,
            Map.of("query", "roadmap", "toolFilterType", "exclude", "toolsToExclude", List.of("search-pages")));

        assertThat(callToolResult.isError()).isNotEqualTo(Boolean.TRUE);
        assertThat(getText(callToolResult)).isEqualTo("found roadmap");

        List<McpSchema.CallToolRequest> callToolRequests = stubMcpServer.getCallToolRequests();

        McpSchema.CallToolRequest callToolRequest = callToolRequests.getFirst();

        assertThat(callToolRequest.arguments())
            .containsEntry("query", "roadmap")
            .containsEntry("toolFilterType", "exclude");

        verify(clusterElementDefinitionFacade).callMcpTool(
            eq("mcpClient"), eq(1), eq("mcpTools"), eq(parameters), eq(5L), eq(StubMcpServer.SEARCH_PAGES), any());

        ExternalInvocationEvent externalInvocationEvent = captureRecordedExternalInvocationEvent();

        assertThat(externalInvocationEvent.kind()).isEqualTo(ExternalInvocationKind.COMPONENT);
        assertThat(externalInvocationEvent.invocationName()).isEqualTo(StubMcpServer.SEARCH_PAGES);
        assertThat(externalInvocationEvent.operationName()).isEqualTo("mcpTools");
        assertThat(externalInvocationEvent.connectionId()).isEqualTo(5L);
        assertThat(externalInvocationEvent.mcpServerId()).isEqualTo(30L);
        assertThat(externalInvocationEvent.status()).isEqualTo(ExternalInvocationStatus.SUCCESS);
    }

    @Test
    void testARemoteErrorResultIsReturnedUnchangedAndRecordedAsAFailure() {
        stubMcpServer = StubMcpServer.start();

        McpTool mcpTool = givenMcpClientEntry(Map.of(), stubMcpServer.getPort());

        givenEnabledMcpServer();

        when(mcpToolServiceTarget.fetchMcpTool(3L)).thenReturn(Optional.of(mcpTool));

        McpSchema.CallToolResult callToolResult = callRemoteTool(mcpTool, StubMcpServer.FETCH_PAGE, Map.of());

        assertThat(callToolResult.isError()).isTrue();
        assertThat(getText(callToolResult)).isEqualTo("page not found");

        ExternalInvocationEvent externalInvocationEvent = captureRecordedExternalInvocationEvent();

        assertThat(externalInvocationEvent.status()).isEqualTo(ExternalInvocationStatus.ERROR);
        assertThat(externalInvocationEvent.errorMessage()).isEqualTo("page not found");
    }

    @Test
    void testARemoteToolCallIsRejectedWhenTheMcpToolIsDisabled() {
        stubMcpServer = StubMcpServer.start();

        McpTool mcpTool = givenMcpClientEntry(Map.of(), stubMcpServer.getPort());

        givenEnabledMcpServer();

        when(mcpToolServiceTarget.fetchMcpTool(3L)).thenReturn(Optional.of(mcpTool(false)));

        McpSchema.CallToolResult callToolResult = callRemoteTool(
            mcpTool, StubMcpServer.SEARCH_PAGES, Map.of("query", "roadmap"));

        assertThat(callToolResult.isError()).isTrue();
        assertThat(getText(callToolResult)).contains("MCP tool is disabled");
        assertThat(stubMcpServer.getCallToolRequests()).isEmpty();
        assertThat(publishedEvents).isEmpty();
    }

    @Test
    void testAnMcpClientEntryWhoseRemoteServerIsDownYieldsNoToolsAndIsNotRetriedRightAway() {
        McpTool mcpTool = givenMcpClientEntry(Map.of(), StubMcpServer.findFreePort());

        assertThat(facade.getToolSpecifications(mcpTool)).isEmpty();
        assertThat(facade.getToolSpecifications(mcpTool)).isEmpty();

        verify(clusterElementDefinitionFacade, times(1)).listMcpTools(any(), anyInt(), any(), any(), any());
    }

    @Test
    void testRemoteToolsStayListedAndCallsReturnAnErrorResultWhenTheRemoteServerGoesDown() {
        stubMcpServer = StubMcpServer.start();

        McpTool mcpTool = givenMcpClientEntry(Map.of(), stubMcpServer.getPort());

        givenEnabledMcpServer();

        when(mcpToolServiceTarget.fetchMcpTool(3L)).thenReturn(Optional.of(mcpTool));

        assertThat(facade.getToolSpecifications(mcpTool)).hasSize(2);

        stubMcpServer.close();

        stubMcpServer = null;

        assertThat(facade.getToolSpecifications(mcpTool)).hasSize(2);

        McpSchema.CallToolResult callToolResult = callRemoteTool(
            mcpTool, StubMcpServer.SEARCH_PAGES, Map.of("query", "roadmap"));

        assertThat(callToolResult.isError()).isTrue();
        assertThat(captureRecordedExternalInvocationEvent().status()).isEqualTo(ExternalInvocationStatus.ERROR);
    }

    @Test
    void testRemoteToolDefinitionsAreCachedPerTenant() {
        stubMcpServer = StubMcpServer.start();

        McpTool mcpTool = givenMcpClientEntry(Map.of(), stubMcpServer.getPort());

        TenantContext.runWithTenantId("tenant1", () -> facade.getToolSpecifications(mcpTool));
        TenantContext.runWithTenantId("tenant1", () -> facade.getToolSpecifications(mcpTool));
        TenantContext.runWithTenantId("tenant2", () -> facade.getToolSpecifications(mcpTool));

        verify(clusterElementDefinitionFacade, times(2)).listMcpTools(any(), anyInt(), any(), any(), any());
    }

    @Test
    void testRemoteToolDefinitionsAreLoadedAgainWhenTheConnectionChanges() {
        stubMcpServer = StubMcpServer.start();

        McpTool mcpTool = givenMcpClientEntry(Map.of(), stubMcpServer.getPort());

        facade.getToolSpecifications(mcpTool);

        Connection connection = mock(Connection.class);

        when(connection.getVersion()).thenReturn(2);
        when(connectionService.fetchConnection(5L)).thenReturn(Optional.of(connection));

        facade.getToolSpecifications(mcpTool);

        verify(clusterElementDefinitionFacade, times(2)).listMcpTools(any(), anyInt(), any(), any(), any());
    }

    @Test
    void testRemoteToolDefinitionsAreLoadedAgainWhenTheMcpComponentChanges() {
        stubMcpServer = StubMcpServer.start();

        McpTool mcpTool = givenMcpClientEntry(Map.of(), stubMcpServer.getPort());

        facade.getToolSpecifications(mcpTool);

        McpComponent mcpComponent = new McpComponent("mcpClient", 1, 30L, 5L);

        mcpComponent.setVersion(2);

        when(mcpComponentService.getMcpComponent(2L)).thenReturn(mcpComponent);

        facade.getToolSpecifications(mcpTool);

        verify(clusterElementDefinitionFacade, times(2)).listMcpTools(any(), anyInt(), any(), any(), any());
    }

    @Test
    void testAFailedFirstRemoteToolsListingYieldsNoToolsAndIsRetriedAfterOneMinute() {
        AtomicInteger listCount = new AtomicInteger();
        AtomicLong nanos = new AtomicLong();

        AsyncLoadingCache<RemoteToolsKey, RemoteTools> remoteToolsCache = AutomationMcpToolFacade.buildRemoteToolsCache(
            Runnable::run, nanos::get, remoteToolsKey -> {
                if (listCount.incrementAndGet() == 1) {
                    throw new IllegalStateException("connection refused");
                }

                return FIRST_REMOTE_TOOLS;
            });

        assertThat(getRemoteTools(remoteToolsCache)).isEmpty();

        nanos.addAndGet(Duration.ofSeconds(30)
            .toNanos());

        assertThat(getRemoteTools(remoteToolsCache)).isEmpty();
        assertThat(listCount.get()).isEqualTo(1);

        nanos.addAndGet(Duration.ofSeconds(31)
            .toNanos());

        assertThat(getRemoteTools(remoteToolsCache)).isEqualTo(FIRST_REMOTE_TOOLS);
        assertThat(listCount.get()).isEqualTo(2);
    }

    @Test
    void testTheToolsOfADisabledProviderAreNotListedAgainBeforeTheNextRefresh() {
        AtomicLong nanos = new AtomicLong();
        AsyncLoadingCache<RemoteToolsKey, RemoteTools> remoteToolsCache = AutomationMcpToolFacade.buildRemoteToolsCache(
            Runnable::run, nanos::get, facade::listRemoteTools);

        doThrow(componentDisabledException("mcpClient")).when(clusterElementDefinitionFacade)
            .listMcpTools(any(), anyInt(), any(), any(), any());

        assertThat(getRemoteTools(remoteToolsCache)).isEmpty();

        nanos.addAndGet(Duration.ofMinutes(4)
            .toNanos());

        assertThat(getRemoteTools(remoteToolsCache)).isEmpty();

        verify(clusterElementDefinitionFacade).listMcpTools(any(), anyInt(), any(), any(), any());

        doReturn(FIRST_REMOTE_TOOLS).when(clusterElementDefinitionFacade)
            .listMcpTools(any(), anyInt(), any(), any(), any());

        nanos.addAndGet(Duration.ofMinutes(2)
            .toNanos());

        getRemoteTools(remoteToolsCache);

        assertThat(getRemoteTools(remoteToolsCache)).isEqualTo(FIRST_REMOTE_TOOLS);
    }

    @Test
    void testTheToolsOfAProviderDisabledLaterAreDroppedAtTheNextRefresh() {
        AtomicLong nanos = new AtomicLong();
        AsyncLoadingCache<RemoteToolsKey, RemoteTools> remoteToolsCache = AutomationMcpToolFacade.buildRemoteToolsCache(
            Runnable::run, nanos::get, facade::listRemoteTools);

        doReturn(FIRST_REMOTE_TOOLS).when(clusterElementDefinitionFacade)
            .listMcpTools(any(), anyInt(), any(), any(), any());

        assertThat(getRemoteTools(remoteToolsCache)).isEqualTo(FIRST_REMOTE_TOOLS);

        doThrow(componentDisabledException("mcpClient")).when(clusterElementDefinitionFacade)
            .listMcpTools(any(), anyInt(), any(), any(), any());

        nanos.addAndGet(Duration.ofMinutes(6)
            .toNanos());

        getRemoteTools(remoteToolsCache);

        assertThat(getRemoteTools(remoteToolsCache)).isEmpty();
    }

    @Test
    void testTheCallerIsToldThatAComponentToolIsDisabled() {
        FunctionToolCallback<Map<String, Object>, Object> functionToolCallback = givenListedTool();

        ComponentDisabledException componentDisabledException = componentDisabledException("slack");

        givenEnabledMcpServer();

        when(mcpToolServiceTarget.fetchMcpTool(3L)).thenReturn(Optional.of(mcpTool(true)));
        when(clusterElementDefinitionFacade.executeTool(
            eq("slack"), eq(1), eq("sendMessage"), any(), isNull(), anyLong(), eq(PlatformType.AUTOMATION)))
                .thenThrow(componentDisabledException);

        assertThatThrownBy(() -> functionToolCallback.call("{}"))
            .isInstanceOf(ToolExecutionException.class)
            .hasMessage("Component 'slack' is disabled by an administrator and cannot be executed.");
    }

    @Test
    void testTheCallerIsToldThatARemoteToolIsDisabled() {
        stubMcpServer = StubMcpServer.start();

        McpTool mcpTool = givenMcpClientEntry(Map.of(), stubMcpServer.getPort());

        givenEnabledMcpServer();

        when(mcpToolServiceTarget.fetchMcpTool(3L)).thenReturn(Optional.of(mcpTool));

        assertThat(facade.getToolSpecifications(mcpTool)).hasSize(2);

        doThrow(componentDisabledException("mcpClient")).when(clusterElementDefinitionFacade)
            .callMcpTool(any(), anyInt(), any(), any(), any(), any(), any());

        McpSchema.CallToolResult callToolResult = callRemoteTool(mcpTool, StubMcpServer.SEARCH_PAGES, Map.of());

        assertThat(callToolResult.isError()).isTrue();
        assertThat(getText(callToolResult))
            .contains("Component 'mcpClient' is disabled by an administrator and cannot be executed.");
        assertThat(stubMcpServer.getCallToolRequests()).isEmpty();
    }

    private static ComponentDisabledException componentDisabledException(String componentName) {
        return new ComponentDisabledException(
            "Component '%s' is disabled by an administrator and cannot be executed.".formatted(componentName),
            mock(ErrorType.class));
    }

    @Test
    void testRemoteToolsAreListedAgainAfterFiveMinutes() {
        AtomicInteger listCount = new AtomicInteger();
        AtomicLong nanos = new AtomicLong();

        AsyncLoadingCache<RemoteToolsKey, RemoteTools> remoteToolsCache = AutomationMcpToolFacade.buildRemoteToolsCache(
            Runnable::run, nanos::get,
            remoteToolsKey -> listCount.incrementAndGet() == 1 ? FIRST_REMOTE_TOOLS : SECOND_REMOTE_TOOLS);

        assertThat(getRemoteTools(remoteToolsCache)).isEqualTo(FIRST_REMOTE_TOOLS);

        nanos.addAndGet(Duration.ofMinutes(4)
            .toNanos());

        assertThat(getRemoteTools(remoteToolsCache)).isEqualTo(FIRST_REMOTE_TOOLS);
        assertThat(listCount.get()).isEqualTo(1);

        nanos.addAndGet(Duration.ofMinutes(2)
            .toNanos());

        getRemoteTools(remoteToolsCache);

        assertThat(getRemoteTools(remoteToolsCache)).isEqualTo(SECOND_REMOTE_TOOLS);
        assertThat(listCount.get()).isEqualTo(2);
    }

    @Test
    void testAFailedRemoteToolsRelistingKeepsTheLastListedToolsUntilTheNextRefresh() {
        AtomicInteger listCount = new AtomicInteger();
        AtomicLong nanos = new AtomicLong();

        AsyncLoadingCache<RemoteToolsKey, RemoteTools> remoteToolsCache = AutomationMcpToolFacade.buildRemoteToolsCache(
            Runnable::run, nanos::get, remoteToolsKey -> {
                if (listCount.incrementAndGet() > 1) {
                    throw new IllegalStateException("connection refused");
                }

                return FIRST_REMOTE_TOOLS;
            });

        assertThat(getRemoteTools(remoteToolsCache)).isEqualTo(FIRST_REMOTE_TOOLS);

        nanos.addAndGet(Duration.ofMinutes(6)
            .toNanos());

        assertThat(getRemoteTools(remoteToolsCache)).isEqualTo(FIRST_REMOTE_TOOLS);
        assertThat(getRemoteTools(remoteToolsCache)).isEqualTo(FIRST_REMOTE_TOOLS);
        assertThat(listCount.get()).isEqualTo(2);

        nanos.addAndGet(Duration.ofMinutes(4)
            .toNanos());

        assertThat(getRemoteTools(remoteToolsCache)).isEqualTo(FIRST_REMOTE_TOOLS);
        assertThat(listCount.get()).isEqualTo(2);

        nanos.addAndGet(Duration.ofMinutes(2)
            .toNanos());

        assertThat(getRemoteTools(remoteToolsCache)).isEqualTo(FIRST_REMOTE_TOOLS);
        assertThat(listCount.get()).isEqualTo(3);
    }

    @Test
    void testMcpServerConfigurationReadsAreDeniedOutsideTheFacade() {
        assertThatThrownBy(() -> mcpProjectService.getMcpServerMcpProjects(30L))
            .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> mcpServerService.getMcpServer(30L))
            .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> mcpToolService.fetchMcpTool(3L))
            .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void testJobWorkflowExposureReadsMcpServerProjectsWithoutWorkspacePermissionChecks() {
        Job job = mock(Job.class);
        McpProject mcpProject = mock(McpProject.class);
        McpProjectWorkflow mcpProjectWorkflow = mock(McpProjectWorkflow.class);
        ProjectDeploymentWorkflow projectDeploymentWorkflow = mock(ProjectDeploymentWorkflow.class);

        when(job.getWorkflowId()).thenReturn("wf1");
        when(jobService.fetchJob(7L)).thenReturn(Optional.of(job));
        when(mcpProject.getId()).thenReturn(10L);
        when(mcpProjectServiceTarget.getMcpServerMcpProjects(30L)).thenReturn(List.of(mcpProject));
        when(mcpProjectWorkflow.getProjectDeploymentWorkflowId()).thenReturn(21L);
        when(mcpProjectWorkflowService.getMcpProjectMcpProjectWorkflows(10L)).thenReturn(List.of(mcpProjectWorkflow));
        when(projectDeploymentWorkflow.getWorkflowId()).thenReturn("wf1");
        when(projectDeploymentWorkflowService.getProjectDeploymentWorkflow(21L)).thenReturn(projectDeploymentWorkflow);

        assertThat(facade.isJobWorkflowExposedByMcpServer(7L, 30L)).isTrue();
        assertThat(AutomationAuthorizationContext.isSkipChecks()).isFalse();
    }

    @Test
    void testJobWorkflowExposureSkipsStaleRowAndMatchesLaterRow() {
        Job job = mock(Job.class);
        McpProject mcpProject = mock(McpProject.class);
        McpProjectWorkflow staleMcpProjectWorkflow = mock(McpProjectWorkflow.class);
        McpProjectWorkflow mcpProjectWorkflow = mock(McpProjectWorkflow.class);
        ProjectDeploymentWorkflow projectDeploymentWorkflow = mock(ProjectDeploymentWorkflow.class);

        when(job.getWorkflowId()).thenReturn("wf1");
        when(jobService.fetchJob(11L)).thenReturn(Optional.of(job));
        when(mcpProject.getId()).thenReturn(10L);
        when(mcpProjectServiceTarget.getMcpServerMcpProjects(30L)).thenReturn(List.of(mcpProject));
        when(staleMcpProjectWorkflow.getProjectDeploymentWorkflowId()).thenReturn(20L);
        when(mcpProjectWorkflow.getProjectDeploymentWorkflowId()).thenReturn(21L);
        when(mcpProjectWorkflowService.getMcpProjectMcpProjectWorkflows(10L))
            .thenReturn(List.of(staleMcpProjectWorkflow, mcpProjectWorkflow));
        when(projectDeploymentWorkflowService.getProjectDeploymentWorkflow(20L))
            .thenThrow(new NoSuchElementException("No value present"));
        when(projectDeploymentWorkflow.getWorkflowId()).thenReturn("wf1");
        when(projectDeploymentWorkflowService.getProjectDeploymentWorkflow(21L)).thenReturn(projectDeploymentWorkflow);

        assertThat(facade.isJobWorkflowExposedByMcpServer(11L, 30L)).isTrue();
    }

    @Test
    void testAwaitApprovedWorkflowRunReturnsOutputsWhenRunCompletes() {
        FileEntry outputs = mock(FileEntry.class);
        Job job = mock(Job.class);

        when(job.getId()).thenReturn(1L);
        when(job.getStatus()).thenReturn(Job.Status.COMPLETED);
        when(job.getOutputs()).thenReturn(outputs);
        when(jobService.getJob(1L)).thenReturn(job);
        when(jobCompletionAwaiter.await(anyLong(), any())).thenReturn(CompletableFuture.completedFuture(job));

        Map<String, ?> jobOutputs = Map.of("result", "ok");

        when(taskExecutionService.fetchLastJobTaskExecution(1L)).thenReturn(Optional.empty());
        doReturn(jobOutputs).when(taskFileStorage)
            .readJobOutputs(outputs);

        Object result = facade.awaitApprovedWorkflowRun(1L);

        assertThat(result).isEqualTo(jobOutputs);
    }

    @Test
    void testAwaitApprovedWorkflowRunReturnsDescriptorWhenPollingIsInterruptedWhileStopped() {
        Job job = mock(Job.class);

        when(job.getId()).thenReturn(2L);
        when(job.getStatus()).thenReturn(Job.Status.WAITING);
        when(job.getMetadata(MetadataConstants.JOB_RESUME_ID)).thenReturn("resume-2");
        when(job.getMetadata(MetadataConstants.APPROVAL_RESUME)).thenReturn(true);
        when(jobService.getJob(2L)).thenReturn(job);

        Thread currentThread = Thread.currentThread();

        currentThread.interrupt();

        Object result;

        try {
            result = facade.awaitApprovedWorkflowRun(2L);
        } finally {
            Thread.interrupted();
        }

        assertThat(result).isInstanceOf(Map.class);
        assertThat((Map<String, Object>) result)
            .containsEntry("status", "approval_required")
            .containsEntry("jobId", 2L)
            .containsEntry("formUrl", "https://example.com/resume/resume-2")
            .doesNotContainKey("resumeToken");
        verify(jobCompletionAwaiter, never()).await(anyLong(), any());
    }

    @Test
    void testAwaitApprovedWorkflowRunReturnsDescriptorWhenAwaiterHandsBackRepausedRun() {
        Job job = mock(Job.class);

        when(job.getId()).thenReturn(3L);
        when(job.getStatus()).thenReturn(Job.Status.STARTED, Job.Status.STARTED, Job.Status.WAITING);
        when(job.getMetadata(MetadataConstants.JOB_RESUME_ID)).thenReturn("resume-3");
        when(job.getMetadata(MetadataConstants.APPROVAL_RESUME)).thenReturn(true);
        when(jobService.getJob(3L)).thenReturn(job);
        when(jobCompletionAwaiter.await(anyLong(), any())).thenReturn(CompletableFuture.completedFuture(job));

        Object result = facade.awaitApprovedWorkflowRun(3L);

        assertThat((Map<String, Object>) result).containsEntry("status", "approval_required");
    }

    @Test
    void testAwaitApprovedWorkflowRunThrowsWhenRunWasStoppedWithoutPendingApproval() {
        Job job = mock(Job.class);

        when(job.getId()).thenReturn(8L);
        when(job.getStatus()).thenReturn(Job.Status.STOPPED);
        when(jobService.getJob(8L)).thenReturn(job);
        when(jobCompletionAwaiter.await(anyLong(), any())).thenReturn(CompletableFuture.completedFuture(job));
        when(taskExecutionService.fetchLastJobTaskExecution(8L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> facade.awaitApprovedWorkflowRun(8L))
            .isInstanceOf(ExecutionException.class)
            .hasMessageContaining("was stopped");
    }

    @Test
    void testResolveApprovalAndAwaitReturnsUnavailableWhenResumeIsGone() {
        when(jobResumeFacade.resumeJob("token", Map.of())).thenReturn(JobResumeOutcome.GONE);

        Object result = facade.resolveApprovalAndAwait("token", Map.of(), 4L);

        assertThat((Map<String, Object>) result)
            .containsEntry("status", "approval_unavailable");
        assertThat((String) ((Map<String, Object>) result).get("message")).contains("GONE");
        verify(jobService, never()).getJob(anyLong());
    }

    @Test
    void testResolveApprovalAndAwaitKeepsARequestThatNeedsAnIdentifiedReviewerOpen() {
        when(jobResumeFacade.resumeJob("token", Map.of("approved", true)))
            .thenReturn(JobResumeOutcome.REVIEWER_REQUIRED);

        Object result = facade.resolveApprovalAndAwait("token", Map.of("approved", true), 4L);

        assertThat((Map<String, Object>) result).containsEntry("status", "approval_reviewer_required");
        assertThat((String) ((Map<String, Object>) result).get("message")).contains("It is still open");
        verify(jobService, never()).getJob(anyLong());
    }

    @Test
    void testRestrictedRequestCannotBeAnsweredHere() {
        when(jobResumeFacade.resumeJob("token", Map.of("approved", true))).thenReturn(JobResumeOutcome.NOT_ALLOWED);

        Object result = facade.resolveApprovalAndAwait("token", Map.of("approved", true), 4L);

        assertThat((Map<String, Object>) result)
            .containsEntry("status", "approval_not_allowed")
            .containsEntry(
                "message", "Only the people on this request's Who Can Answer list can answer it.");
        verify(jobService, never()).getJob(anyLong());
    }

    @Test
    void testResolveApprovalAndAwaitReturnsUnavailableWhenResumeIdIsInvalid() {
        when(jobResumeFacade.resumeJob("token", Map.of())).thenReturn(JobResumeOutcome.INVALID_ID);

        Object result = facade.resolveApprovalAndAwait("token", Map.of(), 5L);

        assertThat((Map<String, Object>) result).containsEntry("status", "approval_unavailable");
        assertThat((String) ((Map<String, Object>) result).get("message")).contains("INVALID_ID");
    }

    @Test
    void testResolveApprovalAndAwaitAwaitsRunWhenResumeSucceeds() {
        FileEntry outputs = mock(FileEntry.class);
        Job job = mock(Job.class);

        when(job.getId()).thenReturn(6L);
        when(job.getStatus()).thenReturn(Job.Status.COMPLETED);
        when(job.getOutputs()).thenReturn(outputs);
        when(jobResumeFacade.resumeJob("token", Map.of())).thenReturn(JobResumeOutcome.OK);

        Map<String, ?> jobOutputs = Map.of("done", true);

        when(jobService.getJob(6L)).thenReturn(job);
        when(jobCompletionAwaiter.await(anyLong(), any())).thenReturn(CompletableFuture.completedFuture(job));
        when(taskExecutionService.fetchLastJobTaskExecution(6L)).thenReturn(Optional.empty());
        doReturn(jobOutputs).when(taskFileStorage)
            .readJobOutputs(outputs);

        Object result = facade.resolveApprovalAndAwait("token", Map.of(), 6L);

        assertThat(result).isEqualTo(jobOutputs);
    }

    @Test
    void testCallReadsMcpServerConfigurationWithoutWorkspacePermissionChecks() {
        FunctionToolCallback<Map<String, Object>, Object> functionToolCallback = givenListedTool();

        AtomicBoolean executedSkippingChecks = new AtomicBoolean(true);

        givenEnabledMcpServer();

        when(mcpToolServiceTarget.fetchMcpTool(3L)).thenReturn(Optional.of(mcpTool(true)));
        when(clusterElementDefinitionFacade.executeTool(
            eq("slack"), eq(1), eq("sendMessage"), any(), isNull(), anyLong(), eq(PlatformType.AUTOMATION)))
                .thenAnswer(invocation -> {
                    executedSkippingChecks.set(AutomationAuthorizationContext.isSkipChecks());

                    return Map.of("ok", true);
                });

        functionToolCallback.call("{}");

        verify(clusterElementDefinitionFacade).executeTool(
            eq("slack"), eq(1), eq("sendMessage"), any(), isNull(), anyLong(), eq(PlatformType.AUTOMATION));
        assertThat(executedSkippingChecks).isFalse();
        assertThat(AutomationAuthorizationContext.isSkipChecks()).isFalse();
    }

    @Test
    void testABlockingComponentRuleDeniesAComponentToolCallWithoutRunningIt() {
        ComponentRuleEnforcer componentRuleEnforcer = mock(ComponentRuleEnforcer.class);

        when(componentRuleEnforcer.enforceBeforeCall(any()))
            .thenReturn(new Decision.Block("Tool 'sendMessage' of component 'slack' was blocked.", List.of()));

        facade = createFacade(List.of(componentRuleEnforcer));

        FunctionToolCallback<Map<String, Object>, Object> functionToolCallback = givenListedTool(Optional.of(4L));

        givenEnabledMcpServer();

        when(mcpToolServiceTarget.fetchMcpTool(3L)).thenReturn(Optional.of(mcpTool(true)));

        String result = functionToolCallback.call("{\"text\": \"hi\"}");

        assertThat(result)
            .contains("\"blocked\":true")
            .contains("was blocked");
        verify(clusterElementDefinitionFacade, never())
            .executeTool(anyString(), anyInt(), anyString(), any(), any(), anyLong(), any());

        ArgumentCaptor<ToolCall> toolCallArgumentCaptor = ArgumentCaptor.forClass(ToolCall.class);

        verify(componentRuleEnforcer).enforceBeforeCall(toolCallArgumentCaptor.capture());

        ToolCall toolCall = toolCallArgumentCaptor.getValue();

        assertThat(toolCall.componentName()).isEqualTo("slack");
        assertThat(toolCall.toolName()).isEqualTo("sendMessage");
        Map<String, ?> inputParameters = toolCall.inputParameters();

        assertThat(inputParameters.get("text")).isEqualTo("hi");
        assertThat(toolCall.workspaceId()).isEqualTo(4L);
        assertThat(toolCall.platformType()).isEqualTo(PlatformType.AUTOMATION);
    }

    @Test
    void testAComponentRuleRequiringApprovalDeniesAComponentToolCallBecauseTheMcpServerCannotPause() {
        ComponentRuleEnforcer componentRuleEnforcer = mock(ComponentRuleEnforcer.class);

        when(componentRuleEnforcer.enforceBeforeCall(any()))
            .thenReturn(
                new Decision.RequireApproval(
                    List.of(7L), "Approve tool call: SLACK_SEND_MESSAGE", "Rule 7", Instant.now(), List.of(), List.of(),
                    null, null));

        facade = createFacade(List.of(componentRuleEnforcer));

        FunctionToolCallback<Map<String, Object>, Object> functionToolCallback = givenListedTool();

        givenEnabledMcpServer();

        when(mcpToolServiceTarget.fetchMcpTool(3L)).thenReturn(Optional.of(mcpTool(true)));

        String result = functionToolCallback.call("{}");

        assertThat(result)
            .contains("\"blocked\":true")
            .contains("Approve tool call: SLACK_SEND_MESSAGE")
            .contains("cannot pause for an approval");
        verify(clusterElementDefinitionFacade, never())
            .executeTool(anyString(), anyInt(), anyString(), any(), any(), anyLong(), any());
    }

    @Test
    void testAnAllowedComponentToolCallRunsAndRecordsTheAfterPhase() {
        ComponentRuleEnforcer componentRuleEnforcer = mock(ComponentRuleEnforcer.class);

        when(componentRuleEnforcer.enforceBeforeCall(any())).thenReturn(new Decision.Allow());

        facade = createFacade(List.of(componentRuleEnforcer));

        FunctionToolCallback<Map<String, Object>, Object> functionToolCallback = givenListedTool();

        givenEnabledMcpServer();

        when(mcpToolServiceTarget.fetchMcpTool(3L)).thenReturn(Optional.of(mcpTool(true)));
        when(clusterElementDefinitionFacade.executeTool(
            eq("slack"), eq(1), eq("sendMessage"), any(), isNull(), anyLong(), eq(PlatformType.AUTOMATION)))
                .thenReturn(Map.of("ok", true));

        functionToolCallback.call("{}");

        verify(componentRuleEnforcer).recordAfterCall(any(), eq(Map.of("ok", true)));
    }

    @Test
    void testABlockingComponentRuleDeniesARemoteToolCallWithoutCallingTheRemoteServer() {
        ComponentRuleEnforcer componentRuleEnforcer = mock(ComponentRuleEnforcer.class);

        when(componentRuleEnforcer.enforceBeforeCall(any()))
            .thenReturn(new Decision.Block("Tool 'mcpTools' of component 'mcpClient' was blocked.", List.of()));

        facade = createFacade(List.of(componentRuleEnforcer));

        stubMcpServer = StubMcpServer.start();

        McpTool mcpTool = givenMcpClientEntry(Map.of(), stubMcpServer.getPort());

        givenEnabledMcpServer();

        when(mcpToolServiceTarget.fetchMcpTool(3L)).thenReturn(Optional.of(mcpTool));

        McpSchema.CallToolResult callToolResult = callRemoteTool(
            mcpTool, StubMcpServer.SEARCH_PAGES, Map.of("query", "roadmap"));

        assertThat(callToolResult.isError()).isTrue();
        assertThat(getText(callToolResult))
            .contains("\"blocked\":true")
            .contains("was blocked");
        assertThat(stubMcpServer.getCallToolRequests()).isEmpty();

        ArgumentCaptor<ToolCall> toolCallArgumentCaptor = ArgumentCaptor.forClass(ToolCall.class);

        verify(componentRuleEnforcer).enforceBeforeCall(toolCallArgumentCaptor.capture());

        ToolCall toolCall = toolCallArgumentCaptor.getValue();

        assertThat(toolCall.componentName()).isEqualTo("mcpClient");
        assertThat(toolCall.toolName()).isEqualTo("mcpTools");
        assertThat(toolCall.toolCallName()).isEqualTo(StubMcpServer.SEARCH_PAGES);
        assertThat(toolCall.inputParameters()).isEqualTo(Map.of("query", "roadmap"));
    }

    @Test
    void testCallOfToolDisabledAfterListingIsRejected() {
        FunctionToolCallback<Map<String, Object>, Object> functionToolCallback = givenListedTool();

        givenEnabledMcpServer();

        when(mcpToolServiceTarget.fetchMcpTool(3L)).thenReturn(Optional.of(mcpTool(false)));

        assertThatThrownBy(() -> functionToolCallback.call("{}"))
            .isInstanceOf(ToolExecutionException.class)
            .hasMessageContaining("disabled")
            .hasCauseInstanceOf(ConfigurationException.class);

        verify(clusterElementDefinitionFacade, never())
            .executeTool(anyString(), anyInt(), anyString(), any(), any(), anyLong(), any());
    }

    @Test
    void testCallOfToolDeletedAfterListingIsRejected() {
        FunctionToolCallback<Map<String, Object>, Object> functionToolCallback = givenListedTool();

        givenEnabledMcpServer();

        when(mcpToolServiceTarget.fetchMcpTool(3L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> functionToolCallback.call("{}"))
            .isInstanceOf(ToolExecutionException.class)
            .hasCauseInstanceOf(ConfigurationException.class);

        verify(clusterElementDefinitionFacade, never())
            .executeTool(anyString(), anyInt(), anyString(), any(), any(), anyLong(), any());
    }

    // The tool name is optional, so a tool configured without one still has to reach the model under a callable
    // name derived from the component and the cluster element.
    @Test
    void testToolNameFallsBackToTheClusterElement() {
        ToolDefinition toolDefinition = getToolDefinition(Map.of());

        assertThat(toolDefinition.name()).isEqualTo("HTTPCLIENT_POST");
    }

    @Test
    void testToolNameUsesTheConfiguredName() {
        ToolDefinition toolDefinition = getToolDefinition(Map.of("toolName", "postThing"));

        assertThat(toolDefinition.name()).isEqualTo("postThing");
    }

    // The description is optional, so a tool configured without one is described to the model by the cluster
    // element's own description.
    @Test
    void testToolDescriptionFallsBackToTheClusterElement() {
        ToolDefinition toolDefinition = getToolDefinition(Map.of());

        assertThat(toolDefinition.description())
            .isEqualTo("The POST method submits an entity to the specified resource.");
    }

    @Test
    void testToolDescriptionUsesTheConfiguredDescription() {
        ToolDefinition toolDefinition = getToolDefinition(Map.of("toolDescription", "Posts a thing"));

        assertThat(toolDefinition.description()).isEqualTo("Posts a thing");
    }

    @Test
    void testToolDescriptionFallsBackWhenTheConfiguredDescriptionIsBlank() {
        ToolDefinition toolDefinition = getToolDefinition(Map.of("toolDescription", "   "));

        assertThat(toolDefinition.description())
            .isEqualTo("The POST method submits an entity to the specified resource.");
    }

    @Test
    void testWorkflowWithoutToolNameMappingIsSkipped() {
        McpProject mcpProject = mcpProject();

        McpProjectWorkflow unmappedMcpProjectWorkflow = mcpProjectWorkflow(20L, Map.of());

        stubCallableWorkflow(20L, "wf1");

        when(mcpProjectWorkflowService.getMcpProjectMcpProjectWorkflows(10L))
            .thenReturn(List.of(unmappedMcpProjectWorkflow));

        try (MockedStatic<WorkflowTrigger> workflowTriggerMockedStatic = mockStatic(WorkflowTrigger.class);
            MockedStatic<WorkflowNodeType> workflowNodeTypeMockedStatic = mockStatic(WorkflowNodeType.class)) {

            stubNewWorkflowCallTrigger(workflowTriggerMockedStatic, workflowNodeTypeMockedStatic);

            List<ToolCallback> toolCallbacks = facade.getFunctionToolCallbacks(mcpProject);

            assertThat(toolCallbacks).isEmpty();
        }
    }

    @Test
    void testUnmappedWorkflowDoesNotHideMappedWorkflow() {
        McpProject mcpProject = mcpProject();

        McpProjectWorkflow unmappedMcpProjectWorkflow = mcpProjectWorkflow(20L, Map.of());
        McpProjectWorkflow mappedMcpProjectWorkflow = mcpProjectWorkflow(
            21L, Map.of("toolName", "mappedTool", "toolDescription", "A mapped tool"));

        stubCallableWorkflow(20L, "wf1");
        stubCallableWorkflow(21L, "wf2");

        when(mcpProjectWorkflowService.getMcpProjectMcpProjectWorkflows(10L))
            .thenReturn(List.of(unmappedMcpProjectWorkflow, mappedMcpProjectWorkflow));

        try (MockedStatic<WorkflowTrigger> workflowTriggerMockedStatic = mockStatic(WorkflowTrigger.class);
            MockedStatic<WorkflowNodeType> workflowNodeTypeMockedStatic = mockStatic(WorkflowNodeType.class)) {

            stubNewWorkflowCallTrigger(workflowTriggerMockedStatic, workflowNodeTypeMockedStatic);

            List<ToolCallback> toolCallbacks = facade.getFunctionToolCallbacks(mcpProject);

            assertThat(toolCallbacks).hasSize(1);
            assertThat(toolCallbacks.getFirst()
                .getToolDefinition()
                .name()).isEqualTo("mappedTool");
        }
    }

    @Test
    void testDisabledWorkflowIsNotExposedAsATool() {
        McpProject mcpProject = mcpProject();

        McpProjectWorkflow disabledMcpProjectWorkflow = mcpProjectWorkflow(
            20L, Map.of("toolName", "disabledTool", "toolDescription", "A disabled tool"), false);
        McpProjectWorkflow enabledMcpProjectWorkflow = mcpProjectWorkflow(
            21L, Map.of("toolName", "enabledTool", "toolDescription", "An enabled tool"));

        stubCallableWorkflow(20L, "wf1");
        stubCallableWorkflow(21L, "wf2");

        when(mcpProjectWorkflowService.getMcpProjectMcpProjectWorkflows(10L))
            .thenReturn(List.of(disabledMcpProjectWorkflow, enabledMcpProjectWorkflow));

        try (MockedStatic<WorkflowTrigger> workflowTriggerMockedStatic = mockStatic(WorkflowTrigger.class);
            MockedStatic<WorkflowNodeType> workflowNodeTypeMockedStatic = mockStatic(WorkflowNodeType.class)) {

            stubNewWorkflowCallTrigger(workflowTriggerMockedStatic, workflowNodeTypeMockedStatic);

            List<ToolCallback> toolCallbacks = facade.getFunctionToolCallbacks(mcpProject);

            assertThat(toolCallbacks)
                .extracting(toolCallback -> toolCallback.getToolDefinition()
                    .name())
                .containsExactly("enabledTool");
        }
    }

    @Test
    void testCallOfWorkflowToolReadsMcpServerWithoutWorkspacePermissionChecks() {
        McpProject mcpProject = mcpProject();

        McpProjectWorkflow mappedMcpProjectWorkflow = mcpProjectWorkflow(
            21L, Map.of("toolName", "mappedTool", "toolDescription", "A mapped tool"));

        stubCallableWorkflow(21L, "wf2");

        AtomicBoolean jobCreatedSkippingChecks = new AtomicBoolean(true);

        givenEnabledMcpServer();

        when(mcpProjectWorkflowService.getMcpProjectMcpProjectWorkflows(10L))
            .thenReturn(List.of(mappedMcpProjectWorkflow));
        when(principalJobFacade.createJob(any(), anyLong(), any(), any())).thenAnswer(invocation -> {
            jobCreatedSkippingChecks.set(AutomationAuthorizationContext.isSkipChecks());

            return 5L;
        });

        Job completedJob = completedJob();

        when(jobCompletionAwaiter.await(eq(5L), any())).thenReturn(CompletableFuture.completedFuture(completedJob));

        try (MockedStatic<WorkflowTrigger> workflowTriggerMockedStatic = mockStatic(WorkflowTrigger.class);
            MockedStatic<WorkflowNodeType> workflowNodeTypeMockedStatic = mockStatic(WorkflowNodeType.class)) {

            stubNewWorkflowCallTrigger(workflowTriggerMockedStatic, workflowNodeTypeMockedStatic);

            List<ToolCallback> toolCallbacks = facade.getFunctionToolCallbacks(mcpProject);

            ToolCallback toolCallback = toolCallbacks.getFirst();

            toolCallback.call("{}");

            verify(principalJobFacade).createJob(any(), anyLong(), any(), eq(JobStartSource.CALLER));
            assertThat(jobCreatedSkippingChecks).isFalse();
            assertThat(AutomationAuthorizationContext.isSkipChecks()).isFalse();
        }
    }

    @Test
    void testCallOfWorkflowToolDisabledAfterListingIsRejected() {
        McpProject mcpProject = mcpProject();

        McpProjectWorkflow mappedMcpProjectWorkflow = mcpProjectWorkflow(
            21L, Map.of("toolName", "mappedTool", "toolDescription", "A mapped tool"));

        stubCallableWorkflow(21L, "wf2");
        givenEnabledMcpServer();

        when(mcpProjectWorkflowService.getMcpProjectMcpProjectWorkflows(10L))
            .thenReturn(List.of(mappedMcpProjectWorkflow));

        try (MockedStatic<WorkflowTrigger> workflowTriggerMockedStatic = mockStatic(WorkflowTrigger.class);
            MockedStatic<WorkflowNodeType> workflowNodeTypeMockedStatic = mockStatic(WorkflowNodeType.class)) {

            stubNewWorkflowCallTrigger(workflowTriggerMockedStatic, workflowNodeTypeMockedStatic);

            List<ToolCallback> toolCallbacks = facade.getFunctionToolCallbacks(mcpProject);

            ProjectDeploymentWorkflow disabledProjectDeploymentWorkflow = mock(ProjectDeploymentWorkflow.class);

            when(disabledProjectDeploymentWorkflow.isEnabled()).thenReturn(false);
            when(projectDeploymentWorkflowService.getProjectDeploymentWorkflow(21L))
                .thenReturn(disabledProjectDeploymentWorkflow);

            ToolCallback toolCallback = toolCallbacks.getFirst();

            assertThatThrownBy(() -> toolCallback.call("{}"))
                .isInstanceOf(ToolExecutionException.class)
                .hasMessageContaining("disabled")
                .hasCauseInstanceOf(ConfigurationException.class);

            verify(principalJobFacade, never()).createJob(any(), anyLong(), any(), any());
        }
    }

    @Test
    void testCallOfEnabledWorkflowToolCreatesJob() {
        McpProject mcpProject = mcpProject();

        McpProjectWorkflow mappedMcpProjectWorkflow = mcpProjectWorkflow(
            21L, Map.of("toolName", "mappedTool", "toolDescription", "A mapped tool"));

        stubCallableWorkflow(21L, "wf2");

        when(mcpServerServiceTarget.getMcpServer(30L)).thenReturn(
            new McpServer("test-server", PlatformType.AUTOMATION, Environment.PRODUCTION, true));
        when(mcpProjectWorkflowService.getMcpProjectMcpProjectWorkflows(10L))
            .thenReturn(List.of(mappedMcpProjectWorkflow));
        when(principalJobFacade.createJob(any(), anyLong(), any(), any())).thenReturn(5L);

        Job completedJob = completedJob();

        when(jobCompletionAwaiter.await(eq(5L), any())).thenReturn(CompletableFuture.completedFuture(completedJob));

        try (MockedStatic<WorkflowTrigger> workflowTriggerMockedStatic = mockStatic(WorkflowTrigger.class);
            MockedStatic<WorkflowNodeType> workflowNodeTypeMockedStatic = mockStatic(WorkflowNodeType.class)) {

            stubNewWorkflowCallTrigger(workflowTriggerMockedStatic, workflowNodeTypeMockedStatic);

            List<ToolCallback> toolCallbacks = facade.getFunctionToolCallbacks(mcpProject);

            ToolCallback toolCallback = toolCallbacks.getFirst();

            toolCallback.call("{}");

            ArgumentCaptor<JobParametersDTO> jobParametersDTOArgumentCaptor =
                ArgumentCaptor.forClass(JobParametersDTO.class);

            verify(principalJobFacade).createJob(jobParametersDTOArgumentCaptor.capture(), anyLong(), any(),
                eq(JobStartSource.CALLER));

            JobParametersDTO jobParametersDTO = jobParametersDTOArgumentCaptor.getValue();

            assertThat(jobParametersDTO.getInputs())
                .containsEntry(JobInputConstants.TRIGGER_NAME_INPUT, "newWorkflowCall_1")
                .containsKey("newWorkflowCall_1");

            ExternalInvocationEvent externalInvocationEvent = captureRecordedExternalInvocationEvent();

            assertThat(externalInvocationEvent.type()).isEqualTo(PlatformType.AUTOMATION);
            assertThat(externalInvocationEvent.environment()).isEqualTo(Environment.PRODUCTION.ordinal());
        }
    }

    @Test
    void testCallRecordsTheWorkspaceAndEnvironmentOfTheMcpServer() {
        FunctionToolCallback<Map<String, Object>, Object> functionToolCallback = givenListedTool(Optional.of(4L));

        when(mcpServerServiceTarget.getMcpServer(30L)).thenReturn(
            new McpServer("test-server", PlatformType.AUTOMATION, Environment.PRODUCTION, true));
        when(mcpToolServiceTarget.fetchMcpTool(3L)).thenReturn(Optional.of(mcpTool(true)));
        functionToolCallback.call("{}");

        ExternalInvocationEvent externalInvocationEvent = captureRecordedExternalInvocationEvent();

        assertThat(externalInvocationEvent.type()).isEqualTo(PlatformType.AUTOMATION);
        assertThat(externalInvocationEvent.workspaceId()).isEqualTo(4L);
        assertThat(externalInvocationEvent.environment()).isEqualTo(Environment.PRODUCTION.ordinal());
    }

    @Test
    void testCallOfWorkflowToolReportsPendingApprovalWhenRunIsPausedOnApproval() {
        Job job = mock(Job.class);

        when(job.getId()).thenReturn(5L);
        when(job.getStatus()).thenReturn(Job.Status.WAITING);
        when(job.getMetadata(MetadataConstants.JOB_RESUME_ID)).thenReturn("resume-5");
        when(job.getMetadata(MetadataConstants.APPROVAL_RESUME)).thenReturn(true);

        ToolCallback toolCallback = getWorkflowToolCallbackAwaiting(job);

        assertThat(toolCallback.call("{}")).contains("approval_required");
        assertThat(captureRecordedExternalInvocationEvent().status())
            .isEqualTo(ExternalInvocationStatus.APPROVAL_REQUIRED);
    }

    @Test
    void testCompletedWorkflowRunWhoseOutputLooksLikeAnApprovalIsRecordedAsASuccess() {
        Job job = completedJob();
        FileEntry outputs = new FileEntry("outputs.json", "memory://outputs.json");

        when(job.getOutputs()).thenReturn(outputs);

        ToolCallback toolCallback = getWorkflowToolCallbackAwaiting(job);

        doReturn(Map.of("status", "approval_required")).when(taskFileStorage)
            .readJobOutputs(outputs);

        assertThat(toolCallback.call("{}")).contains("approval_required");
        assertThat(captureRecordedExternalInvocationEvent().status()).isEqualTo(ExternalInvocationStatus.SUCCESS);
    }

    @Test
    void testCallOfWorkflowToolSignsTheFormUrlToTheApprovalExpiry() {
        Job job = mock(Job.class);
        Instant expiresAt = Instant.now()
            .plus(Duration.ofDays(1));
        TaskExecution taskExecution = mock(TaskExecution.class);
        ApprovalTokens approvalTokens = mock(ApprovalTokens.class);
        ObjectProvider<ApprovalTokens> approvalTokensObjectProvider = mock(ObjectProvider.class);

        when(job.getId()).thenReturn(5L);
        when(job.getStatus()).thenReturn(Job.Status.WAITING);
        when(job.getMetadata(MetadataConstants.JOB_RESUME_ID)).thenReturn("resume-5");
        when(job.getMetadata(MetadataConstants.APPROVAL_RESUME)).thenReturn(true);
        when(job.getMetadata(MetadataConstants.TASK_EXECUTION_RESUME_ID)).thenReturn(7L);
        doReturn(Map.of("suspend", Map.of("expiresAt", expiresAt.toString()))).when(taskExecution)
            .getMetadata();
        when(taskExecutionService.fetchTaskExecution(7L)).thenReturn(Optional.of(taskExecution));
        when(approvalTokensObjectProvider.getIfAvailable()).thenReturn(approvalTokens);
        when(approvalTokens.toSignedTokenIfConfigured(eq("resume-5"), any(Duration.class)))
            .thenReturn(Optional.of("v1.signed"));

        ExternalInvocationRecorder externalInvocationRecorder = new ExternalInvocationRecorderImpl(
            publishedEvents::add, mock(ObjectProvider.class));

        facade = new AutomationMcpToolFacade(
            approvalTokensObjectProvider, clusterElementDefinitionFacade, clusterElementDefinitionService,
            connectionService, mock(Evaluator.class), jobCompletionAwaiter, jobResumeFacade, jobService,
            mcpComponentService,
            mcpProjectService, mcpProjectWorkflowService, mcpServerService, mcpToolService, principalJobFacade,
            projectDeploymentWorkflowService, "https://example.com", taskExecutionService, taskFileStorage,
            externalInvocationRecorder, workflowService, workspaceMcpServerService,
            Runnable::run, List.of());

        ToolCallback toolCallback = getWorkflowToolCallbackAwaiting(job);

        assertThat(toolCallback.call("{}")).contains("https://example.com/resume/v1.signed");

        ArgumentCaptor<Duration> durationArgumentCaptor = ArgumentCaptor.forClass(Duration.class);

        verify(approvalTokens).toSignedTokenIfConfigured(eq("resume-5"), durationArgumentCaptor.capture());

        assertThat(durationArgumentCaptor.getValue()).isBetween(
            Duration.ofDays(1), Duration.ofDays(1)
                .plus(ApprovalFormUrls.APPROVAL_TOKEN_TTL_MARGIN));
    }

    @Test
    void testCallOfWorkflowToolReportsWaitingWhenRunIsPausedOnWaitStep() {
        Job job = mock(Job.class);

        when(job.getId()).thenReturn(5L);
        when(job.getStatus()).thenReturn(Job.Status.WAITING);
        when(job.getMetadata(MetadataConstants.JOB_RESUME_ID)).thenReturn("resume-5");

        ToolCallback toolCallback = getWorkflowToolCallbackAwaiting(job);

        assertThat(toolCallback.call("{}"))
            .contains("waiting")
            .doesNotContain("approval_required")
            .doesNotContain("resumeToken")
            .doesNotContain("formUrl");
        assertThat(captureRecordedExternalInvocationEvent().status()).isEqualTo(ExternalInvocationStatus.SUSPENDED);
    }

    @Test
    void testRunWaitingOnAQuestionSaysSo() {
        Job job = mock(Job.class);

        when(job.getId()).thenReturn(5L);
        when(job.getStatus()).thenReturn(Job.Status.WAITING);
        when(job.getMetadata(MetadataConstants.JOB_RESUME_ID)).thenReturn("resume-5");
        when(job.getMetadata(MetadataConstants.QUESTION_RESUME)).thenReturn(true);

        ToolCallback toolCallback = getWorkflowToolCallbackAwaiting(job);

        assertThat(toolCallback.call("{}"))
            .contains("waiting")
            .contains("The workflow run is paused until a person answers a question. It continues on its own " +
                "after the answer, or when the question expires.")
            .doesNotContain("wait step")
            .doesNotContain("approval_required");
        assertThat(captureRecordedExternalInvocationEvent().status()).isEqualTo(ExternalInvocationStatus.SUSPENDED);
    }

    @Test
    void testCallOfWorkflowToolSendsARuleApprovalToApprovalTasksInsteadOfTheForm() {
        Job job = mock(Job.class);
        TaskExecution taskExecution = mock(TaskExecution.class);

        when(job.getId()).thenReturn(5L);
        when(job.getStatus()).thenReturn(Job.Status.WAITING);
        when(job.getMetadata(MetadataConstants.JOB_RESUME_ID)).thenReturn("resume-5");
        when(job.getMetadata(MetadataConstants.APPROVAL_RESUME)).thenReturn(true);
        when(job.getMetadata(MetadataConstants.TASK_EXECUTION_RESUME_ID)).thenReturn(7L);
        doReturn(
            Map.of(
                "suspend",
                Map.of("continueParameters", Map.of(MetadataConstants.APPROVAL_REVIEWER_REQUIRED, true))))
                    .when(taskExecution)
                    .getMetadata();
        when(taskExecutionService.fetchTaskExecution(7L)).thenReturn(Optional.of(taskExecution));
        when(jobService.fetchJob(5L)).thenReturn(Optional.of(job));

        ToolCallback toolCallback = getWorkflowToolCallbackAwaiting(job);

        assertThat(toolCallback.call("{}"))
            .contains("approval_required")
            .contains("Approval Tasks")
            .doesNotContain("formUrl")
            .doesNotContain("Resolve it at");
        assertThat(facade.resolvePendingApprovalResumeToken(5L)).isEmpty();
        assertThat(facade.resolvePendingApprovalFormUrl(5L)).isEmpty();
    }

    @Test
    void testResolvePendingApprovalResumeTokenIsEmptyWhenRunIsPausedOnWaitStep() {
        Job job = mock(Job.class);

        when(job.getStatus()).thenReturn(Job.Status.WAITING);
        when(job.getMetadata(MetadataConstants.JOB_RESUME_ID)).thenReturn("resume-6");
        when(jobService.fetchJob(6L)).thenReturn(Optional.of(job));

        assertThat(facade.resolvePendingApprovalResumeToken(6L)).isEmpty();
        assertThat(facade.resolvePendingApprovalFormUrl(6L)).isEmpty();
    }

    @Test
    void testAwaitApprovedWorkflowRunReturnsWaitingWhenResumedRunPausesOnWaitStep() {
        Job job = mock(Job.class);

        when(job.getId()).thenReturn(9L);
        when(job.getStatus()).thenReturn(Job.Status.STARTED, Job.Status.WAITING);
        when(job.getMetadata(MetadataConstants.JOB_RESUME_ID)).thenReturn("resume-9");
        when(jobService.getJob(9L)).thenReturn(job);
        when(jobCompletionAwaiter.await(anyLong(), any())).thenReturn(CompletableFuture.completedFuture(job));

        Object result = facade.awaitApprovedWorkflowRun(9L);

        assertThat((Map<String, Object>) result)
            .containsEntry("status", "waiting")
            .containsEntry("jobId", 9L)
            .doesNotContainKey("resumeToken");
    }

    @Test
    void testCallOfWorkflowToolFailsWhenRunWasStoppedWithoutPendingApproval() {
        Job job = mock(Job.class);

        when(job.getId()).thenReturn(5L);
        when(job.getStatus()).thenReturn(Job.Status.STOPPED);

        ToolCallback toolCallback = getWorkflowToolCallbackAwaiting(job);

        assertThatThrownBy(() -> toolCallback.call("{}"))
            .isInstanceOf(ToolExecutionException.class)
            .hasMessageContaining("was stopped")
            .hasCauseInstanceOf(ExecutionException.class);

        ExternalInvocationEvent externalInvocationEvent = captureRecordedExternalInvocationEvent();

        assertThat(externalInvocationEvent.status()).isEqualTo(ExternalInvocationStatus.ERROR);
        assertThat(externalInvocationEvent.errorMessage()).contains("was stopped");
    }

    @Test
    void testWorkflowToolRunThatDoesNotFinishInTimeIsRecordedAsATimeout() {
        ToolCallback toolCallback = getWorkflowToolCallbackAwaiting(completedJob());

        when(jobCompletionAwaiter.await(anyLong(), any()))
            .thenReturn(CompletableFuture.failedFuture(new TimeoutException("Job 5 did not finish within PT5M")));

        assertThatThrownBy(() -> toolCallback.call("{}"))
            .hasMessageContaining("did not finish");

        ExternalInvocationEvent externalInvocationEvent = captureRecordedExternalInvocationEvent();

        assertThat(externalInvocationEvent.status()).isEqualTo(ExternalInvocationStatus.TIMEOUT);
        assertThat(externalInvocationEvent.jobId()).isEqualTo(5L);
    }

    @Test
    void testWorkflowToolRunThatFailsToStartIsRecordedAsAnError() {
        ToolCallback toolCallback = getWorkflowToolCallbackAwaiting(completedJob());

        when(principalJobFacade.createJob(any(), anyLong(), any(), any()))
            .thenThrow(new IllegalArgumentException("Missing required input: email"));

        assertThatThrownBy(() -> toolCallback.call("{}"))
            .hasMessageContaining("Missing required input: email");

        ExternalInvocationEvent externalInvocationEvent = captureRecordedExternalInvocationEvent();

        assertThat(externalInvocationEvent.status()).isEqualTo(ExternalInvocationStatus.ERROR);
        assertThat(externalInvocationEvent.errorType()).isEqualTo("IllegalArgumentException");
        assertThat(externalInvocationEvent.errorMessage()).isEqualTo("Missing required input: email");
        assertThat(externalInvocationEvent.mcpServerId()).isEqualTo(30L);
        assertThat(externalInvocationEvent.jobId()).isNull();
    }

    @Test
    void testARefusedWorkflowToolRunIsReportedWithItsReason() {
        ToolCallback toolCallback = getWorkflowToolCallbackAwaiting(completedJob());

        when(principalJobFacade.createJob(any(), anyLong(), any(), eq(JobStartSource.CALLER)))
            .thenThrow(RunLimitExceededException.ofRunRate(Duration.ofSeconds(7)));

        assertThatThrownBy(() -> toolCallback.call("{}"))
            .hasMessageContaining("Workflow run limit reached. Try again in 7 seconds.");

        ExternalInvocationEvent externalInvocationEvent = captureRecordedExternalInvocationEvent();

        assertThat(externalInvocationEvent.status()).isEqualTo(ExternalInvocationStatus.ERROR);
        assertThat(externalInvocationEvent.errorType()).isEqualTo("RunLimitExceededException");
    }

    @Test
    void testWorkflowToolRunRecordsTheJobId() {
        ToolCallback toolCallback = getWorkflowToolCallbackAwaiting(completedJob());

        toolCallback.call("{}");

        assertThat(captureRecordedExternalInvocationEvent().jobId()).isEqualTo(5L);
    }

    @Test
    void testCallFillsMissingDefaultedParameter() {
        FunctionToolCallback<Map<String, Object>, Object> functionToolCallback = givenListedToolWithDefaults(Map.of());

        givenEnabledMcpServer();

        when(mcpToolServiceTarget.fetchMcpTool(3L)).thenReturn(Optional.of(mcpTool(true)));

        functionToolCallback.call("{}");

        assertThat(captureExecutedToolParameters()).isEqualTo(
            Map.of("length", 8L, "text", "default", "body", Map.of("format", "text")));
    }

    @Test
    void testCallLetsSavedValuesAndModelArgumentsWinOverDefaults() {
        FunctionToolCallback<Map<String, Object>, Object> functionToolCallback = givenListedToolWithDefaults(
            Map.of("text", "saved", "body", Map.of("content", "x")));

        givenEnabledMcpServer();

        when(mcpToolServiceTarget.fetchMcpTool(3L)).thenReturn(Optional.of(mcpTool(true)));

        functionToolCallback.call("{\"length\": 12}");

        assertThat(captureExecutedToolParameters()).isEqualTo(
            Map.of("length", 12, "text", "saved", "body", Map.of("content", "x", "format", "text")));
    }

    @Test
    void testCallKeepsExplicitlyClearedSavedValuesOverDefaults() {
        Map<String, Object> savedBody = new HashMap<>();

        savedBody.put("format", null);

        Map<String, Object> savedParameters = new HashMap<>();

        savedParameters.put("text", null);
        savedParameters.put("body", savedBody);

        FunctionToolCallback<Map<String, Object>, Object> functionToolCallback =
            givenListedToolWithDefaults(savedParameters);

        givenEnabledMcpServer();

        when(mcpToolServiceTarget.fetchMcpTool(3L)).thenReturn(Optional.of(mcpTool(true)));

        functionToolCallback.call("{}");

        assertThat(captureExecutedToolParameters()).isEqualTo(Map.of("length", 8L, "body", savedBody));
    }

    @Test
    void testDefaultsDoNotChangeTheToolInputSchema() {
        FunctionToolCallback<Map<String, Object>, Object> functionToolCallback = givenListedToolWithDefaults(Map.of());

        ToolDefinition toolDefinition = functionToolCallback.getToolDefinition();

        assertThat(toolDefinition.inputSchema()).doesNotContain("length", "body");
    }

    @Test
    void testListedToolOffersTheOptionsOfItsCurrentConnection() {
        McpTool mcpTool = new McpTool(
            "sendMessage",
            Map.of("channel", new FromAiResult("channel", "STRING", null, null, List.<Object>of("stale"), true)), 1L);

        mcpTool.setId(4L);

        when(mcpComponentService.getMcpComponent(1L)).thenReturn(new McpComponent("slack", 1, 1L, 5L));

        ClusterElementDefinition clusterElementDefinition = mock(ClusterElementDefinition.class);

        when(clusterElementDefinition.getComponentName()).thenReturn("slack");
        when(clusterElementDefinition.getComponentVersion()).thenReturn(1);
        when(clusterElementDefinition.getName()).thenReturn("sendMessage");
        doReturn(
            List.of(
                Property.toProperty(
                    string("channel").options(
                        (com.bytechef.component.definition.ClusterElementDefinition.OptionsFunction<String>) (
                            inputParameters, connectionParameters, lookupDependsOnPaths, searchText,
                            context) -> List.of()))))
                                .when(clusterElementDefinition)
                                .getProperties();
        when(clusterElementDefinitionService.getClusterElementDefinition("slack", 1, "sendMessage"))
            .thenReturn(clusterElementDefinition);
        when(clusterElementDefinitionFacade.executeOptions(
            eq("slack"), eq(1), eq("sendMessage"), eq("channel"), any(), any(), any(), isNull(), eq(5L), any(),
            any()))
                .thenReturn(List.of(new Option(option("General", "general"))));

        String inputSchema = facade.getFunctionToolCallback(mcpTool)
            .getToolDefinition()
            .inputSchema();

        assertThat(inputSchema).contains("\"general\"")
            .doesNotContain("stale");
    }

    @Test
    void testResolveToolNamesUsesCustomToolName() {
        givenClusterElementDefinition("gmail", "sendEmail", false);
        givenClusterElementDefinition("gmail", "searchEmails", false);

        List<McpToolNameResolver.ResolvedToolName> resolvedToolNames = facade.resolveToolNames(
            new McpComponent("gmail", 1, 1L, 5L),
            List.of(
                new McpTool("sendEmail", Map.of("toolName", "send personal email")),
                new McpTool("searchEmails", Map.of())));

        assertThat(resolvedToolNames).containsExactly(
            new McpToolNameResolver.ResolvedToolName("send_personal_email", true),
            new McpToolNameResolver.ResolvedToolName("GMAIL_SEARCH_EMAILS", true));
    }

    @Test
    void testResolveToolNamesListsFilteredRemoteTools() {
        givenClusterElementDefinition("mcpClient", "mcpTools", true);

        Map<String, Object> parameters = Map.of("toolFilterType", "include", "toolsToInclude", List.of("search"));

        when(clusterElementDefinitionFacade.listMcpTools("mcpClient", 1, "mcpTools", parameters, 5L))
            .thenReturn(List.of(new McpRemoteTool("search", "Searches the workspace", Map.of())));

        List<McpToolNameResolver.ResolvedToolName> resolvedToolNames = facade.resolveToolNames(
            new McpComponent("mcpClient", 1, 1L, 5L), List.of(new McpTool("mcpTools", parameters)));

        assertThat(resolvedToolNames).containsExactly(new McpToolNameResolver.ResolvedToolName("search", false));
    }

    @Test
    void testResolveToolNamesReusesTheListedRemoteToolsOfASavedEntryAndListsAnUnsavedEntryEachTime() {
        givenClusterElementDefinition("mcpClient", "mcpTools", true);

        when(clusterElementDefinitionFacade.listMcpTools(eq("mcpClient"), eq(1), eq("mcpTools"), any(), eq(5L)))
            .thenReturn(List.of(new McpRemoteTool("search", "Searches the workspace", Map.of())));

        McpComponent mcpComponent = new McpComponent("mcpClient", 1, 30L, 5L);
        McpTool savedMcpTool = new McpTool("mcpTools", Map.of(), 2L);

        savedMcpTool.setId(3L);

        facade.resolveToolNames(mcpComponent, List.of(savedMcpTool));

        List<McpToolNameResolver.ResolvedToolName> savedResolvedToolNames = facade.resolveToolNames(
            mcpComponent, List.of(savedMcpTool));

        assertThat(savedResolvedToolNames).containsExactly(new McpToolNameResolver.ResolvedToolName("search", false));

        verify(clusterElementDefinitionFacade, times(1)).listMcpTools(any(), anyInt(), any(), any(), any());

        facade.resolveToolNames(mcpComponent, List.of(new McpTool("mcpTools", Map.of())));
        facade.resolveToolNames(mcpComponent, List.of(new McpTool("mcpTools", Map.of())));

        verify(clusterElementDefinitionFacade, times(3)).listMcpTools(any(), anyInt(), any(), any(), any());
    }

    @Test
    void testResolveToolNamesReturnsNoRemoteNamesWhenListingFails() {
        givenClusterElementDefinition("mcpClient", "mcpTools", true);
        givenClusterElementDefinition("gmail", "sendEmail", false);

        when(clusterElementDefinitionFacade.listMcpTools(eq("mcpClient"), eq(1), eq("mcpTools"), any(), eq(5L)))
            .thenThrow(new IllegalStateException("Connection refused"));

        List<McpToolNameResolver.ResolvedToolName> mcpClientToolNames = facade.resolveToolNames(
            new McpComponent("mcpClient", 1, 1L, 5L), List.of(new McpTool("mcpTools", Map.of())));
        List<McpToolNameResolver.ResolvedToolName> gmailToolNames = facade.resolveToolNames(
            new McpComponent("gmail", 1, 1L, null), List.of(new McpTool("sendEmail", Map.of())));

        assertThat(mcpClientToolNames).isEmpty();
        assertThat(gmailToolNames).containsExactly(
            new McpToolNameResolver.ResolvedToolName("GMAIL_SEND_EMAIL", true));
    }

    private void givenClusterElementDefinition(
        String componentName, String clusterElementName, boolean mcpToolsProvider) {

        ClusterElementDefinition clusterElementDefinition = mock(ClusterElementDefinition.class);

        when(clusterElementDefinition.getComponentName()).thenReturn(componentName);
        when(clusterElementDefinition.getComponentVersion()).thenReturn(1);
        when(clusterElementDefinition.getName()).thenReturn(clusterElementName);
        when(clusterElementDefinition.isMcpToolsProvider()).thenReturn(mcpToolsProvider);
        when(clusterElementDefinitionService.getClusterElementDefinition(componentName, 1, clusterElementName))
            .thenReturn(clusterElementDefinition);
    }

    private ToolDefinition getToolDefinition(Map<String, Object> parameters) {
        McpTool mcpTool = new McpTool("post", parameters, 1L);

        mcpTool.setId(4L);

        McpComponent mcpComponent = new McpComponent("httpClient", 1, 1L, null);

        when(mcpComponentService.getMcpComponent(1L)).thenReturn(mcpComponent);

        ClusterElementDefinition clusterElementDefinition = mock(ClusterElementDefinition.class);

        when(clusterElementDefinition.getComponentName()).thenReturn("httpClient");
        when(clusterElementDefinition.getComponentVersion()).thenReturn(1);
        when(clusterElementDefinition.getName()).thenReturn("post");
        when(clusterElementDefinition.getDescription())
            .thenReturn("The POST method submits an entity to the specified resource.");
        when(clusterElementDefinitionService.getClusterElementDefinition("httpClient", 1, "post"))
            .thenReturn(clusterElementDefinition);
        when(workspaceMcpServerService.fetchMcpServerWorkspaceId(1L)).thenReturn(Optional.empty());

        FunctionToolCallback<Map<String, Object>, Object> functionToolCallback =
            facade.getFunctionToolCallback(mcpTool);

        return functionToolCallback.getToolDefinition();
    }

    private McpTool givenMcpClientEntry(Map<String, Object> parameters, int stubMcpServerPort) {
        McpTool mcpTool = new McpTool("mcpTools", parameters, 2L);

        mcpTool.setId(3L);
        mcpTool.setEnabled(true);

        ClusterElementDefinition clusterElementDefinition = mock(ClusterElementDefinition.class);

        when(clusterElementDefinition.getComponentName()).thenReturn("mcpClient");
        when(clusterElementDefinition.getComponentVersion()).thenReturn(1);
        when(clusterElementDefinition.getName()).thenReturn("mcpTools");
        when(clusterElementDefinition.isMcpToolsProvider()).thenReturn(true);

        Connection connection = mock(Connection.class);

        when(connection.getVersion()).thenReturn(1);

        when(mcpComponentService.getMcpComponent(2L)).thenReturn(new McpComponent("mcpClient", 1, 30L, 5L));
        when(clusterElementDefinitionService.getClusterElementDefinition("mcpClient", 1, "mcpTools"))
            .thenReturn(clusterElementDefinition);
        when(connectionService.fetchConnection(5L)).thenReturn(Optional.of(connection));
        when(workspaceMcpServerService.fetchMcpServerWorkspaceId(30L)).thenReturn(Optional.empty());
        when(clusterElementDefinitionFacade.listMcpTools(eq("mcpClient"), eq(1), eq("mcpTools"), any(), eq(5L)))
            .thenAnswer(invocation -> StubMcpServer.listTools(stubMcpServerPort));
        when(
            clusterElementDefinitionFacade.callMcpTool(
                eq("mcpClient"), eq(1), eq("mcpTools"), any(), eq(5L), anyString(), any()))
                    .thenAnswer(invocation -> StubMcpServer.callTool(
                        stubMcpServerPort, invocation.getArgument(5), invocation.getArgument(6)));

        return mcpTool;
    }

    private static List<McpRemoteTool> getRemoteTools(
        AsyncLoadingCache<RemoteToolsKey, RemoteTools> remoteToolsCache) {

        CompletableFuture<RemoteTools> remoteToolsFuture = remoteToolsCache.get(REMOTE_TOOLS_KEY);

        RemoteTools remoteTools = remoteToolsFuture.join();

        return remoteTools.mcpRemoteTools();
    }

    private McpSchema.CallToolResult callRemoteTool(McpTool mcpTool, String toolName, Map<String, Object> arguments) {
        List<McpServerFeatures.AsyncToolSpecification> toolSpecifications = facade.getToolSpecifications(mcpTool);

        McpServerFeatures.AsyncToolSpecification toolSpecification = toolSpecifications.stream()
            .filter(curToolSpecification -> toolName.equals(getToolName(curToolSpecification)))
            .findFirst()
            .orElseThrow();

        BiFunction<McpAsyncServerExchange, McpSchema.CallToolRequest, Mono<McpSchema.CallToolResult>> callHandler =
            toolSpecification.callHandler();

        Mono<McpSchema.CallToolResult> callToolResultMono = callHandler.apply(
            null, new McpSchema.CallToolRequest(toolName, arguments));

        return callToolResultMono.block();
    }

    private static String getToolName(McpServerFeatures.AsyncToolSpecification toolSpecification) {
        McpSchema.Tool tool = toolSpecification.tool();

        return tool.name();
    }

    private static String getText(McpSchema.CallToolResult callToolResult) {
        List<McpSchema.Content> contents = callToolResult.content();

        McpSchema.TextContent textContent = (McpSchema.TextContent) contents.getFirst();

        return textContent.text();
    }

    private ToolCallback getWorkflowToolCallbackAwaiting(Job job) {
        McpProject mcpProject = mcpProject();

        McpProjectWorkflow mappedMcpProjectWorkflow = mcpProjectWorkflow(
            21L, Map.of("toolName", "mappedTool", "toolDescription", "A mapped tool"));

        stubCallableWorkflow(21L, "wf2");
        givenEnabledMcpServer();

        when(mcpProjectWorkflowService.getMcpProjectMcpProjectWorkflows(10L))
            .thenReturn(List.of(mappedMcpProjectWorkflow));
        when(principalJobFacade.createJob(any(), anyLong(), any(), any())).thenReturn(5L);
        when(jobCompletionAwaiter.await(anyLong(), any())).thenReturn(CompletableFuture.completedFuture(job));
        when(taskExecutionService.fetchLastJobTaskExecution(5L)).thenReturn(Optional.empty());

        try (MockedStatic<WorkflowTrigger> workflowTriggerMockedStatic = mockStatic(WorkflowTrigger.class);
            MockedStatic<WorkflowNodeType> workflowNodeTypeMockedStatic = mockStatic(WorkflowNodeType.class)) {

            stubNewWorkflowCallTrigger(workflowTriggerMockedStatic, workflowNodeTypeMockedStatic);

            List<ToolCallback> toolCallbacks = facade.getFunctionToolCallbacks(mcpProject);

            return toolCallbacks.getFirst();
        }
    }

    private AutomationMcpToolFacade createFacade(List<ComponentRuleEnforcer> componentRuleEnforcers) {
        ExternalInvocationRecorder externalInvocationRecorder = new ExternalInvocationRecorderImpl(
            publishedEvents::add, mock(ObjectProvider.class));

        return new AutomationMcpToolFacade(
            (ObjectProvider<ApprovalTokens>) mock(ObjectProvider.class), clusterElementDefinitionFacade,
            clusterElementDefinitionService, connectionService, mock(Evaluator.class), jobCompletionAwaiter,
            jobResumeFacade,
            jobService, mcpComponentService, mcpProjectService, mcpProjectWorkflowService, mcpServerService,
            mcpToolService, principalJobFacade, projectDeploymentWorkflowService, "https://example.com",
            taskExecutionService, taskFileStorage, externalInvocationRecorder, workflowService,
            workspaceMcpServerService, Runnable::run, componentRuleEnforcers);
    }

    private ExternalInvocationEvent captureRecordedExternalInvocationEvent() {
        assertThat(publishedEvents).hasSize(1);

        return (ExternalInvocationEvent) publishedEvents.getFirst();
    }

    private static Job completedJob() {
        Job job = mock(Job.class);

        when(job.getId()).thenReturn(5L);
        when(job.getStatus()).thenReturn(Job.Status.COMPLETED);

        return job;
    }

    private FunctionToolCallback<Map<String, Object>, Object> givenListedTool() {
        return givenListedTool(Optional.empty());
    }

    private FunctionToolCallback<Map<String, Object>, Object> givenListedTool(Optional<Long> workspaceId) {
        McpComponent mcpComponent = mock(McpComponent.class);

        when(mcpComponent.getComponentName()).thenReturn("slack");
        when(mcpComponent.getComponentVersion()).thenReturn(1);
        when(mcpComponent.getMcpServerId()).thenReturn(30L);
        when(mcpComponent.getConnectionId()).thenReturn(null);

        ClusterElementDefinition clusterElementDefinition = mock(ClusterElementDefinition.class);

        when(clusterElementDefinition.getComponentName()).thenReturn("slack");
        when(clusterElementDefinition.getComponentVersion()).thenReturn(1);
        when(clusterElementDefinition.getName()).thenReturn("sendMessage");
        when(clusterElementDefinition.getDescription()).thenReturn("Send a message");

        when(mcpComponentService.getMcpComponent(2L)).thenReturn(mcpComponent);
        when(clusterElementDefinitionService.getClusterElementDefinition("slack", 1, "sendMessage"))
            .thenReturn(clusterElementDefinition);
        when(workspaceMcpServerService.fetchMcpServerWorkspaceId(30L)).thenReturn(workspaceId);

        return facade.getFunctionToolCallback(mcpTool(true));
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> captureExecutedToolParameters() {
        ArgumentCaptor<Map<String, Object>> parametersArgumentCaptor = ArgumentCaptor.forClass(Map.class);

        verify(clusterElementDefinitionFacade).executeTool(
            eq("slack"), eq(1), eq("sendMessage"), parametersArgumentCaptor.capture(), isNull(), anyLong(),
            eq(PlatformType.AUTOMATION));

        return parametersArgumentCaptor.getValue();
    }

    private FunctionToolCallback<Map<String, Object>, Object> givenListedToolWithDefaults(
        Map<String, Object> parameters) {

        McpComponent mcpComponent = mock(McpComponent.class);

        when(mcpComponent.getComponentName()).thenReturn("slack");
        when(mcpComponent.getComponentVersion()).thenReturn(1);
        when(mcpComponent.getMcpServerId()).thenReturn(30L);
        when(mcpComponent.getConnectionId()).thenReturn(null);

        ClusterElementDefinition clusterElementDefinition = mock(ClusterElementDefinition.class);

        when(clusterElementDefinition.getComponentName()).thenReturn("slack");
        when(clusterElementDefinition.getComponentVersion()).thenReturn(1);
        when(clusterElementDefinition.getName()).thenReturn("sendMessage");
        doReturn(
            List.of(
                Property.toProperty(integer("length").defaultValue(8)),
                Property.toProperty(string("text").defaultValue("default")),
                Property.toProperty(
                    object("body").properties(string("content"), string("format").defaultValue("text")))))
                        .when(clusterElementDefinition)
                        .getProperties();

        when(mcpComponentService.getMcpComponent(2L)).thenReturn(mcpComponent);
        when(clusterElementDefinitionService.getClusterElementDefinition("slack", 1, "sendMessage"))
            .thenReturn(clusterElementDefinition);
        when(workspaceMcpServerService.fetchMcpServerWorkspaceId(30L)).thenReturn(Optional.empty());

        McpTool mcpTool = new McpTool("sendMessage", parameters, 2L);

        mcpTool.setId(3L);
        mcpTool.setEnabled(true);

        return facade.getFunctionToolCallback(mcpTool);
    }

    private void givenEnabledMcpServer() {
        when(mcpServerServiceTarget.getMcpServer(30L)).thenReturn(
            new McpServer("test-server", PlatformType.AUTOMATION, Environment.DEVELOPMENT, true));
    }

    private static McpTool mcpTool(boolean enabled) {
        McpTool mcpTool = new McpTool("sendMessage", Map.of(), 2L);

        mcpTool.setId(3L);
        mcpTool.setEnabled(enabled);

        return mcpTool;
    }

    private static McpProject mcpProject() {
        McpProject mcpProject = mock(McpProject.class);

        when(mcpProject.getId()).thenReturn(10L);
        when(mcpProject.getMcpServerId()).thenReturn(30L);

        return mcpProject;
    }

    private static McpProjectWorkflow mcpProjectWorkflow(
        long projectDeploymentWorkflowId, Map<String, Object> parameters) {

        return mcpProjectWorkflow(projectDeploymentWorkflowId, parameters, true);
    }

    private static McpProjectWorkflow mcpProjectWorkflow(
        long projectDeploymentWorkflowId, Map<String, Object> parameters, boolean enabled) {

        McpProjectWorkflow mcpProjectWorkflow = mock(McpProjectWorkflow.class);

        when(mcpProjectWorkflow.isEnabled()).thenReturn(enabled);
        when(mcpProjectWorkflow.getProjectDeploymentWorkflowId()).thenReturn(projectDeploymentWorkflowId);
        doReturn(parameters).when(mcpProjectWorkflow)
            .getParameters();

        return mcpProjectWorkflow;
    }

    private void stubCallableWorkflow(long projectDeploymentWorkflowId, String workflowId) {
        ProjectDeploymentWorkflow projectDeploymentWorkflow = mock(ProjectDeploymentWorkflow.class);

        when(projectDeploymentWorkflow.getId()).thenReturn(projectDeploymentWorkflowId);
        when(projectDeploymentWorkflow.isEnabled()).thenReturn(true);
        when(projectDeploymentWorkflow.getWorkflowId()).thenReturn(workflowId);
        when(projectDeploymentWorkflow.getProjectDeploymentId()).thenReturn(40L);
        when(projectDeploymentWorkflow.getInputs()).thenReturn(Map.of());

        when(projectDeploymentWorkflowService.getProjectDeploymentWorkflow(projectDeploymentWorkflowId))
            .thenReturn(projectDeploymentWorkflow);
        when(workflowService.getWorkflow(workflowId)).thenReturn(mock(Workflow.class));
    }

    private static void stubNewWorkflowCallTrigger(
        MockedStatic<WorkflowTrigger> workflowTriggerMockedStatic,
        MockedStatic<WorkflowNodeType> workflowNodeTypeMockedStatic) {

        WorkflowTrigger workflowTrigger = mock(WorkflowTrigger.class);
        WorkflowNodeType workflowNodeType = mock(WorkflowNodeType.class);

        when(workflowTrigger.getType()).thenReturn(NEW_WORKFLOW_CALL_TYPE);
        when(workflowTrigger.getName()).thenReturn("newWorkflowCall_1");
        when(workflowNodeType.name()).thenReturn(WorkflowConstants.WORKFLOW);
        when(workflowNodeType.operation()).thenReturn(WorkflowConstants.NEW_WORKFLOW_CALL);

        workflowTriggerMockedStatic.when(() -> WorkflowTrigger.ofEnabled(any(Workflow.class)))
            .thenReturn(List.of(workflowTrigger));
        workflowNodeTypeMockedStatic.when(() -> WorkflowNodeType.ofType(NEW_WORKFLOW_CALL_TYPE))
            .thenReturn(workflowNodeType);
    }
}
