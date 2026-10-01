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

package com.bytechef.component.workflow;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.component.workflow.subflow.sync.SubflowSyncExecutor;
import com.bytechef.platform.workflow.task.dispatcher.subflow.CallableAiAgentDataSource;
import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowDataSource;
import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowResolver;
import com.bytechef.test.jsonasssert.JsonFileAssert;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

/**
 * @author Ivica Cardic
 */
public class WorkflowComponentHandlerTest {

    @Test
    @SuppressWarnings("unchecked")
    void testGetComponentDefinition() {
        ObjectProvider<CallableAiAgentDataSource> callableAgentDataSourceProvider = mock(ObjectProvider.class);

        when(callableAgentDataSourceProvider.getIfAvailable()).thenReturn(mock(CallableAiAgentDataSource.class));

        JsonFileAssert.assertEquals(
            "definition/workflow_v1.json",
            new WorkflowComponentHandler(
                mock(SubflowDataSource.class), mock(SubflowResolver.class), mock(SubflowSyncExecutor.class),
                callableAgentDataSourceProvider)
                    .getDefinition());
    }
}
