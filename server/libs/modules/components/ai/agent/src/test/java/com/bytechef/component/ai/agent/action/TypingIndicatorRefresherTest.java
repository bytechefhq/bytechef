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

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.component.test.definition.MockParametersFactory;
import com.bytechef.platform.component.ComponentConnection;
import com.bytechef.platform.component.definition.ActionContextAware;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class TypingIndicatorRefresherTest {

    private static final int TIMEOUT = 10_000;

    private final ActionContextAware actionContext = mock(ActionContextAware.class);
    private final ClusterElementDefinitionService clusterElementDefinitionService = mock(
        ClusterElementDefinitionService.class);
    private final ComponentConnection componentConnection = mock(ComponentConnection.class);

    @Test
    void testTypingIsRefreshedUntilItIsClosed() {
        stubRefreshInterval(Duration.ofMillis(1));

        TypingIndicatorRefresher typingIndicatorRefresher = start("42");

        verify(clusterElementDefinitionService, timeout(TIMEOUT).atLeast(2)).executeTypingIndicator(
            eq("telegram"), eq(1), eq("typingIndicator"), eq(Map.of("conversationId", "42")),
            same(componentConnection), same(actionContext));

        typingIndicatorRefresher.close();

        clearInvocations(clusterElementDefinitionService);

        verify(clusterElementDefinitionService, after(1500).never()).executeTypingIndicator(
            anyString(), anyInt(), anyString(), anyMap(), any(), any());
    }

    @Test
    void testTypingStopsWhenTheChannelShowsNone() {
        stubRefreshInterval(null);

        TypingIndicatorRefresher typingIndicatorRefresher = start("42");

        verify(clusterElementDefinitionService, after(1500).times(1)).executeTypingIndicator(
            anyString(), anyInt(), anyString(), anyMap(), any(), any());

        typingIndicatorRefresher.close();
    }

    @Test
    void testTypingIsSkippedForAChannelThatDidNotStartTheRun() {
        TypingIndicatorRefresher typingIndicatorRefresher = start("${telegram_1.message.chat.id}");

        verify(clusterElementDefinitionService, after(200).never()).executeTypingIndicator(
            anyString(), anyInt(), anyString(), anyMap(), any(), any());

        typingIndicatorRefresher.close();
    }

    private TypingIndicatorRefresher start(String conversationId) {
        Map<String, Object> clusterElements = Map.of(
            "typingIndicators", List.of(
                Map.of(
                    "name", "telegram_1_typingIndicator", "type", "telegram/v1/typingIndicator", "parameters",
                    Map.of("conversationId", conversationId))));

        return TypingIndicatorRefresher.start(
            Map.of("telegram_1_typingIndicator", componentConnection),
            MockParametersFactory.create(Map.of("clusterElements", clusterElements)), clusterElementDefinitionService,
            actionContext);
    }

    private void stubRefreshInterval(Duration refreshInterval) {
        when(clusterElementDefinitionService.executeTypingIndicator(
            anyString(), anyInt(), anyString(), anyMap(), any(), any())).thenReturn(refreshInterval);
    }
}
