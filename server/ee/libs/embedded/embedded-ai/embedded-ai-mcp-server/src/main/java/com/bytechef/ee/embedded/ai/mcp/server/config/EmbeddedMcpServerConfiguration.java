/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.ai.mcp.server.config;

import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.atlas.execution.service.TaskExecutionService;
import com.bytechef.atlas.file.storage.TaskFileStorage;
import com.bytechef.commons.util.CollectionUtils;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.embedded.ai.mcp.server.facade.EmbeddedMcpToolCallback;
import com.bytechef.ee.embedded.ai.mcp.server.facade.EmbeddedMcpToolFacade;
import com.bytechef.ee.embedded.ai.mcp.server.security.web.authentication.EmbeddedMcpServerApiKeyAuthenticationToken;
import com.bytechef.ee.embedded.ai.mcp.server.security.web.configurer.EmbeddedMcpServerSecurityConfigurer;
import com.bytechef.ee.embedded.ai.mcp.server.security.web.oauth2.EmbeddedMcpProtectedResource;
import com.bytechef.ee.embedded.ai.mcp.server.security.web.oauth2.TrustedLoginAuthenticator;
import com.bytechef.ee.embedded.ai.mcp.server.security.web.oauth2.TrustedLoginJwtDecoder;
import com.bytechef.ee.embedded.ai.mcp.service.McpAutomationProjectConfigurationService;
import com.bytechef.ee.embedded.ai.mcp.service.McpAutomationProjectConfigurationWorkflowService;
import com.bytechef.ee.embedded.ai.mcp.service.McpConnectedUserProjectWorkflowService;
import com.bytechef.ee.embedded.ai.mcp.service.McpIntegrationComponentService;
import com.bytechef.ee.embedded.ai.mcp.service.McpIntegrationInstanceConfigurationService;
import com.bytechef.ee.embedded.ai.mcp.service.McpIntegrationInstanceConfigurationWorkflowService;
import com.bytechef.ee.embedded.ai.mcp.service.McpIntegrationInstanceToolService;
import com.bytechef.ee.embedded.ai.mcp.service.McpIntegrationInstanceWorkflowService;
import com.bytechef.ee.embedded.configuration.facade.ConnectedUserMcpAutomationResolver;
import com.bytechef.ee.embedded.configuration.service.IntegrationInstanceConfigurationService;
import com.bytechef.ee.embedded.configuration.service.IntegrationInstanceConfigurationWorkflowService;
import com.bytechef.ee.embedded.configuration.service.IntegrationInstanceService;
import com.bytechef.ee.embedded.configuration.service.IntegrationInstanceWorkflowService;
import com.bytechef.ee.embedded.configuration.service.IntegrationService;
import com.bytechef.ee.embedded.connected.user.service.ConnectedUserService;
import com.bytechef.ee.embedded.security.service.JwtTokenService;
import com.bytechef.ee.embedded.security.service.SigningKeyService;
import com.bytechef.ee.embedded.security.service.TrustedLoginService;
import com.bytechef.evaluator.Evaluator;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.component.facade.ClusterElementDefinitionFacade;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.component.service.ComponentDefinitionService;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.configuration.service.EnvironmentService;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.external.invocation.ExternalInvocationRecorder;
import com.bytechef.platform.mcp.domain.McpServer;
import com.bytechef.platform.mcp.server.FilterableMcpAsyncServer;
import com.bytechef.platform.mcp.server.FilterableMcpServerBuilder;
import com.bytechef.platform.mcp.service.McpComponentService;
import com.bytechef.platform.mcp.service.McpServerService;
import com.bytechef.platform.mcp.service.McpToolService;
import com.bytechef.platform.security.util.SecurityUtils;
import com.bytechef.platform.security.web.config.SecurityConfigurerContributor;
import com.bytechef.platform.security.web.mcp.McpAnonymousAuthenticationToken;
import com.bytechef.platform.workflow.execution.JobCompletionAwaiter;
import com.bytechef.platform.workflow.execution.facade.PrincipalJobFacade;
import com.bytechef.tenant.domain.TenantKey;
import io.modelcontextprotocol.common.McpTransportContext;
import io.modelcontextprotocol.server.McpServerFeatures;
import io.modelcontextprotocol.spec.McpSchema;
import jakarta.servlet.http.HttpServletRequest;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.mcp.McpToolUtils;
import org.springframework.ai.mcp.server.webmvc.transport.WebMvcStreamableServerTransportProvider;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.HttpSecurityBuilder;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.servlet.function.RouterFunction;
import org.springframework.web.servlet.function.ServerResponse;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Configuration
@ConditionalOnEEVersion
public class EmbeddedMcpServerConfiguration {

    private static final String AUTHENTICATION = "authentication";
    private static final String ENVIRONMENT = "environment";
    private static final String EXTERNAL_USER_ID = "externalUserId";
    private static final String SECRET_KEY = "secretKey";

    @Bean
    WebMvcStreamableServerTransportProvider embeddedWebMvcStreamableHttpServerTransportProvider() {
        return WebMvcStreamableServerTransportProvider.builder()
            .mcpEndpoint("/api/embedded/{secretKey}/mcp")
            .contextExtractor(serverRequest -> {
                HttpServletRequest httpServletRequest = serverRequest.servletRequest();

                return createMcpTransportContext(
                    serverRequest.pathVariable(SECRET_KEY), httpServletRequest.getHeader("X-Environment"));
            })
            .build();
    }

    @Bean
    RouterFunction<ServerResponse> embeddedMcpRouterFunction() {
        return embeddedWebMvcStreamableHttpServerTransportProvider().getRouterFunction();
    }

    @Bean
    EmbeddedMcpToolFacade embeddedMcpToolFacade(
        ApplicationProperties applicationProperties, ClusterElementDefinitionFacade clusterElementDefinitionFacade,
        ClusterElementDefinitionService clusterElementDefinitionService,
        ComponentDefinitionService componentDefinitionService,
        ConnectedUserMcpAutomationResolver connectedUserMcpAutomationResolver,
        ConnectedUserService connectedUserService, ConnectionService connectionService,
        TaskFileStorage durableTaskFileStorage, Evaluator evaluator,
        IntegrationInstanceConfigurationService integrationInstanceConfigurationService,
        IntegrationInstanceConfigurationWorkflowService integrationInstanceConfigurationWorkflowService,
        IntegrationInstanceService integrationInstanceService,
        IntegrationInstanceWorkflowService integrationInstanceWorkflowService, IntegrationService integrationService,
        JobCompletionAwaiter jobCompletionAwaiter, JwtTokenService jwtTokenService,
        McpAutomationProjectConfigurationWorkflowService mcpAutomationProjectConfigurationWorkflowService,
        McpComponentService mcpComponentService,
        McpConnectedUserProjectWorkflowService mcpConnectedUserProjectWorkflowService,
        McpIntegrationComponentService mcpIntegrationComponentService,
        McpIntegrationInstanceConfigurationWorkflowService mcpIntegrationInstanceConfigurationWorkflowService,
        McpIntegrationInstanceToolService mcpIntegrationInstanceToolService,
        McpIntegrationInstanceWorkflowService mcpIntegrationInstanceWorkflowService, McpServerService mcpServerService,
        PrincipalJobFacade principalJobFacade, TaskExecutionService taskExecutionService,
        ExternalInvocationRecorder externalInvocationRecorder, WorkflowService workflowService) {

        return new EmbeddedMcpToolFacade(
            clusterElementDefinitionFacade, clusterElementDefinitionService, componentDefinitionService,
            connectedUserMcpAutomationResolver, connectedUserService, connectionService, evaluator,
            integrationInstanceConfigurationService, integrationInstanceConfigurationWorkflowService,
            integrationInstanceService, integrationInstanceWorkflowService, integrationService, jobCompletionAwaiter,
            jwtTokenService, mcpAutomationProjectConfigurationWorkflowService, mcpComponentService,
            mcpConnectedUserProjectWorkflowService, mcpIntegrationComponentService,
            mcpIntegrationInstanceConfigurationWorkflowService,
            mcpIntegrationInstanceToolService, mcpIntegrationInstanceWorkflowService, mcpServerService,
            principalJobFacade, applicationProperties.getPublicUrl(), taskExecutionService, durableTaskFileStorage,
            externalInvocationRecorder,
            workflowService);
    }

    @Bean
    FilterableMcpAsyncServer embeddedMcpAsyncServer(
        McpAutomationProjectConfigurationService mcpAutomationProjectConfigurationService,
        McpComponentService mcpComponentService,
        McpIntegrationInstanceConfigurationService mcpIntegrationInstanceConfigurationService,
        McpServerService mcpServerService, McpToolService mcpToolService,
        EmbeddedMcpToolFacade embeddedMcpToolFacade) {

        return new FilterableMcpServerBuilder(embeddedWebMvcStreamableHttpServerTransportProvider())
            .serverInfo("embedded-mcp-server", "1.0.0")
            .capabilities(
                McpSchema.ServerCapabilities.builder()
                    .resources(false, true)
                    .tools(true)
                    .prompts(true)
                    .logging()
                    .build())
            .toolFilter((exchange) -> {
                List<ToolCallback> toolCallbacks = new ArrayList<>();

                McpTransportContext mcpTransportContext = exchange.transportContext();

                String externalUserId = (String) mcpTransportContext.get(EXTERNAL_USER_ID);
                Environment environment = getEnvironment(
                    (String) mcpTransportContext.get(ENVIRONMENT));
                McpServer mcpServer = mcpServerService.getMcpServer((String) mcpTransportContext.get(SECRET_KEY));

                TenantKey tenantKey = TenantKey.parse(mcpServer.getSecretKey());

                String tenantId = tenantKey.getTenantId();

                Authentication authentication = (Authentication) mcpTransportContext.get(AUTHENTICATION);

                mcpComponentService.getMcpServerMcpComponents(mcpServer.getId())
                    .stream()
                    .flatMap(
                        mcpComponent -> CollectionUtils.stream(
                            mcpToolService.getMcpComponentMcpTools(mcpComponent.getId())))
                    .forEach(mcpTool -> {
                        var callback = embeddedMcpToolFacade.getFunctionToolCallback(
                            mcpTool, externalUserId, environment, tenantId, authentication);

                        if (callback != null) {
                            toolCallbacks.add(callback);
                        }
                    });

                mcpIntegrationInstanceConfigurationService
                    .getMcpServerMcpIntegrationInstanceConfigurations(mcpServer.getId())
                    .stream()
                    .flatMap(mcpIntegrationInstanceConfiguration -> CollectionUtils.stream(
                        embeddedMcpToolFacade.getFunctionToolCallbacks(
                            mcpIntegrationInstanceConfiguration, externalUserId, environment, tenantId,
                            authentication)))
                    .forEach(toolCallbacks::add);

                mcpAutomationProjectConfigurationService
                    .getMcpServerMcpAutomationProjectConfigurations(mcpServer.getId())
                    .stream()
                    .flatMap(mcpAutomationProjectConfiguration -> CollectionUtils.stream(
                        embeddedMcpToolFacade.getAutomationToolCallbacks(
                            mcpAutomationProjectConfiguration, externalUserId, environment, tenantId,
                            authentication)))
                    .forEach(toolCallbacks::add);

                return addConnectAnotherAccountTool(
                    toolCallbacks,
                    integrationIds -> embeddedMcpToolFacade.getConnectAnotherAccountToolCallback(
                        mcpServer.getId(), integrationIds, externalUserId, environment, tenantId, authentication))
                            .stream()
                            .map(EmbeddedMcpServerConfiguration::toAsyncToolSpecification)
                            .toList();
            })
            .build();
    }

    @Bean
    EmbeddedMcpProtectedResource embeddedMcpProtectedResource(
        ApplicationProperties applicationProperties, McpServerService mcpServerService,
        TrustedLoginService trustedLoginService) {

        return new EmbeddedMcpProtectedResource(
            mcpServerService, applicationProperties.getPublicUrl(), trustedLoginService);
    }

    @Bean
    SecurityConfigurerContributor embeddedMcpServerSecurityConfigurerContributor(
        ApplicationProperties applicationProperties, ConnectedUserService connectedUserService,
        EmbeddedMcpProtectedResource embeddedMcpProtectedResource, EnvironmentService environmentService,
        McpServerService mcpServerService, SigningKeyService signingKeyService,
        TrustedLoginService trustedLoginService) {

        List<String> allowedHosts = applicationProperties.getOauth2()
            .getDiscovery()
            .getAllowedPrivateHosts();

        TrustedLoginAuthenticator trustedLoginAuthenticator = new TrustedLoginAuthenticator(
            mcpServerService, applicationProperties.getPublicUrl(),
            new TrustedLoginJwtDecoder(Set.copyOf(allowedHosts)), trustedLoginService);

        return new SecurityConfigurerContributor() {

            @Override
            @SuppressWarnings("unchecked")
            public <T extends AbstractHttpConfigurer<T, B>, B extends HttpSecurityBuilder<B>> T
                getSecurityConfigurerAdapter() {

                return (T) new EmbeddedMcpServerSecurityConfigurer(
                    connectedUserService, embeddedMcpProtectedResource, environmentService, mcpServerService,
                    signingKeyService, trustedLoginAuthenticator);
            }
        };
    }

    static McpTransportContext createMcpTransportContext(String secretKey, @Nullable String environment) {
        Map<String, Object> context = new HashMap<>();

        context.put(SECRET_KEY, secretKey);

        SecurityContext securityContext = SecurityContextHolder.getContext();

        Authentication authentication = securityContext.getAuthentication();

        if (authentication instanceof EmbeddedMcpServerApiKeyAuthenticationToken token) {
            Environment authenticatedEnvironment = Environment.values()[(int) token.environmentId()];

            context.put(ENVIRONMENT, authenticatedEnvironment.name());
        } else if (environment != null) {
            context.put(ENVIRONMENT, environment);
        }

        if (!(authentication instanceof McpAnonymousAuthenticationToken)) {
            context.put(EXTERNAL_USER_ID, SecurityUtils.getCurrentUserLogin());
        }

        // The tool callbacks run on a pooled worker that does not inherit the request's security context, so they get
        // the principal from here and act as that connected user rather than as nobody.
        if (authentication != null) {
            context.put(AUTHENTICATION, authentication);
        }

        return McpTransportContext.create(context);
    }

    static List<ToolCallback> addConnectAnotherAccountTool(
        List<ToolCallback> toolCallbacks, Function<Set<Long>, @Nullable ToolCallback> toolCallbackFunction) {

        Set<Long> integrationIds = toolCallbacks.stream()
            .filter(EmbeddedMcpToolCallback.class::isInstance)
            .map(EmbeddedMcpToolCallback.class::cast)
            .map(EmbeddedMcpToolCallback::meta)
            .map(meta -> meta.get(EmbeddedMcpToolCallback.INTEGRATION_ID_META_KEY))
            .filter(Long.class::isInstance)
            .map(Long.class::cast)
            .collect(Collectors.toSet());

        if (integrationIds.isEmpty()) {
            return toolCallbacks;
        }

        ToolCallback connectAnotherAccountToolCallback = toolCallbackFunction.apply(integrationIds);

        if (connectAnotherAccountToolCallback == null) {
            return toolCallbacks;
        }

        String name = getName(connectAnotherAccountToolCallback);

        if (toolCallbacks.stream()
            .map(EmbeddedMcpServerConfiguration::getName)
            .anyMatch(name::equals)) {

            return toolCallbacks;
        }

        List<ToolCallback> extendedToolCallbacks = new ArrayList<>(toolCallbacks);

        extendedToolCallbacks.add(connectAnotherAccountToolCallback);

        return extendedToolCallbacks;
    }

    private static String getName(ToolCallback toolCallback) {
        ToolDefinition toolDefinition = toolCallback.getToolDefinition();

        return toolDefinition.name();
    }

    static McpServerFeatures.AsyncToolSpecification toAsyncToolSpecification(ToolCallback toolCallback) {
        McpServerFeatures.AsyncToolSpecification toolSpecification = McpToolUtils.toAsyncToolSpecification(
            toolCallback);

        if (!(toolCallback instanceof EmbeddedMcpToolCallback embeddedMcpToolCallback)) {
            return toolSpecification;
        }

        McpSchema.Tool tool = toolSpecification.tool();

        McpSchema.Tool toolWithMeta = McpSchema.Tool.builder()
            .name(tool.name())
            .title(tool.title())
            .description(tool.description())
            .inputSchema(tool.inputSchema())
            .outputSchema(tool.outputSchema())
            .annotations(tool.annotations())
            .icons(tool.icons())
            .meta(embeddedMcpToolCallback.meta())
            .build();

        return new McpServerFeatures.AsyncToolSpecification(toolWithMeta, toolSpecification.callHandler());
    }

    private Environment getEnvironment(String environment) {
        if (StringUtils.isNotBlank(environment)) {
            try {
                return Environment.valueOf(environment.toUpperCase());
            } catch (IllegalArgumentException illegalArgumentException) {
                return Environment.PRODUCTION;
            }
        }

        return Environment.PRODUCTION;
    }
}
