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

package com.bytechef.platform.scheduler;

import com.bytechef.platform.workflow.WorkflowExecutionId;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
public interface TriggerScheduler {

    void cancelDynamicWebhookTriggerRefresh(String workflowExecutionId);

    /**
     * Cancels the one-time task scheduled with {@link #scheduleOneTimeTask(Instant, Map, long)} for the job, if it has
     * not run yet. Does nothing when no such task exists. Implementations that cannot cancel one-time tasks, such as
     * the remote scheduler client, throw {@link UnsupportedOperationException}.
     */
    void cancelOneTimeTask(long jobId);

    void cancelScheduleTrigger(String workflowExecutionId);

    void cancelPollingTrigger(String workflowExecutionId);

    void scheduleDynamicWebhookTriggerRefresh(
        Instant webhookExpirationDate, String componentName, int componentVersion,
        WorkflowExecutionId workflowExecutionId, @Nullable Long connectionId);

    void scheduleScheduleTrigger(
        String pattern, String zoneId, Map<String, Object> output, WorkflowExecutionId workflowExecutionId);

    void schedulePollingTrigger(WorkflowExecutionId workflowExecutionId);

    void scheduleOneTimeTask(Instant executeAt, Map<String, ?> output, long jobId);

    default void validateScheduleTrigger(String pattern, String zoneId) {
        try {
            ZoneId.of(zoneId);
        } catch (DateTimeException exception) {
            throw new IllegalArgumentException("Unknown timezone '" + zoneId + "'", exception);
        }
    }
}
