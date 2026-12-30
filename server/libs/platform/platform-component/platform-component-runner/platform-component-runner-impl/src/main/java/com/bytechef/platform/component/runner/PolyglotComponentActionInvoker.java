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

package com.bytechef.platform.component.runner;

import com.bytechef.atlas.configuration.constant.WorkflowConstants;
import com.bytechef.component.definition.ActionContext;
import com.bytechef.platform.ai.code.ClusterElementComposer;
import com.bytechef.platform.ai.code.CodeCallSuspension;
import com.bytechef.platform.component.ComponentConnection;
import com.bytechef.platform.component.definition.ActionContextAware;
import com.bytechef.platform.component.definition.ClusterElementContextAware;
import com.bytechef.platform.component.definition.JobContextAware;
import com.bytechef.platform.component.domain.ComponentDefinition;
import com.bytechef.platform.component.polyglot.ComponentActionInvoker;
import com.bytechef.platform.component.service.ActionDefinitionService;
import com.bytechef.platform.configuration.constant.WorkflowExtConstants;
import com.bytechef.platform.definition.WorkflowNodeType;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import javax.annotation.Nullable;
import org.springframework.context.ApplicationContext;

/**
 * @author Ivica Cardic
 */
class PolyglotComponentActionInvoker implements ComponentActionInvoker {

    private final ApplicationContext applicationContext;
    private final Map<String, ComponentConnection> componentConnections;
    private final JobContextAware jobContextAware;
    private final PolyglotComponentCatalog componentCatalog;
    private final ScriptCaller scriptCaller;

    PolyglotComponentActionInvoker(
        ApplicationContext applicationContext, Map<String, ComponentConnection> componentConnections,
        ScriptCaller scriptCaller, JobContextAware jobContextAware,
        PolyglotComponentCatalog componentCatalog) {

        this.applicationContext = applicationContext;
        this.componentConnections = componentConnections;
        this.jobContextAware = jobContextAware;
        this.componentCatalog = componentCatalog;
        this.scriptCaller = scriptCaller;
    }

    @Override
    @SuppressWarnings({
        "rawtypes", "unchecked"
    })
    public Object invoke(
        String componentName, String actionName, Map<String, ?> input, String connectionName,
        Map<String, ?> clusterElements) {

        ComponentDefinition componentDefinition = componentCatalog.getComponentDefinition(componentName);

        if (scriptCaller.isAgent()) {
            checkCodeComponent(componentDefinition.getName());
        }

        if (scriptCaller == ScriptCaller.AGENT_TOOL) {
            checkConnectedComponent(componentDefinition.getName());
        }

        ComponentConnection componentConnection = connectionName == null
            ? getFirstComponentConnection(componentDefinition.getName()) : getComponentConnection(connectionName);

        if (scriptCaller.isAgent() && componentConnection != null) {
            checkComponentConnection(componentConnection, componentDefinition.getName());
        }

        ActionDefinitionService actionDefinitionService = applicationContext.getBean(ActionDefinitionService.class);

        ClusterElementComposer.ComposedClusterElements composedClusterElements = ClusterElementComposer.compose(
            new WorkflowNodeType(componentDefinition.getName(), componentDefinition.getVersion(), actionName),
            clusterElements, componentConnections, this::getClusterElementComponentConnection);

        Map<String, ComponentConnection> callComponentConnections = composedClusterElements.connections();

        if (scriptCaller.isAgent()) {
            callComponentConnections = new HashMap<>();

            checkClusterElements(
                composedClusterElements.extensions(), composedClusterElements.connections(), callComponentConnections);

            if (!componentDefinition.isClusterRoot()) {
                callComponentConnections = Map.of();
            }
        }

        JobContextAware callContextAware = getCallContextAware();

        ActionContext newActionContext = CodeCallSuspension.rejectSuspend(
            callContextAware.toActionContext(
                componentDefinition.getName(), componentDefinition.getVersion(), actionName, componentConnection));

        Object result = actionDefinitionService.executePerformForPolyglot(
            componentDefinition.getName(), componentDefinition.getVersion(), actionName, (Map) input,
            componentConnection, callComponentConnections, composedClusterElements.extensions(),
            jobContextAware.getEnvironmentId(), newActionContext);

        CodeCallSuspension.checkNotSuspended(newActionContext);

        return result;
    }

    private JobContextAware getCallContextAware() {
        if (jobContextAware instanceof ClusterElementContextAware clusterElementContextAware) {
            return clusterElementContextAware.withoutRunControl();
        }

        if (scriptCaller.isAgent() && jobContextAware instanceof ActionContextAware actionContextAware) {
            return actionContextAware.withoutRunControl();
        }

        return jobContextAware;
    }

    private void checkClusterElements(
        Map<?, ?> extensions, Map<String, ComponentConnection> composedConnections,
        Map<String, ComponentConnection> clusterElementConnections) {

        if (!(extensions.get(WorkflowExtConstants.CLUSTER_ELEMENTS) instanceof Map<?, ?> clusterElements)) {
            return;
        }

        for (Object value : clusterElements.values()) {
            List<?> elements = value instanceof List<?> list ? list : List.of(value);

            for (Object element : elements) {
                Map<?, ?> elementMap = (Map<?, ?>) element;

                String name = (String) elementMap.get(WorkflowConstants.NAME);
                WorkflowNodeType workflowNodeType = WorkflowNodeType.ofType(
                    (String) elementMap.get(WorkflowConstants.TYPE));

                String componentName = getComponentName(workflowNodeType.name());

                checkCodeComponent(componentName);
                checkCodeClusterElement(componentName, workflowNodeType.operation());

                if (scriptCaller == ScriptCaller.AGENT_TOOL) {
                    checkConnectedComponent(componentName);
                }

                ComponentConnection componentConnection = composedConnections.get(name);

                if (componentConnection != null) {
                    checkComponentConnection(componentConnection, componentName);

                    clusterElementConnections.put(name, componentConnection);
                }

                checkClusterElements(elementMap, composedConnections, clusterElementConnections);
            }
        }
    }

    private static void checkCodeClusterElement(String componentName, String clusterElementName) {
        if (CodeComponents.isCodeClusterElement(componentName, clusterElementName)) {
            throw new IllegalStateException(
                "A script that an AI agent runs cannot use %s of the component %s, because it runs commands".formatted(
                    clusterElementName, componentName));
        }
    }

    private static void checkCodeComponent(String componentName) {
        if (CodeComponents.isCodeComponent(componentName)) {
            throw new IllegalStateException(
                "A script that an AI agent runs cannot call the component %s, because it runs code"
                    .formatted(componentName));
        }
    }

    private static void checkComponentConnection(ComponentConnection componentConnection, String componentName) {
        if (!Objects.equals(componentConnection.getComponentName(), componentName)) {
            throw new IllegalArgumentException(
                "The connection belongs to the component %s, so it cannot be used with the component %s".formatted(
                    componentConnection.getComponentName(), componentName));
        }
    }

    private void checkConnectedComponent(String componentName) {
        boolean connected = componentConnections.values()
            .stream()
            .anyMatch(componentConnection -> Objects.equals(componentConnection.getComponentName(), componentName));

        if (!connected) {
            throw new IllegalStateException(
                ("A script tool of an AI agent cannot call the component %s, because no connection for it is set on " +
                    "the tool").formatted(componentName));
        }
    }

    private @Nullable ComponentConnection getClusterElementComponentConnection(String componentName) {
        return getFirstComponentConnection(
            scriptCaller.isAgent() ? getComponentName(componentName) : componentName);
    }

    private ComponentConnection getComponentConnection(String connectionName) {
        ComponentConnection componentConnection = componentConnections.get(connectionName);

        if (componentConnection == null) {
            throw new IllegalArgumentException("Connection with name %s does not exist".formatted(connectionName));
        }

        return toComponentConnection(componentConnection);
    }

    private String getComponentName(String name) {
        ComponentDefinition componentDefinition = componentCatalog.getComponentDefinition(name);

        return componentDefinition.getName();
    }

    private @Nullable ComponentConnection getFirstComponentConnection(String componentName) {
        return componentConnections.values()
            .stream()
            .filter(componentConnection -> Objects.equals(componentConnection.getComponentName(), componentName))
            .findFirst()
            .map(this::toComponentConnection)
            .orElse(null);
    }

    private ComponentConnection toComponentConnection(ComponentConnection componentConnection) {
        return new ComponentConnection(
            componentConnection.getComponentName(), componentConnection.getVersion(),
            componentConnection.getConnectionId(), componentConnection.getParameters(),
            componentConnection.getAuthorizationType());
    }
}
