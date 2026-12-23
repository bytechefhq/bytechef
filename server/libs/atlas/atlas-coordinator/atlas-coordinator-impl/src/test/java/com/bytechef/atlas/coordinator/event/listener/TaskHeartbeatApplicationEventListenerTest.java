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

package com.bytechef.atlas.coordinator.event.listener;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.coordinator.event.TaskHeartbeatApplicationEvent;
import com.bytechef.atlas.coordinator.event.TaskStartedApplicationEvent;
import com.bytechef.atlas.execution.service.TaskExecutionService;
import com.bytechef.message.route.MessageRoute;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class TaskHeartbeatApplicationEventListenerTest {

    private static final Instant NOW = Instant.parse("2026-12-23T12:00:00Z");

    private final TaskExecutionService taskExecutionService = mock(TaskExecutionService.class);
    private final TaskHeartbeatApplicationEventListener listener = new TaskHeartbeatApplicationEventListener(
        taskExecutionService);

    @Test
    void testTheStartOfAMonitoredTaskCountsAsItsFirstHeartbeat() {
        TaskStartedApplicationEvent event = new TaskStartedApplicationEvent(1, 2, true);

        listener.onApplicationEvent(event);

        verify(taskExecutionService).saveHeartbeats(List.of(2L), List.of(), event.getCreateDate());
    }

    @Test
    void testTheStartOfATaskWithoutHeartbeatsIsIgnored() {
        listener.onApplicationEvent(new TaskStartedApplicationEvent(1, 2));

        verifyNoInteractions(taskExecutionService);
    }

    @Test
    void testAHeartbeatSavesRunningAndFinishedTasks() {
        TaskHeartbeatApplicationEvent event = new TaskHeartbeatApplicationEvent(List.of(1L), List.of(2L));

        listener.onApplicationEvent(event);

        verify(taskExecutionService).saveHeartbeats(List.of(1L), List.of(2L), event.getCreateDate());
    }

    @Test
    void testADelayedHeartbeatDoesNotReportATaskAsRunning() {
        TaskHeartbeatApplicationEvent event = mock(TaskHeartbeatApplicationEvent.class);

        Instant createDate = Instant.now()
            .minusSeconds(120);

        when(event.getCreateDate()).thenReturn(createDate);
        when(event.getFinishedTaskExecutionIds()).thenReturn(List.of(2L));
        when(event.getRunningTaskExecutionIds()).thenReturn(List.of(1L));

        listener.onApplicationEvent(event);

        verify(taskExecutionService).saveHeartbeats(List.of(), List.of(2L), createDate);
    }

    @Test
    void testAHeartbeatReachesEveryCoordinator() {
        TaskHeartbeatApplicationEvent event = new TaskHeartbeatApplicationEvent(List.of(1L), List.of());

        MessageRoute messageRoute = event.getRoute();

        assertThat(messageRoute.isControlExchange()).isTrue();
    }

    @Test
    void testHeartbeatsAreTrustedOnlyAfterTheyArrivedInTimeForAWhile() {
        assertThat(listener.isReceivingHeartbeats(NOW)).isFalse();

        listener.registerHeartbeat(NOW, NOW);

        assertThat(listener.isReceivingHeartbeats(NOW.plusSeconds(1))).isFalse();

        listener.registerHeartbeat(NOW.plusSeconds(120), NOW.plusSeconds(120));

        assertThat(listener.isReceivingHeartbeats(NOW.plusSeconds(121))).isTrue();
        assertThat(listener.isReceivingHeartbeats(NOW.plusSeconds(300))).isFalse();
    }

    @Test
    void testHeartbeatsAreNotTrustedRightAfterAnOutage() {
        listener.registerHeartbeat(NOW, NOW);
        listener.registerHeartbeat(NOW.plusSeconds(120), NOW.plusSeconds(120));
        listener.registerHeartbeat(NOW.plusSeconds(600), NOW.plusSeconds(600));

        assertThat(listener.isReceivingHeartbeats(NOW.plusSeconds(601))).isFalse();

        listener.registerHeartbeat(NOW.plusSeconds(720), NOW.plusSeconds(720));

        assertThat(listener.isReceivingHeartbeats(NOW.plusSeconds(721))).isTrue();
    }

    @Test
    void testDelayedHeartbeatsAreNotTrusted() {
        listener.registerHeartbeat(NOW, NOW);
        listener.registerHeartbeat(NOW.plusSeconds(10), NOW.plusSeconds(130));

        assertThat(listener.isReceivingHeartbeats(NOW.plusSeconds(131))).isFalse();

        listener.registerHeartbeat(NOW.plusSeconds(260), NOW.plusSeconds(260));

        assertThat(listener.isReceivingHeartbeats(NOW.plusSeconds(261))).isFalse();

        listener.registerHeartbeat(NOW.plusSeconds(380), NOW.plusSeconds(380));

        assertThat(listener.isReceivingHeartbeats(NOW.plusSeconds(381))).isTrue();
    }
}
