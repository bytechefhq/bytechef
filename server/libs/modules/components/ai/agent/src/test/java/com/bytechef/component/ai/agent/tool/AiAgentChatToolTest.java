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

package com.bytechef.component.ai.agent.tool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.ActionDefinition;
import com.bytechef.component.definition.ClusterElementContext;
import com.bytechef.component.definition.Parameters;
import com.bytechef.platform.ai.tool.ToolSuspension;
import com.bytechef.platform.component.definition.ActionContextAware;
import com.bytechef.platform.component.definition.ClusterElementContextAware;
import com.bytechef.platform.component.definition.JobContextAware;
import com.bytechef.platform.component.definition.MultipleConnectionsPerformFunction;
import com.bytechef.platform.component.definition.ai.agent.MultipleConnectionsToolFunction;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class AiAgentChatToolTest {

    private final AtomicReference<ActionContext> performedContext = new AtomicReference<>();

    @Test
    void testNestedAgentContextKeepsTheParentJobReachable() throws Exception {
        ClusterElementContextAware clusterElementContext = mock(ClusterElementContextAware.class);
        ActionContext parentJobActionContext = mock(ActionContext.class);

        when(clusterElementContext.getEnvironmentId()).thenReturn(2L);
        when(clusterElementContext.toActionContext("component", 1, "action", null))
            .thenReturn(parentJobActionContext);

        performWith(clusterElementContext);

        assertThat(performedContext.get()).isInstanceOf(JobContextAware.class);

        JobContextAware jobContextAware = (JobContextAware) performedContext.get();

        assertThat(jobContextAware.getEnvironmentId()).isEqualTo(2L);
        assertThat(jobContextAware.toActionContext("component", 1, "action", null)).isSameAs(parentJobActionContext);
    }

    @Test
    void testSecondAgentCallInARoundAppendsToTheBatch() throws Exception {
        AtomicReference<ActionContext.Suspend> suspendRef = new AtomicReference<>();
        ActionContext parentJobActionContext = mock(ActionContext.class, withSettings().extraInterfaces(
            ActionContextAware.class));

        when(((ActionContextAware) parentJobActionContext).getSuspend()).thenAnswer(invocation -> suspendRef.get());
        doAnswer(invocation -> {
            suspendRef.set(invocation.getArgument(0));

            return null;
        }).when(parentJobActionContext)
            .suspend(any());

        ClusterElementContextAware clusterElementContext = mock(ClusterElementContextAware.class);

        when(clusterElementContext.toActionContext("workflow", 1, "callWorkflow", null))
            .thenReturn(parentJobActionContext);

        // the nested agent's sub-workflow tool registers into the parent job's suspend, which must stay open for
        // the next agent call of the same round
        MultipleConnectionsPerformFunction performFunction = (
            inputParameters, componentConnections, extensions, actionContext) -> {

            ActionContext parentContext = ((JobContextAware) actionContext)
                .toActionContext("workflow", 1, "callWorkflow", null);
            ActionContextAware parentAware = (ActionContextAware) parentContext;
            Map<String, Object> continueParameters = new HashMap<>();
            List<String> markers = new ArrayList<>();
            String marker = ToolSuspension.newSuspendedToolResult();

            ActionContext.Suspend suspend = parentAware.getSuspend();

            if (suspend != null) {
                continueParameters.putAll(suspend.continueParameters());
                markers.addAll(ToolSuspension.getSuspendedToolResults(suspend));
            }

            markers.add(marker);

            continueParameters.put("__BYTECHEF_SUBFLOW_RESUME__", true);
            continueParameters.put(ToolSuspension.SUSPENDED_TOOL_RESULTS, markers);

            parentContext.suspend(new ActionContext.Suspend(continueParameters, null));

            return marker;
        };

        ActionDefinition actionDefinition = mock(ActionDefinition.class);

        doReturn(Optional.of(performFunction)).when(actionDefinition)
            .getPerform();

        MultipleConnectionsToolFunction toolFunction = AiAgentChatTool.of(actionDefinition)
            .getElement();

        Object first = toolFunction.apply(
            mock(Parameters.class), mock(Parameters.class), mock(Parameters.class), Map.of(), clusterElementContext);
        Object second = toolFunction.apply(
            mock(Parameters.class), mock(Parameters.class), mock(Parameters.class), Map.of(), clusterElementContext);

        assertThat(ToolSuspension.getSuspendedToolResults(suspendRef.get())).containsExactly(
            (String) first, (String) second);
        assertThat(ToolSuspension.isSubflowBatch(suspendRef.get())).isTrue();
    }

    @Test
    void testContextWithoutAJobIsNotJobAware() throws Exception {
        performWith(mock(ClusterElementContext.class));

        assertThat(performedContext.get()).isNotNull()
            .isNotInstanceOf(JobContextAware.class);
    }

    @Test
    void testTheToolNamesTheActionItRuns() {
        ActionDefinition actionDefinition = mock(ActionDefinition.class);
        MultipleConnectionsPerformFunction performFunction = (
            inputParameters, componentConnections, extensions, actionContext) -> null;

        doReturn(Optional.of(performFunction)).when(actionDefinition)
            .getPerform();
        when(actionDefinition.getName()).thenReturn("chat");

        MultipleConnectionsToolFunction toolFunction = AiAgentChatTool.of(actionDefinition)
            .getElement();

        assertThat(toolFunction.actionName()).isEqualTo("chat");
    }

    private void performWith(ClusterElementContext context) throws Exception {
        ActionDefinition actionDefinition = mock(ActionDefinition.class);
        MultipleConnectionsPerformFunction performFunction = (
            inputParameters, componentConnections, extensions, actionContext) -> {

            performedContext.set(actionContext);

            return null;
        };

        doReturn(Optional.of(performFunction)).when(actionDefinition)
            .getPerform();

        MultipleConnectionsToolFunction toolFunction = AiAgentChatTool.of(actionDefinition)
            .getElement();

        toolFunction.apply(mock(Parameters.class), mock(Parameters.class), mock(Parameters.class), Map.of(), context);
    }
}
