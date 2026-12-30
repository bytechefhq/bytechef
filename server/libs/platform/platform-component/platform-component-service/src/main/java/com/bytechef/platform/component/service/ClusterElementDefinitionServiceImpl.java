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

package com.bytechef.platform.component.service;

import static com.bytechef.component.definition.ai.agent.BaseToolFunction.TOOLS;
import static com.bytechef.platform.component.util.ClusterElementTypeUtils.isSameClusterElementType;

import com.bytechef.commons.util.CollectionUtils;
import com.bytechef.commons.util.MapUtils;
import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.ActionDefinition;
import com.bytechef.component.definition.ClusterElementContext;
import com.bytechef.component.definition.ClusterElementDefinition.ClusterElementType;
import com.bytechef.component.definition.ClusterElementDefinition.OptionsFunction;
import com.bytechef.component.definition.ClusterElementDefinition.PropertiesFunction;
import com.bytechef.component.definition.ClusterElementDefinition.WorkflowNodeDescriptionFunction;
import com.bytechef.component.definition.ComponentDefinition;
import com.bytechef.component.definition.DynamicOptionsProperty;
import com.bytechef.component.definition.OptionsDataSource;
import com.bytechef.component.definition.OutputDefinition;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.PropertiesDataSource;
import com.bytechef.component.definition.Property.DynamicPropertiesProperty;
import com.bytechef.component.definition.ai.agent.ActionToolFunction;
import com.bytechef.component.definition.ai.agent.ToolFunction;
import com.bytechef.component.definition.ai.agent.TypingIndicatorFunction;
import com.bytechef.component.definition.approval.ApprovalChannelFunction;
import com.bytechef.component.exception.ProviderException;
import com.bytechef.definition.BaseOutputDefinition;
import com.bytechef.definition.BaseProperty;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.exception.ExecutionException;
import com.bytechef.platform.ai.tool.constant.ToolConstants;
import com.bytechef.platform.ai.tool.util.ToolNameUtils;
import com.bytechef.platform.ai.tool.util.ToolPropertyUtils;
import com.bytechef.platform.ai.usage.AiUsageContext;
import com.bytechef.platform.ai.usage.AiUsageContextHolder;
import com.bytechef.platform.ai.usage.AiUsageRecordingChatModel;
import com.bytechef.platform.ai.usage.AiUsageSource;
import com.bytechef.platform.component.ComponentConnection;
import com.bytechef.platform.component.ComponentDefinitionRegistry;
import com.bytechef.platform.component.annotation.WithTokenRefresh;
import com.bytechef.platform.component.annotation.WithTokenRefresh.ComponentNameParam;
import com.bytechef.platform.component.annotation.WithTokenRefresh.ConnectionParam;
import com.bytechef.platform.component.context.ContextFactory;
import com.bytechef.platform.component.definition.ActionContextAdapater;
import com.bytechef.platform.component.definition.ActionContextAware;
import com.bytechef.platform.component.definition.ClusterRootComponentDefinition;
import com.bytechef.platform.component.definition.JobContextAware;
import com.bytechef.platform.component.definition.ParametersFactory;
import com.bytechef.platform.component.definition.PropertyFactory;
import com.bytechef.platform.component.definition.Respondents;
import com.bytechef.platform.component.definition.ai.agent.McpRemoteTool;
import com.bytechef.platform.component.definition.ai.agent.McpToolsProvider;
import com.bytechef.platform.component.definition.ai.agent.McpToolsProviderFunction;
import com.bytechef.platform.component.definition.ai.agent.ModelFunction;
import com.bytechef.platform.component.definition.ai.agent.MultipleConnectionsToolCallbackProviderFunction;
import com.bytechef.platform.component.definition.ai.agent.MultipleConnectionsToolFunction;
import com.bytechef.platform.component.definition.ai.agent.ToolCallbackProviderFunction;
import com.bytechef.platform.component.definition.datastream.ClusterElementResolverFunction;
import com.bytechef.platform.component.domain.ClusterElementDefinition;
import com.bytechef.platform.component.domain.Option;
import com.bytechef.platform.component.domain.OptionsDataSourceAware;
import com.bytechef.platform.component.domain.Property;
import com.bytechef.platform.component.exception.AgentToolOnlyException;
import com.bytechef.platform.component.exception.ClusterElementDefinitionErrorType;
import com.bytechef.platform.component.visibility.ComponentVisibilityProvider;
import com.bytechef.platform.component.visibility.exception.ComponentDisabledException;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.domain.OutputResponse;
import com.bytechef.platform.util.PropertyUtils;
import com.bytechef.platform.util.SchemaUtils;
import com.bytechef.platform.util.WorkflowNodeDescriptionUtils;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.model.Model;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;

/**
 * @author Ivica Cardic
 */
@Service("clusterElementDefinitionService")
public class ClusterElementDefinitionServiceImpl implements ClusterElementDefinitionService {

    private static final Logger log = LoggerFactory.getLogger(ClusterElementDefinitionServiceImpl.class);

    private static final Property TOOL_DESCRIPTION_PROPERTY = ToolPropertyUtils.toolDescriptionProperty("tool");

    private static final String APPROVAL_CHANNEL_CHECK_FAILED_TEXT =
        "The request was not sent because ByteChef could not check whether an administrator disabled the channel. " +
            "Try again later.";
    private static final String APPROVAL_DELIVERY_FAILURE_METRIC_NAME = "bytechef_approval_delivery_failure";
    private static final String APPROVAL_REQUEST_METRIC_NAME = "bytechef_approval_request";
    private static final String QUESTION_DELIVERY_FAILURE_METRIC_NAME = "bytechef_question_delivery_failure";
    private static final String QUESTION_REQUEST_METRIC_NAME = "bytechef_question_request";

    private final ComponentDefinitionRegistry componentDefinitionRegistry;
    private final ContextFactory contextFactory;
    private final ObjectProvider<MeterRegistry> meterRegistryObjectProvider;
    private final List<ComponentVisibilityProvider> componentVisibilityProviders;

    @SuppressFBWarnings("EI")
    public ClusterElementDefinitionServiceImpl(
        @Lazy ComponentDefinitionRegistry componentDefinitionRegistry, ContextFactory contextFactory,
        List<ComponentVisibilityProvider> componentVisibilityProviders,
        ObjectProvider<MeterRegistry> meterRegistryObjectProvider) {

        this.componentDefinitionRegistry = componentDefinitionRegistry;
        this.contextFactory = contextFactory;
        this.componentVisibilityProviders = componentVisibilityProviders;
        this.meterRegistryObjectProvider = meterRegistryObjectProvider;
    }

    @Override
    public void checkToolEnabled(String componentName, int componentVersion, String clusterElementName) {
        checkComponentVisible(componentName);

        ComponentClusterElementDefinitionResult result = getComponentClusterElementDefinition(
            componentName, componentVersion, clusterElementName);

        String actionName = getToolActionName(result.clusterElementDefinition);

        boolean visible = componentVisibilityProviders.stream()
            .allMatch(
                componentVisibilityProvider -> componentVisibilityProvider.isActionVisible(componentName, actionName));

        if (!visible) {
            throw new ComponentDisabledException(
                "Action '%s' of component '%s' is disabled by an administrator and cannot be executed.".formatted(
                    actionName, componentName),
                ClusterElementDefinitionErrorType.ACTION_DISABLED);
        }
    }

    @Override
    @WithTokenRefresh(
        errorTypeClass = ClusterElementDefinitionErrorType.class, errorTypeField = "EXECUTE_DYNAMIC_PROPERTIES")
    public List<Property> executeDynamicProperties(
        @ComponentNameParam String componentName, int componentVersion, String clusterElementName,
        String propertyName, Map<String, ?> inputParameters, List<String> lookupDependsOnPaths,
        @ConnectionParam @Nullable ComponentConnection componentConnection) {

        ClusterElementContext clusterElementContext = contextFactory.createClusterElementContext(
            componentName, componentVersion, clusterElementName, componentConnection, true);

        return doExecuteDynamicProperties(
            componentName, componentVersion, clusterElementName, propertyName, inputParameters,
            lookupDependsOnPaths, componentConnection, clusterElementContext);
    }

    @Override
    @WithTokenRefresh(
        errorTypeClass = ClusterElementDefinitionErrorType.class, errorTypeField = "EXECUTE_DYNAMIC_PROPERTIES")
    public List<Property> executeDynamicProperties(
        @ComponentNameParam String componentName, int componentVersion, String clusterElementName,
        String propertyName, Map<String, ?> inputParameters, List<String> lookupDependsOnPaths,
        @ConnectionParam @Nullable ComponentConnection componentConnection,
        ClusterElementResolverFunction clusterElementResolver) {

        ClusterElementContext clusterElementContext = contextFactory.createClusterElementContext(
            componentName, componentVersion, clusterElementName, componentConnection, true, clusterElementResolver);

        return doExecuteDynamicProperties(
            componentName, componentVersion, clusterElementName, propertyName, inputParameters,
            lookupDependsOnPaths, componentConnection, clusterElementContext);
    }

    @Override
    @WithTokenRefresh(errorTypeClass = ClusterElementDefinitionErrorType.class, errorTypeField = "EXECUTE_OPTIONS")
    public List<Option> executeOptions(
        @ComponentNameParam String componentName, int componentVersion, String clusterElementName,
        String propertyName, Map<String, ?> inputParameters, List<String> lookupDependsOnPaths, String searchText,
        @ConnectionParam @Nullable ComponentConnection componentConnection, @Nullable String workflowId,
        ClusterElementResolverFunction clusterElementResolver) {

        ClusterElementContext clusterElementContext = contextFactory.createClusterElementContext(
            componentName, componentVersion, clusterElementName, componentConnection, workflowId, true,
            clusterElementResolver);

        return doExecuteOptions(
            componentName, componentVersion, clusterElementName, propertyName, inputParameters,
            lookupDependsOnPaths, searchText, componentConnection, clusterElementContext);
    }

    @Override
    @WithTokenRefresh(
        errorTypeClass = ClusterElementDefinitionErrorType.class, errorTypeField = "EXECUTE_OUTPUT")
    public @Nullable OutputResponse executeOutput(
        @ComponentNameParam String componentName, int componentVersion, String clusterElementName,
        Map<String, ?> inputParameters, @ConnectionParam @Nullable ComponentConnection componentConnection) {

        com.bytechef.component.definition.ClusterElementDefinition.OutputFunction outputFunction =
            (com.bytechef.component.definition.ClusterElementDefinition.OutputFunction) componentDefinitionRegistry
                .getClusterElementDefinition(componentName, componentVersion, clusterElementName)
                .getOutputDefinition()
                .flatMap(OutputDefinition::getOutput)
                .orElse(null);

        if (outputFunction == null) {
            return null;
        }

        ClusterElementContext clusterElementContext = contextFactory.createClusterElementContext(
            componentName, componentVersion, clusterElementName, componentConnection, true);

        Parameters inputParams = ParametersFactory.create(inputParameters);
        Parameters connectionParams = ParametersFactory.create(componentConnection);

        try {
            BaseOutputDefinition.OutputResponse outputResponse = outputFunction.apply(
                inputParams, connectionParams, clusterElementContext);

            return toOutputResponse(outputResponse);
        } catch (Exception exception) {
            if (exception instanceof ProviderException) {
                throw (ProviderException) exception;
            }

            throw new ConfigurationException(
                exception, inputParameters, ClusterElementDefinitionErrorType.EXECUTE_OUTPUT);
        }
    }

    @Override
    public ProviderException executeProcessErrorResponse(
        String componentName, int componentVersion, int connectionVersion, @Nullable String componentOperationName,
        int statusCode, Object body, Map<String, List<String>> headers) {

        return executeProcessErrorResponse(
            componentName, componentVersion, componentOperationName, statusCode, body, headers,
            contextFactory.createClusterElementContext(
                componentName, componentVersion, componentOperationName, null, false));
    }

    @Override
    @WithTokenRefresh(errorTypeClass = ClusterElementDefinitionErrorType.class, errorTypeField = "EXECUTE_PERFORM")
    public List<McpRemoteTool> listMcpTools(
        @ComponentNameParam String componentName, int componentVersion, String clusterElementName,
        Map<String, ?> inputParameters, @ConnectionParam @Nullable ComponentConnection componentConnection) {

        return applyMcpToolsProvider(
            componentName, componentVersion, clusterElementName, inputParameters, componentConnection,
            McpToolsProvider::listTools);
    }

    @Override
    @WithTokenRefresh(errorTypeClass = ClusterElementDefinitionErrorType.class, errorTypeField = "EXECUTE_PERFORM")
    public Map<String, Object> callMcpTool(
        @ComponentNameParam String componentName, int componentVersion, String clusterElementName,
        Map<String, ?> inputParameters, @ConnectionParam @Nullable ComponentConnection componentConnection,
        String toolName, Map<String, Object> arguments) {

        return applyMcpToolsProvider(
            componentName, componentVersion, clusterElementName, inputParameters, componentConnection,
            mcpToolsProvider -> mcpToolsProvider.callTool(toolName, arguments));
    }

    @Override
    public Object executeTool(
        String componentName, String clusterElementName, Map<String, ?> inputParameters,
        @Nullable ComponentConnection componentConnection, @Nullable Long environmentId, @Nullable PlatformType type,
        boolean editorEnvironment) {

        ComponentDefinition componentDefinition = componentDefinitionRegistry.getComponentDefinition(
            componentName, null);

        return executeTool(
            componentName, componentDefinition.getVersion(), clusterElementName, inputParameters, componentConnection,
            environmentId, type, editorEnvironment);
    }

    @Override
    @WithTokenRefresh(errorTypeClass = ClusterElementDefinitionErrorType.class, errorTypeField = "EXECUTE_PERFORM")
    public Object executeTool(
        @ComponentNameParam String componentName, int componentVersion, String clusterElementName,
        Map<String, ?> inputParameters, @ConnectionParam @Nullable ComponentConnection componentConnection,
        @Nullable Long environmentId, @Nullable PlatformType type, boolean editorEnvironment) {

        checkToolEnabled(componentName, componentVersion, clusterElementName);

        ClusterElementContext clusterElementContext = contextFactory.createClusterElementContext(
            componentName, componentVersion, clusterElementName, componentConnection, environmentId, type,
            editorEnvironment);

        return AiUsageContextHolder.callWith(
            createAiUsageContext(componentName, environmentId, type),
            () -> doExecuteTool(
                componentName, componentVersion, clusterElementName, inputParameters, componentConnection,
                clusterElementContext));
    }

    @Override
    public Object executeTool(
        String componentName, int componentVersion, String clusterElementName, Map<String, ?> inputParameters,
        Map<String, ?> extensions, Map<String, ComponentConnection> componentConnections, @Nullable Long environmentId,
        @Nullable PlatformType type, boolean editorEnvironment) {

        checkToolEnabled(componentName, componentVersion, clusterElementName);

        ClusterElementContext clusterElementContext = contextFactory.createClusterElementContext(
            componentName, componentVersion, clusterElementName, getFirstConnection(componentConnections),
            environmentId, type, editorEnvironment);

        return AiUsageContextHolder.callWith(
            createAiUsageContext(componentName, environmentId, type),
            () -> doExecuteTool(
                componentName, componentVersion, clusterElementName, inputParameters, extensions, componentConnections,
                clusterElementContext));
    }

    @Override
    @WithTokenRefresh(errorTypeClass = ClusterElementDefinitionErrorType.class, errorTypeField = "EXECUTE_PERFORM")
    public Object executeTool(
        @ComponentNameParam String componentName, int componentVersion, String clusterElementName,
        Map<String, ?> inputParameters, @ConnectionParam @Nullable ComponentConnection componentConnection,
        ActionContextAware actionContext) {

        checkToolEnabled(componentName, componentVersion, clusterElementName);

        ClusterElementContext clusterElementContext = actionContext.toClusterElementContext(
            componentName, componentVersion, clusterElementName, componentConnection);

        return AiUsageContextHolder.callWith(
            createAiUsageContext(componentName, actionContext),
            () -> doExecuteTool(
                componentName, componentVersion, clusterElementName, inputParameters, componentConnection,
                clusterElementContext));
    }

    @Override
    public Object executeTool(
        String componentName, int componentVersion, String clusterElementName, Map<String, ?> inputParameters,
        Map<String, ?> extensions, Map<String, ComponentConnection> componentConnections,
        ActionContextAware actionContext) {

        checkToolEnabled(componentName, componentVersion, clusterElementName);

        ClusterElementContext clusterElementContext = actionContext.toClusterElementContext(
            componentName, componentVersion, clusterElementName, getFirstConnection(componentConnections));

        return AiUsageContextHolder.callWith(
            createAiUsageContext(componentName, actionContext),
            () -> doExecuteTool(
                componentName, componentVersion, clusterElementName, inputParameters, extensions, componentConnections,
                clusterElementContext));
    }

    @Override
    @WithTokenRefresh(errorTypeClass = ClusterElementDefinitionErrorType.class, errorTypeField = "EXECUTE_PERFORM")
    public Duration executeTypingIndicator(
        @ComponentNameParam String componentName, int componentVersion, String clusterElementName,
        Map<String, ?> inputParameters, @ConnectionParam @Nullable ComponentConnection componentConnection,
        ActionContextAware actionContext) {

        checkComponentVisible(componentName);

        TypingIndicatorFunction typingIndicatorFunction = getClusterElement(
            componentName, componentVersion, clusterElementName);

        ClusterElementContext clusterElementContext = actionContext.toClusterElementContext(
            componentName, componentVersion, clusterElementName, componentConnection);

        try {
            return typingIndicatorFunction.apply(
                ParametersFactory.create(inputParameters), ParametersFactory.create(componentConnection),
                clusterElementContext);
        } catch (ProviderException providerException) {
            throw providerException;
        } catch (Exception exception) {
            throw new ExecutionException(
                exception, inputParameters, ClusterElementDefinitionErrorType.EXECUTE_PERFORM);
        }
    }

    @Override
    @WithTokenRefresh(errorTypeClass = ClusterElementDefinitionErrorType.class, errorTypeField = "EXECUTE_PERFORM")
    public Object executeApprovalChannel(
        @ComponentNameParam String componentName, int componentVersion, String clusterElementName,
        Map<String, ?> inputParameters, String formUrl,
        @ConnectionParam @Nullable ComponentConnection componentConnection, ActionContextAware actionContext) {

        ApprovalChannelFunction approvalChannelFunction = getClusterElement(
            componentName, componentVersion, clusterElementName);

        boolean isQuestion = inputParameters.get(ApprovalChannelFunction.REQUEST_KIND) instanceof String requestKind &&
            ApprovalChannelFunction.isAnswerRequest(requestKind);

        try {
            checkApprovalChannelEnabled(componentName, componentVersion, clusterElementName);
        } catch (RuntimeException exception) {
            incrementApprovalChannelCounter(
                isQuestion ? QUESTION_DELIVERY_FAILURE_METRIC_NAME : APPROVAL_DELIVERY_FAILURE_METRIC_NAME,
                componentName, clusterElementName);

            throw exception;
        }

        // Rebuild the context from componentConnection so a token-refresh retry (which swaps in the refreshed
        // connection) runs the channel against fresh credentials, while preserving the action's execution context.
        ClusterElementContext clusterElementContext = actionContext.toClusterElementContext(
            componentName, componentVersion, clusterElementName, componentConnection);

        Parameters inputParams = ParametersFactory.create(inputParameters);
        Parameters connectionParams = ParametersFactory.create(componentConnection);

        try {
            Object result = approvalChannelFunction.apply(inputParams, connectionParams, formUrl,
                clusterElementContext);

            incrementApprovalChannelCounter(
                isQuestion ? QUESTION_REQUEST_METRIC_NAME : APPROVAL_REQUEST_METRIC_NAME, componentName,
                clusterElementName);

            return result;
        } catch (Exception exception) {
            incrementApprovalChannelCounter(
                isQuestion ? QUESTION_DELIVERY_FAILURE_METRIC_NAME : APPROVAL_DELIVERY_FAILURE_METRIC_NAME,
                componentName, clusterElementName);

            if (exception instanceof ProviderException) {
                throw (ProviderException) exception;
            }

            throw new ExecutionException(
                exception, Respondents.withoutEmails(inputParameters),
                ClusterElementDefinitionErrorType.EXECUTE_PERFORM);
        }
    }

    private void incrementApprovalChannelCounter(String metricName, String componentName, String clusterElementName) {
        MeterRegistry meterRegistry = meterRegistryObjectProvider.getIfAvailable();

        if (meterRegistry == null) {
            return;
        }

        meterRegistry.counter(metricName, "channel", componentName + "/" + clusterElementName)
            .increment();
    }

    @Override
    public String executeWorkflowNodeDescription(
        String componentName, int componentVersion, String clusterElementName, Map<String, ?> inputParameters) {

        return executeWorkflowNodeDescription(
            componentName, componentVersion, clusterElementName, inputParameters,
            contextFactory.createClusterElementContext(
                componentName, componentVersion, clusterElementName, null, true));
    }

    @Override
    public boolean clusterElementDefinesConnection(
        String componentName, int componentVersion, String clusterElementName) {

        if (!componentDefinitionRegistry.hasComponentDefinition(componentName, componentVersion)) {
            return false;
        }

        ComponentDefinition componentDefinition = componentDefinitionRegistry.getComponentDefinition(
            componentName, componentVersion);

        return componentDefinition.getConnection()
            .isPresent();
    }

    @Override
    public <T> T getClusterElement(String componentName, int componentVersion, String clusterElementName) {
        ComponentClusterElementDefinitionResult result = getComponentClusterElementDefinition(
            componentName, componentVersion, clusterElementName);

        return getClusterElement(componentName, result.clusterElementDefinition);
    }

    @Override
    public <T> T getClusterElement(
        String componentName, int componentVersion, String clusterElementName, ClusterElementType clusterElementType) {

        return getClusterElement(
            componentName,
            componentDefinitionRegistry.getClusterElementDefinition(
                componentName, componentVersion, clusterElementName, clusterElementType));
    }

    @SuppressWarnings("unchecked")
    private static <T> T getClusterElement(
        String componentName,
        com.bytechef.component.definition.ClusterElementDefinition<?> clusterElementDefinition) {

        Object clusterElement = clusterElementDefinition.getElement();

        if (clusterElement instanceof ModelFunction modelFunction) {
            return (T) toAiUsageRecordingModelFunction(componentName, modelFunction);
        }

        return (T) clusterElement;
    }

    @Override
    public ClusterElementDefinition getClusterElementDefinition(String componentName, String clusterElementName) {
        ComponentClusterElementDefinitionResult result = getComponentClusterElementDefinition(
            componentName, null, clusterElementName);

        ComponentDefinition componentDefinition = result.componentDefinition;

        return toClusterElementDefinition(
            result.clusterElementDefinition, componentDefinition.getName(), componentDefinition.getVersion(),
            getIcon(componentDefinition));
    }

    @Override
    public ClusterElementDefinition getClusterElementDefinition(
        String componentName, int componentVersion, String clusterElementName) {

        ComponentClusterElementDefinitionResult result = getComponentClusterElementDefinition(
            componentName, componentVersion, clusterElementName);

        ComponentDefinition componentDefinition = result.componentDefinition;

        return toClusterElementDefinition(
            result.clusterElementDefinition, componentDefinition.getName(), componentVersion,
            getIcon(componentDefinition));
    }

    @Override
    public ClusterElementDefinition getClusterElementDefinition(
        String componentName, int componentVersion, String clusterElementName, String clusterElementTypeName) {

        ComponentDefinition componentDefinition = componentDefinitionRegistry.getComponentDefinition(
            componentName, componentVersion);

        List<com.bytechef.component.definition.ClusterElementDefinition<?>> clusterElementDefinitions =
            componentDefinition.getClusterElements();

        com.bytechef.component.definition.ClusterElementDefinition<?> matchedDefinition =
            clusterElementDefinitions.stream()
                .filter(clusterElementDefinition -> {
                    ClusterElementType type = clusterElementDefinition.getType();

                    return clusterElementName.equals(clusterElementDefinition.getName()) &&
                        clusterElementTypeName.equalsIgnoreCase(type.name());
                })
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException(
                    "Cluster element definition " + clusterElementName + " with type " + clusterElementTypeName +
                        " not found in component " + componentName));

        return toClusterElementDefinition(
            matchedDefinition, componentDefinition.getName(), componentVersion, getIcon(componentDefinition));
    }

    @Override
    public List<ClusterElementDefinition> getClusterElementDefinitions(ClusterElementType clusterElementType) {
        return collectClusterElementDefinitions(componentDefinitionRegistry.getComponentDefinitions(),
            clusterElementType);
    }

    @Override
    public List<ClusterElementDefinition> getClusterElementDefinitionStubs(ClusterElementType clusterElementType) {
        return collectClusterElementDefinitions(
            componentDefinitionRegistry.getStaticComponentDefinitions(), clusterElementType);
    }

    private static List<ClusterElementDefinition> collectClusterElementDefinitions(
        List<ComponentDefinition> componentDefinitions, ClusterElementType clusterElementType) {

        return componentDefinitions.stream()
            .flatMap(componentDefinition -> componentDefinition.getClusterElements()
                .stream()
                .filter(clusterElementDefinition -> isSameClusterElementType(
                    clusterElementType, clusterElementDefinition.getType()))
                .map(clusterElementDefinition -> toClusterElementDefinition(
                    clusterElementDefinition, componentDefinition.getName(), componentDefinition.getVersion(),
                    getIcon(componentDefinition))))
            .distinct()
            .toList();
    }

    @Override
    public List<ClusterElementDefinition> getClusterElementDefinitions(String componentName, int componentVersion) {
        ComponentDefinition componentDefinition = componentDefinitionRegistry.getComponentDefinition(
            componentName, componentVersion);

        String icon = getIcon(componentDefinition);

        return componentDefinition.getClusterElements()
            .stream()
            .map(clusterElementDefinition -> toClusterElementDefinition(
                clusterElementDefinition, componentDefinition.getName(), componentVersion, icon))
            .toList();
    }

    @Override
    public List<ClusterElementDefinition> getClusterElementDefinitions(
        String componentName, int componentVersion, ClusterElementType clusterElementType) {

        ComponentDefinition componentDefinition = componentDefinitionRegistry.getComponentDefinition(
            componentName, componentVersion);

        String icon = getIcon(componentDefinition);

        return componentDefinition.getClusterElements()
            .stream()
            .filter(clusterElementDefinition -> isSameClusterElementType(
                clusterElementType, clusterElementDefinition.getType()))
            .map(clusterElementDefinition -> toClusterElementDefinition(
                clusterElementDefinition, componentDefinition.getName(), componentVersion, icon))
            .toList();
    }

    private static ClusterElementDefinition toClusterElementDefinition(
        com.bytechef.component.definition.ClusterElementDefinition<?> clusterElementDefinition, String componentName,
        int componentVersion, @Nullable String icon) {

        ClusterElementDefinition platformClusterElementDefinition = new ClusterElementDefinition(
            clusterElementDefinition, componentName, componentVersion, icon);

        if (platformClusterElementDefinition.isToolsProvider()) {
            return platformClusterElementDefinition;
        }

        return injectToolOverrideProperties(platformClusterElementDefinition);
    }

    private static ClusterElementDefinition injectToolOverrideProperties(
        ClusterElementDefinition clusterElementDefinition) {

        ClusterElementType type = clusterElementDefinition.getType();

        if (type == null || !TOOLS.name()
            .equals(type.name())) {

            return clusterElementDefinition;
        }

        List<String> propertyNames = CollectionUtils.map(clusterElementDefinition.getProperties(), Property::getName);

        List<Property> additionalProperties = new ArrayList<>();

        if (!propertyNames.contains(ToolConstants.TOOL_NAME)) {
            additionalProperties.add(
                ToolPropertyUtils.toolNameProperty(
                    ToolNameUtils.getDefaultToolName(
                        clusterElementDefinition.getComponentName(), clusterElementDefinition.getName())));
        }

        if (!propertyNames.contains(ToolConstants.TOOL_DESCRIPTION)) {
            additionalProperties.add(TOOL_DESCRIPTION_PROPERTY);
        }

        if (additionalProperties.isEmpty()) {
            return clusterElementDefinition;
        }

        return clusterElementDefinition.withPrependedProperties(additionalProperties);
    }

    @Override
    public ClusterElementType getClusterElementType(
        String rootComponentName, int rootComponentVersion, String clusterElementTypeName) {

        ClusterRootComponentDefinition rootComponentDefinition =
            (ClusterRootComponentDefinition) componentDefinitionRegistry.getComponentDefinition(
                rootComponentName, rootComponentVersion);

        Optional<ClusterElementType> found = findClusterElementType(rootComponentDefinition, clusterElementTypeName);

        return found.orElseGet(
            () -> componentDefinitionRegistry.getComponentDefinitions()
                .stream()
                .filter(ClusterRootComponentDefinition.class::isInstance)
                .map(ClusterRootComponentDefinition.class::cast)
                .map(nestedRoot -> findClusterElementType(nestedRoot, clusterElementTypeName))
                .flatMap(Optional::stream)
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException(
                    "Cluster element type %s not found in root component %s".formatted(
                        clusterElementTypeName, rootComponentName))));

    }

    private static Optional<ClusterElementType> findClusterElementType(
        ClusterRootComponentDefinition rootComponentDefinition, String clusterElementTypeName) {

        return rootComponentDefinition.getClusterElementTypes()
            .stream()
            .filter(curClusterElementType -> clusterElementTypeName.equalsIgnoreCase(curClusterElementType.name())
                || clusterElementTypeName.equalsIgnoreCase(curClusterElementType.key()))
            .findFirst();
    }

    @Override
    public List<ClusterElementDefinition> getRootClusterElementDefinitions(
        String rootComponentName, int rootComponentVersion, String clusterElementTypeName) {

        ClusterElementType clusterElementType = getClusterElementType(
            rootComponentName, rootComponentVersion, clusterElementTypeName);

        return getClusterElementDefinitions(clusterElementType);
    }

    @Override
    public List<String> getPropertyLookupDependsOn(
        String componentName, int componentVersion, String clusterElementName, String propertyName) {

        Property property = findClusterElementProperty(
            componentName, componentVersion, clusterElementName, propertyName);

        if (!(property instanceof OptionsDataSourceAware optionsDataSourceAware)) {
            return List.of();
        }

        com.bytechef.platform.component.domain.OptionsDataSource optionsDataSource =
            optionsDataSourceAware.getOptionsDataSource();

        if (optionsDataSource == null) {
            return List.of();
        }

        return optionsDataSource.getOptionsLookupDependsOn();
    }

    @Override
    public boolean propertyHasOptionsDataSource(
        String componentName, int componentVersion, String clusterElementName, String propertyName) {

        Property property = findClusterElementProperty(
            componentName, componentVersion, clusterElementName, propertyName);

        if (!(property instanceof OptionsDataSourceAware optionsDataSourceAware)) {
            return false;
        }

        return optionsDataSourceAware.getOptionsDataSource() != null;
    }

    private @Nullable Property findClusterElementProperty(
        String componentName, int componentVersion, String clusterElementName, String propertyName) {

        if (!componentDefinitionRegistry.hasComponentDefinition(componentName, componentVersion)) {
            return null;
        }

        ComponentClusterElementDefinitionResult result = getComponentClusterElementDefinition(
            componentName, componentVersion, clusterElementName);

        com.bytechef.component.definition.ClusterElementDefinition<?> clusterElementDefinition =
            result.clusterElementDefinition;

        List<? extends BaseProperty> properties = clusterElementDefinition.getProperties();

        BaseProperty property = PropertyUtils.findPropertyByPath(properties, propertyName);

        return Property.toProperty((com.bytechef.component.definition.Property) property);
    }

    private static ConvertResult convert(
        Map<String, ?> inputParameters, List<String> lookupDependsOnPaths,
        @Nullable ComponentConnection componentConnection) {

        return new ConvertResult(
            ParametersFactory.create(inputParameters), ParametersFactory.create(componentConnection),
            getLookupDependsOnPathsMap(lookupDependsOnPaths));
    }

    private List<Property> doExecuteDynamicProperties(
        String componentName, int componentVersion, String clusterElementNameName, String propertyName,
        Map<String, ?> inputParameters, List<String> lookupDependsOnPaths,
        @Nullable ComponentConnection componentConnection, ClusterElementContext context) {

        ConvertResult convertResult = convert(inputParameters, lookupDependsOnPaths, componentConnection);

        try {
            PropertiesFunction propertiesFunction =
                getComponentPropertiesFunction(
                    componentName, componentVersion, clusterElementNameName, propertyName,
                    convertResult.inputParameters,
                    convertResult.connectionParameters, convertResult.lookupDependsOnPathsMap, context);

            return propertiesFunction
                .apply(
                    convertResult.inputParameters, convertResult.connectionParameters,
                    convertResult.lookupDependsOnPathsMap,
                    context)
                .stream()
                .map(valueProperty -> (Property) Property.toProperty(valueProperty))
                .toList();
        } catch (Exception e) {
            if (e instanceof ProviderException) {
                throw (ProviderException) e;
            }

            throw new ConfigurationException(
                e, inputParameters, ClusterElementDefinitionErrorType.EXECUTE_DYNAMIC_PROPERTIES);
        }
    }

    private List<Option> doExecuteOptions(
        String componentName, int componentVersion, String clusterElementName, String propertyName,
        Map<String, ?> inputParameters, List<String> lookupDependsOnPaths, String searchText,
        @Nullable ComponentConnection componentConnection, ClusterElementContext context) {

        try {
            ConvertResult convertResult = convert(inputParameters, lookupDependsOnPaths, componentConnection);

            OptionsFunction<?> optionsFunction = getComponentOptionsFunction(
                componentName, componentVersion, clusterElementName, propertyName, convertResult.inputParameters(),
                convertResult.connectionParameters(), convertResult.lookupDependsOnPathsMap(), context);

            return optionsFunction
                .apply(
                    convertResult.inputParameters(), convertResult.connectionParameters(),
                    convertResult.lookupDependsOnPathsMap(), searchText, context)
                .stream()
                .map(Option::new)
                .toList();
        } catch (Exception e) {
            if (e instanceof ProviderException) {
                throw (ProviderException) e;
            }

            throw new ConfigurationException(e, inputParameters, ClusterElementDefinitionErrorType.EXECUTE_OPTIONS);
        }
    }

    private ProviderException executeProcessErrorResponse(
        String componentName, int componentVersion, @Nullable String clusterElementName, int statusCode, Object body,
        Map<String, List<String>> headers, ClusterElementContext context) {

        com.bytechef.component.definition.ClusterElementDefinition<?> clusterElementDefinition =
            componentDefinitionRegistry.getClusterElementDefinition(
                componentName, componentVersion, clusterElementName);

        try {
            return clusterElementDefinition.getProcessErrorResponse()
                .orElseGet(() -> (statusCode1, body1, headers1, context1) -> ProviderException.getProviderException(
                    statusCode1, body1))
                .apply(statusCode, body, headers, context);
        } catch (Exception e) {
            throw new ExecutionException(e, ClusterElementDefinitionErrorType.EXECUTE_PROCESS_ERROR_RESPONSE);
        }
    }

    private <T> T applyMcpToolsProvider(
        String componentName, int componentVersion, String clusterElementName, Map<String, ?> inputParameterMap,
        @Nullable ComponentConnection componentConnection, Function<McpToolsProvider, T> mcpToolsProviderFunction) {

        checkToolEnabled(componentName, componentVersion, clusterElementName);

        Object clusterElement = getClusterElement(componentName, componentVersion, clusterElementName);

        if (!(clusterElement instanceof McpToolsProviderFunction mcpToolsProviderElement)) {
            throw new ExecutionException(
                "Cluster element " + componentName + "/" + clusterElementName + " does not provide MCP tools",
                inputParameterMap, ClusterElementDefinitionErrorType.EXECUTE_PERFORM);
        }

        ClusterElementContext clusterElementContext = contextFactory.createClusterElementContext(
            componentName, componentVersion, clusterElementName, componentConnection, false);

        McpToolsProvider mcpToolsProvider;

        try {
            mcpToolsProvider = mcpToolsProviderElement.apply(
                ParametersFactory.create(inputParameterMap), ParametersFactory.create(componentConnection),
                clusterElementContext);
        } catch (ProviderException providerException) {
            throw providerException;
        } catch (Exception exception) {
            throw new ExecutionException(
                exception, inputParameterMap, ClusterElementDefinitionErrorType.EXECUTE_PERFORM);
        }

        try {
            return mcpToolsProviderFunction.apply(mcpToolsProvider);
        } catch (ProviderException providerException) {
            throw providerException;
        } catch (RuntimeException runtimeException) {
            throw new ExecutionException(
                runtimeException, inputParameterMap, ClusterElementDefinitionErrorType.EXECUTE_PERFORM);
        } finally {
            closeMcpToolsProvider(mcpToolsProvider, componentName, clusterElementName);
        }
    }

    private static void closeMcpToolsProvider(
        McpToolsProvider mcpToolsProvider, String componentName, String clusterElementName) {

        try {
            mcpToolsProvider.close();
        } catch (RuntimeException runtimeException) {
            log.warn(
                "Closing the MCP tools provider of {}/{} failed: {}", componentName, clusterElementName,
                runtimeException.getMessage());
        }
    }

    private static List<Map<String, Object>> readAndCloseToolCallbackProvider(
        ToolCallbackProvider toolCallbackProvider, String componentName, String clusterElementName) {

        try {
            List<Map<String, Object>> toolDefinitionMaps = new ArrayList<>();

            for (ToolCallback toolCallback : toolCallbackProvider.getToolCallbacks()) {
                ToolDefinition toolDefinition = toolCallback.getToolDefinition();

                Map<String, Object> toolDefinitionMap = new LinkedHashMap<>();

                toolDefinitionMap.put("name", toolDefinition.name());
                toolDefinitionMap.put("description", toolDefinition.description());
                toolDefinitionMap.put("inputSchema", toolDefinition.inputSchema());

                toolDefinitionMaps.add(toolDefinitionMap);
            }

            return toolDefinitionMaps;
        } finally {
            closeToolCallbackProvider(toolCallbackProvider, componentName, clusterElementName);
        }
    }

    private static void closeToolCallbackProvider(
        ToolCallbackProvider toolCallbackProvider, String componentName, String clusterElementName) {

        if (!(toolCallbackProvider instanceof AutoCloseable autoCloseable)) {
            return;
        }

        try {
            autoCloseable.close();
        } catch (Exception exception) {
            log.warn(
                "Closing the tool callback provider of {}/{} failed: {}", componentName, clusterElementName,
                exception.getMessage());
        }
    }

    private static AiUsageContext createAiUsageContext(String componentName, ActionContextAware actionContext) {
        AiUsageContext currentAiUsageContext = AiUsageContextHolder.fetchCurrent();

        if (currentAiUsageContext != null) {
            return currentAiUsageContext.withComponentName(componentName);
        }

        Long jobId = actionContext.getJobId();
        String workflowId = actionContext.getWorkflowId();

        AiUsageContext.Builder builder = AiUsageContext.builder(
            jobId == null && workflowId == null ? AiUsageSource.OTHER : AiUsageSource.WORKFLOW);

        return builder.componentName(componentName)
            .environmentId(actionContext.getEnvironmentId())
            .jobId(jobId)
            .jobPrincipalId(actionContext.getJobPrincipalId())
            .platformType(actionContext.getPlatformType())
            .taskExecutionId(actionContext.getTaskExecutionId())
            .workflowId(workflowId)
            .build();
    }

    private static AiUsageContext createAiUsageContext(
        String componentName, @Nullable Long environmentId, @Nullable PlatformType type) {

        AiUsageContext currentAiUsageContext = AiUsageContextHolder.fetchCurrent();

        if (currentAiUsageContext != null) {
            return currentAiUsageContext.withComponentName(componentName);
        }

        AiUsageContext.Builder builder = AiUsageContext.builder(AiUsageSource.OTHER);

        return builder.componentName(componentName)
            .environmentId(environmentId)
            .platformType(type)
            .build();
    }

    private static ModelFunction toAiUsageRecordingModelFunction(String componentName, ModelFunction modelFunction) {
        return (inputParameters, connectionParameters, responseFormatRequired) -> {
            Model<?, ?> model = modelFunction.apply(inputParameters, connectionParameters, responseFormatRequired);

            if (model instanceof ChatModel chatModel) {
                return AiUsageRecordingChatModel.ofCurrentContext(chatModel, componentName);
            }

            return model;
        };
    }

    private Object doExecuteTool(
        String componentName, Integer componentVersion, String clusterElementName, Map<String, ?> inputParameterMap,
        @Nullable ComponentConnection componentConnection, ClusterElementContext context) {

        Object clusterElement = getClusterElement(
            componentName, componentVersion, clusterElementName);

        if (clusterElement instanceof MultipleConnectionsToolFunction ||
            clusterElement instanceof MultipleConnectionsToolCallbackProviderFunction) {

            throw new AgentToolOnlyException(componentName, clusterElementName, inputParameterMap);
        }

        Parameters inputParameters = ParametersFactory.create(inputParameterMap);
        Parameters connectionParameters = ParametersFactory.create(componentConnection);

        try {
            if (clusterElement instanceof ToolCallbackProviderFunction toolCallbackProviderFunction) {
                ToolCallbackProvider toolCallbackProvider = toolCallbackProviderFunction.apply(
                    inputParameters, connectionParameters, context);

                return readAndCloseToolCallbackProvider(toolCallbackProvider, componentName, clusterElementName);
            }

            if (clusterElement instanceof ActionToolFunction actionToolFunction &&
                context instanceof JobContextAware jobContextAware) {

                return performActionTool(
                    componentName, componentVersion, actionToolFunction, inputParameters, connectionParameters,
                    componentConnection, jobContextAware);
            }

            if (clusterElement instanceof ToolFunction toolFunction) {
                return toolFunction.apply(inputParameters, connectionParameters, context);
            }

            throw new ExecutionException(
                "Unsupported cluster element type: " + clusterElement.getClass()
                    .getName(),
                inputParameters, ClusterElementDefinitionErrorType.EXECUTE_PERFORM);
        } catch (Exception exception) {
            if (exception instanceof ProviderException) {
                throw (ProviderException) exception;
            }

            throw new ExecutionException(
                exception, inputParameterMap, ClusterElementDefinitionErrorType.EXECUTE_PERFORM);
        }
    }

    private Object doExecuteTool(
        String componentName, Integer componentVersion, String clusterElementName, Map<String, ?> inputParameterMap,
        Map<String, ?> extensionMap, Map<String, ComponentConnection> componentConnections,
        ClusterElementContext context) {

        Object clusterElement = getClusterElement(componentName, componentVersion, clusterElementName);

        Parameters inputParameters = ParametersFactory.create(inputParameterMap);
        Parameters connectionParameters = ParametersFactory.create(Map.of());
        Parameters extensions = ParametersFactory.create(extensionMap);

        try {
            if (clusterElement instanceof MultipleConnectionsToolFunction multipleConnectionsToolFunction) {
                return multipleConnectionsToolFunction.apply(
                    inputParameters, connectionParameters, extensions, componentConnections, context);
            }

            if (clusterElement instanceof ToolCallbackProviderFunction toolCallbackProviderFunction) {
                ToolCallbackProvider toolCallbackProvider = toolCallbackProviderFunction.apply(
                    inputParameters, connectionParameters, context);

                return readAndCloseToolCallbackProvider(toolCallbackProvider, componentName, clusterElementName);
            }

            if (clusterElement instanceof ActionToolFunction actionToolFunction &&
                context instanceof JobContextAware jobContextAware) {

                return performActionTool(
                    componentName, componentVersion, actionToolFunction, inputParameters, connectionParameters,
                    getFirstConnection(componentConnections), jobContextAware);
            }

            if (clusterElement instanceof ToolFunction toolFunction) {
                return toolFunction.apply(inputParameters, connectionParameters, context);
            }

            throw new ExecutionException(
                "Unsupported cluster element type: " + clusterElement.getClass()
                    .getName(),
                inputParameters, ClusterElementDefinitionErrorType.EXECUTE_PERFORM);
        } catch (Exception exception) {
            if (exception instanceof ProviderException) {
                throw (ProviderException) exception;
            }

            throw new ExecutionException(
                exception, inputParameterMap, ClusterElementDefinitionErrorType.EXECUTE_PERFORM);
        }
    }

    private static Object performActionTool(
        String componentName, int componentVersion, ActionToolFunction actionToolFunction,
        Parameters inputParameters, Parameters connectionParameters, @Nullable ComponentConnection componentConnection,
        JobContextAware jobContextAware) throws Exception {

        ActionContext actionContext = jobContextAware.toActionContext(
            componentName, componentVersion, actionToolFunction.actionName(), componentConnection);

        return actionToolFunction.perform(inputParameters, connectionParameters, actionContext);
    }

    private static @Nullable ComponentConnection getFirstConnection(
        Map<String, ComponentConnection> componentConnections) {

        if (componentConnections.isEmpty()) {
            return null;
        }

        Collection<ComponentConnection> connections = componentConnections.values();

        Iterator<ComponentConnection> iterator = connections.iterator();

        return iterator.next();
    }

    private String executeWorkflowNodeDescription(
        String componentName, int componentVersion, String clusterElementName, Map<String, ?> inputParameters,
        ClusterElementContext context) {

        WorkflowNodeDescriptionFunction workflowNodeDescriptionFunction = getWorkflowNodeDescriptionFunction(
            componentName, componentVersion, clusterElementName);

        try {
            return workflowNodeDescriptionFunction.apply(ParametersFactory.create(inputParameters), context);
        } catch (Exception e) {
            throw new ConfigurationException(
                e, inputParameters, ClusterElementDefinitionErrorType.EXECUTE_WORKFLOW_NODE_DESCRIPTION);
        }
    }

    private ComponentClusterElementDefinitionResult getComponentClusterElementDefinition(
        String componentName, @Nullable Integer componentVersion, String clusterElementName) {

        ComponentDefinition componentDefinition = componentDefinitionRegistry.getComponentDefinition(
            componentName, componentVersion);

        List<com.bytechef.component.definition.ClusterElementDefinition<?>> clusterElementDefinitions =
            componentDefinition.getClusterElements();

        return new ComponentClusterElementDefinitionResult(
            componentDefinition,
            clusterElementDefinitions.stream()
                .filter(clusterElementDefinition -> clusterElementName.equals(clusterElementDefinition.getName()))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException(
                    "Cluster element definition " + clusterElementName + " not found in component " + componentName)));
    }

    private PropertiesFunction getComponentPropertiesFunction(
        String componentName, int componentVersion, String clusterElementName, String propertyName,
        Parameters inputParameters, Parameters connectionParameters, Map<String, String> lookupDependsOnPaths,
        ClusterElementContext context) throws Exception {

        DynamicPropertiesProperty dynamicPropertiesProperty = (DynamicPropertiesProperty) componentDefinitionRegistry
            .getClusterElementProperty(
                componentName, componentVersion, clusterElementName, propertyName, inputParameters,
                connectionParameters, lookupDependsOnPaths, context);

        PropertiesDataSource<?> propertiesDataSource = dynamicPropertiesProperty.getDynamicPropertiesDataSource();

        PropertiesDataSource.BasePropertiesFunction basePropertiesFunction = propertiesDataSource.getProperties();

        if (basePropertiesFunction instanceof ActionDefinition.PropertiesFunction propertiesFunction) {
            return (inputParameters1, connectionParameters1, lookupDependsOnPaths1, context1) -> propertiesFunction
                .apply(
                    inputParameters1, connectionParameters1, lookupDependsOnPaths1,
                    new ActionContextAdapater(context1));
        } else {
            return (PropertiesFunction) propertiesDataSource.getProperties();
        }
    }

    @SuppressWarnings("unchecked")
    private OptionsFunction<?> getComponentOptionsFunction(
        String componentName, int componentVersion, String clusterElementName, String propertyName,
        Parameters inputParameters, Parameters connectionParameters, Map<String, String> lookupDependsOnPaths,
        ClusterElementContext context) throws Exception {

        DynamicOptionsProperty<?> dynamicOptionsProperty = (DynamicOptionsProperty<?>) componentDefinitionRegistry
            .getClusterElementProperty(
                componentName, componentVersion, clusterElementName, propertyName, inputParameters,
                connectionParameters, lookupDependsOnPaths, context);

        OptionsDataSource<?> optionsDataSource = dynamicOptionsProperty.getOptionsDataSource()
            .orElseThrow(() -> new IllegalArgumentException(
                "Options data source not found for property " + propertyName + " in cluster element " +
                    clusterElementName));

        OptionsDataSource.BaseOptionsFunction baseOptionsFunction = optionsDataSource.getOptions();

        if (baseOptionsFunction instanceof ActionDefinition.OptionsFunction<?> optionsFunction) {
            return (
                inputParameters1, connectionParameters1, lookupDependsOnPaths1, searchText,
                context1) -> (List<? extends com.bytechef.component.definition.Option<Object>>) optionsFunction.apply(
                    inputParameters1, connectionParameters1, lookupDependsOnPaths1, searchText,
                    new ActionContextAdapater(context1));
        } else {
            return (OptionsFunction<?>) baseOptionsFunction;
        }
    }

    static String getToolActionName(
        com.bytechef.component.definition.ClusterElementDefinition<?> clusterElementDefinition) {

        Object clusterElement = clusterElementDefinition.getElement();
        String actionName = null;

        if (clusterElement instanceof ActionToolFunction actionToolFunction) {
            actionName = actionToolFunction.actionName();
        } else if (clusterElement instanceof MultipleConnectionsToolFunction multipleConnectionsToolFunction) {
            actionName = multipleConnectionsToolFunction.actionName();
        }

        return actionName == null ? clusterElementDefinition.getName() : actionName;
    }

    private static @Nullable String getIcon(ComponentDefinition componentDefinition) {
        return componentDefinition.getIcon()
            .orElse(null);
    }

    private static Map<String, String> getLookupDependsOnPathsMap(List<String> lookupDependsOnPaths) {
        return MapUtils.toMap(lookupDependsOnPaths, item -> item.substring(item.lastIndexOf(".") + 1), item -> item);
    }

    private WorkflowNodeDescriptionFunction getWorkflowNodeDescriptionFunction(
        String componentName, int componentVersion, String triggerName) {

        ComponentDefinition componentDefinition = componentDefinitionRegistry.getComponentDefinition(
            componentName, componentVersion);

        com.bytechef.component.definition.ClusterElementDefinition<?> clusterElementDefinition =
            componentDefinitionRegistry.getClusterElementDefinition(componentName, componentVersion, triggerName);

        String componentTitle = componentDefinition.getTitle()
            .orElse(componentDefinition.getName());
        String operationTitle = clusterElementDefinition.getTitle()
            .orElse(clusterElementDefinition.getName());
        String operationDescription = clusterElementDefinition
            .getDescription()
            .orElse(null);

        return clusterElementDefinition.getWorkflowNodeDescription()
            .orElse((inputParameters, context) -> WorkflowNodeDescriptionUtils.renderComponentProperties(
                inputParameters, componentTitle, operationTitle, operationDescription));
    }

    private static @Nullable OutputResponse toOutputResponse(
        BaseOutputDefinition.@Nullable OutputResponse outputResponse) {

        if (outputResponse == null) {
            return null;
        }

        return SchemaUtils.toOutput(
            outputResponse, PropertyFactory.OUTPUT_FACTORY_FUNCTION, PropertyFactory.PROPERTY_FACTORY);
    }

    @SuppressWarnings("PMD.PreserveStackTrace")
    private void checkApprovalChannelEnabled(String componentName, int componentVersion, String clusterElementName) {
        try {
            checkToolEnabled(componentName, componentVersion, clusterElementName);
        } catch (ComponentDisabledException componentDisabledException) {
            throw componentDisabledException;
        } catch (RuntimeException exception) {
            log.warn(
                "Could not check whether channel {}/{} is disabled", componentName, clusterElementName, exception);

            throw new IllegalStateException(APPROVAL_CHANNEL_CHECK_FAILED_TEXT);
        }
    }

    private void checkComponentVisible(String componentName) {
        boolean visible = componentVisibilityProviders.stream()
            .allMatch(componentVisibilityProvider -> componentVisibilityProvider.isVisible(componentName));

        if (!visible) {
            throw new ComponentDisabledException(
                "Component '%s' is disabled by an administrator and cannot be executed.".formatted(componentName),
                ClusterElementDefinitionErrorType.COMPONENT_DISABLED);
        }
    }

    record ComponentClusterElementDefinitionResult(
        ComponentDefinition componentDefinition,
        com.bytechef.component.definition.ClusterElementDefinition<?> clusterElementDefinition) {
    }

    private record ConvertResult(
        Parameters inputParameters, Parameters connectionParameters, Map<String, String> lookupDependsOnPathsMap) {
    }
}
