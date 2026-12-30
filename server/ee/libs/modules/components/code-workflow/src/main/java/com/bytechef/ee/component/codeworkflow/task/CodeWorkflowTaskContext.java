/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.component.codeworkflow.task;

import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.Context;
import com.bytechef.platform.ai.code.ClusterElementComposer;
import com.bytechef.platform.ai.code.CodeCallSuspension;
import com.bytechef.platform.component.ComponentConnection;
import com.bytechef.platform.component.definition.ActionContextAware;
import com.bytechef.platform.component.definition.JobContextAware;
import com.bytechef.platform.component.domain.ComponentDefinition;
import com.bytechef.platform.component.polyglot.ComponentActionInvoker;
import com.bytechef.platform.component.service.ActionDefinitionService;
import com.bytechef.platform.component.service.ComponentDefinitionService;
import com.bytechef.platform.definition.WorkflowNodeType;
import com.bytechef.workflow.definition.TaskContext;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class CodeWorkflowTaskContext implements TaskContext, ComponentActionInvoker {

    private final ActionContext actionContext;
    private final ActionDefinitionService actionDefinitionService;
    private final Map<String, ? extends ComponentConnection> componentConnections;
    private final ComponentDefinitionService componentDefinitionService;
    private final @Nullable Long environmentId;

    @SuppressFBWarnings("EI")
    public CodeWorkflowTaskContext(
        ActionContext actionContext, ActionDefinitionService actionDefinitionService,
        Map<String, ? extends ComponentConnection> componentConnections,
        ComponentDefinitionService componentDefinitionService) {

        this.actionContext = actionContext;
        this.actionDefinitionService = actionDefinitionService;
        this.componentConnections = componentConnections;
        this.componentDefinitionService = componentDefinitionService;
        this.environmentId = actionContext instanceof ActionContextAware actionContextAware
            ? actionContextAware.getEnvironmentId() : null;
    }

    @Override
    public Object component(
        String componentName, String actionName, Map<String, ?> input, String connectionName,
        @Nullable Map<String, ?> clusterElements) throws Exception {

        return invoke(componentName, actionName, input, connectionName, clusterElements);
    }

    @Override
    public Object invoke(
        String componentName, String actionName, Map<String, ?> input, @Nullable String connectionName,
        @Nullable Map<String, ?> clusterElements) throws Exception {

        ComponentDefinition componentDefinition = componentDefinitionService.getComponentDefinition(
            componentName, null);

        boolean unnamedConnection = connectionName == null || connectionName.isBlank();

        ComponentConnection componentConnection = unnamedConnection
            ? componentConnections.get(componentName) : resolveComponentConnection(connectionName);

        if (componentConnection == null) {
            if (unnamedConnection) {
                if (componentDefinition.isConnectionRequired()) {
                    throw new IllegalArgumentException(
                        "No connection is declared for component %s; declare one or pass its name".formatted(
                            componentName));
                }
            } else if (actionDefinitionService.actionDefinesConnection(
                componentDefinition.getName(), componentDefinition.getVersion(), actionName)) {

                throw new IllegalArgumentException(
                    "Connection with name %s does not exist".formatted(connectionName));
            }
        }

        ClusterElementComposer.ComposedClusterElements composedClusterElements = ClusterElementComposer.compose(
            new WorkflowNodeType(componentDefinition.getName(), componentDefinition.getVersion(), actionName),
            clusterElements, componentConnections, componentConnections::get);

        ActionContext invokedActionContext = toInvokedActionContext(
            componentDefinition.getName(), componentDefinition.getVersion(), actionName, componentConnection);

        Object result = actionDefinitionService.executePerformForPolyglot(
            componentDefinition.getName(), componentDefinition.getVersion(), actionName, input, componentConnection,
            composedClusterElements.connections(), composedClusterElements.extensions(), environmentId,
            invokedActionContext);

        if (invokedActionContext != actionContext) {
            CodeCallSuspension.checkNotSuspended(invokedActionContext);
        }

        return result;
    }

    private ActionContext toInvokedActionContext(
        String componentName, int componentVersion, String actionName,
        @Nullable ComponentConnection componentConnection) {

        if (actionContext instanceof JobContextAware jobContextAware) {
            return CodeCallSuspension.rejectSuspend(
                jobContextAware.toActionContext(componentName, componentVersion, actionName, componentConnection));
        }

        return actionContext;
    }

    @Override
    public void log(LogLevel level, String message) {
        actionContext.log(log -> logAtLevel(log, level, message));
    }

    private @Nullable ComponentConnection resolveComponentConnection(@Nullable String connectionName) {
        if (connectionName == null) {
            return null;
        }

        return componentConnections.get(connectionName);
    }

    private void logAtLevel(Context.Log log, LogLevel level, String message) {
        switch (level) {
            case DEBUG -> log.debug(message);
            case WARN -> log.warn(message);
            case ERROR -> log.error(message);
            case TRACE -> log.trace(message);
            default -> log.info(message);
        }
    }
}
