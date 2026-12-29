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

package com.bytechef.component.discord.action;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.RETURNS_SELF;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.component.definition.Context;
import com.bytechef.component.definition.Context.ContextFunction;
import com.bytechef.component.definition.Context.Http;
import com.bytechef.component.definition.TypeReference;
import com.bytechef.component.test.definition.MockParametersFactory;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/**
 * @author Ivica Cardic
 */
class DiscordSendAgentReplyActionTest {

    private final Context context = mock(Context.class);
    private final Http.Executor executor = mock(Http.Executor.class, RETURNS_SELF);
    private final Http http = mock(Http.class);

    @BeforeEach
    void beforeEach() {
        Http.Response response = mock(Http.Response.class);

        when(context.http(any())).thenAnswer(invocation -> {
            ContextFunction<Http, ?> contextFunction = invocation.getArgument(0);

            return contextFunction.apply(http);
        });
        when(http.post(anyString())).thenReturn(executor);
        when(executor.execute()).thenReturn(response);
        when(response.getBody(any(TypeReference.class))).thenReturn(Map.of("id", "m2"));
    }

    @Test
    void testPerformPingsNobody() {
        assertEquals(Map.of("id", "m2"), perform("Hi @everyone"));

        verify(http).post("/channels/c1/messages");

        assertEquals(
            List.of(Map.of("content", "Hi @everyone", "allowed_mentions", Map.of("parse", List.of()))),
            getSentContents(1));
    }

    @Test
    void testPerformSplitsALongText() {
        perform("a".repeat(4_500));

        List<Integer> lengths = new ArrayList<>();

        for (Map<?, ?> content : getSentContents(3)) {
            String text = String.valueOf(content.get("content"));

            lengths.add(text.length());
        }

        assertEquals(List.of(2_000, 2_000, 500), lengths);
    }

    private List<Map<?, ?>> getSentContents(int count) {
        ArgumentCaptor<Http.Body> bodyArgumentCaptor = ArgumentCaptor.forClass(Http.Body.class);

        verify(executor, times(count)).body(bodyArgumentCaptor.capture());

        List<Map<?, ?>> contents = new ArrayList<>();

        for (Http.Body body : bodyArgumentCaptor.getAllValues()) {
            contents.add((Map<?, ?>) body.getContent());
        }

        return contents;
    }

    private Object perform(String text) {
        return DiscordSendAgentReplyAction.perform(
            MockParametersFactory.create(Map.of("channelId", "c1", "text", text)),
            MockParametersFactory.create(Map.of()), context);
    }
}
