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

package com.bytechef.platform.workflow.tool;

import static com.bytechef.platform.workflow.task.dispatcher.definition.TaskDispatcherDsl.taskDispatcher;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.platform.workflow.task.dispatcher.domain.TaskDispatcherDefinition;
import com.bytechef.platform.workflow.task.dispatcher.facade.TaskDispatcherDefinitionFacade;
import com.bytechef.platform.workflow.tool.TaskDispatcherTools.TaskDispatcherMinimalInfo;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * @author Ivica Cardic
 */
class TaskDispatcherToolsTest {

    private final TaskDispatcherDefinitionFacade taskDispatcherDefinitionFacade =
        mock(TaskDispatcherDefinitionFacade.class);
    private final TaskDispatcherTools taskDispatcherTools = new TaskDispatcherTools(taskDispatcherDefinitionFacade);

    @BeforeEach
    void beforeEach() {
        when(taskDispatcherDefinitionFacade.getTaskDispatcherDefinitions()).thenReturn(
            List.of(
                new TaskDispatcherDefinition(taskDispatcher("condition").description("Directs a flow.")),
                new TaskDispatcherDefinition(taskDispatcher("callAiAgent").description("Calls an AI agent.")),
                new TaskDispatcherDefinition(
                    taskDispatcher("waitForApproval").description("Waits for an agent or a person.")
                        .deprecated(true))));
    }

    @Test
    void testListTaskDispatchersLeavesOutOnlyDeprecatedOnes() {
        assertThat(taskDispatcherTools.listTaskDispatchers())
            .extracting(TaskDispatcherMinimalInfo::name)
            .containsExactly("condition", "callAiAgent");
    }

    @Test
    void testSearchTaskDispatchersFindsTheCallAiAgentTaskButNoDeprecatedOne() {
        assertThat(taskDispatcherTools.searchTaskDispatchers("agent"))
            .extracting(TaskDispatcherMinimalInfo::name)
            .containsExactly("callAiAgent");
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "branch", "callAiAgent", "condition", "each", "fork-join", "graph", "loop", "loopBreak", "map", "on-error",
        "parallel", "subflow", "terminate"
    })
    void testEveryTaskDispatcherHasBuildInstructions(String name) {
        assertThat(taskDispatcherTools.getTaskDispatcherInstructions(name)).isNotBlank();
    }
}
