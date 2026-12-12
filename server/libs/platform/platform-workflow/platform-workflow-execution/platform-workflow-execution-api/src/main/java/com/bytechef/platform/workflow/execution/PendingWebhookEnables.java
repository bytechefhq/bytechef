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

package com.bytechef.platform.workflow.execution;

import com.bytechef.commons.util.JsonUtils;
import com.bytechef.platform.definition.WorkflowNodeType;
import com.bytechef.platform.workflow.WorkflowExecutionId;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Duration;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;

/**
 * Remembers the webhook triggers whose enabling is not committed yet, so the node that receives the provider's
 * verification request can answer it.
 *
 * @author Ivica Cardic
 */
public class PendingWebhookEnables {

    public static final String CACHE = PendingWebhookEnables.class.getName() + ".pendingWebhookEnable";
    public static final Duration TIME_TO_LIVE = Duration.ofMinutes(2);

    private final CacheManager cacheManager;

    @SuppressFBWarnings("EI")
    public PendingWebhookEnables(CacheManager cacheManager) {
        this.cacheManager = cacheManager;
    }

    public void delete(WorkflowExecutionId workflowExecutionId) {
        Cache cache = getCache();

        cache.evictIfPresent(workflowExecutionId.toString());
    }

    public Optional<PendingWebhookEnable> fetch(WorkflowExecutionId workflowExecutionId) {
        Cache cache = getCache();

        String value = cache.get(workflowExecutionId.toString(), String.class);

        return value == null ? Optional.empty() : Optional.of(JsonUtils.read(value, PendingWebhookEnable.class));
    }

    public void save(
        WorkflowExecutionId workflowExecutionId, WorkflowNodeType workflowNodeType, Map<String, ?> triggerParameters,
        @Nullable Long connectionId) {

        Cache cache = getCache();

        cache.put(
            workflowExecutionId.toString(),
            JsonUtils.write(
                new PendingWebhookEnable(
                    workflowNodeType.name(), workflowNodeType.version(), workflowNodeType.operation(),
                    triggerParameters, connectionId)));
    }

    private Cache getCache() {
        return Objects.requireNonNull(cacheManager.getCache(CACHE));
    }

    @SuppressFBWarnings("EI")
    public record PendingWebhookEnable(
        String componentName, int componentVersion, String triggerName, Map<String, ?> triggerParameters,
        @Nullable Long connectionId) {
    }
}
