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

package com.bytechef.component.slack.cluster;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.RETURNS_SELF;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.component.definition.ClusterElementContext;
import com.bytechef.component.definition.Context.ContextFunction;
import com.bytechef.component.definition.Context.Http;
import com.bytechef.component.definition.TypeReference;
import com.bytechef.component.definition.ai.agent.TypingIndicatorFunction;
import com.bytechef.component.test.definition.MockParametersFactory;
import java.time.Duration;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class SlackTypingIndicatorTest {

    private final ClusterElementContext context = mock(ClusterElementContext.class);
    private final Http http = mock(Http.class);
    private final Http.Response response = mock(Http.Response.class);

    @BeforeEach
    void beforeEach() {
        Http.Executor executor = mock(Http.Executor.class, RETURNS_SELF);

        when(context.http(any())).thenAnswer(invocation -> {
            ContextFunction<Http, ?> contextFunction = invocation.getArgument(0);

            return contextFunction.apply(http);
        });
        when(http.post("/assistant.threads.setStatus")).thenReturn(executor);
        when(executor.execute()).thenReturn(response);
    }

    @Test
    void testApplyKeepsTheStatusInAnAssistantThread() throws Exception {
        when(response.getBody(any(TypeReference.class))).thenReturn(Map.of("ok", true));

        assertEquals(Duration.ofSeconds(90), apply("1765540000.000100"));
    }

    @Test
    void testApplyStopsWhereSlackShowsNoStatus() throws Exception {
        when(response.getBody(any(TypeReference.class))).thenReturn(Map.of("ok", false, "error", "invalid_thread_ts"));

        assertNull(apply("1765540000.000100"));
    }

    @Test
    void testApplyStopsOutsideAThread() throws Exception {
        assertNull(apply(""));

        verify(http, never()).post(anyString());
    }

    private Duration apply(String threadId) throws Exception {
        TypingIndicatorFunction typingIndicatorFunction = SlackTypingIndicator.CLUSTER_ELEMENT_DEFINITION.getElement();

        return typingIndicatorFunction.apply(
            MockParametersFactory.create(Map.of("conversationId", "C1", "threadId", threadId)),
            MockParametersFactory.create(Map.of()), context);
    }
}
