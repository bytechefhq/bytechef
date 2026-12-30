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

package com.bytechef.component.ai.agent.action;

import static com.bytechef.component.definition.ai.agent.TypingIndicatorFunction.TYPING_INDICATORS;

import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.Parameters;
import com.bytechef.platform.component.ComponentConnection;
import com.bytechef.platform.component.definition.ActionContextAware;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.configuration.domain.ClusterElement;
import com.bytechef.platform.configuration.domain.ClusterElementMap;
import com.bytechef.tenant.TenantContext;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * @author Ivica Cardic
 */
public final class TypingIndicatorRefresher implements AutoCloseable {

    private static final Logger log = LoggerFactory.getLogger(TypingIndicatorRefresher.class);

    private static final Duration MIN_REFRESH_INTERVAL = Duration.ofSeconds(1);
    private static final String UNRESOLVED_EXPRESSION_PREFIX = "${";

    private final List<Thread> threads = new ArrayList<>();

    private TypingIndicatorRefresher() {
    }

    static TypingIndicatorRefresher start(
        Map<String, ComponentConnection> componentConnections, Parameters extensions,
        ClusterElementDefinitionService clusterElementDefinitionService, ActionContext context) {

        TypingIndicatorRefresher typingIndicatorRefresher = new TypingIndicatorRefresher();

        if (!(context instanceof ActionContextAware actionContextAware)) {
            return typingIndicatorRefresher;
        }

        ClusterElementMap clusterElementMap = ClusterElementMap.of(extensions);
        String tenantId = TenantContext.getCurrentTenantId();

        for (ClusterElement clusterElement : clusterElementMap.getClusterElements(TYPING_INDICATORS)) {
            if (hasUnresolvedParameter(clusterElement)) {
                continue;
            }

            ComponentConnection componentConnection = componentConnections.get(clusterElement.getWorkflowNodeName());

            typingIndicatorRefresher.startThread(
                tenantId, clusterElement, componentConnection, clusterElementDefinitionService, actionContextAware);
        }

        return typingIndicatorRefresher;
    }

    @Override
    public void close() {
        for (Thread thread : threads) {
            thread.interrupt();
        }
    }

    private void startThread(
        String tenantId, ClusterElement clusterElement, @Nullable ComponentConnection componentConnection,
        ClusterElementDefinitionService clusterElementDefinitionService, ActionContextAware actionContext) {

        Thread.Builder.OfVirtual builder = Thread.ofVirtual();

        Thread thread = builder.name("typing-indicator-" + clusterElement.getWorkflowNodeName())
            .unstarted(
                () -> TenantContext.runWithTenantId(
                    tenantId,
                    () -> refresh(
                        clusterElement, componentConnection, clusterElementDefinitionService, actionContext)));

        threads.add(thread);

        thread.start();
    }

    private static void refresh(
        ClusterElement clusterElement, @Nullable ComponentConnection componentConnection,
        ClusterElementDefinitionService clusterElementDefinitionService, ActionContextAware actionContext) {

        Thread thread = Thread.currentThread();

        try {
            while (!thread.isInterrupted()) {
                Duration refreshInterval = clusterElementDefinitionService.executeTypingIndicator(
                    clusterElement.getComponentName(), clusterElement.getComponentVersion(),
                    clusterElement.getClusterElementName(), clusterElement.getParameters(), componentConnection,
                    actionContext);

                if (refreshInterval == null) {
                    return;
                }

                Thread.sleep(
                    refreshInterval.compareTo(MIN_REFRESH_INTERVAL) < 0 ? MIN_REFRESH_INTERVAL : refreshInterval);
            }
        } catch (InterruptedException interruptedException) {
            thread.interrupt();
        } catch (RuntimeException runtimeException) {
            if (log.isWarnEnabled() && !thread.isInterrupted()) {
                log.warn(
                    "Stopped showing the typing indicator '{}': {}", clusterElement.getWorkflowNodeName(),
                    runtimeException.getMessage());
            }
        }
    }

    private static boolean hasUnresolvedParameter(ClusterElement clusterElement) {
        Map<String, ?> parameters = clusterElement.getParameters();

        return parameters.values()
            .stream()
            .anyMatch(value -> value instanceof String string && string.contains(UNRESOLVED_EXPRESSION_PREFIX));
    }
}
