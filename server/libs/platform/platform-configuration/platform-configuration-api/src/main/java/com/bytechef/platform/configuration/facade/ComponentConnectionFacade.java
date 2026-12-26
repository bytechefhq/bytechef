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

package com.bytechef.platform.configuration.facade;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.domain.WorkflowTask;
import com.bytechef.atlas.configuration.util.WorkflowTaskUtils;
import com.bytechef.platform.configuration.domain.ComponentConnection;
import com.bytechef.platform.configuration.domain.WorkflowTrigger;
import java.util.ArrayList;
import java.util.List;

/**
 * @author Ivica Cardic
 */
public interface ComponentConnectionFacade {

    ComponentConnection getClusterElementComponentConnection(
        String workflowId, String workflowNodeName, String clusterElementType,
        String clusterElementWorkflowNodeName, String key);

    List<ComponentConnection> getClusterElementComponentConnections(
        String workflowId, String workflowNodeName, String clusterElementType, String clusterElementWorkflowNodeName);

    ComponentConnection getComponentConnection(String workflowId, String workflowNodeName, String key);

    List<ComponentConnection> getComponentConnections(WorkflowTask workflowTask);

    List<ComponentConnection> getComponentConnections(WorkflowTrigger workflowTrigger);

    default List<ComponentConnection> getComponentConnections(Workflow workflow) {
        return collectComponentConnections(this, workflow);
    }

    default List<ComponentConnection> getRequiredComponentConnections(Workflow workflow) {
        List<ComponentConnection> componentConnections = collectComponentConnections(this, workflow);

        return componentConnections.stream()
            .filter(ComponentConnection::required)
            .toList();
    }

    /**
     * Every connection slot of a workflow: its triggers, every task including those nested inside task dispatchers, and
     * the cluster elements the cluster-root connection factory adds. {@code deployProject}, the API collection facade
     * and the app build-loop tools enumerate slots through it; some older deployment paths still walk the workflow
     * themselves. Callers authorize: it is deliberately unguarded because every caller already sits behind its own gate
     * on the project, deployment or API collection the workflow belongs to.
     */
    List<ComponentConnection> getWorkflowComponentConnections(String workflowId);

    List<ComponentConnection> getWorkflowNodeComponentConnections(String workflowId, String workflowNodeName);

    private static List<ComponentConnection> collectComponentConnections(
        ComponentConnectionFacade componentConnectionFacade, Workflow workflow) {

        List<ComponentConnection> componentConnections = new ArrayList<>();

        for (WorkflowTrigger workflowTrigger : WorkflowTrigger.of(workflow)) {
            componentConnections.addAll(componentConnectionFacade.getComponentConnections(workflowTrigger));
        }

        List<String> disabledTaskNames = WorkflowTaskUtils.getDisabledTaskNames(workflow.getTasks());

        for (WorkflowTask workflowTask : workflow.getTasks(true)) {
            if (!disabledTaskNames.contains(workflowTask.getName())) {
                componentConnections.addAll(componentConnectionFacade.getComponentConnections(workflowTask));
            }
        }

        return componentConnections;
    }
}
