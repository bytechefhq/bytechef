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

import com.bytechef.component.definition.ActionContext;
import com.bytechef.platform.ai.code.ClusterElementComposer;
import com.bytechef.platform.ai.code.CodeCallSuspension;
import com.bytechef.platform.component.ComponentConnection;
import com.bytechef.platform.component.definition.JobContextAware;
import com.bytechef.platform.component.domain.ComponentDefinition;
import com.bytechef.platform.component.polyglot.ComponentActionInvoker;
import com.bytechef.platform.component.service.ActionDefinitionService;
import com.bytechef.platform.definition.WorkflowNodeType;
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

    PolyglotComponentActionInvoker(
        ApplicationContext applicationContext, Map<String, ComponentConnection> componentConnections,
        JobContextAware jobContextAware, PolyglotComponentCatalog componentCatalog) {

        this.applicationContext = applicationContext;
        this.componentConnections = componentConnections;
        this.jobContextAware = jobContextAware;
        this.componentCatalog = componentCatalog;
    }

    @Override
    @SuppressWarnings({
        "rawtypes", "unchecked"
    })
    public Object invoke(
        String componentName, String actionName, Map<String, ?> input, String connectionName,
        Map<String, ?> clusterElements) {

        ComponentDefinition componentDefinition = componentCatalog.getComponentDefinition(componentName);

        ComponentConnection componentConnection = connectionName == null
            ? getFirstComponentConnection(componentDefinition.getName()) : getComponentConnection(connectionName);

        ActionDefinitionService actionDefinitionService = applicationContext.getBean(ActionDefinitionService.class);

        ClusterElementComposer.ComposedClusterElements composedClusterElements = ClusterElementComposer.compose(
            new WorkflowNodeType(componentDefinition.getName(), componentDefinition.getVersion(), actionName),
            clusterElements, componentConnections, this::getFirstComponentConnection);

        ActionContext newActionContext = CodeCallSuspension.rejectSuspend(
            jobContextAware.toActionContext(
                componentDefinition.getName(), componentDefinition.getVersion(), actionName, componentConnection));

        Object result = actionDefinitionService.executePerformForPolyglot(
            componentDefinition.getName(), componentDefinition.getVersion(), actionName, (Map) input,
            componentConnection, composedClusterElements.connections(), composedClusterElements.extensions(),
            jobContextAware.getEnvironmentId(), newActionContext);

        CodeCallSuspension.checkNotSuspended(newActionContext);

        return result;
    }

    private ComponentConnection getComponentConnection(String connectionName) {
        ComponentConnection componentConnection = componentConnections.get(connectionName);

        if (componentConnection == null) {
            throw new IllegalArgumentException("Connection with name %s does not exist".formatted(connectionName));
        }

        return toComponentConnection(componentConnection);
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
