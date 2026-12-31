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

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.domain.SuspendedJobs;
import com.bytechef.atlas.execution.dto.JobParametersDTO;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.atlas.execution.service.TaskExecutionService;
import com.bytechef.atlas.file.storage.TaskFileStorage;
import com.bytechef.automation.ai.mcp.domain.McpProject;
import com.bytechef.automation.ai.mcp.domain.McpProjectWorkflow;
import com.bytechef.automation.ai.mcp.server.exception.McpServerErrorType;
import com.bytechef.automation.ai.mcp.service.McpProjectService;
import com.bytechef.automation.ai.mcp.service.McpProjectWorkflowService;
import com.bytechef.automation.ai.mcp.service.WorkspaceMcpServerService;
import com.bytechef.automation.ai.mcp.util.McpWorkflowUtils;
import com.bytechef.automation.configuration.domain.ProjectDeploymentWorkflow;
import com.bytechef.automation.configuration.security.AutomationAuthorizationContext;
import com.bytechef.automation.configuration.service.ProjectDeploymentWorkflowService;
import com.bytechef.commons.util.ConvertUtils;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.commons.util.MapUtils;
import com.bytechef.component.definition.ActionDefinition;
import com.bytechef.evaluator.Evaluator;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.ai.tool.FromAiResult;
import com.bytechef.platform.ai.tool.ToolOptionsResolver;
import com.bytechef.platform.ai.tool.facade.AbstractToolFacade;
import com.bytechef.platform.ai.tool.util.FromAiInputSchemaUtils;
import com.bytechef.platform.ai.tool.util.ToolNameUtils;
import com.bytechef.platform.ai.tool.util.ToolParameterDefaultsUtils;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.component.definition.SuspendUtils;
import com.bytechef.platform.component.definition.ai.agent.McpRemoteTool;
import com.bytechef.platform.component.domain.ClusterElementDefinition;
import com.bytechef.platform.component.facade.ClusterElementDefinitionFacade;
import com.bytechef.platform.component.rule.ComponentRuleEnforcer;
import com.bytechef.platform.component.rule.ComponentRuleEnforcer.Decision;
import com.bytechef.platform.component.rule.ComponentRuleEnforcer.ToolCall;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.component.util.ComponentRuleEnforcerUtils;
import com.bytechef.platform.component.visibility.exception.ComponentDisabledException;
import com.bytechef.platform.configuration.domain.WorkflowTrigger;
import com.bytechef.platform.connection.domain.Connection;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.constant.JobInputConstants;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.external.invocation.ExternalInvocationEvent;
import com.bytechef.platform.external.invocation.ExternalInvocationKind;
import com.bytechef.platform.external.invocation.ExternalInvocationRecorder;
import com.bytechef.platform.external.invocation.ExternalInvocationSource;
import com.bytechef.platform.external.invocation.ExternalInvocationStatus;
import com.bytechef.platform.external.invocation.WorkflowToolRunResult;
import com.bytechef.platform.mcp.domain.McpComponent;
import com.bytechef.platform.mcp.domain.McpServer;
import com.bytechef.platform.mcp.domain.McpTool;
import com.bytechef.platform.mcp.facade.McpToolNameResolver;
import com.bytechef.platform.mcp.service.McpComponentService;
import com.bytechef.platform.mcp.service.McpServerService;
import com.bytechef.platform.mcp.service.McpToolService;
import com.bytechef.platform.workflow.execution.JobCompletionAwaiter;
import com.bytechef.platform.workflow.execution.JobExecutionErrors;
import com.bytechef.platform.workflow.execution.JobStartSource;
import com.bytechef.platform.workflow.execution.JobSuspends;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade;
import com.bytechef.platform.workflow.execution.facade.PrincipalJobFacade;
import com.bytechef.platform.workflow.execution.token.ApprovalFormUrls;
import com.bytechef.platform.workflow.execution.token.ApprovalTokens;
import com.bytechef.tenant.TenantContext;
import com.bytechef.tenant.util.TenantCacheKeyUtils;
import com.github.benmanes.caffeine.cache.AsyncLoadingCache;
import com.github.benmanes.caffeine.cache.CacheLoader;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.Expiry;
import com.github.benmanes.caffeine.cache.Ticker;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import io.modelcontextprotocol.json.McpJsonDefaults;
import io.modelcontextprotocol.json.McpJsonMapper;
import io.modelcontextprotocol.server.McpServerFeatures;
import io.modelcontextprotocol.spec.McpSchema;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Function;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.mcp.McpToolUtils;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.function.FunctionToolCallback;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.concurrent.DelegatingSecurityContextCallable;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

/**
 * @author Matija Petanjek
 */
public class AutomationMcpToolFacade extends AbstractToolFacade implements McpToolNameResolver {

    private static final Logger log = LoggerFactory.getLogger(AutomationMcpToolFacade.class);

    private static final String APPROVAL_REQUIRED_STATUS = "approval_required";
    private static final String NON_SUSPENDABLE_APPROVAL_REASON =
        "an MCP server tool call cannot pause for an approval. Ask an administrator to change the rule, or run the " +
            "tool from a workflow agent instead.";
    private static final long RESUME_POLL_INTERVAL_MILLIS = 500;

    static final Duration REMOTE_TOOLS_EXPIRE_AFTER_ACCESS = Duration.ofHours(1);
    static final Duration REMOTE_TOOLS_FAILED_LOAD_RETRY_DELAY = Duration.ofMinutes(1);
    static final long REMOTE_TOOLS_MAXIMUM_SIZE = 10_000;
    static final Duration REMOTE_TOOLS_REFRESH_INTERVAL = Duration.ofMinutes(5);

    private final ClusterElementDefinitionFacade clusterElementDefinitionFacade;
    private final ClusterElementDefinitionService clusterElementDefinitionService;
    private final List<ComponentRuleEnforcer> componentRuleEnforcers;
    private final ConnectionService connectionService;
    private final ObjectProvider<ApprovalTokens> approvalTokensObjectProvider;
    private final JobCompletionAwaiter jobCompletionAwaiter;
    private final JobResumeFacade jobResumeFacade;
    private final JobService jobService;
    private final @Nullable String publicUrl;
    private final McpComponentService mcpComponentService;
    private final McpProjectService mcpProjectService;
    private final McpProjectWorkflowService mcpProjectWorkflowService;
    private final McpServerService mcpServerService;
    private final McpToolService mcpToolService;
    private final PrincipalJobFacade principalJobFacade;
    private final ProjectDeploymentWorkflowService projectDeploymentWorkflowService;
    private final AsyncLoadingCache<RemoteToolsKey, RemoteTools> remoteToolsCache;
    private final TaskExecutionService taskExecutionService;
    private final TaskFileStorage taskFileStorage;
    private final ExternalInvocationRecorder externalInvocationRecorder;
    private final ToolOptionsResolver toolOptionsResolver;
    private final WorkflowService workflowService;
    private final WorkspaceMcpServerService workspaceMcpServerService;

    @SuppressFBWarnings("EI")
    public AutomationMcpToolFacade(
        ObjectProvider<ApprovalTokens> approvalTokensObjectProvider,
        ClusterElementDefinitionFacade clusterElementDefinitionFacade,
        ClusterElementDefinitionService clusterElementDefinitionService, ConnectionService connectionService,
        Evaluator evaluator, JobCompletionAwaiter jobCompletionAwaiter, JobResumeFacade jobResumeFacade,
        JobService jobService,
        McpComponentService mcpComponentService, McpProjectService mcpProjectService,
        McpProjectWorkflowService mcpProjectWorkflowService, McpServerService mcpServerService,
        McpToolService mcpToolService, PrincipalJobFacade principalJobFacade,
        ProjectDeploymentWorkflowService projectDeploymentWorkflowService,
        @Nullable String publicUrl, TaskExecutionService taskExecutionService, TaskFileStorage taskFileStorage,
        ExternalInvocationRecorder externalInvocationRecorder, WorkflowService workflowService,
        WorkspaceMcpServerService workspaceMcpServerService, Executor remoteToolsExecutor,
        List<ComponentRuleEnforcer> componentRuleEnforcers) {

        super(evaluator);

        this.approvalTokensObjectProvider = approvalTokensObjectProvider;
        this.clusterElementDefinitionFacade = clusterElementDefinitionFacade;
        this.clusterElementDefinitionService = clusterElementDefinitionService;
        this.componentRuleEnforcers = List.copyOf(componentRuleEnforcers);
        this.connectionService = connectionService;
        this.jobCompletionAwaiter = jobCompletionAwaiter;
        this.jobResumeFacade = jobResumeFacade;
        this.jobService = jobService;
        this.publicUrl = publicUrl;
        this.mcpComponentService = mcpComponentService;
        this.mcpProjectService = mcpProjectService;
        this.mcpProjectWorkflowService = mcpProjectWorkflowService;
        this.mcpServerService = mcpServerService;
        this.mcpToolService = mcpToolService;
        this.principalJobFacade = principalJobFacade;
        this.projectDeploymentWorkflowService = projectDeploymentWorkflowService;
        this.remoteToolsCache =
            buildRemoteToolsCache(remoteToolsExecutor, Ticker.systemTicker(), this::listRemoteTools);
        this.taskExecutionService = taskExecutionService;
        this.taskFileStorage = taskFileStorage;
        this.externalInvocationRecorder = externalInvocationRecorder;
        this.toolOptionsResolver = new ToolOptionsResolver(clusterElementDefinitionFacade);
        this.workflowService = workflowService;
        this.workspaceMcpServerService = workspaceMcpServerService;
    }

    public FunctionToolCallback<Map<String, Object>, Object> getFunctionToolCallback(McpTool mcpTool) {
        McpComponent mcpComponent = mcpComponentService.getMcpComponent(mcpTool.getMcpComponentId());

        ClusterElementDefinition clusterElementDefinition =
            clusterElementDefinitionService.getClusterElementDefinition(
                mcpComponent.getComponentName(), mcpComponent.getComponentVersion(), mcpTool.getName());

        return getFunctionToolCallback(mcpTool, mcpComponent, clusterElementDefinition);
    }

    public List<McpServerFeatures.AsyncToolSpecification> getToolSpecifications(McpTool mcpTool) {
        McpComponent mcpComponent = mcpComponentService.getMcpComponent(mcpTool.getMcpComponentId());

        ClusterElementDefinition clusterElementDefinition =
            clusterElementDefinitionService.getClusterElementDefinition(
                mcpComponent.getComponentName(), mcpComponent.getComponentVersion(), mcpTool.getName());

        if (clusterElementDefinition.isMcpToolsProvider()) {
            return getRemoteToolSpecifications(mcpTool, mcpComponent);
        }

        return List.of(
            McpToolUtils.toAsyncToolSpecification(
                getFunctionToolCallback(mcpTool, mcpComponent, clusterElementDefinition)));
    }

    @Override
    public List<ResolvedToolName> resolveToolNames(McpComponent mcpComponent, List<McpTool> mcpTools) {
        List<ResolvedToolName> resolvedToolNames = new ArrayList<>();

        for (McpTool mcpTool : mcpTools) {
            ClusterElementDefinition clusterElementDefinition =
                clusterElementDefinitionService.getClusterElementDefinition(
                    mcpComponent.getComponentName(), mcpComponent.getComponentVersion(), mcpTool.getName());

            if (clusterElementDefinition.isMcpToolsProvider()) {
                List<McpRemoteTool> mcpRemoteTools = mcpTool.getId() == null
                    ? listMcpRemoteTools(mcpComponent, mcpTool) : getCachedMcpRemoteTools(mcpTool, mcpComponent);

                for (McpRemoteTool mcpRemoteTool : mcpRemoteTools) {
                    resolvedToolNames.add(new ResolvedToolName(mcpRemoteTool.name(), false));
                }

                continue;
            }

            String toolName = getToolName(
                clusterElementDefinition.getComponentName(), clusterElementDefinition.getName(),
                mcpTool.getParameters());

            resolvedToolNames.add(new ResolvedToolName(toolName, true));
        }

        return resolvedToolNames;
    }

    private List<McpRemoteTool> getCachedMcpRemoteTools(McpTool mcpTool, McpComponent mcpComponent) {
        long mcpToolId = Objects.requireNonNull(mcpTool.getId());
        int componentVersion = mcpComponent.getComponentVersion();
        Long connectionId = mcpComponent.getConnectionId();

        RemoteToolsKey remoteToolsKey = new RemoteToolsKey(
            TenantCacheKeyUtils.getKey(
                mcpToolId, mcpTool.getVersion(), mcpComponent.getId(), mcpComponent.getVersion(), componentVersion,
                connectionId, getConnectionVersion(connectionId)),
            TenantContext.getCurrentTenantId(), mcpToolId, mcpComponent.getComponentName(), componentVersion,
            mcpTool.getName(), mcpTool.getParameters(), connectionId);

        CompletableFuture<RemoteTools> remoteToolsFuture = remoteToolsCache.get(remoteToolsKey);

        RemoteTools remoteTools = remoteToolsFuture.join();

        return remoteTools.mcpRemoteTools();
    }

    private List<McpRemoteTool> listMcpRemoteTools(McpComponent mcpComponent, McpTool mcpTool) {
        try {
            return clusterElementDefinitionFacade.listMcpTools(
                mcpComponent.getComponentName(), mcpComponent.getComponentVersion(), mcpTool.getName(),
                mcpTool.getParameters(), mcpComponent.getConnectionId());
        } catch (ComponentDisabledException componentDisabledException) {
            log.debug("MCP tool {} offers no tools: {}", mcpTool.getId(), componentDisabledException.getMessage());

            return List.of();
        } catch (RuntimeException runtimeException) {
            log.warn(
                "Skipping the tool name check of MCP tool {} ({}/{}): its remote tools could not be listed: {}",
                mcpTool.getId(), mcpComponent.getComponentName(), mcpTool.getName(), runtimeException.getMessage(),
                runtimeException);

            return List.of();
        }
    }

    private FunctionToolCallback<Map<String, Object>, Object> getFunctionToolCallback(
        McpTool mcpTool, McpComponent mcpComponent, ClusterElementDefinition clusterElementDefinition) {

        List<FromAiResult> fromAiResults = applyRuntimeOptions(
            extractFromAiResults(mcpTool.getParameters()), mcpTool.getParameters(),
            clusterElementDefinition.getProperties(),
            property -> toolOptionsResolver.resolveOptions(
                clusterElementDefinition.getComponentName(), clusterElementDefinition.getComponentVersion(),
                clusterElementDefinition.getName(), property, mcpTool.getParameters(),
                mcpComponent.getConnectionId()));

        String toolName = getToolName(
            clusterElementDefinition.getComponentName(), clusterElementDefinition.getName(), mcpTool.getParameters());

        FunctionToolCallback.Builder<Map<String, Object>, Object> builder = FunctionToolCallback
            .builder(
                toolName,
                getClusterElementToolCallbackFunction(
                    toolName, clusterElementDefinition.getComponentName(),
                    clusterElementDefinition.getComponentVersion(), clusterElementDefinition.getName(),
                    mcpTool.getParameters(),
                    ToolParameterDefaultsUtils.collectPropertyDefaults(clusterElementDefinition.getProperties()),
                    mcpComponent.getConnectionId(), mcpComponent.getMcpServerId(),
                    Objects.requireNonNull(mcpTool.getId())))
            .inputType(Map.class)
            .inputSchema(FromAiInputSchemaUtils.generateInputSchema(fromAiResults));

        String toolDescription = getToolDescription(mcpTool.getParameters(), null);

        if (toolDescription == null) {
            toolDescription = clusterElementDefinition.getDescription();
        }

        if (toolDescription != null) {
            builder.description(toolDescription);
        }

        return builder.build();
    }

    public List<ToolCallback> getFunctionToolCallbacks(McpProject mcpProject) {
        List<ToolCallback> toolCallbacks = new ArrayList<>();

        for (McpProjectWorkflow mcpProjectWorkflow : mcpProjectWorkflowService.getMcpProjectMcpProjectWorkflows(
            mcpProject.getId())) {

            if (!mcpProjectWorkflow.isEnabled()) {
                continue;
            }

            ProjectDeploymentWorkflow projectDeploymentWorkflow =
                projectDeploymentWorkflowService.getProjectDeploymentWorkflow(
                    mcpProjectWorkflow.getProjectDeploymentWorkflowId());

            if (!projectDeploymentWorkflow.isEnabled()) {
                continue;
            }

            Workflow workflow = workflowService.getWorkflow(projectDeploymentWorkflow.getWorkflowId());

            WorkflowTrigger trigger = McpWorkflowUtils.getCallableTrigger(workflow);

            if (trigger == null) {
                continue;
            }

            Map<String, ?> workflowParameters = mcpProjectWorkflow.getParameters();

            String toolName = ToolNameUtils.getWorkflowToolName(workflowParameters, workflow.getLabel());

            if (toolName == null) {
                log.warn(
                    "Skipping workflow {} on MCP server {}: tool mapping is not completed (missing toolName)",
                    projectDeploymentWorkflow.getWorkflowId(), mcpProject.getMcpServerId());

                continue;
            }

            List<FromAiResult> fromAiResults = extractFromAiResults(workflowParameters);

            FunctionToolCallback.Builder<Map<String, Object>, Object> builder = FunctionToolCallback
                .builder(
                    toolName,
                    getWorkflowToolCallbackFunction(
                        toolName, projectDeploymentWorkflow, trigger.getName(), workflowParameters,
                        ToolParameterDefaultsUtils.collectTriggerInputDefaults(trigger.getParameters()),
                        mcpProject.getMcpServerId()))
                .inputType(Map.class)
                .inputSchema(FromAiInputSchemaUtils.generateInputSchema(fromAiResults));

            String description = getToolDescription(workflowParameters, null);

            if (description == null) {
                description = workflow.getDescription();
            }

            if (description != null) {
                builder.description(description);
            }

            toolCallbacks.add(builder.build());
        }

        return toolCallbacks;
    }

    private List<McpServerFeatures.AsyncToolSpecification> getRemoteToolSpecifications(
        McpTool mcpTool, McpComponent mcpComponent) {

        long mcpToolId = Objects.requireNonNull(mcpTool.getId());
        String componentName = mcpComponent.getComponentName();
        int componentVersion = mcpComponent.getComponentVersion();
        String clusterElementName = mcpTool.getName();
        Long connectionId = mcpComponent.getConnectionId();
        Map<String, ?> parameters = mcpTool.getParameters();

        List<McpRemoteTool> mcpRemoteTools = getCachedMcpRemoteTools(mcpTool, mcpComponent);

        long mcpServerId = mcpComponent.getMcpServerId();
        Long workspaceId = workspaceMcpServerService.fetchMcpServerWorkspaceId(mcpServerId)
            .orElse(null);

        return mcpRemoteTools.stream()
            .map(mcpRemoteTool -> McpServerFeatures.AsyncToolSpecification.builder()
                .tool(toTool(mcpRemoteTool))
                .callHandler((exchange, callToolRequest) -> {
                    String tenantId = TenantContext.getCurrentTenantId();

                    Callable<McpSchema.CallToolResult> remoteToolCall = new DelegatingSecurityContextCallable<>(
                        () -> TenantContext.callWithTenantId(
                            tenantId,
                            () -> callRemoteTool(
                                mcpRemoteTool.name(), callToolRequest.arguments(), componentName, componentVersion,
                                clusterElementName, parameters, connectionId, mcpServerId, mcpToolId, workspaceId)));

                    return Mono.fromCallable(remoteToolCall)
                        .subscribeOn(Schedulers.boundedElastic());
                })
                .build())
            .toList();
    }

    private McpSchema.CallToolResult callRemoteTool(
        String toolName, @Nullable Map<String, Object> arguments, String componentName, int componentVersion,
        String clusterElementName, Map<String, ?> parameters, @Nullable Long connectionId, long mcpServerId,
        long mcpToolId, @Nullable Long workspaceId) {

        try {
            McpServer mcpServer = readMcpServerConfiguration(() -> mcpServerService.getMcpServer(mcpServerId));

            if (!mcpServer.isEnabled()) {
                throw new ConfigurationException("MCP server is disabled", McpServerErrorType.MCP_SERVER_DISABLED);
            }

            boolean toolEnabled = readMcpServerConfiguration(() -> mcpToolService.fetchMcpTool(mcpToolId))
                .map(McpTool::isEnabled)
                .orElse(false);

            if (!toolEnabled) {
                throw new ConfigurationException("MCP tool is disabled", McpServerErrorType.MCP_TOOL_DISABLED);
            }

            Map<String, Object> remoteArguments = arguments == null ? Map.of() : arguments;

            ToolCall toolCall = new ToolCall(
                componentName, clusterElementName, toolName, remoteArguments, connectionId, null, null, null, null,
                PlatformType.AUTOMATION, null, workspaceId);

            Decision decision = ComponentRuleEnforcerUtils.enforceBeforeCall(componentRuleEnforcers, toolCall);

            Optional<Map<String, Object>> denialOptional = ComponentRuleEnforcerUtils.fetchNonSuspendableDenial(
                decision, NON_SUSPENDABLE_APPROVAL_REASON);

            if (denialOptional.isPresent()) {
                return McpSchema.CallToolResult.builder()
                    .textContent(List.of(JsonUtils.write(denialOptional.get())))
                    .isError(true)
                    .build();
            }

            ExternalInvocationEvent.Builder eventBuilder = ExternalInvocationEvent
                .builder(
                    PlatformType.AUTOMATION, ExternalInvocationSource.MCP_SERVER, ExternalInvocationKind.COMPONENT,
                    toolName)
                .componentName(componentName)
                .componentVersion(componentVersion)
                .operationName(clusterElementName)
                .connectionId(connectionId)
                .environment(Math.toIntExact(mcpServer.getEnvironmentId()))
                .mcpServerId(mcpServerId)
                .workspaceId(workspaceId);

            McpJsonMapper mcpJsonMapper = McpJsonDefaults.getMapper();

            McpSchema.CallToolResult callToolResult = externalInvocationRecorder.record(
                eventBuilder,
                () -> mcpJsonMapper.convertValue(
                    clusterElementDefinitionFacade.callMcpTool(
                        componentName, componentVersion, clusterElementName, parameters, connectionId, toolName,
                        remoteArguments),
                    McpSchema.CallToolResult.class),
                result -> {
                    if (!Boolean.TRUE.equals(result.isError())) {
                        return ExternalInvocationStatus.SUCCESS;
                    }

                    eventBuilder.errorMessage(getFirstTextContent(result));

                    return ExternalInvocationStatus.ERROR;
                });

            ComponentRuleEnforcerUtils.recordAfterCall(componentRuleEnforcers, toolCall, callToolResult);

            return callToolResult;
        } catch (RuntimeException exception) {
            String message = exception.getMessage();

            if (message == null) {
                Class<?> exceptionClass = exception.getClass();

                message = exceptionClass.getName();
            }

            return McpSchema.CallToolResult.builder()
                .textContent(List.of(message))
                .isError(true)
                .build();
        }
    }

    private @Nullable Integer getConnectionVersion(@Nullable Long connectionId) {
        if (connectionId == null) {
            return null;
        }

        return connectionService.fetchConnection(connectionId)
            .map(Connection::getVersion)
            .orElse(null);
    }

    private static @Nullable String getFirstTextContent(McpSchema.CallToolResult callToolResult) {
        List<McpSchema.Content> contents = callToolResult.content();

        if (contents == null) {
            return null;
        }

        return contents.stream()
            .filter(content -> content instanceof McpSchema.TextContent)
            .map(content -> ((McpSchema.TextContent) content).text())
            .findFirst()
            .orElse(null);
    }

    private static McpSchema.Tool toTool(McpRemoteTool mcpRemoteTool) {
        Map<String, Object> annotations = mcpRemoteTool.annotations();

        McpSchema.ToolAnnotations toolAnnotations = null;

        if (annotations != null) {
            McpJsonMapper mcpJsonMapper = McpJsonDefaults.getMapper();

            toolAnnotations = mcpJsonMapper.convertValue(annotations, McpSchema.ToolAnnotations.class);
        }

        return McpSchema.Tool.builder(mcpRemoteTool.name(), mcpRemoteTool.inputSchema())
            .title(mcpRemoteTool.title())
            .description(mcpRemoteTool.description())
            .outputSchema(mcpRemoteTool.outputSchema())
            .annotations(toolAnnotations)
            .build();
    }

    private Function<Map<String, Object>, Object> getClusterElementToolCallbackFunction(
        String toolName, String componentName, int componentVersion, String clusterElementName,
        Map<String, ?> parameters, Map<String, Object> propertyDefaults, @Nullable Long connectionId,
        long mcpServerId, long mcpToolId) {

        Long workspaceId = workspaceMcpServerService.fetchMcpServerWorkspaceId(mcpServerId)
            .orElse(null);

        return request -> {
            McpServer mcpServer = readMcpServerConfiguration(() -> mcpServerService.getMcpServer(mcpServerId));

            if (!mcpServer.isEnabled()) {
                throw new ConfigurationException("MCP server is disabled", McpServerErrorType.MCP_SERVER_DISABLED);
            }

            boolean toolEnabled = readMcpServerConfiguration(() -> mcpToolService.fetchMcpTool(mcpToolId))
                .map(McpTool::isEnabled)
                .orElse(false);

            if (!toolEnabled) {
                throw new ConfigurationException("MCP tool is disabled", McpServerErrorType.MCP_TOOL_DISABLED);
            }

            Map<String, Object> resolvedParameters = new HashMap<>();

            for (Map.Entry<String, ?> entry : parameters.entrySet()) {
                resolvedParameters.put(entry.getKey(), resolveParameterValue(entry.getValue(), request));
            }

            Map<String, Object> inputParameters = ToolParameterDefaultsUtils.mergeParameters(
                ToolParameterDefaultsUtils.removeClearedDefaults(propertyDefaults, parameters),
                MapUtils.concat(request, resolvedParameters));

            ToolCall toolCall = new ToolCall(
                componentName, clusterElementName, toolName, inputParameters, connectionId, null, null, null, null,
                PlatformType.AUTOMATION, null, workspaceId);

            Decision decision = ComponentRuleEnforcerUtils.enforceBeforeCall(componentRuleEnforcers, toolCall);

            Optional<Map<String, Object>> denialOptional = ComponentRuleEnforcerUtils.fetchNonSuspendableDenial(
                decision, NON_SUSPENDABLE_APPROVAL_REASON);

            if (denialOptional.isPresent()) {
                return denialOptional.get();
            }

            Object result = externalInvocationRecorder.record(
                ExternalInvocationEvent
                    .builder(PlatformType.AUTOMATION, ExternalInvocationSource.MCP_SERVER,
                        ExternalInvocationKind.COMPONENT,
                        toolName)
                    .componentName(componentName)
                    .componentVersion(componentVersion)
                    .operationName(clusterElementName)
                    .connectionId(connectionId)
                    .environment(Math.toIntExact(mcpServer.getEnvironmentId()))
                    .mcpServerId(mcpServerId)
                    .workspaceId(workspaceId),
                () -> clusterElementDefinitionFacade.executeTool(
                    componentName, componentVersion, clusterElementName, inputParameters, connectionId,
                    mcpServer.getEnvironmentId(), PlatformType.AUTOMATION));

            ComponentRuleEnforcerUtils.recordAfterCall(componentRuleEnforcers, toolCall, result);

            return result;
        };
    }

    private Function<Map<String, Object>, Object> getWorkflowToolCallbackFunction(
        String toolName, ProjectDeploymentWorkflow projectDeploymentWorkflow, String triggerName,
        Map<String, ?> workflowParameters, Map<String, Object> triggerInputDefaults, long mcpServerId) {

        Long workspaceId = workspaceMcpServerService.fetchMcpServerWorkspaceId(mcpServerId)
            .orElse(null);
        long projectDeploymentWorkflowId = Objects.requireNonNull(projectDeploymentWorkflow.getId());

        return inputParameters -> {
            McpServer mcpServer = readMcpServerConfiguration(() -> mcpServerService.getMcpServer(mcpServerId));

            if (!mcpServer.isEnabled()) {
                throw new ConfigurationException("MCP server is disabled", McpServerErrorType.MCP_SERVER_DISABLED);
            }

            ProjectDeploymentWorkflow currentProjectDeploymentWorkflow =
                projectDeploymentWorkflowService.getProjectDeploymentWorkflow(projectDeploymentWorkflowId);

            if (!currentProjectDeploymentWorkflow.isEnabled()) {
                throw new ConfigurationException("MCP tool is disabled", McpServerErrorType.MCP_TOOL_DISABLED);
            }

            Map<String, Object> inputs = new HashMap<>(projectDeploymentWorkflow.getInputs());

            Map<String, Object> resolvedTriggerInputs = new HashMap<>();

            for (Map.Entry<String, ?> entry : workflowParameters.entrySet()) {
                resolvedTriggerInputs.put(entry.getKey(), resolveParameterValue(entry.getValue(), inputParameters));
            }

            resolvedTriggerInputs.putAll(inputParameters);

            if (!triggerInputDefaults.isEmpty()) {
                resolvedTriggerInputs = ToolParameterDefaultsUtils.mergeParameters(
                    ToolParameterDefaultsUtils.removeClearedDefaults(triggerInputDefaults, workflowParameters),
                    resolvedTriggerInputs);
            }

            inputs.put(triggerName, resolvedTriggerInputs);
            inputs.put(JobInputConstants.TRIGGER_NAME_INPUT, triggerName);

            ExternalInvocationEvent.Builder eventBuilder = ExternalInvocationEvent
                .builder(PlatformType.AUTOMATION, ExternalInvocationSource.MCP_SERVER,
                    ExternalInvocationKind.WORKFLOW,
                    toolName)
                .environment(Math.toIntExact(mcpServer.getEnvironmentId()))
                .mcpServerId(mcpServerId)
                .workspaceId(workspaceId);

            WorkflowToolRunResult workflowToolRunResult = externalInvocationRecorder.record(
                eventBuilder,
                () -> {
                    long jobId = principalJobFacade.createJob(
                        new JobParametersDTO(projectDeploymentWorkflow.getWorkflowId(), inputs),
                        projectDeploymentWorkflow.getProjectDeploymentId(), PlatformType.AUTOMATION,
                        JobStartSource.CALLER);

                    eventBuilder.jobId(jobId);

                    return getWorkflowRunResult(
                        jobCompletionAwaiter.await(jobId, JobCompletionAwaiter.DEFAULT_SYNC_TIMEOUT)
                            .join());
                },
                WorkflowToolRunResult::getExternalInvocationStatus);

            return workflowToolRunResult.result();
        };
    }

    private WorkflowToolRunResult getWorkflowRunResult(Job job) {
        if (isPausedOnApproval(job)) {
            return new WorkflowToolRunResult(
                WorkflowToolRunResult.Status.APPROVAL_REQUIRED, describePendingApproval(job));
        }

        if (isPausedOnWait(job)) {
            return new WorkflowToolRunResult(WorkflowToolRunResult.Status.PAUSED, describePendingWait(job));
        }

        JobExecutionErrors.checkForError(job, taskExecutionService);
        JobExecutionErrors.checkCompleted(job);

        if (job.getOutputs() == null) {
            return WorkflowToolRunResult.completed(null);
        }

        return WorkflowToolRunResult.completed(
            getCallableResponseOutput(job)
                .orElseGet(() -> taskFileStorage.readJobOutputs(job.getOutputs())));
    }

    private static boolean isPausedOnApproval(Job job) {
        return SuspendedJobs.isSuspended(job) && !JobSuspends.isWaitingWithoutApproval(job);
    }

    private static boolean isPausedOnWait(Job job) {
        return JobSuspends.isWaitingWithoutApproval(job);
    }

    private static Map<String, Object> describePendingWait(Job job) {
        Map<String, Object> result = new HashMap<>();

        result.put("status", "waiting");
        result.put(
            "message",
            JobSuspends.isSuspendedForQuestion(job)
                ? "The workflow run is paused until a person answers a question. It continues on its own after " +
                    "the answer, or when the question expires."
                : "The workflow run is paused at a wait step and continues on its own when the wait ends; no " +
                    "action is required.");

        if (job.getId() != null) {
            result.put("jobId", job.getId());
        }

        return result;
    }

    private Map<String, Object> describePendingApproval(Job job) {
        Object jobResumeId = job.getMetadata(MetadataConstants.JOB_RESUME_ID);

        String jobResumeIdString = jobResumeId == null ? null : jobResumeId.toString();
        ApprovalTokens approvalTokens = approvalTokensObjectProvider.getIfAvailable();

        Map<String, Object> result = new HashMap<>();

        result.put("status", APPROVAL_REQUIRED_STATUS);

        if (job.getId() != null) {
            result.put("jobId", job.getId());
        }

        if (isApprovalReviewerRequired(job)) {
            result.put("approverRequired", true);
            result.put(
                "message",
                "Approval required. An agent rule paused the workflow run until an identified approver decides: " +
                    "an administrator can approve it in ByteChef under Approval Tasks. A form or a link can only " +
                    "discard it.");

            return result;
        }

        String formUrl = ApprovalFormUrls
            .buildFormUrl(publicUrl, jobResumeIdString, approvalTokens, resolveApprovalExpiresAt(job))
            .orElse(null);

        result.put(
            "message",
            formUrl == null
                ? "Approval required — the workflow run is paused waiting for a human decision."
                : "Approval required — the workflow run is paused waiting for a human decision. " +
                    "Resolve it at: " + formUrl);

        if (formUrl != null) {
            result.put("formUrl", formUrl);
        }

        return result;
    }

    public Optional<String> resolvePendingApprovalResumeToken(long jobId) {
        Job job = jobService.fetchJob(jobId)
            .orElse(null);

        if (job == null || !isPausedOnApproval(job) || isApprovalReviewerRequired(job)) {
            return Optional.empty();
        }

        Object jobResumeId = Objects.requireNonNull(job.getMetadata(MetadataConstants.JOB_RESUME_ID));

        return ApprovalFormUrls.buildResumeToken(
            jobResumeId.toString(), approvalTokensObjectProvider.getIfAvailable(), resolveApprovalExpiresAt(job));
    }

    public boolean isJobWorkflowExposedByMcpServer(long jobId, long mcpServerId) {
        String workflowId = jobService.fetchJob(jobId)
            .map(Job::getWorkflowId)
            .orElse(null);

        if (workflowId == null) {
            return false;
        }

        List<McpProject> mcpProjects = readMcpServerConfiguration(
            () -> mcpProjectService.getMcpServerMcpProjects(mcpServerId));

        for (McpProject mcpProject : mcpProjects) {
            for (McpProjectWorkflow mcpProjectWorkflow : mcpProjectWorkflowService.getMcpProjectMcpProjectWorkflows(
                mcpProject.getId())) {

                try {
                    ProjectDeploymentWorkflow projectDeploymentWorkflow =
                        projectDeploymentWorkflowService.getProjectDeploymentWorkflow(
                            mcpProjectWorkflow.getProjectDeploymentWorkflowId());

                    if (workflowId.equals(projectDeploymentWorkflow.getWorkflowId())) {
                        return true;
                    }
                } catch (NoSuchElementException noSuchElementException) {
                    if (log.isDebugEnabled()) {
                        log.debug(
                            "Skipping unresolvable project-deployment-workflow {} while checking MCP exposure: {}",
                            mcpProjectWorkflow.getProjectDeploymentWorkflowId(), noSuchElementException.getMessage());
                    }
                } catch (RuntimeException runtimeException) {
                    log.warn(
                        "Skipping project-deployment-workflow {} while checking MCP exposure: {}",
                        mcpProjectWorkflow.getProjectDeploymentWorkflowId(), runtimeException.getMessage(),
                        runtimeException);
                }
            }
        }

        return false;
    }

    public Optional<String> resolvePendingApprovalFormUrl(long jobId) {
        Job job = jobService.fetchJob(jobId)
            .orElse(null);

        if (job == null || !isPausedOnApproval(job) || isApprovalReviewerRequired(job)) {
            return Optional.empty();
        }

        Object jobResumeId = Objects.requireNonNull(job.getMetadata(MetadataConstants.JOB_RESUME_ID));

        return ApprovalFormUrls.buildFormUrl(
            publicUrl, jobResumeId.toString(), approvalTokensObjectProvider.getIfAvailable(),
            resolveApprovalExpiresAt(job));
    }

    private boolean isApprovalReviewerRequired(Job job) {
        Object taskExecutionResumeId = job.getMetadata(MetadataConstants.TASK_EXECUTION_RESUME_ID);

        if (taskExecutionResumeId == null) {
            return false;
        }

        return taskExecutionService.fetchTaskExecution(ConvertUtils.convertValue(taskExecutionResumeId, Long.class))
            .map(taskExecution -> SuspendUtils.isApprovalReviewerRequired(taskExecution.getMetadata()))
            .orElse(false);
    }

    private @Nullable Instant resolveApprovalExpiresAt(Job job) {
        Object taskExecutionResumeId = job.getMetadata(MetadataConstants.TASK_EXECUTION_RESUME_ID);

        if (taskExecutionResumeId == null) {
            return null;
        }

        return taskExecutionService.fetchTaskExecution(ConvertUtils.convertValue(taskExecutionResumeId, Long.class))
            .map(taskExecution -> SuspendUtils.extractSuspendExpiresAt(taskExecution.getMetadata()))
            .orElse(null);
    }

    public @Nullable Object awaitApprovedWorkflowRun(long jobId) {
        Instant deadline = Instant.now()
            .plus(JobCompletionAwaiter.DEFAULT_SYNC_TIMEOUT);

        Job job = jobService.getJob(jobId);

        while (isPausedOnApproval(job) && Instant.now()
            .isBefore(deadline)) {

            try {
                Thread.sleep(RESUME_POLL_INTERVAL_MILLIS);
            } catch (InterruptedException interruptedException) {
                Thread.currentThread()
                    .interrupt();

                break;
            }

            job = jobService.getJob(jobId);
        }

        if (isPausedOnApproval(job)) {
            return describePendingApproval(job);
        }

        Duration remaining = Duration.between(Instant.now(), deadline);

        job = jobCompletionAwaiter.await(jobId, remaining.isNegative() ? Duration.ofSeconds(1) : remaining)
            .join();

        WorkflowToolRunResult workflowToolRunResult = getWorkflowRunResult(job);

        return workflowToolRunResult.result();
    }

    public @Nullable Object resolveApprovalAndAwait(String resumeToken, Map<String, Object> data, long jobId) {
        JobResumeFacade.JobResumeOutcome status = jobResumeFacade.resumeJob(resumeToken, data);

        if (status == JobResumeFacade.JobResumeOutcome.REVIEWER_REQUIRED) {
            return Map.of(
                "status", "approval_reviewer_required",
                "message",
                "This approval needs an identified approver, and an MCP client does not name one. It is still open: an "
                    +
                    "administrator can approve it under Approval Tasks in ByteChef.");
        }

        if (status == JobResumeFacade.JobResumeOutcome.NOT_ALLOWED) {
            return Map.of(
                "status", "approval_not_allowed",
                "message", "Only the people on this request's Who Can Answer list can answer it.");
        }

        if (status != JobResumeFacade.JobResumeOutcome.OK) {
            return Map.of(
                "status", "approval_unavailable",
                "message", "The approval could no longer be resolved (" + status + ").");
        }

        return awaitApprovedWorkflowRun(jobId);
    }

    private Optional<Object> getCallableResponseOutput(Job job) {
        try {
            return taskExecutionService.fetchLastJobTaskExecution(Objects.requireNonNull(job.getId()))
                .filter(
                    lastTaskExecution -> {
                        Map<String, ?> metadata = lastTaskExecution.getMetadata();

                        return metadata.containsKey(MetadataConstants.CALLABLE_RESPONSE);
                    })
                .map(lastTaskExecution -> {
                    ActionDefinition.CallableResponse callableResponse = ConvertUtils.convertValue(
                        taskFileStorage.readTaskExecutionOutput(lastTaskExecution.getOutput()),
                        ActionDefinition.CallableResponse.class);

                    return callableResponse.output();
                });
        } catch (Exception exception) {
            log.warn(
                "Failed to extract callable response output from job {}: {}", job.getId(), exception.getMessage());

            return Optional.empty();
        }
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

    static AsyncLoadingCache<RemoteToolsKey, RemoteTools> buildRemoteToolsCache(
        Executor executor, Ticker ticker, Function<RemoteToolsKey, List<McpRemoteTool>> remoteToolsLister) {

        return Caffeine.newBuilder()
            .executor(executor)
            .expireAfter(new RemoteToolsExpiry())
            .maximumSize(REMOTE_TOOLS_MAXIMUM_SIZE)
            .refreshAfterWrite(REMOTE_TOOLS_REFRESH_INTERVAL)
            .ticker(ticker)
            .buildAsync(new CacheLoader<>() {

                @Override
                public RemoteTools load(RemoteToolsKey remoteToolsKey) {
                    return listRemoteTools(remoteToolsKey, remoteToolsLister, RemoteTools.FAILED_LOAD);
                }

                @Override
                public RemoteTools reload(RemoteToolsKey remoteToolsKey, RemoteTools remoteTools) {
                    return listRemoteTools(remoteToolsKey, remoteToolsLister, remoteTools);
                }
            });
    }

    private static RemoteTools listRemoteTools(
        RemoteToolsKey remoteToolsKey, Function<RemoteToolsKey, List<McpRemoteTool>> remoteToolsLister,
        RemoteTools fallbackRemoteTools) {

        try {
            return new RemoteTools(List.copyOf(remoteToolsLister.apply(remoteToolsKey)), false);
        } catch (RuntimeException exception) {
            log.warn(
                "Listing the tools of MCP tool {} ({}/{}) failed, next attempt in {}: {}", remoteToolsKey.mcpToolId(),
                remoteToolsKey.componentName(), remoteToolsKey.clusterElementName(),
                fallbackRemoteTools.loadFailed() ? REMOTE_TOOLS_FAILED_LOAD_RETRY_DELAY : REMOTE_TOOLS_REFRESH_INTERVAL,
                exception.getMessage());

            return fallbackRemoteTools;
        }
    }

    List<McpRemoteTool> listRemoteTools(RemoteToolsKey remoteToolsKey) {
        return TenantContext.callWithTenantId(
            remoteToolsKey.tenantId(),
            () -> {
                try {
                    return clusterElementDefinitionFacade.listMcpTools(
                        remoteToolsKey.componentName(), remoteToolsKey.componentVersion(),
                        remoteToolsKey.clusterElementName(), remoteToolsKey.parameters(),
                        remoteToolsKey.connectionId());
                } catch (ComponentDisabledException exception) {
                    log.debug("MCP tool {} offers no tools: {}", remoteToolsKey.mcpToolId(), exception.getMessage());

                    return List.of();
                }
            });
    }

    record RemoteTools(List<McpRemoteTool> mcpRemoteTools, boolean loadFailed) {

        static final RemoteTools FAILED_LOAD = new RemoteTools(List.of(), true);
    }

    @SuppressFBWarnings("EI")
    record RemoteToolsKey(
        String cacheKey, String tenantId, long mcpToolId, String componentName, int componentVersion,
        String clusterElementName, Map<String, ?> parameters, @Nullable Long connectionId) {
    }

    private static final class RemoteToolsExpiry implements Expiry<RemoteToolsKey, RemoteTools> {

        @Override
        public long expireAfterCreate(RemoteToolsKey remoteToolsKey, RemoteTools remoteTools, long currentTime) {
            return getExpiresAfterWrite(remoteTools);
        }

        @Override
        public long expireAfterUpdate(
            RemoteToolsKey remoteToolsKey, RemoteTools remoteTools, long currentTime, long currentDuration) {

            return getExpiresAfterWrite(remoteTools);
        }

        @Override
        public long expireAfterRead(
            RemoteToolsKey remoteToolsKey, RemoteTools remoteTools, long currentTime, long currentDuration) {

            return remoteTools.loadFailed() ? currentDuration : REMOTE_TOOLS_EXPIRE_AFTER_ACCESS.toNanos();
        }

        private static long getExpiresAfterWrite(RemoteTools remoteTools) {
            return remoteTools.loadFailed()
                ? REMOTE_TOOLS_FAILED_LOAD_RETRY_DELAY.toNanos() : REMOTE_TOOLS_EXPIRE_AFTER_ACCESS.toNanos();
        }
    }
}
