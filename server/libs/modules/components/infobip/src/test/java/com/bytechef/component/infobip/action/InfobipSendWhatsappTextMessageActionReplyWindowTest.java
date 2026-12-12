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

package com.bytechef.component.infobip.action;

import static com.bytechef.component.infobip.constant.InfobipConstants.CONTENT;
import static com.bytechef.component.infobip.constant.InfobipConstants.FALLBACK_TEMPLATE_LANGUAGE;
import static com.bytechef.component.infobip.constant.InfobipConstants.FALLBACK_TEMPLATE_NAME;
import static com.bytechef.component.infobip.constant.InfobipConstants.FROM;
import static com.bytechef.component.infobip.constant.InfobipConstants.TEXT;
import static com.bytechef.component.infobip.constant.InfobipConstants.TO;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.Context.Http;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.TypeReference;
import com.bytechef.component.test.definition.MockParametersFactory;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/**
 * @author Ivica Cardic
 */
class InfobipSendWhatsappTextMessageActionReplyWindowTest {

    private static final String OWN_NUMBER = "441134960000";
    private static final String RECIPIENT = "385911234567";

    private final ArgumentCaptor<Http.Body> bodyArgumentCaptor = ArgumentCaptor.forClass(Http.Body.class);
    private final ActionContext mockedActionContext = mock(ActionContext.class);
    private final Http.Executor mockedExecutor = mock(Http.Executor.class);
    private final Http.Response mockedResponse = mock(Http.Response.class);
    private final Map<String, Object> sendResponse = Map.of("messageId", "1");

    @BeforeEach
    void beforeEach() {
        when(mockedActionContext.http(any())).thenReturn(mockedExecutor);
        when(mockedExecutor.body(bodyArgumentCaptor.capture())).thenReturn(mockedExecutor);
        when(mockedExecutor.configuration(any())).thenReturn(mockedExecutor);
        when(mockedExecutor.execute()).thenReturn(mockedResponse);
    }

    @Test
    void testOpenWindowSendsTheText() {
        stubLastMessageAt(Duration.ofHours(1));

        when(mockedResponse.getBody(any(TypeReference.class))).thenReturn(sendResponse);

        Map<String, Object> result = InfobipSendWhatsappTextMessageAction.perform(
            createParameters("reply_after_24h"), createParameters("reply_after_24h"), mockedActionContext);

        assertEquals(sendResponse, result);
        assertEquals(Map.of(FROM, OWN_NUMBER, TO, RECIPIENT, CONTENT, Map.of(TEXT, "hello")), getSentContent());
    }

    @Test
    void testClosedWindowWithTemplateSendsTheTemplate() {
        stubLastMessageAt(Duration.ofHours(25));

        Map<String, Object> templates = Map.of(
            "templates", List.of(
                Map.of(
                    "name", "reply_after_24h", "language", "en",
                    "structure", Map.of("body", Map.of(TEXT, "We have an answer: {{1}}")))));

        when(mockedResponse.getBody(any(TypeReference.class))).thenReturn(templates, sendResponse);

        Map<String, Object> result = InfobipSendWhatsappTextMessageAction.perform(
            createParameters("reply_after_24h"), createParameters("reply_after_24h"), mockedActionContext);

        assertEquals(sendResponse, result);
        assertEquals(
            Map.of(
                "messages", List.of(
                    Map.of(
                        FROM, OWN_NUMBER, TO, RECIPIENT,
                        CONTENT, Map.of(
                            "templateName", "reply_after_24h",
                            "templateData", Map.of("body", Map.of("placeholders", List.of("hello"))),
                            "language", "en")))),
            getSentContent());
    }

    @Test
    void testClosedWindowWithoutTemplateSendsTheText() {
        stubLastMessageAt(Duration.ofHours(25));

        when(mockedResponse.getBody(any(TypeReference.class))).thenReturn(sendResponse);

        Map<String, Object> result = InfobipSendWhatsappTextMessageAction.perform(
            createParameters(null), createParameters(null), mockedActionContext);

        assertEquals(sendResponse, result);
        assertEquals(Map.of(FROM, OWN_NUMBER, TO, RECIPIENT, CONTENT, Map.of(TEXT, "hello")), getSentContent());
    }

    @Test
    void testUnreadableStateSendsTheText() {
        when(mockedActionContext.data(any())).thenThrow(new IllegalStateException("environment"));
        when(mockedResponse.getBody(any(TypeReference.class))).thenReturn(sendResponse);

        Map<String, Object> result = InfobipSendWhatsappTextMessageAction.perform(
            createParameters("reply_after_24h"), createParameters("reply_after_24h"), mockedActionContext);

        assertEquals(sendResponse, result);
        assertEquals(Map.of(FROM, OWN_NUMBER, TO, RECIPIENT, CONTENT, Map.of(TEXT, "hello")), getSentContent());
    }

    private Parameters createParameters(String fallbackTemplateName) {
        Map<String, Object> parameters = new HashMap<>();

        parameters.put(FROM, OWN_NUMBER);
        parameters.put(TEXT, "hello");
        parameters.put(TO, RECIPIENT);

        if (fallbackTemplateName != null) {
            parameters.put(FALLBACK_TEMPLATE_LANGUAGE, "");
            parameters.put(FALLBACK_TEMPLATE_NAME, fallbackTemplateName);
        }

        return MockParametersFactory.create(parameters);
    }

    private Object getSentContent() {
        Http.Body body = bodyArgumentCaptor.getValue();

        return body.getContent();
    }

    private void stubLastMessageAt(Duration age) {
        Instant lastMessageAt = Instant.now()
            .minus(age);

        when(mockedActionContext.data(any()))
            .thenReturn(Optional.of(Map.of("lastMessageAt", lastMessageAt.getEpochSecond())));
    }
}
