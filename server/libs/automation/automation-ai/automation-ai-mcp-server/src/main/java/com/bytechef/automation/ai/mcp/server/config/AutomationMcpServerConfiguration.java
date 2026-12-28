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

import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.atlas.execution.service.TaskExecutionService;
import com.bytechef.atlas.file.storage.TaskFileStorage;
import com.bytechef.automation.ai.mcp.domain.McpProject;
import com.bytechef.automation.ai.mcp.server.facade.AutomationMcpToolFacade;
import com.bytechef.automation.ai.mcp.server.spi.McpServerWorkspaceToolCallbackContributor;
import com.bytechef.automation.ai.mcp.server.spi.McpToolAuthorizer;
import com.bytechef.automation.ai.mcp.server.spi.McpToolAuthorizer.McpToolAuthorization;
import com.bytechef.automation.ai.mcp.service.McpProjectService;
import com.bytechef.automation.ai.mcp.service.McpProjectWorkflowService;
import com.bytechef.automation.ai.mcp.service.WorkspaceMcpServerService;
import com.bytechef.automation.configuration.security.AutomationAuthorizationContext;
import com.bytechef.automation.configuration.service.ProjectDeploymentWorkflowService;
import com.bytechef.commons.util.CollectionUtils;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.config.ApplicationProperties.Edition;
import com.bytechef.evaluator.Evaluator;
import com.bytechef.platform.component.facade.ClusterElementDefinitionFacade;
import com.bytechef.platform.component.rule.ComponentRuleEnforcer;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.external.invocation.ExternalInvocationRecorder;
import com.bytechef.platform.mcp.domain.McpComponent;
import com.bytechef.platform.mcp.domain.McpServer;
import com.bytechef.platform.mcp.domain.McpTool;
import com.bytechef.platform.mcp.server.FilterableMcpAsyncServer;
import com.bytechef.platform.mcp.server.FilterableMcpServerBuilder;
import com.bytechef.platform.mcp.server.McpToolAuthorizationEvaluator;
import com.bytechef.platform.mcp.service.McpComponentService;
import com.bytechef.platform.mcp.service.McpServerService;
import com.bytechef.platform.mcp.service.McpToolService;
import com.bytechef.platform.security.util.SecurityUtils;
import com.bytechef.platform.workflow.execution.JobCompletionAwaiter;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade;
import com.bytechef.platform.workflow.execution.facade.PrincipalJobFacade;
import com.bytechef.platform.workflow.execution.token.ApprovalTokens;
import com.github.benmanes.caffeine.cache.Caffeine;
import io.modelcontextprotocol.common.McpTransportContext;
import io.modelcontextprotocol.server.McpServerFeatures;
import io.modelcontextprotocol.spec.McpSchema;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.Executor;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.mcp.McpToolUtils;
import org.springframework.ai.mcp.server.webmvc.transport.WebMvcStreamableServerTransportProvider;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.ApplicationListener;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.servlet.function.RouterFunction;
import org.springframework.web.servlet.function.ServerResponse;

/**
 * @author Ivica Cardic
 */
@Configuration
public class AutomationMcpServerConfiguration {

    private static final Logger log = LoggerFactory.getLogger(AutomationMcpServerConfiguration.class);

    private static final ConcurrentMap<String, Boolean> LOGGED_TOOL_COLLISIONS = Caffeine.newBuilder()
        .maximumSize(1_000)
        .<String, Boolean>build()
        .asMap();

    public static final String SECRET_KEY = "secretKey";
    private static final String AUTHENTICATION = "authentication";
    private static final String AUTHORITIES = "authorities";

    private static final Duration REQUEST_TIMEOUT = Duration.ofHours(10);

    private static final McpToolAuthorizationEvaluator TOOL_AUTHORIZATION_EVALUATOR =
        new McpToolAuthorizationEvaluator();

    @Bean
    WebMvcStreamableServerTransportProvider automationWebMvcStreamableHttpServerTransportProvider() {
        return WebMvcStreamableServerTransportProvider.builder()
            .mcpEndpoint("/api/automation/{secretKey}/mcp")
            .contextExtractor(serverRequest -> {
                String secretKey = serverRequest.pathVariable(SECRET_KEY);

                return createTransportContext(secretKey);
            })
            .build();
    }

    @Bean
    RouterFunction<ServerResponse> automationMcpRouterFunction() {
        return automationWebMvcStreamableHttpServerTransportProvider().getRouterFunction();
    }

    @Bean
    AutomationMcpToolFacade mcpToolFacade(
        ObjectProvider<ApprovalTokens> approvalTokensObjectProvider,
        ClusterElementDefinitionFacade clusterElementDefinitionFacade,
        ClusterElementDefinitionService clusterElementDefinitionService, ConnectionService connectionService,
        TaskFileStorage durableTaskFileStorage, Evaluator evaluator, JobCompletionAwaiter jobCompletionAwaiter,
        JobResumeFacade jobResumeFacade,
        JobService jobService, McpComponentService mcpComponentService, McpProjectService mcpProjectService,
        McpProjectWorkflowService mcpProjectWorkflowService, McpServerService mcpServerService,
        McpToolService mcpToolService, PrincipalJobFacade principalJobFacade,
        ProjectDeploymentWorkflowService projectDeploymentWorkflowService,
        @Value("${bytechef.public-url}") @Nullable String publicUrl,
        TaskExecutionService taskExecutionService, ExternalInvocationRecorder externalInvocationRecorder,
        WorkflowService workflowService, WorkspaceMcpServerService workspaceMcpServerService,
        @Qualifier("workerExecutor") Executor workerExecutor, List<ComponentRuleEnforcer> componentRuleEnforcers) {

        return new AutomationMcpToolFacade(
            approvalTokensObjectProvider, clusterElementDefinitionFacade, clusterElementDefinitionService,
            connectionService, evaluator,
            jobCompletionAwaiter, jobResumeFacade, jobService, mcpComponentService, mcpProjectService,
            mcpProjectWorkflowService, mcpServerService, mcpToolService, principalJobFacade,
            projectDeploymentWorkflowService, publicUrl, taskExecutionService,
            durableTaskFileStorage, externalInvocationRecorder, workflowService, workspaceMcpServerService,
            workerExecutor, componentRuleEnforcers);
    }

    @Bean
    FilterableMcpAsyncServer automationMcpAsyncServer(
        McpComponentService mcpComponentService, McpProjectService mcpProjectService,
        McpServerService mcpServerService, McpToolService mcpToolService, AutomationMcpToolFacade mcpToolFacade,
        ObjectProvider<McpServerWorkspaceToolCallbackContributor> workspaceToolProviders,
        WorkspaceMcpServerService workspaceMcpServerService, ApplicationProperties applicationProperties,
        ObjectProvider<McpToolAuthorizer> mcpToolAuthorizerProvider) {

        return new FilterableMcpServerBuilder(automationWebMvcStreamableHttpServerTransportProvider())
            .serverInfo("automation-mcp-server", "1.0.0")
            .requestTimeout(REQUEST_TIMEOUT)
            .capabilities(
                McpSchema.ServerCapabilities.builder()
                    .resources(false, true)
                    .tools(true)
                    .prompts(true)
                    .logging()
                    .build())
            .toolFilter((exchange) -> {
                McpTransportContext mcpTransportContext = exchange.transportContext();

                Object secretKeyObject = mcpTransportContext.get(SECRET_KEY);

                if (secretKeyObject == null) {
                    return List.of();
                }

                return buildToolSpecifications(
                    secretKeyObject.toString(),
                    (mcpServer, mcpComponents) -> authorize(
                        mcpServer, mcpComponents, mcpTransportContext, applicationProperties.getEdition(),
                        mcpToolAuthorizerProvider.getIfAvailable()),
                    mcpComponentService, mcpProjectService, mcpServerService, mcpToolService, mcpToolFacade,
                    workspaceToolProviders,
                    workspaceMcpServerService);
            })
            .build();
    }

    @Bean
    ApplicationListener<ApplicationReadyEvent> missingMcpToolAuthorizerListener(
        ApplicationProperties applicationProperties, ObjectProvider<McpToolAuthorizer> mcpToolAuthorizerProvider) {

        return applicationReadyEvent -> {
            if (applicationProperties.getEdition() == Edition.EE
                && mcpToolAuthorizerProvider.getIfAvailable() == null) {
                log.error(
                    "No McpToolAuthorizer is available. MCP servers that limit tools by role list no tools to anybody.");
            }
        };
    }

    @SuppressWarnings("unchecked")
    private static Set<String> authorities(McpTransportContext mcpTransportContext) {
        Object authoritiesObject = mcpTransportContext.get(AUTHORITIES);

        return authoritiesObject instanceof Set ? (Set<String>) authoritiesObject : Set.of();
    }

    static McpTransportContext createTransportContext(String secretKey) {
        Map<String, Object> metadata = new HashMap<>();

        metadata.put(SECRET_KEY, secretKey);
        metadata.put(AUTHORITIES, SecurityUtils.fetchCurrentUserAuthorities());

        SecurityContext securityContext = SecurityContextHolder.getContext();

        Authentication authentication = securityContext.getAuthentication();

        if (authentication != null) {
            metadata.put(AUTHENTICATION, authentication);
        }

        return McpTransportContext.create(metadata);
    }

    static McpToolAuthorization authorize(
        McpServer mcpServer, List<McpComponent> mcpComponents, McpTransportContext mcpTransportContext,
        Edition edition, @Nullable McpToolAuthorizer mcpToolAuthorizer) {

        if (!mcpServer.isEnforceToolAuthorization()) {
            return new McpToolAuthorization(Set.of(), true);
        }

        if (mcpToolAuthorizer != null) {
            if (!(mcpTransportContext.get(AUTHENTICATION) instanceof Authentication authentication)) {
                return McpToolAuthorization.none();
            }

            return SecurityUtils.runAs(
                authentication, () -> mcpToolAuthorizer.authorize(mcpServer, mcpComponents));
        }

        if (edition == Edition.EE) {
            return McpToolAuthorization.none();
        }

        Set<String> principalAuthorities = authorities(mcpTransportContext);

        Set<Long> mcpComponentIds = mcpComponents.stream()
            .filter(
                mcpComponent -> TOOL_AUTHORIZATION_EVALUATOR.isComponentAuthorized(
                    principalAuthorities, mcpComponent.getRequiredAuthorities()))
            .map(McpComponent::getId)
            .collect(Collectors.toSet());

        return new McpToolAuthorization(mcpComponentIds, false);
    }

    static List<McpServerFeatures.AsyncToolSpecification> buildToolSpecifications(
        String secretKey, BiFunction<McpServer, List<McpComponent>, McpToolAuthorization> authorizationFunction,
        McpComponentService mcpComponentService, McpProjectService mcpProjectService, McpServerService mcpServerService,
        McpToolService mcpToolService,
        AutomationMcpToolFacade mcpToolFacade,
        ObjectProvider<McpServerWorkspaceToolCallbackContributor> workspaceToolProviders,
        WorkspaceMcpServerService workspaceMcpServerService) {

        McpServer mcpServer = mcpServerService.getMcpServer(secretKey);

        if (!mcpServer.isEnabled() || mcpServer.getType() != PlatformType.AUTOMATION) {
            return List.of();
        }

        List<McpServerFeatures.AsyncToolSpecification> tools = new ArrayList<>();
        Map<String, String> toolSources = new HashMap<>();

        List<McpComponent> mcpComponents = mcpComponentService.getMcpServerMcpComponents(mcpServer.getId());

        McpToolAuthorization mcpToolAuthorization = authorizationFunction.apply(mcpServer, mcpComponents);

        Set<Long> authorizedMcpComponentIds = mcpToolAuthorization.mcpComponentIds();

        for (McpComponent mcpComponent : sortById(mcpComponents, McpComponent::getId)) {
            if (!mcpToolAuthorization.unrestricted() && !authorizedMcpComponentIds.contains(mcpComponent.getId())) {
                continue;
            }

            List<McpTool> mcpTools = mcpToolService.getMcpComponentMcpTools(mcpComponent.getId());

            for (McpTool mcpTool : sortById(mcpTools, McpTool::getId)) {
                if (!mcpTool.isEnabled()) {
                    continue;
                }

                String source = "tool " + mcpTool.getName() + " of component " + mcpComponent.getComponentName();

                for (McpServerFeatures.AsyncToolSpecification toolSpecification : mcpToolFacade.getToolSpecifications(
                    mcpTool)) {

                    addToolSpecification(tools, toolSources, toolSpecification, source, mcpServer.getId());
                }
            }
        }

        if (!mcpToolAuthorization.unrestricted()) {
            return tools;
        }

        List<McpProject> mcpProjects = readMcpServerConfiguration(
            () -> mcpProjectService.getMcpServerMcpProjects(mcpServer.getId()));

        for (McpProject mcpProject : sortById(mcpProjects, McpProject::getId)) {
            String source = "workflow tools of MCP project " + mcpProject.getId();

            for (ToolCallback toolCallback : mcpToolFacade.getFunctionToolCallbacks(mcpProject)) {
                addToolSpecification(
                    tools, toolSources,
                    ApprovalElicitingToolSpecifications.decorate(
                        McpToolUtils.toAsyncToolSpecification(toolCallback), mcpToolFacade, mcpServer.getId()),
                    source, mcpServer.getId());
            }
        }

        Long workspaceId = workspaceMcpServerService.fetchMcpServerWorkspaceId(mcpServer.getId())
            .orElse(null);

        if (workspaceId != null) {
            List<ToolCallback> workspaceToolCallbacks = workspaceToolProviders.orderedStream()
                .flatMap(provider -> CollectionUtils.stream(provider.getFunctionToolCallbacks(workspaceId)))
                .toList();

            for (ToolCallback toolCallback : workspaceToolCallbacks) {
                addToolSpecification(
                    tools, toolSources, McpToolUtils.toAsyncToolSpecification(toolCallback),
                    "workspace tools of workspace " + workspaceId, mcpServer.getId());
            }
        }

        return tools;
    }

    private static void addToolSpecification(
        List<McpServerFeatures.AsyncToolSpecification> tools, Map<String, String> toolSources,
        McpServerFeatures.AsyncToolSpecification toolSpecification, String source, long mcpServerId) {

        McpSchema.Tool tool = toolSpecification.tool();

        String toolName = tool.name();

        String existingSource = toolSources.putIfAbsent(toolName, source);

        if (existingSource != null) {
            String collisionKey = mcpServerId + "/" + toolName + "/" + source;

            if (LOGGED_TOOL_COLLISIONS.putIfAbsent(collisionKey, Boolean.TRUE) == null) {
                log.warn(
                    "Dropping tool {} of {} on MCP server {}: the name is already used by {}", toolName, source,
                    mcpServerId, existingSource);
            }

            return;
        }

        tools.add(toolSpecification);
    }

    private static <T> List<T> sortById(List<T> items, Function<T, @Nullable Long> idFunction) {
        return items.stream()
            .sorted(Comparator.comparing(idFunction, Comparator.nullsLast(Comparator.naturalOrder())))
            .toList();
    }

    private static <T> T readMcpServerConfiguration(Supplier<T> read) {
        try {
            return AutomationAuthorizationContext.callSkippingChecks(read::get);
        } catch (RuntimeException | Error exception) {
            throw exception;
        } catch (Throwable throwable) {
            throw new IllegalStateException(throwable);
        }
    }
}
