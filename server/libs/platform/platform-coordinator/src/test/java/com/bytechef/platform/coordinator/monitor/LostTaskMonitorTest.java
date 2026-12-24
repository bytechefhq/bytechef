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

package com.bytechef.platform.coordinator.monitor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.domain.WorkflowTask;
import com.bytechef.atlas.coordinator.constant.MetadataConstants;
import com.bytechef.atlas.coordinator.event.TaskExecutionErrorEvent;
import com.bytechef.atlas.coordinator.event.listener.TaskHeartbeatApplicationEventListener;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.atlas.execution.service.TaskExecutionService;
import com.bytechef.error.ExecutionError;
import com.bytechef.tenant.service.TenantService;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class LostTaskMonitorTest {

    private final List<Object> events = new ArrayList<>();
    private final TaskExecutionService taskExecutionService = mock(TaskExecutionService.class);
    private final TaskHeartbeatApplicationEventListener taskHeartbeatApplicationEventListener = mock(
        TaskHeartbeatApplicationEventListener.class);
    private final TenantService tenantService = mock(TenantService.class);

    private LostTaskMonitor lostTaskMonitor;

    @BeforeEach
    void beforeEach() {
        lostTaskMonitor = new LostTaskMonitor(
            events::add, taskExecutionService, taskHeartbeatApplicationEventListener, tenantService);

        when(taskHeartbeatApplicationEventListener.isReceivingHeartbeats(any())).thenReturn(true);
        when(tenantService.getTenantIds()).thenReturn(List.of("public"));
    }

    @Test
    void testNothingFailsWhileHeartbeatsDoNotArrive() {
        when(taskHeartbeatApplicationEventListener.isReceivingHeartbeats(any())).thenReturn(false);

        lostTaskMonitor.failLostTasks();

        verifyNoInteractions(taskExecutionService);

        assertThat(events).isEmpty();
    }

    @Test
    void testALostTaskFailsWithItsOwnRetries() {
        TaskExecution taskExecution = failLostTask("httpClient/v1/get", 0);

        ExecutionError executionError = Objects.requireNonNull(taskExecution.getError());

        assertThat(executionError.getMessage()).isEqualTo("The worker that ran the task stopped responding");
        assertThat(taskExecution.getMaxRetries()).isZero();
        assertThat(taskExecution.getMetadata()
            .get(MetadataConstants.LOST_TASK)).isEqualTo(true);
    }

    @Test
    void testALostSpringAgentIsRunAgain() {
        TaskExecution taskExecution = failLostTask("springAgent/v1/run", 0);

        assertThat(taskExecution.getMaxRetries()).isEqualTo(1);
    }

    @Test
    void testALostSpringAgentIsNotRunAgainForever() {
        TaskExecution taskExecution = failLostTask("springAgent/v1/run", LostTaskMonitor.MAX_ADDITIONAL_RETRIES);

        assertThat(taskExecution.getMaxRetries()).isEqualTo(LostTaskMonitor.MAX_ADDITIONAL_RETRIES);
    }

    private TaskExecution failLostTask(String type, int maxRetries) {
        TaskExecution taskExecution = TaskExecution.builder()
            .maxRetries(maxRetries)
            .workflowTask(new WorkflowTask(Map.of("name", "name", "type", type)))
            .build();

        when(taskExecutionService.claimLostTaskExecutions(any())).thenReturn(List.of(taskExecution));

        lostTaskMonitor.failLostTasks();

        assertThat(events).hasSize(1);

        TaskExecutionErrorEvent taskExecutionErrorEvent = (TaskExecutionErrorEvent) events.getFirst();

        return taskExecutionErrorEvent.getTaskExecution();
    }
}
