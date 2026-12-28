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

import static com.bytechef.platform.component.exception.ActionDefinitionErrorType.EXECUTE_DYNAMIC_PROPERTIES;
import static com.bytechef.platform.component.exception.ActionDefinitionErrorType.EXECUTE_PERFORM;

import com.bytechef.commons.util.CollectionUtils;
import com.bytechef.commons.util.MapUtils;
import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.ActionDefinition.BaseOutputFunction;
import com.bytechef.component.definition.ActionDefinition.BasePerformFunction;
import com.bytechef.component.definition.ActionDefinition.BaseResumePerformFunction;
import com.bytechef.component.definition.ActionDefinition.BeforeResumeFunction;
import com.bytechef.component.definition.ActionDefinition.BeforeSuspendConsumer;
import com.bytechef.component.definition.ActionDefinition.BeforeTimeoutResumeFunction;
import com.bytechef.component.definition.ActionDefinition.OptionsFunction;
import com.bytechef.component.definition.ActionDefinition.OutputFunction;
import com.bytechef.component.definition.ActionDefinition.PerformFunction;
import com.bytechef.component.definition.ActionDefinition.PropertiesFunction;
import com.bytechef.component.definition.ActionDefinition.ResumePerformFunction;
import com.bytechef.component.definition.ActionDefinition.WorkflowNodeDescriptionFunction;
import com.bytechef.component.definition.ComponentDefinition;
import com.bytechef.component.definition.DynamicOptionsProperty;
import com.bytechef.component.definition.OptionsDataSource;
import com.bytechef.component.definition.OutputDefinition;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.PropertiesDataSource;
import com.bytechef.component.definition.Property.DynamicPropertiesProperty;
import com.bytechef.component.exception.ProviderException;
import com.bytechef.definition.BaseOutputDefinition;
import com.bytechef.definition.BaseProperty;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.exception.ExecutionException;
import com.bytechef.platform.ai.usage.AiUsageContext;
import com.bytechef.platform.ai.usage.AiUsageContextHolder;
import com.bytechef.platform.ai.usage.AiUsageSource;
import com.bytechef.platform.component.ComponentConnection;
import com.bytechef.platform.component.ComponentDefinitionRegistry;
import com.bytechef.platform.component.annotation.WithTokenRefresh;
import com.bytechef.platform.component.annotation.WithTokenRefresh.ComponentNameParam;
import com.bytechef.platform.component.annotation.WithTokenRefresh.ConnectionParam;
import com.bytechef.platform.component.context.ContextFactory;
import com.bytechef.platform.component.definition.ActionContextAware;
import com.bytechef.platform.component.definition.LogEntryBufferAware;
import com.bytechef.platform.component.definition.MultipleConnectionsOptionsFunction;
import com.bytechef.platform.component.definition.MultipleConnectionsOutputFunction;
import com.bytechef.platform.component.definition.MultipleConnectionsPerformFunction;
import com.bytechef.platform.component.definition.MultipleConnectionsResumePerformFunction;
import com.bytechef.platform.component.definition.MultipleConnectionsSseStreamResponsePerformFunction;
import com.bytechef.platform.component.definition.MultipleConnectionsStreamPerformFunction;
import com.bytechef.platform.component.definition.ParametersFactory;
import com.bytechef.platform.component.definition.PropertyFactory;
import com.bytechef.platform.component.definition.SuspendAwareSseEmitterHandler;
import com.bytechef.platform.component.domain.ActionDefinition;
import com.bytechef.platform.component.domain.Option;
import com.bytechef.platform.component.domain.OptionsDataSourceAware;
import com.bytechef.platform.component.domain.Property;
import com.bytechef.platform.component.exception.ActionDefinitionErrorType;
import com.bytechef.platform.component.visibility.ComponentVisibilityProvider;
import com.bytechef.platform.configuration.context.EnvironmentContext;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.domain.OutputResponse;
import com.bytechef.platform.util.PropertyUtils;
import com.bytechef.platform.util.SchemaUtils;
import com.bytechef.platform.util.WorkflowNodeDescriptionUtils;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;

/**
 * @author Ivica Cardic
 */
@Service("actionDefinitionService")
public class ActionDefinitionServiceImpl implements ActionDefinitionService {

    private final ClusterElementEnabledChecker clusterElementEnabledChecker;
    private final ComponentDefinitionRegistry componentDefinitionRegistry;
    private final ContextFactory contextFactory;
    private final List<ComponentVisibilityProvider> componentVisibilityProviders;

    @SuppressFBWarnings("EI2")
    public ActionDefinitionServiceImpl(
        @Lazy ComponentDefinitionRegistry componentDefinitionRegistry, ContextFactory contextFactory,
        List<ComponentVisibilityProvider> componentVisibilityProviders) {

        this.clusterElementEnabledChecker = new ClusterElementEnabledChecker(
            componentDefinitionRegistry, componentVisibilityProviders);
        this.componentDefinitionRegistry = componentDefinitionRegistry;
        this.contextFactory = contextFactory;
        this.componentVisibilityProviders = componentVisibilityProviders;
    }

    @Override
    public boolean actionDefinesConnection(String componentName, int componentVersion, String actionName) {
        if (!componentDefinitionRegistry.hasComponentDefinition(componentName, componentVersion)) {
            return false;
        }

        ComponentDefinition componentDefinition = componentDefinitionRegistry.getComponentDefinition(
            componentName, componentVersion);

        return componentDefinition.getConnection()
            .isPresent();
    }

    @Override
    @WithTokenRefresh(
        errorTypeClass = ActionDefinitionErrorType.class,
        errorTypeField = "EXECUTE_DYNAMIC_PROPERTIES")
    public List<Property> executeDynamicProperties(
        @ComponentNameParam String componentName, int componentVersion, String actionName,
        String propertyName, Map<String, ?> inputParameters, List<String> lookupDependsOnPaths, String workflowId,
        @ConnectionParam @Nullable ComponentConnection componentConnection) {

        ActionContext actionContext = contextFactory.createActionContext(
            componentName, componentVersion, actionName, null, null, null, null, workflowId, componentConnection, null,
            null, true);

        return doExecuteDynamicProperties(
            componentName, componentVersion, actionName, propertyName, inputParameters, lookupDependsOnPaths,
            componentConnection, actionContext);
    }

    @Override
    @WithTokenRefresh(
        errorTypeClass = ActionDefinitionErrorType.class,
        errorTypeField = "EXECUTE_OPTIONS")
    public List<Option> executeOptions(
        @ComponentNameParam String componentName, int componentVersion, String actionName,
        String propertyName, Map<String, ?> inputParameters, List<String> lookupDependsOnPaths, String searchText,
        @ConnectionParam @Nullable ComponentConnection componentConnection) {

        return executeOptions(
            componentName, componentVersion, actionName, propertyName, inputParameters, lookupDependsOnPaths,
            searchText, componentConnection, null);
    }

    @Override
    @WithTokenRefresh(
        errorTypeClass = ActionDefinitionErrorType.class,
        errorTypeField = "EXECUTE_OPTIONS")
    public List<Option> executeOptions(
        @ComponentNameParam String componentName, int componentVersion, String actionName,
        String propertyName, Map<String, ?> inputParameters, List<String> lookupDependsOnPaths, String searchText,
        @ConnectionParam @Nullable ComponentConnection componentConnection, @Nullable String workflowId) {

        ActionContext actionContext = contextFactory.createActionContext(
            componentName, componentVersion, actionName, null, null, null, null, workflowId, componentConnection, null,
            null, true);

        return doExecuteOptions(
            componentName, componentVersion, actionName, propertyName, inputParameters, lookupDependsOnPaths,
            searchText, componentConnection, actionContext);
    }

    @Override
    @WithTokenRefresh(
        errorTypeClass = ActionDefinitionErrorType.class,
        errorTypeField = "EXECUTE_OPTIONS")
    public List<Option> executeOptions(
        @ComponentNameParam String componentName, int componentVersion, String actionName,
        String propertyName, Map<String, ?> inputParameters, List<String> lookupDependsOnPaths, String searchText,
        @ConnectionParam Map<String, ComponentConnection> componentConnections, Map<String, ?> extensions) {

        return executeOptions(
            componentName, componentVersion, actionName, propertyName, inputParameters, lookupDependsOnPaths,
            searchText, componentConnections, extensions, null);
    }

    @Override
    @WithTokenRefresh(
        errorTypeClass = ActionDefinitionErrorType.class,
        errorTypeField = "EXECUTE_OPTIONS")
    public List<Option> executeOptions(
        @ComponentNameParam String componentName, int componentVersion, String actionName,
        String propertyName, Map<String, ?> inputParameters, List<String> lookupDependsOnPaths, String searchText,
        @ConnectionParam Map<String, ComponentConnection> componentConnections, Map<String, ?> extensions,
        @Nullable String workflowId) {

        ComponentConnection firstComponentConnection = getFirstComponentConnection(componentConnections);

        ActionContext actionContext = contextFactory.createActionContext(
            componentName, componentVersion, actionName, null, null, null, null, workflowId, firstComponentConnection,
            null, null, true);

        return doExecuteMultipleConnectionsOptions(
            componentName, componentVersion, actionName, propertyName, inputParameters, lookupDependsOnPaths,
            searchText, componentConnections, extensions, actionContext);
    }

    @Override
    @WithTokenRefresh(
        errorTypeClass = ActionDefinitionErrorType.class,
        errorTypeField = "EXECUTE_OUTPUT")
    public @Nullable OutputResponse executeOutput(
        @ComponentNameParam String componentName, int componentVersion, String actionName,
        Map<String, ?> inputParameters, @ConnectionParam Map<String, ComponentConnection> componentConnections) {

        return executeOutput(componentName, componentVersion, actionName, inputParameters, componentConnections, null);
    }

    @Override
    @WithTokenRefresh(
        errorTypeClass = ActionDefinitionErrorType.class,
        errorTypeField = "EXECUTE_OUTPUT")
    public @Nullable OutputResponse executeOutput(
        @ComponentNameParam String componentName, int componentVersion, String actionName,
        Map<String, ?> inputParameters, @ConnectionParam Map<String, ComponentConnection> componentConnections,
        @Nullable String workflowId) {

        BaseOutputFunction baseOutputFunction = (BaseOutputFunction) componentDefinitionRegistry
            .getActionDefinition(componentName, componentVersion, actionName)
            .getOutputDefinition()
            .flatMap(OutputDefinition::getOutput)
            .orElse(null);

        if (baseOutputFunction == null) {
            return null;
        }

        if (baseOutputFunction instanceof OutputFunction outputFunction) {
            ComponentConnection firstComponentConnection = getFirstComponentConnection(componentConnections);

            ActionContext actionContext = contextFactory.createActionContext(
                componentName, componentVersion, actionName, null, null, null, null, workflowId,
                firstComponentConnection, null, null, true);

            return executeSingleConnectionOutput(
                outputFunction, inputParameters, firstComponentConnection, actionContext);
        } else {
            ActionContext actionContext = contextFactory.createActionContext(
                componentName, componentVersion, actionName, null, null, null, null, workflowId, null, null, null,
                true);

            return executeMultipleConnectionsOutput(
                (MultipleConnectionsOutputFunction) baseOutputFunction, inputParameters, componentConnections, Map.of(),
                actionContext);
        }
    }

    @Override
    @WithTokenRefresh(
        errorTypeClass = ActionDefinitionErrorType.class,
        errorTypeField = "EXECUTE_PERFORM")
    public Object executePerform(
        @ComponentNameParam String componentName, int componentVersion, String actionName, Long jobPrincipalId,
        Long jobPrincipalWorkflowId, Long jobId, @Nullable Long taskExecutionId, String workflowId,
        Map<String, ?> inputParameters, @ConnectionParam Map<String, ComponentConnection> componentConnections,
        Map<String, ?> extensions, @Nullable Long environmentId, boolean editorEnvironment, PlatformType type,
        @Nullable Map<String, ?> continueParameters, @Nullable Map<String, ?> resumeData,
        @Nullable Instant suspendExpiresAt) {

        return executePerform(
            componentName, componentVersion, actionName, jobPrincipalId, jobPrincipalWorkflowId, jobId,
            taskExecutionId, workflowId, inputParameters, componentConnections, extensions, environmentId,
            editorEnvironment, type, continueParameters, resumeData, suspendExpiresAt, false, null);
    }

    @Override
    @WithTokenRefresh(
        errorTypeClass = ActionDefinitionErrorType.class,
        errorTypeField = "EXECUTE_PERFORM")
    public Object executePerform(
        @ComponentNameParam String componentName, int componentVersion, String actionName, Long jobPrincipalId,
        Long jobPrincipalWorkflowId, Long jobId, @Nullable Long taskExecutionId, String workflowId,
        Map<String, ?> inputParameters, @ConnectionParam Map<String, ComponentConnection> componentConnections,
        Map<String, ?> extensions, @Nullable Long environmentId, boolean editorEnvironment, PlatformType type,
        @Nullable Map<String, ?> continueParameters, @Nullable Map<String, ?> resumeData,
        @Nullable Instant suspendExpiresAt, boolean pausableTestRun) {

        return executePerform(
            componentName, componentVersion, actionName, jobPrincipalId, jobPrincipalWorkflowId, jobId,
            taskExecutionId, workflowId, inputParameters, componentConnections, extensions, environmentId,
            editorEnvironment, type, continueParameters, resumeData, suspendExpiresAt, pausableTestRun, null);
    }

    @Override
    @WithTokenRefresh(
        errorTypeClass = ActionDefinitionErrorType.class,
        errorTypeField = "EXECUTE_PERFORM")
    public Object executePerform(
        @ComponentNameParam String componentName, int componentVersion, String actionName, Long jobPrincipalId,
        Long jobPrincipalWorkflowId, Long jobId, @Nullable Long taskExecutionId, String workflowId,
        Map<String, ?> inputParameters, @ConnectionParam Map<String, ComponentConnection> componentConnections,
        Map<String, ?> extensions, @Nullable Long environmentId, boolean editorEnvironment, PlatformType type,
        @Nullable Map<String, ?> continueParameters, @Nullable Map<String, ?> resumeData,
        @Nullable Instant suspendExpiresAt, boolean pausableTestRun, @Nullable String idempotencyKey) {

        Environment previousEnvironment = EnvironmentContext.fetchCurrentEnvironment();

        if (environmentId != null) {
            EnvironmentContext.set(environmentId.intValue());
        }

        try {
            AiUsageContext aiUsageContext = createAiUsageContext(
                componentName, jobPrincipalId, jobId, taskExecutionId, workflowId, environmentId, type);

            return AiUsageContextHolder.callWith(
                aiUsageContext,
                () -> doExecutePerform(
                    componentName, componentVersion, actionName, jobPrincipalId, jobPrincipalWorkflowId, jobId,
                    taskExecutionId, workflowId, inputParameters, componentConnections, extensions, environmentId,
                    editorEnvironment, type, continueParameters, resumeData, suspendExpiresAt, pausableTestRun,
                    idempotencyKey));
        } finally {
            if (environmentId != null) {
                if (previousEnvironment == null) {
                    EnvironmentContext.clear();
                } else {
                    EnvironmentContext.set(previousEnvironment);
                }
            }
        }
    }

    private static AiUsageContext createAiUsageContext(
        String componentName, @Nullable Long jobPrincipalId, @Nullable Long jobId, @Nullable Long taskExecutionId,
        @Nullable String workflowId, @Nullable Long environmentId, @Nullable PlatformType type) {

        AiUsageContext currentAiUsageContext = AiUsageContextHolder.fetchCurrent();

        if (currentAiUsageContext != null && jobId == null) {
            return currentAiUsageContext.withComponentName(componentName);
        }

        AiUsageContext.Builder builder = AiUsageContext.builder(
            jobId == null && workflowId == null ? AiUsageSource.OTHER : AiUsageSource.WORKFLOW);

        return builder.componentName(componentName)
            .environmentId(environmentId)
            .jobId(jobId)
            .jobPrincipalId(jobPrincipalId)
            .platformType(type)
            .taskExecutionId(taskExecutionId)
            .userId(currentAiUsageContext == null ? null : currentAiUsageContext.userId())
            .workflowId(workflowId)
            .build();
    }

    private Object doExecutePerform(
        String componentName, int componentVersion, String actionName, Long jobPrincipalId,
        Long jobPrincipalWorkflowId, Long jobId, @Nullable Long taskExecutionId, String workflowId,
        Map<String, ?> inputParameters, Map<String, ComponentConnection> componentConnections,
        Map<String, ?> extensions, @Nullable Long environmentId, boolean editorEnvironment, PlatformType type,
        @Nullable Map<String, ?> continueParameters, @Nullable Map<String, ?> resumeData,
        @Nullable Instant suspendExpiresAt, boolean pausableTestRun, @Nullable String idempotencyKey) {

        checkComponentVisible(componentName);
        checkActionVisible(componentName, actionName);

        clusterElementEnabledChecker.checkClusterElementsEnabled(
            componentName, componentVersion, actionName, extensions);

        com.bytechef.component.definition.ActionDefinition actionDefinition = componentDefinitionRegistry
            .getActionDefinition(componentName, componentVersion, actionName);

        Optional<? extends BaseResumePerformFunction> resumePerformOptional = actionDefinition.getResumePerform();

        ActionContext actionContext = null;

        try {
            if (continueParameters == null || resumePerformOptional.isEmpty()) {
                BasePerformFunction basePerformFunction = actionDefinition.getPerform()
                    .orElseThrow(() -> new IllegalArgumentException("Perform function is not defined."));

                Object result;

                if (basePerformFunction instanceof PerformFunction performFunction) {
                    ComponentConnection firstComponentConnection = getFirstComponentConnection(componentConnections);

                    actionContext = contextFactory.createActionContext(
                        componentName, componentVersion, actionName, jobPrincipalId, jobPrincipalWorkflowId, jobId,
                        taskExecutionId, workflowId, firstComponentConnection, environmentId, type,
                        editorEnvironment, pausableTestRun, idempotencyKey);

                    result = executeSingleConnectionPerform(
                        performFunction, inputParameters, firstComponentConnection, actionContext);
                } else {
                    actionContext = contextFactory.createActionContext(
                        componentName, componentVersion, actionName, jobPrincipalId, jobPrincipalWorkflowId, jobId,
                        taskExecutionId, workflowId, null, environmentId, type, editorEnvironment,
                        pausableTestRun, idempotencyKey);

                    if (basePerformFunction instanceof MultipleConnectionsPerformFunction performFunction) {
                        result = executeMultipleConnectionsPerform(
                            performFunction, inputParameters, componentConnections, extensions, actionContext);
                    } else if (basePerformFunction instanceof MultipleConnectionsStreamPerformFunction performFunction) {
                        result = executeMultipleConnectionsStreamPerform(
                            performFunction, inputParameters, componentConnections, extensions, actionContext);
                    } else {
                        result = executeMultipleConnectionsSseStreamResponsePerform(
                            (MultipleConnectionsSseStreamResponsePerformFunction) basePerformFunction,
                            inputParameters, componentConnections, extensions, actionContext);
                    }
                }

                return checkSuspend(actionDefinition, actionContext, result);
            } else {
                BaseResumePerformFunction baseResumePerformFunction = resumePerformOptional.get();

                Object result;

                if (baseResumePerformFunction instanceof ResumePerformFunction resumePerformFunction) {
                    ComponentConnection firstComponentConnection = getFirstComponentConnection(componentConnections);

                    actionContext = contextFactory.createActionContext(
                        componentName, componentVersion, actionName, jobPrincipalId, jobPrincipalWorkflowId, jobId,
                        taskExecutionId, workflowId, firstComponentConnection, environmentId, type,
                        editorEnvironment, pausableTestRun, idempotencyKey);

                    result = executeSingleConnectionResumePerform(
                        actionDefinition, resumePerformFunction, inputParameters, continueParameters, resumeData,
                        suspendExpiresAt, firstComponentConnection, actionContext);
                } else if (baseResumePerformFunction instanceof MultipleConnectionsResumePerformFunction resumePerformFunction) {
                    actionContext = contextFactory.createActionContext(
                        componentName, componentVersion, actionName, jobPrincipalId, jobPrincipalWorkflowId, jobId,
                        taskExecutionId, workflowId, null, environmentId, type, editorEnvironment,
                        pausableTestRun, idempotencyKey);

                    result = executeMultipleConnectionsResumePerform(
                        actionDefinition, resumePerformFunction, inputParameters, componentConnections, extensions,
                        continueParameters, resumeData, suspendExpiresAt, actionContext);
                } else {
                    throw new IllegalArgumentException(
                        "Unsupported resume perform function type: " +
                            baseResumePerformFunction.getClass()
                                .getName());
                }

                return checkSuspend(actionDefinition, actionContext, result);
            }
        } finally {
            if (actionContext instanceof LogEntryBufferAware logEntryBufferAware) {
                logEntryBufferAware.flushLogEntries();
            }
        }
    }

    @Override
    @WithTokenRefresh(
        errorTypeClass = ActionDefinitionErrorType.class,
        errorTypeField = "EXECUTE_PERFORM")
    public Object executePerformForPolyglot(
        @ComponentNameParam String componentName, int componentVersion, String actionName,
        Map<String, ?> inputParameters, @ConnectionParam @Nullable ComponentConnection componentConnection,
        Map<String, ? extends ComponentConnection> componentConnections, Map<String, ?> extensions,
        @Nullable Long environmentId, ActionContext context) {

        checkComponentVisible(componentName);
        checkActionVisible(componentName, actionName);

        clusterElementEnabledChecker.checkClusterElementsEnabled(
            componentName, componentVersion, actionName, extensions);

        BasePerformFunction basePerformFunction = componentDefinitionRegistry
            .getActionDefinition(componentName, componentVersion, actionName)
            .getPerform()
            .orElseThrow(() -> new IllegalArgumentException("Perform function is not defined."));

        AiUsageContext aiUsageContext = createAiUsageContext(
            componentName, null, null, null, null, environmentId, null);

        if (basePerformFunction instanceof PerformFunction performFunction) {
            return AiUsageContextHolder.callWith(
                aiUsageContext,
                () -> executeSingleConnectionPerform(performFunction, inputParameters, componentConnection, context));
        }

        if (basePerformFunction instanceof MultipleConnectionsPerformFunction performFunction) {
            Map<String, ComponentConnection> connections = new HashMap<>(componentConnections);

            if (componentConnection != null) {
                connections.putIfAbsent(componentName, componentConnection);
            }

            return AiUsageContextHolder.callWith(
                aiUsageContext,
                () -> executeMultipleConnectionsPerform(
                    performFunction, inputParameters, connections, extensions, context));
        }

        throw new IllegalArgumentException(
            ("Action %s of component %s cannot be invoked from code: its perform streams its result to a sink that "
                + "only a workflow node provides").formatted(actionName, componentName));
    }

    @Override
    public ProviderException executeProcessErrorResponse(
        String componentName, int componentVersion, int connectionVersion, @Nullable String componentOperationName,
        int statusCode, Object body, Map<String, List<String>> headers) {

        com.bytechef.component.definition.ActionDefinition actionDefinition =
            componentDefinitionRegistry.getActionDefinition(componentName, componentVersion, componentOperationName);
        ActionContext actionContext = contextFactory.createActionContext(
            componentName, componentVersion, componentOperationName, null, null, null, null, null, null, null, null,
            false);

        try {
            return actionDefinition.getProcessErrorResponse()
                .orElseGet(() -> (statusCode1, body1, headers1, context1) -> ProviderException.getProviderException(
                    statusCode1, body1, headers1))
                .apply(statusCode, body, headers, actionContext);
        } catch (Exception e) {
            throw new ExecutionException(e, ActionDefinitionErrorType.EXECUTE_PROCESS_ERROR_RESPONSE);
        }
    }

    @Override
    public String executeWorkflowNodeDescription(
        String componentName, int componentVersion, String actionName, Map<String, ?> inputParameters) {

        WorkflowNodeDescriptionFunction workflowNodeDescriptionFunction =
            getWorkflowNodeDescriptionFunction(componentName, componentVersion, actionName);
        ActionContext actionContext = contextFactory.createActionContext(
            componentName, componentVersion, actionName, null, null, null, null, null, null, null, null, true);

        try {
            return workflowNodeDescriptionFunction.apply(ParametersFactory.create(inputParameters), actionContext);
        } catch (Exception e) {
            throw new ConfigurationException(
                e, inputParameters, ActionDefinitionErrorType.EXECUTE_WORKFLOW_NODE_DESCRIPTION);
        }
    }

    @Override
    public ActionDefinition getActionDefinition(String componentName, int componentVersion, String actionName) {
        return new ActionDefinition(
            doGetActionDefinition(componentName, componentVersion, actionName), componentName, componentVersion);
    }

    @Override
    public List<ActionDefinition> getActionDefinitions(String componentName, int componentVersion) {
        return componentDefinitionRegistry.getActionDefinitions(componentName, componentVersion)
            .stream()
            .filter(actionDefinition -> componentVisibilityProviders.stream()
                .allMatch(componentVisibilityProvider -> componentVisibilityProvider.isActionVisible(
                    componentName, actionDefinition.getName())))
            .map(actionDefinition -> new ActionDefinition(actionDefinition, componentName, componentVersion))
            .toList();
    }

    @Override
    public List<String> getPropertyLookupDependsOn(
        String componentName, int componentVersion, String actionName, String propertyName) {

        if (!componentDefinitionRegistry.hasComponentDefinition(componentName, componentVersion)) {
            return List.of();
        }

        Property property = findActionProperty(componentName, componentVersion, actionName, propertyName);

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
    public boolean isDynamicOutputDefined(String componentName, int componentVersion, String actionName) {
        ActionDefinition actionDefinition = getActionDefinition(componentName, componentVersion, actionName);

        return actionDefinition.isOutputFunctionDefined();
    }

    @Override
    public boolean propertyHasOptionsDataSource(
        String componentName, int componentVersion, String actionName, String propertyName) {

        if (!componentDefinitionRegistry.hasComponentDefinition(componentName, componentVersion)) {
            return false;
        }

        Property property = findActionProperty(componentName, componentVersion, actionName, propertyName);

        if (!(property instanceof OptionsDataSourceAware optionsDataSourceAware)) {
            return false;
        }

        return optionsDataSourceAware.getOptionsDataSource() != null;
    }

    private com.bytechef.component.definition.ActionDefinition doGetActionDefinition(
        String componentName, int componentVersion, String actionName) {

        if (componentDefinitionRegistry.hasComponentDefinition(componentName, componentVersion)) {
            return componentDefinitionRegistry.getActionDefinition(componentName, componentVersion, actionName);
        }

        return componentDefinitionRegistry.getActionDefinition("missing", 1, "missing");
    }

    private @Nullable Property findActionProperty(
        String componentName, int componentVersion, String actionName, String propertyName) {

        if (!componentDefinitionRegistry.hasComponentDefinition(componentName, componentVersion)) {
            return null;
        }

        com.bytechef.component.definition.ActionDefinition actionDefinition = doGetActionDefinition(
            componentName, componentVersion, actionName);

        List<? extends BaseProperty> properties = actionDefinition.getProperties();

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
        String componentName, int componentVersion, String actionName, String propertyName,
        Map<String, ?> inputParameters, List<String> lookupDependsOnPaths,
        @Nullable ComponentConnection componentConnection, ActionContext context) {

        ConvertResult convertResult = convert(inputParameters, lookupDependsOnPaths, componentConnection);

        try {
            PropertiesFunction propertiesFunction = getComponentPropertiesFunction(
                componentName, componentVersion, actionName, propertyName, convertResult.inputParameters,
                convertResult.connectionParameters, convertResult.lookupDependsOnPathsMap, context);

            return propertiesFunction
                .apply(
                    convertResult.inputParameters, convertResult.connectionParameters,
                    convertResult.lookupDependsOnPathsMap, context)
                .stream()
                .map(valueProperty -> (Property) Property.toProperty(valueProperty))
                .toList();
        } catch (Exception e) {
            if (e instanceof ProviderException) {
                throw (ProviderException) e;
            }

            throw new ConfigurationException(e, inputParameters, EXECUTE_DYNAMIC_PROPERTIES);
        }
    }

    private @Nullable OutputResponse executeMultipleConnectionsOutput(
        MultipleConnectionsOutputFunction outputFunction, Map<String, ?> inputParameters,
        Map<String, ComponentConnection> connections, Map<String, ?> extensions, ActionContext context) {

        try {
            BaseOutputDefinition.OutputResponse outputResponse = outputFunction.apply(
                ParametersFactory.create(inputParameters), connections, ParametersFactory.create(extensions), context);

            return toOutputResponse(outputResponse);
        } catch (Exception e) {
            throw new ConfigurationException(e, inputParameters, ActionDefinitionErrorType.EXECUTE_OUTPUT);
        }
    }

    private Object executeMultipleConnectionsPerform(
        MultipleConnectionsPerformFunction performFunction, Map<String, ?> inputParameters,
        Map<String, ComponentConnection> componentConnections, Map<String, ?> extensions, ActionContext context) {

        try {
            return performFunction.apply(
                ParametersFactory.create(inputParameters), componentConnections, ParametersFactory.create(extensions),
                context);
        } catch (Exception e) {
            throw new ExecutionException(toUserFriendlyMessage(e), e, inputParameters, EXECUTE_PERFORM);
        }
    }

    private Object executeMultipleConnectionsStreamPerform(
        MultipleConnectionsStreamPerformFunction performFunction, Map<String, ?> inputParameters,
        Map<String, ComponentConnection> componentConnections, Map<String, ?> extensions, ActionContext context) {

        try {
            return performFunction.apply(
                ParametersFactory.create(inputParameters), componentConnections, ParametersFactory.create(extensions),
                context);
        } catch (Exception e) {
            throw new ExecutionException(toUserFriendlyMessage(e), e, inputParameters, EXECUTE_PERFORM);
        }
    }

    private Object executeMultipleConnectionsSseStreamResponsePerform(
        MultipleConnectionsSseStreamResponsePerformFunction performFunction, Map<String, ?> inputParameters,
        Map<String, ComponentConnection> componentConnections, Map<String, ?> extensions, ActionContext context) {

        try {
            return performFunction.apply(
                ParametersFactory.create(inputParameters), componentConnections, ParametersFactory.create(extensions),
                context);
        } catch (Exception e) {
            throw new ExecutionException(toUserFriendlyMessage(e), e, inputParameters, EXECUTE_PERFORM);
        }
    }

    private List<Option> doExecuteOptions(
        String componentName, int componentVersion, String actionName, String propertyName,
        Map<String, ?> inputParameters, List<String> lookupDependsOnPaths, String searchText,
        @Nullable ComponentConnection componentConnection, ActionContext context) {

        try {
            ConvertResult convertResult = convert(inputParameters, lookupDependsOnPaths, componentConnection);

            OptionsDataSource.BaseOptionsFunction baseOptionsFunction = getComponentBaseOptionsFunction(
                componentName, componentVersion, actionName, propertyName, convertResult.inputParameters(),
                convertResult.connectionParameters(), convertResult.lookupDependsOnPathsMap(), context);

            OptionsFunction<?> optionsFunction = (OptionsFunction<?>) baseOptionsFunction;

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

            throw new ConfigurationException(e, inputParameters, ActionDefinitionErrorType.EXECUTE_OPTIONS);
        }
    }

    private List<Option> doExecuteMultipleConnectionsOptions(
        String componentName, int componentVersion, String actionName, String propertyName,
        Map<String, ?> inputParameters, List<String> lookupDependsOnPaths, String searchText,
        Map<String, ComponentConnection> componentConnections, Map<String, ?> extensions, ActionContext context) {

        try {
            ComponentConnection firstComponentConnection = getFirstComponentConnection(componentConnections);
            ConvertResult convertResult = convert(inputParameters, lookupDependsOnPaths, firstComponentConnection);

            OptionsDataSource.BaseOptionsFunction baseOptionsFunction = getComponentBaseOptionsFunction(
                componentName, componentVersion, actionName, propertyName, convertResult.inputParameters(),
                convertResult.connectionParameters(), convertResult.lookupDependsOnPathsMap(), context);

            if (baseOptionsFunction instanceof MultipleConnectionsOptionsFunction<?> multipleConnectionsOptionsFunction) {

                return multipleConnectionsOptionsFunction
                    .apply(
                        convertResult.inputParameters(), componentConnections, ParametersFactory.create(extensions),
                        context)
                    .stream()
                    .map(Option::new)
                    .toList();
            }

            OptionsFunction<?> optionsFunction = (OptionsFunction<?>) baseOptionsFunction;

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

            throw new ConfigurationException(e, inputParameters, ActionDefinitionErrorType.EXECUTE_OPTIONS);
        }
    }

    private @Nullable OutputResponse executeSingleConnectionOutput(
        OutputFunction outputFunction, Map<String, ?> inputParameters,
        @Nullable ComponentConnection componentConnection, ActionContext context) {

        try {
            BaseOutputDefinition.OutputResponse outputResponse = outputFunction.apply(
                ParametersFactory.create(inputParameters), ParametersFactory.create(componentConnection),
                context);

            return toOutputResponse(outputResponse);
        } catch (Exception e) {
            if (e instanceof ProviderException) {
                throw (ProviderException) e;
            }

            throw new ConfigurationException(e, inputParameters, ActionDefinitionErrorType.EXECUTE_OUTPUT);
        }
    }

    private Object executeSingleConnectionResumePerform(
        com.bytechef.component.definition.ActionDefinition actionDefinition,
        ResumePerformFunction resumePerformFunction, Map<String, ?> inputParameters, Map<String, ?> continueParameters,
        @Nullable Map<String, ?> resumeData, @Nullable Instant suspendExpiresAt,
        @Nullable ComponentConnection componentConnection, ActionContext context) {

        try {
            Map<String, ?> mergedInputParameters = mergeResumeInputParameters(
                actionDefinition, inputParameters, continueParameters, suspendExpiresAt, context);

            return resumePerformFunction.apply(
                ParametersFactory.create(mergedInputParameters), ParametersFactory.create(componentConnection),
                ParametersFactory.create(continueParameters), ParametersFactory.create(resumeData),
                context);
        } catch (Exception exception) {
            if (exception instanceof ProviderException) {
                throw (ProviderException) exception;
            }

            throw new ExecutionException(
                toUserFriendlyMessage(exception), exception, inputParameters,
                EXECUTE_PERFORM);
        }
    }

    private Object executeMultipleConnectionsResumePerform(
        com.bytechef.component.definition.ActionDefinition actionDefinition,
        MultipleConnectionsResumePerformFunction resumePerformFunction, Map<String, ?> inputParameters,
        Map<String, ComponentConnection> componentConnections, Map<String, ?> extensions,
        Map<String, ?> continueParameters, @Nullable Map<String, ?> resumeData, @Nullable Instant suspendExpiresAt,
        ActionContext context) {

        try {
            Map<String, ?> mergedInputParameters = mergeResumeInputParameters(
                actionDefinition, inputParameters, continueParameters, suspendExpiresAt, context);

            return resumePerformFunction.apply(
                ParametersFactory.create(mergedInputParameters), componentConnections,
                ParametersFactory.create(extensions), ParametersFactory.create(continueParameters),
                ParametersFactory.create(resumeData), context);
        } catch (Exception exception) {
            if (exception instanceof ProviderException) {
                throw (ProviderException) exception;
            }

            throw new ExecutionException(
                toUserFriendlyMessage(exception), exception, inputParameters,
                EXECUTE_PERFORM);
        }
    }

    private static Map<String, ?> mergeResumeInputParameters(
        com.bytechef.component.definition.ActionDefinition actionDefinition, Map<String, ?> inputParameters,
        Map<String, ?> continueParameters, @Nullable Instant suspendExpiresAt, ActionContext context)
        throws Exception {

        Map<String, Object> mergedInputParameters = new HashMap<>(inputParameters);

        if (suspendExpiresAt != null) {
            Optional<BeforeTimeoutResumeFunction> beforeTimeoutResumeOptional =
                actionDefinition.getBeforeTimeoutResume();

            if (beforeTimeoutResumeOptional.isPresent()) {
                BeforeTimeoutResumeFunction beforeTimeoutResumeFunction = beforeTimeoutResumeOptional.get();

                Optional<Map<String, ?>> additionalParameters = beforeTimeoutResumeFunction.apply(
                    ParametersFactory.create(inputParameters), ParametersFactory.create(continueParameters),
                    context);

                additionalParameters.ifPresent(mergedInputParameters::putAll);
            }
        } else {
            Optional<BeforeResumeFunction> beforeResumeOptional = actionDefinition.getBeforeResume();

            if (beforeResumeOptional.isPresent()) {
                BeforeResumeFunction beforeResumeFunction = beforeResumeOptional.get();

                Optional<Map<String, ?>> additionalParameters = beforeResumeFunction.apply(
                    null, ParametersFactory.create(mergedInputParameters),
                    ParametersFactory.create(continueParameters), context);

                additionalParameters.ifPresent(mergedInputParameters::putAll);
            }
        }

        return mergedInputParameters;
    }

    private Object checkSuspend(
        com.bytechef.component.definition.ActionDefinition actionDefinition, ActionContext actionContext,
        Object performResult) {

        if (actionContext instanceof ActionContextAware actionContextAware) {
            ActionContext.Suspend suspend = actionContextAware.getSuspend();

            if (suspend != null) {
                invokeBeforeSuspend(actionDefinition, actionContextAware, suspend);

                return Objects.requireNonNull(actionContextAware.getSuspend());
            }

            if (performResult instanceof SuspendAwareSseEmitterHandler suspendAwareSseEmitterHandler) {
                return suspendAwareSseEmitterHandler.withBeforeSuspend(
                    streamSuspend -> invokeBeforeSuspend(actionDefinition, actionContextAware, streamSuspend));
            }
        }

        return performResult;
    }

    private void invokeBeforeSuspend(
        com.bytechef.component.definition.ActionDefinition actionDefinition, ActionContextAware actionContextAware,
        ActionContext.Suspend suspend) {

        Optional<BeforeSuspendConsumer> beforeSuspendOptional = actionDefinition.getBeforeSuspend();

        if (beforeSuspendOptional.isEmpty()) {
            return;
        }

        try {
            BeforeSuspendConsumer beforeSuspendConsumer = beforeSuspendOptional.get();

            beforeSuspendConsumer.apply(
                actionContextAware.getResumeUrl(), suspend.expiresAt(),
                ParametersFactory.create(suspend.continueParameters()), actionContextAware);
        } catch (Exception exception) {
            throw new ExecutionException(toUserFriendlyMessage(exception), exception, Map.of(), EXECUTE_PERFORM);
        }
    }

    private Object executeSingleConnectionPerform(
        PerformFunction performFunction, Map<String, ?> inputParameters,
        @Nullable ComponentConnection componentConnection, ActionContext context) throws ExecutionException {

        try {
            return performFunction.apply(
                ParametersFactory.create(inputParameters), ParametersFactory.create(componentConnection),
                context);
        } catch (Exception e) {
            if (e instanceof ProviderException) {
                throw (ProviderException) e;
            }

            throw new ExecutionException(
                toUserFriendlyMessage(e), e, inputParameters, EXECUTE_PERFORM);
        }
    }

    private OptionsDataSource.BaseOptionsFunction getComponentBaseOptionsFunction(
        String componentName, int componentVersion, String actionName, String propertyName,
        Parameters inputParameters, Parameters connectionParameters, Map<String, String> lookupDependsOnPaths,
        ActionContext context) throws Exception {

        DynamicOptionsProperty<?> dynamicOptionsProperty = (DynamicOptionsProperty<?>) componentDefinitionRegistry
            .getActionProperty(
                componentName, componentVersion, actionName, propertyName, inputParameters, connectionParameters,
                lookupDependsOnPaths, context);

        OptionsDataSource<?> optionsDataSource = dynamicOptionsProperty.getOptionsDataSource()
            .orElseThrow(() -> new IllegalArgumentException("Options data source is not defined."));

        return optionsDataSource.getOptions();
    }

    private PropertiesFunction getComponentPropertiesFunction(
        String componentName, int componentVersion, String actionName, String propertyName,
        Parameters inputParameters, Parameters connectionParameters, Map<String, String> lookupDependsOnPaths,
        ActionContext context) throws Exception {

        DynamicPropertiesProperty dynamicPropertiesProperty = (DynamicPropertiesProperty) componentDefinitionRegistry
            .getActionProperty(
                componentName, componentVersion, actionName, propertyName, inputParameters, connectionParameters,
                lookupDependsOnPaths, context);

        PropertiesDataSource<?> propertiesDataSource = dynamicPropertiesProperty.getDynamicPropertiesDataSource();

        return (PropertiesFunction) propertiesDataSource.getProperties();
    }

    private WorkflowNodeDescriptionFunction
        getWorkflowNodeDescriptionFunction(String componentName, int componentVersion, String actionName) {

        if (!componentDefinitionRegistry.hasComponentDefinition(componentName, componentVersion)) {
            componentName = "missing";
            componentVersion = 1;
            actionName = "missing";
        }

        ComponentDefinition componentDefinition = componentDefinitionRegistry.getComponentDefinition(
            componentName, componentVersion);
        com.bytechef.component.definition.ActionDefinition actionDefinition =
            componentDefinitionRegistry.getActionDefinition(componentName, componentVersion, actionName);

        Optional<String> componentDefinitionTitle = componentDefinition.getTitle();
        Optional<String> actionDefinitionTitle = actionDefinition.getTitle();
        Optional<String> actionDefinitionDescription = actionDefinition.getDescription();

        return actionDefinition.getWorkflowNodeDescription()
            .orElse((inputParameters, context) -> WorkflowNodeDescriptionUtils.renderComponentProperties(
                inputParameters, componentDefinitionTitle.orElse(componentDefinition.getName()),
                actionDefinitionTitle.orElse(actionDefinition.getName()),
                actionDefinitionDescription.orElse(null)));
    }

    private static Map<String, String> getLookupDependsOnPathsMap(List<String> lookupDependsOnPaths) {
        return MapUtils.toMap(lookupDependsOnPaths, item -> item.substring(item.lastIndexOf(".") + 1), item -> item);
    }

    private @Nullable ComponentConnection
        getFirstComponentConnection(Map<String, ComponentConnection> componentConnections) {
        Set<Map.Entry<String, ComponentConnection>> entries = componentConnections.entrySet();

        return !entries.isEmpty() ? CollectionUtils.getFirstMap(entries, Map.Entry::getValue) : null;
    }

    private static @Nullable OutputResponse toOutputResponse(
        BaseOutputDefinition.@Nullable OutputResponse outputResponse) {

        if (outputResponse == null) {
            return null;
        }

        return SchemaUtils.toOutput(
            outputResponse, PropertyFactory.OUTPUT_FACTORY_FUNCTION, PropertyFactory.PROPERTY_FACTORY);
    }

    private static String toUserFriendlyMessage(Exception exception) {
        Throwable rootCause = exception;

        while (rootCause.getCause() != null) {
            rootCause = rootCause.getCause();
        }

        String originalMessage = rootCause.getMessage();

        if (originalMessage == null) {
            return exception.getMessage();
        }

        String rootCauseClassName = rootCause.getClass()
            .getSimpleName();

        if (rootCauseClassName.equals("MismatchedInputException") &&
            originalMessage.contains("ArrayList") && originalMessage.contains("String value")) {

            return """
                Type mismatch: a parameter value was passed as a plain string, but the platform expects an array \
                (e.g., use ["value"] instead of "value"). This commonly happens with 'headers' or 'queryParameters' \
                in httpClient calls. Original error: %s""".formatted(originalMessage);
        }

        if (rootCauseClassName.equals("MismatchedInputException")) {
            return """
                Type mismatch in input parameters: the script returned or passed a value of an unexpected type. \
                Original error: %s""".formatted(originalMessage);
        }

        if (originalMessage.startsWith("Unexpected character")) {
            return "JSON parsing error: the input is not valid JSON. " + originalMessage;
        }

        return exception.getMessage();
    }

    private void checkComponentVisible(String componentName) {
        boolean visible = componentVisibilityProviders.stream()
            .allMatch(componentVisibilityProvider -> componentVisibilityProvider.isVisible(componentName));

        if (!visible) {
            throw new ConfigurationException(
                "Component '%s' is disabled by an administrator and cannot be executed.".formatted(componentName),
                ActionDefinitionErrorType.COMPONENT_DISABLED);
        }
    }

    private void checkActionVisible(String componentName, String actionName) {
        boolean visible = componentVisibilityProviders.stream()
            .allMatch(componentVisibilityProvider -> componentVisibilityProvider.isActionVisible(
                componentName, actionName));

        if (!visible) {
            throw new ConfigurationException(
                "Action '%s' of component '%s' is disabled by an administrator and cannot be executed."
                    .formatted(actionName, componentName),
                ActionDefinitionErrorType.ACTION_DISABLED);
        }
    }

    private record ConvertResult(
        Parameters inputParameters, Parameters connectionParameters, Map<String, String> lookupDependsOnPathsMap) {
    }
}
