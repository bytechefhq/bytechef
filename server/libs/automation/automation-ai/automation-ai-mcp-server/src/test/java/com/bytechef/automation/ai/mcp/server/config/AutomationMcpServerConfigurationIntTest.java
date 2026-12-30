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

package com.bytechef.automation.ai.mcp.server.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.atlas.execution.service.TaskExecutionService;
import com.bytechef.atlas.file.storage.TaskFileStorage;
import com.bytechef.automation.ai.mcp.server.StubMcpServer;
import com.bytechef.automation.ai.mcp.server.facade.AutomationMcpToolFacade;
import com.bytechef.automation.ai.mcp.server.spi.McpServerWorkspaceToolCallbackContributor;
import com.bytechef.automation.ai.mcp.server.spi.McpToolAuthorizer;
import com.bytechef.automation.ai.mcp.server.spi.McpToolAuthorizer.McpToolAuthorization;
import com.bytechef.automation.ai.mcp.service.McpProjectService;
import com.bytechef.automation.ai.mcp.service.McpProjectWorkflowService;
import com.bytechef.automation.ai.mcp.service.WorkspaceMcpServerService;
import com.bytechef.automation.configuration.security.AutomationAuthorizationContext;
import com.bytechef.automation.configuration.service.ProjectDeploymentWorkflowService;
import com.bytechef.config.ApplicationProperties.Edition;
import com.bytechef.evaluator.Evaluator;
import com.bytechef.platform.component.domain.ClusterElementDefinition;
import com.bytechef.platform.component.facade.ClusterElementDefinitionFacade;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.external.invocation.ExternalInvocationRecorderImpl;
import com.bytechef.platform.mcp.domain.McpComponent;
import com.bytechef.platform.mcp.domain.McpServer;
import com.bytechef.platform.mcp.domain.McpTool;
import com.bytechef.platform.mcp.service.McpComponentService;
import com.bytechef.platform.mcp.service.McpServerService;
import com.bytechef.platform.mcp.service.McpToolService;
import com.bytechef.platform.security.util.SecurityUtils;
import com.bytechef.platform.workflow.execution.JobCompletionAwaiter;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade;
import com.bytechef.platform.workflow.execution.facade.PrincipalJobFacade;
import com.bytechef.platform.workflow.execution.token.ApprovalTokens;
import io.modelcontextprotocol.common.McpTransportContext;
import io.modelcontextprotocol.server.McpAsyncServerExchange;
import io.modelcontextprotocol.server.McpServerFeatures;
import io.modelcontextprotocol.spec.McpSchema;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.ai.tool.function.FunctionToolCallback;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.AopTestUtils;
import reactor.core.publisher.Mono;

/**
 * @author Ivica Cardic
 */
@SpringBootTest(classes = AutomationMcpServerMethodSecurityIntTestConfiguration.class)
class AutomationMcpServerConfigurationIntTest {

    private static final McpToolAuthorization UNRESTRICTED = new McpToolAuthorization(Set.of(), true);

    @Autowired
    private McpProjectService mcpProjectService;

    @Autowired
    private McpServerService mcpServerService;

    @Autowired
    private McpToolService mcpToolService;

    private McpComponentService mcpComponentService;
    private McpProjectService mcpProjectServiceTarget;
    private McpServerService mcpServerServiceTarget;
    private AutomationMcpToolFacade mcpToolFacade;
    private McpToolService mcpToolServiceTarget;
    private WorkspaceMcpServerService workspaceMcpServerService;
    private ObjectProvider<McpServerWorkspaceToolCallbackContributor> workspaceToolProviders;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void beforeEach() {
        SecurityContextHolder.getContext()
            .setAuthentication(
                new UsernamePasswordAuthenticationToken(
                    "viewer", "n/a", List.of(new SimpleGrantedAuthority("ROLE_USER"))));

        mcpProjectServiceTarget = AopTestUtils.getUltimateTargetObject(mcpProjectService);
        mcpServerServiceTarget = AopTestUtils.getUltimateTargetObject(mcpServerService);
        mcpToolServiceTarget = AopTestUtils.getUltimateTargetObject(mcpToolService);

        reset(mcpProjectServiceTarget, mcpServerServiceTarget, mcpToolServiceTarget);

        mcpComponentService = mock(McpComponentService.class);
        mcpToolFacade = mock(AutomationMcpToolFacade.class);
        workspaceMcpServerService = mock(WorkspaceMcpServerService.class);
        workspaceToolProviders = (ObjectProvider<McpServerWorkspaceToolCallbackContributor>) mock(
            ObjectProvider.class);
    }

    @AfterEach
    void afterEach() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void testMcpServerProjectsAreDeniedOutsideTheToolListing() {
        assertThatThrownBy(() -> mcpProjectService.getMcpServerMcpProjects(1L))
            .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void testMcpServerProjectsAreListedWithoutWorkspacePermissionChecks() {
        McpServer mcpServer = new McpServer("test-server", PlatformType.AUTOMATION, Environment.DEVELOPMENT);

        mcpServer.setId(1L);

        when(mcpServerServiceTarget.getMcpServer("secret")).thenReturn(mcpServer);
        when(mcpComponentService.getMcpServerMcpComponents(1L)).thenReturn(List.of());
        when(mcpProjectServiceTarget.getMcpServerMcpProjects(1L)).thenReturn(List.of());
        when(workspaceMcpServerService.fetchMcpServerWorkspaceId(1L)).thenReturn(Optional.empty());

        List<McpServerFeatures.AsyncToolSpecification> toolSpecifications = buildToolSpecifications(UNRESTRICTED);

        assertThat(toolSpecifications).isEmpty();
        assertThat(AutomationAuthorizationContext.isSkipChecks()).isFalse();
        verify(mcpProjectServiceTarget).getMcpServerMcpProjects(1L);
    }

    @Test
    void testCommunityEditionKeepsOnlyComponentsWithAGrantedAuthority() {
        McpComponent salesforce = component(2L, "salesforce", Set.of("ROLE_SALES"));
        McpComponent admin = component(3L, "admin", Set.of("ROLE_ADMIN"));
        McpComponent open = component(4L, "open", Set.of());

        McpToolAuthorization mcpToolAuthorization = AutomationMcpServerConfiguration.authorize(
            enforcingServer(), List.of(salesforce, admin, open),
            transportContext(Set.of("ROLE_USER", "ROLE_SALES"), null), Edition.CE, null);

        assertThat(mcpToolAuthorization).isEqualTo(new McpToolAuthorization(Set.of(2L), false));
    }

    @Test
    void testServerWithoutTheLimitIsUnrestrictedAndDoesNotAskTheAuthorizer() {
        McpToolAuthorizer mcpToolAuthorizer = mock(McpToolAuthorizer.class);

        for (Edition edition : Edition.values()) {
            McpToolAuthorization mcpToolAuthorization = AutomationMcpServerConfiguration.authorize(
                new McpServer(), List.of(component(2L, "admin", Set.of("ROLE_ADMIN"))),
                transportContext(Set.of(), null), edition, mcpToolAuthorizer);

            assertThat(mcpToolAuthorization.unrestricted()).isTrue();
        }

        verify(mcpToolAuthorizer, never()).authorize(any(), any());
    }

    @Test
    void testEnterpriseEditionWithoutAnAuthorizerAllowsNothing() {
        McpToolAuthorization mcpToolAuthorization = AutomationMcpServerConfiguration.authorize(
            enforcingServer(), List.of(component(2L, "admin", Set.of("ROLE_ADMIN"))),
            transportContext(Set.of("ROLE_ADMIN"), adminAuthentication()), Edition.EE, null);

        assertThat(mcpToolAuthorization).isEqualTo(McpToolAuthorization.none());
    }

    @Test
    void testAnAuthorizerIsNotAskedWithoutAnAuthentication() {
        McpToolAuthorizer mcpToolAuthorizer = mock(McpToolAuthorizer.class);

        McpToolAuthorization mcpToolAuthorization = AutomationMcpServerConfiguration.authorize(
            enforcingServer(), List.of(component(2L, "admin", Set.of("ROLE_ADMIN"))),
            transportContext(Set.of("ROLE_ADMIN"), null), Edition.EE, mcpToolAuthorizer);

        assertThat(mcpToolAuthorization).isEqualTo(McpToolAuthorization.none());
        verify(mcpToolAuthorizer, never()).authorize(any(), any());
    }

    @Test
    void testAnAuthorizerRunsAsTheCallerOnAnotherThread() throws InterruptedException {
        SecurityContextHolder.getContext()
            .setAuthentication(adminAuthentication());

        McpTransportContext mcpTransportContext = AutomationMcpServerConfiguration.createTransportContext("secret");
        List<String> logins = new CopyOnWriteArrayList<>();

        Thread thread = new Thread(() -> AutomationMcpServerConfiguration.authorize(
            enforcingServer(), List.of(), mcpTransportContext, Edition.EE,
            (mcpServer, mcpComponents) -> {
                logins.add(SecurityUtils.getCurrentUserLogin());

                return McpToolAuthorization.none();
            }));

        thread.start();
        thread.join();

        assertThat(logins).containsExactly("admin");
    }

    @Test
    void testTheTransportContextIsBuiltWithoutAnAuthentication() {
        SecurityContextHolder.clearContext();

        McpTransportContext mcpTransportContext = AutomationMcpServerConfiguration.createTransportContext("secret");

        assertThat(mcpTransportContext.get("secretKey")).isEqualTo("secret");
        assertThat(mcpTransportContext.get("authentication")).isNull();
    }

    @Test
    void testOnlyAuthorizedComponentsAreListed() {
        givenServerWithComponents();
        givenComponentTool();

        McpTool mcpClientMcpTool = givenMcpClientTool();

        when(mcpToolFacade.getToolSpecifications(mcpClientMcpTool))
            .thenReturn(List.of(toolSpecification("search-pages")));

        List<McpServerFeatures.AsyncToolSpecification> toolSpecifications =
            buildToolSpecifications(new McpToolAuthorization(Set.of(6L), false));

        assertThat(toolSpecifications)
            .extracting(AutomationMcpServerConfigurationIntTest::getToolName)
            .containsExactly("search-pages");
        verify(mcpProjectServiceTarget, never()).getMcpServerMcpProjects(1L);
        verify(workspaceMcpServerService, never()).fetchMcpServerWorkspaceId(1L);
    }

    @Test
    void testDisabledMcpServerServesNoTools() {
        McpServer mcpServer = new McpServer("test-server", PlatformType.AUTOMATION, Environment.DEVELOPMENT, false);

        mcpServer.setId(1L);

        when(mcpServerServiceTarget.getMcpServer("secret")).thenReturn(mcpServer);

        List<McpServerFeatures.AsyncToolSpecification> toolSpecifications = buildToolSpecifications(UNRESTRICTED);

        assertThat(toolSpecifications).isEmpty();
        verify(mcpComponentService, never()).getMcpServerMcpComponents(1L);
        verify(mcpProjectServiceTarget, never()).getMcpServerMcpProjects(1L);
        verify(workspaceMcpServerService, never()).fetchMcpServerWorkspaceId(1L);
    }

    @Test
    void testEmbeddedMcpServerServesNoTools() {
        McpServer mcpServer = new McpServer("test-server", PlatformType.EMBEDDED, Environment.DEVELOPMENT);

        mcpServer.setId(1L);

        when(mcpServerServiceTarget.getMcpServer("secret")).thenReturn(mcpServer);
        when(mcpComponentService.getMcpServerMcpComponents(1L)).thenReturn(List.of(new McpComponent()));

        List<McpServerFeatures.AsyncToolSpecification> toolSpecifications = buildToolSpecifications(UNRESTRICTED);

        assertThat(toolSpecifications).isEmpty();
        verify(mcpComponentService, never()).getMcpServerMcpComponents(1L);
        verify(mcpProjectServiceTarget, never()).getMcpServerMcpProjects(1L);
        verify(workspaceMcpServerService, never()).fetchMcpServerWorkspaceId(1L);
    }

    @Test
    void testDisabledMcpToolIsNotListed() {
        McpServer mcpServer = new McpServer("test-server", PlatformType.AUTOMATION, Environment.DEVELOPMENT);

        mcpServer.setId(1L);

        McpComponent mcpComponent = new McpComponent();

        mcpComponent.setId(2L);

        McpTool enabledMcpTool = new McpTool("enabledTool", Map.of(), 2L);

        enabledMcpTool.setId(3L);

        McpTool disabledMcpTool = new McpTool("disabledTool", Map.of(), 2L);

        disabledMcpTool.setId(4L);
        disabledMcpTool.setEnabled(false);

        when(mcpServerServiceTarget.getMcpServer("secret")).thenReturn(mcpServer);
        when(mcpComponentService.getMcpServerMcpComponents(1L)).thenReturn(List.of(mcpComponent));
        when(mcpToolServiceTarget.getMcpComponentMcpTools(2L)).thenReturn(List.of(enabledMcpTool, disabledMcpTool));
        when(mcpProjectServiceTarget.getMcpServerMcpProjects(1L)).thenReturn(List.of());
        when(workspaceMcpServerService.fetchMcpServerWorkspaceId(1L)).thenReturn(Optional.empty());
        when(mcpToolFacade.getToolSpecifications(enabledMcpTool)).thenReturn(List.of(toolSpecification("enabledTool")));

        List<McpServerFeatures.AsyncToolSpecification> toolSpecifications = buildToolSpecifications(UNRESTRICTED);

        assertThat(toolSpecifications).hasSize(1);
        verify(mcpToolFacade, never()).getToolSpecifications(disabledMcpTool);
    }

    @Test
    void testWorkspaceToolProvidersReceiveTheServersWorkspaceId() {
        McpServer mcpServer = new McpServer("test-server", PlatformType.AUTOMATION, Environment.DEVELOPMENT);

        mcpServer.setId(1L);

        McpServerWorkspaceToolCallbackContributor workspaceToolProvider =
            mock(McpServerWorkspaceToolCallbackContributor.class);

        when(mcpServerServiceTarget.getMcpServer("secret")).thenReturn(mcpServer);
        when(mcpComponentService.getMcpServerMcpComponents(1L)).thenReturn(List.of());
        when(mcpProjectServiceTarget.getMcpServerMcpProjects(1L)).thenReturn(List.of());
        when(workspaceMcpServerService.fetchMcpServerWorkspaceId(1L)).thenReturn(Optional.of(99L));
        when(workspaceToolProviders.orderedStream()).thenReturn(Stream.of(workspaceToolProvider));
        when(workspaceToolProvider.getFunctionToolCallbacks(99L))
            .thenReturn(List.of(functionToolCallback("workspaceTool")));

        List<McpServerFeatures.AsyncToolSpecification> toolSpecifications = buildToolSpecifications(UNRESTRICTED);

        assertThat(toolSpecifications)
            .extracting(toolSpecification -> toolSpecification.tool()
                .name())
            .containsExactly("workspaceTool");
        verify(workspaceToolProvider).getFunctionToolCallbacks(99L);
    }

    @Test
    void testServerWithoutWorkspaceLinkGetsNoWorkspaceTools() {
        McpServer mcpServer = new McpServer("test-server", PlatformType.AUTOMATION, Environment.DEVELOPMENT);

        mcpServer.setId(1L);

        McpServerWorkspaceToolCallbackContributor workspaceToolProvider =
            mock(McpServerWorkspaceToolCallbackContributor.class);

        when(mcpServerServiceTarget.getMcpServer("secret")).thenReturn(mcpServer);
        when(mcpComponentService.getMcpServerMcpComponents(1L)).thenReturn(List.of());
        when(mcpProjectServiceTarget.getMcpServerMcpProjects(1L)).thenReturn(List.of());
        when(workspaceMcpServerService.fetchMcpServerWorkspaceId(1L)).thenReturn(Optional.empty());
        when(workspaceToolProviders.orderedStream()).thenReturn(Stream.of(workspaceToolProvider));

        List<McpServerFeatures.AsyncToolSpecification> toolSpecifications = buildToolSpecifications(UNRESTRICTED);

        assertThat(toolSpecifications).isEmpty();
        verify(workspaceToolProvider, never()).getFunctionToolCallbacks(any());
    }

    @Test
    void testComponentToolsAndTheRemoteToolsOfAnMcpClientEntryAreListedTogether() {
        McpTool componentMcpTool = givenComponentTool();
        McpTool mcpClientMcpTool = givenMcpClientTool();

        givenServerWithComponents();

        when(mcpToolFacade.getToolSpecifications(componentMcpTool))
            .thenReturn(List.of(toolSpecification("SLACK_SEND_MESSAGE")));
        when(mcpToolFacade.getToolSpecifications(mcpClientMcpTool))
            .thenReturn(List.of(toolSpecification("search-pages"), toolSpecification("fetch_page")));

        List<McpServerFeatures.AsyncToolSpecification> toolSpecifications = buildToolSpecifications(UNRESTRICTED);

        assertThat(toolSpecifications)
            .extracting(AutomationMcpServerConfigurationIntTest::getToolName)
            .containsExactly("SLACK_SEND_MESSAGE", "search-pages", "fetch_page");
    }

    @Test
    void testARemoteToolNamedLikeAComponentToolIsDroppedWithAWarningNamingBoth() {
        McpTool componentMcpTool = givenComponentTool();
        McpTool mcpClientMcpTool = givenMcpClientTool();

        givenServerWithComponents(11L, false);

        McpServerFeatures.AsyncToolSpecification componentToolSpecification = toolSpecification("search-pages");

        when(mcpToolFacade.getToolSpecifications(componentMcpTool)).thenReturn(List.of(componentToolSpecification));
        when(mcpToolFacade.getToolSpecifications(mcpClientMcpTool))
            .thenReturn(List.of(toolSpecification("search-pages"), toolSpecification("fetch_page")));

        Logger logger = (Logger) LoggerFactory.getLogger(AutomationMcpServerConfiguration.class);
        ListAppender<ILoggingEvent> listAppender = new ListAppender<>();

        listAppender.start();

        logger.addAppender(listAppender);

        List<McpServerFeatures.AsyncToolSpecification> toolSpecifications;

        try {
            toolSpecifications = buildToolSpecifications(UNRESTRICTED);

            buildToolSpecifications(UNRESTRICTED);
        } finally {
            logger.detachAppender(listAppender);
        }

        assertThat(toolSpecifications)
            .extracting(AutomationMcpServerConfigurationIntTest::getToolName)
            .containsExactly("search-pages", "fetch_page");
        assertThat(toolSpecifications.getFirst()).isSameAs(componentToolSpecification);

        List<String> warnings = listAppender.list.stream()
            .filter(loggingEvent -> loggingEvent.getLevel() == Level.WARN)
            .map(ILoggingEvent::getFormattedMessage)
            .toList();

        assertThat(warnings)
            .singleElement()
            .asString()
            .contains("search-pages", "tool sendMessage of component slack", "tool mcpTools of component mcpClient");
    }

    @Test
    void testTheComponentWithTheLowestIdKeepsACollidingToolNameWhateverTheListingOrder() {
        McpTool componentMcpTool = givenComponentTool();
        McpTool mcpClientMcpTool = givenMcpClientTool();

        givenServerWithComponents(12L, true);

        McpServerFeatures.AsyncToolSpecification componentToolSpecification = toolSpecification("search-pages");

        when(mcpToolFacade.getToolSpecifications(componentMcpTool)).thenReturn(List.of(componentToolSpecification));
        when(mcpToolFacade.getToolSpecifications(mcpClientMcpTool))
            .thenReturn(List.of(toolSpecification("search-pages"), toolSpecification("fetch_page")));

        List<McpServerFeatures.AsyncToolSpecification> toolSpecifications = buildToolSpecifications(UNRESTRICTED);

        assertThat(toolSpecifications)
            .extracting(AutomationMcpServerConfigurationIntTest::getToolName)
            .containsExactly("search-pages", "fetch_page");
        assertThat(toolSpecifications.getFirst()).isSameAs(componentToolSpecification);
    }

    @Test
    void testTheToolWithTheLowestIdKeepsACollidingToolNameWhateverTheListingOrder() {
        McpTool firstMcpTool = new McpTool("sendMessage", Map.of(), 2L);

        firstMcpTool.setId(3L);
        firstMcpTool.setEnabled(true);

        McpTool secondMcpTool = new McpTool("sendDirectMessage", Map.of(), 2L);

        secondMcpTool.setId(7L);
        secondMcpTool.setEnabled(true);

        when(mcpToolServiceTarget.getMcpComponentMcpTools(2L)).thenReturn(List.of(secondMcpTool, firstMcpTool));
        when(mcpToolServiceTarget.getMcpComponentMcpTools(6L)).thenReturn(List.of());

        givenServerWithComponents(13L, false);

        McpServerFeatures.AsyncToolSpecification firstToolSpecification = toolSpecification("SLACK_SEND");

        when(mcpToolFacade.getToolSpecifications(firstMcpTool)).thenReturn(List.of(firstToolSpecification));
        when(mcpToolFacade.getToolSpecifications(secondMcpTool)).thenReturn(List.of(toolSpecification("SLACK_SEND")));

        List<McpServerFeatures.AsyncToolSpecification> toolSpecifications = buildToolSpecifications(UNRESTRICTED);

        assertThat(toolSpecifications).singleElement()
            .isSameAs(firstToolSpecification);
    }

    @Test
    void testAWorkspaceToolNamedLikeAComponentToolIsDropped() {
        McpTool componentMcpTool = givenComponentTool();

        McpComponent slackMcpComponent = new McpComponent("slack", 1, 1L, null);

        slackMcpComponent.setId(2L);

        McpServer mcpServer = new McpServer("test-server", PlatformType.AUTOMATION, Environment.DEVELOPMENT);

        mcpServer.setId(1L);

        McpServerWorkspaceToolCallbackContributor workspaceToolProvider =
            mock(McpServerWorkspaceToolCallbackContributor.class);

        when(mcpServerServiceTarget.getMcpServer("secret")).thenReturn(mcpServer);
        when(mcpComponentService.getMcpServerMcpComponents(1L)).thenReturn(List.of(slackMcpComponent));
        when(mcpProjectServiceTarget.getMcpServerMcpProjects(1L)).thenReturn(List.of());
        when(workspaceMcpServerService.fetchMcpServerWorkspaceId(1L)).thenReturn(Optional.of(99L));
        when(workspaceToolProviders.orderedStream()).thenReturn(Stream.of(workspaceToolProvider));
        when(workspaceToolProvider.getFunctionToolCallbacks(99L))
            .thenReturn(List.of(functionToolCallback("SLACK_SEND_MESSAGE"), functionToolCallback("workspaceTool")));
        when(mcpToolFacade.getToolSpecifications(componentMcpTool))
            .thenReturn(List.of(toolSpecification("SLACK_SEND_MESSAGE")));

        List<McpServerFeatures.AsyncToolSpecification> toolSpecifications = buildToolSpecifications(UNRESTRICTED);

        assertThat(toolSpecifications)
            .extracting(AutomationMcpServerConfigurationIntTest::getToolName)
            .containsExactly("SLACK_SEND_MESSAGE", "workspaceTool");
    }

    @Test
    void testARemoteToolCallReachesTheRemoteServer() {
        try (StubMcpServer stubMcpServer = StubMcpServer.start()) {
            McpServer mcpServer = new McpServer("test-server", PlatformType.AUTOMATION, Environment.DEVELOPMENT, true);

            mcpServer.setId(30L);

            McpComponent mcpClientMcpComponent = new McpComponent("mcpClient", 1, 30L, 5L);

            mcpClientMcpComponent.setId(6L);

            McpTool mcpClientMcpTool = new McpTool("mcpTools", Map.of(), 6L);

            mcpClientMcpTool.setId(4L);
            mcpClientMcpTool.setEnabled(true);

            when(mcpServerServiceTarget.getMcpServer("secret")).thenReturn(mcpServer);
            when(mcpServerServiceTarget.getMcpServer(30L)).thenReturn(mcpServer);
            when(mcpComponentService.getMcpServerMcpComponents(30L)).thenReturn(List.of(mcpClientMcpComponent));
            when(mcpComponentService.getMcpComponent(6L)).thenReturn(mcpClientMcpComponent);
            when(mcpToolServiceTarget.getMcpComponentMcpTools(6L)).thenReturn(List.of(mcpClientMcpTool));
            when(mcpToolServiceTarget.fetchMcpTool(4L)).thenReturn(Optional.of(mcpClientMcpTool));
            when(mcpProjectServiceTarget.getMcpServerMcpProjects(30L)).thenReturn(List.of());
            when(workspaceMcpServerService.fetchMcpServerWorkspaceId(30L)).thenReturn(Optional.empty());

            AutomationMcpToolFacade automationMcpToolFacade = createAutomationMcpToolFacade(stubMcpServer.getPort());

            List<McpServerFeatures.AsyncToolSpecification> toolSpecifications =
                AutomationMcpServerConfiguration.buildToolSpecifications(
                    "secret", (server, components) -> UNRESTRICTED, mcpComponentService, mcpProjectService,
                    mcpServerService, mcpToolService,
                    automationMcpToolFacade, workspaceToolProviders, workspaceMcpServerService);

            McpServerFeatures.AsyncToolSpecification searchPagesToolSpecification = toolSpecifications.stream()
                .filter(toolSpecification -> StubMcpServer.SEARCH_PAGES.equals(getToolName(toolSpecification)))
                .findFirst()
                .orElseThrow();

            BiFunction<McpAsyncServerExchange, McpSchema.CallToolRequest, Mono<McpSchema.CallToolResult>> callHandler =
                searchPagesToolSpecification.callHandler();

            Mono<McpSchema.CallToolResult> callToolResultMono = callHandler.apply(
                null, new McpSchema.CallToolRequest(StubMcpServer.SEARCH_PAGES, Map.of("query", "roadmap")));

            McpSchema.CallToolResult callToolResult = callToolResultMono.block();

            assertThat(callToolResult).isNotNull();
            assertThat(callToolResult.isError()).isNotEqualTo(Boolean.TRUE);

            List<McpSchema.CallToolRequest> callToolRequests = stubMcpServer.getCallToolRequests();

            assertThat(callToolRequests)
                .extracting(McpSchema.CallToolRequest::arguments)
                .containsExactly(Map.of("query", "roadmap"));
        }
    }

    private List<McpServerFeatures.AsyncToolSpecification> buildToolSpecifications(
        McpToolAuthorization mcpToolAuthorization) {

        return AutomationMcpServerConfiguration.buildToolSpecifications(
            "secret", (mcpServer, mcpComponents) -> mcpToolAuthorization, mcpComponentService, mcpProjectService,
            mcpServerService, mcpToolService,
            mcpToolFacade, workspaceToolProviders, workspaceMcpServerService);
    }

    private McpTool givenComponentTool() {
        McpTool mcpTool = new McpTool("sendMessage", Map.of(), 2L);

        mcpTool.setId(3L);

        when(mcpToolServiceTarget.getMcpComponentMcpTools(2L)).thenReturn(List.of(mcpTool));

        return mcpTool;
    }

    private McpTool givenMcpClientTool() {
        McpTool mcpTool = new McpTool("mcpTools", Map.of(), 6L);

        mcpTool.setId(4L);

        when(mcpToolServiceTarget.getMcpComponentMcpTools(6L)).thenReturn(List.of(mcpTool));

        return mcpTool;
    }

    private void givenServerWithComponents() {
        givenServerWithComponents(1L, false);
    }

    private void givenServerWithComponents(long mcpServerId, boolean reversed) {
        McpServer mcpServer = new McpServer("test-server", PlatformType.AUTOMATION, Environment.DEVELOPMENT);

        mcpServer.setId(mcpServerId);

        McpComponent slackMcpComponent = new McpComponent("slack", 1, 1L, null);

        slackMcpComponent.setId(2L);

        McpComponent mcpClientMcpComponent = new McpComponent("mcpClient", 1, 1L, 5L);

        mcpClientMcpComponent.setId(6L);

        when(mcpServerServiceTarget.getMcpServer("secret")).thenReturn(mcpServer);
        when(mcpComponentService.getMcpServerMcpComponents(mcpServerId))
            .thenReturn(
                reversed ? List.of(mcpClientMcpComponent, slackMcpComponent)
                    : List.of(slackMcpComponent, mcpClientMcpComponent));
        when(mcpProjectServiceTarget.getMcpServerMcpProjects(mcpServerId)).thenReturn(List.of());
        when(workspaceMcpServerService.fetchMcpServerWorkspaceId(mcpServerId)).thenReturn(Optional.empty());
    }

    @SuppressWarnings("unchecked")
    private AutomationMcpToolFacade createAutomationMcpToolFacade(int stubMcpServerPort) {
        ClusterElementDefinitionFacade clusterElementDefinitionFacade = mock(ClusterElementDefinitionFacade.class);
        ClusterElementDefinitionService clusterElementDefinitionService = mock(ClusterElementDefinitionService.class);
        ClusterElementDefinition clusterElementDefinition = mock(ClusterElementDefinition.class);

        when(clusterElementDefinition.isMcpToolsProvider()).thenReturn(true);
        when(clusterElementDefinitionService.getClusterElementDefinition("mcpClient", 1, "mcpTools"))
            .thenReturn(clusterElementDefinition);
        when(clusterElementDefinitionFacade.listMcpTools(eq("mcpClient"), eq(1), eq("mcpTools"), any(), eq(5L)))
            .thenAnswer(invocation -> StubMcpServer.listTools(stubMcpServerPort));
        when(
            clusterElementDefinitionFacade.callMcpTool(
                eq("mcpClient"), eq(1), eq("mcpTools"), any(), eq(5L), anyString(), any()))
                    .thenAnswer(invocation -> StubMcpServer.callTool(
                        stubMcpServerPort, invocation.getArgument(5), invocation.getArgument(6)));

        return new AutomationMcpToolFacade(
            (ObjectProvider<ApprovalTokens>) mock(ObjectProvider.class), clusterElementDefinitionFacade,
            clusterElementDefinitionService, mock(ConnectionService.class), mock(Evaluator.class),
            mock(JobCompletionAwaiter.class), mock(JobResumeFacade.class), mock(JobService.class),
            mcpComponentService, mcpProjectService, mock(McpProjectWorkflowService.class), mcpServerService,
            mcpToolService, mock(PrincipalJobFacade.class), mock(ProjectDeploymentWorkflowService.class),
            "https://example.com", mock(TaskExecutionService.class), mock(TaskFileStorage.class),
            new ExternalInvocationRecorderImpl(event -> {}, mock(ObjectProvider.class)), mock(WorkflowService.class),
            workspaceMcpServerService, Runnable::run, List.of());
    }

    private static String getToolName(McpServerFeatures.AsyncToolSpecification toolSpecification) {
        McpSchema.Tool tool = toolSpecification.tool();

        return tool.name();
    }

    private static McpServerFeatures.AsyncToolSpecification toolSpecification(String toolName) {
        return McpServerFeatures.AsyncToolSpecification.builder()
            .tool(
                McpSchema.Tool.builder(toolName, Map.of("type", "object"))
                    .build())
            .callHandler((exchange, callToolRequest) -> Mono.just(
                McpSchema.CallToolResult.builder()
                    .textContent(List.of(toolName))
                    .build()))
            .build();
    }

    private static FunctionToolCallback<Map<String, Object>, Object> functionToolCallback(String toolName) {
        Function<Map<String, Object>, Object> toolFunction = request -> "ok";

        return FunctionToolCallback.builder(toolName, toolFunction)
            .inputType(Map.class)
            .inputSchema("{\"type\":\"object\"}")
            .build();
    }

    private static McpServer enforcingServer() {
        McpServer mcpServer = new McpServer("test-server", PlatformType.AUTOMATION, Environment.DEVELOPMENT);

        mcpServer.setEnabled(true);
        mcpServer.setEnforceToolAuthorization(true);

        return mcpServer;
    }

    private static Authentication adminAuthentication() {
        return new UsernamePasswordAuthenticationToken(
            "admin", "n/a", List.of(new SimpleGrantedAuthority("ROLE_ADMIN")));
    }

    private static McpTransportContext transportContext(
        Set<String> authorities, @Nullable Authentication authentication) {

        Map<String, Object> metadata = new HashMap<>();

        metadata.put("authorities", authorities);

        if (authentication != null) {
            metadata.put("authentication", authentication);
        }

        return McpTransportContext.create(metadata);
    }

    private static McpComponent component(long id, String componentName, Set<String> requiredAuthorities) {
        McpComponent mcpComponent = new McpComponent();

        mcpComponent.setId(id);

        mcpComponent.setComponentName(componentName);
        mcpComponent.setRequiredAuthorities(requiredAuthorities);

        return mcpComponent;
    }
}
