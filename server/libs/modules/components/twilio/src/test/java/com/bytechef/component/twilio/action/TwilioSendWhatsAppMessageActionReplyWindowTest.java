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

package com.bytechef.component.twilio.action;

import static com.bytechef.component.definition.Authorization.USERNAME;
import static com.bytechef.component.twilio.constant.TwilioConstants.BODY;
import static com.bytechef.component.twilio.constant.TwilioConstants.CONTENT_SID;
import static com.bytechef.component.twilio.constant.TwilioConstants.CONTENT_VARIABLES;
import static com.bytechef.component.twilio.constant.TwilioConstants.FALLBACK_CONTENT_SID;
import static com.bytechef.component.twilio.constant.TwilioConstants.FROM;
import static com.bytechef.component.twilio.constant.TwilioConstants.TO;
import static com.bytechef.component.twilio.constant.TwilioConstants.USE_TEMPLATE;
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
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/**
 * @author Ivica Cardic
 */
class TwilioSendWhatsAppMessageActionReplyWindowTest {

    private static final String FALLBACK_SID = "HX00000000000000000000000000000001";
    private static final String OWN_NUMBER = "whatsapp:+15554449999";
    private static final String RECIPIENT = "whatsapp:+385911234567";

    private final ArgumentCaptor<Http.Body> bodyArgumentCaptor = ArgumentCaptor.forClass(Http.Body.class);
    private final ActionContext mockedActionContext = mock(ActionContext.class);
    private final Http.Executor mockedExecutor = mock(Http.Executor.class);
    private final Http.Response mockedResponse = mock(Http.Response.class);
    private final Map<String, Object> sendResponse = Map.of("sid", "SM1");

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

        Object result = TwilioSendWhatsAppMessageAction.perform(
            createParameters(FALLBACK_SID), createParameters(FALLBACK_SID), mockedActionContext);

        assertEquals(sendResponse, result);
        assertEquals(Map.of(FROM, OWN_NUMBER, TO, RECIPIENT, BODY, "hello"), getSentContent());
    }

    @Test
    void testClosedWindowWithTemplateSendsTheTemplate() {
        stubLastMessageAt(Duration.ofHours(25));

        Map<String, Object> content = Map.of(
            "sid", FALLBACK_SID, "variables", Map.of("1", "reply"),
            "types", Map.of("twilio/text", Map.of("body", "We have an answer: {{1}}")));

        when(mockedResponse.getBody(any(TypeReference.class))).thenReturn(content, sendResponse);
        when(mockedActionContext.json(any())).thenReturn("{\"1\":\"hello\"}");

        Object result = TwilioSendWhatsAppMessageAction.perform(
            createParameters(FALLBACK_SID), createParameters(FALLBACK_SID), mockedActionContext);

        assertEquals(sendResponse, result);
        assertEquals(
            Map.of(
                FROM, OWN_NUMBER, TO, RECIPIENT, CONTENT_SID, FALLBACK_SID, CONTENT_VARIABLES, "{\"1\":\"hello\"}"),
            getSentContent());
    }

    @Test
    void testClosedWindowWithoutTemplateSendsTheText() {
        stubLastMessageAt(Duration.ofHours(25));

        when(mockedResponse.getBody(any(TypeReference.class))).thenReturn(sendResponse);

        Object result = TwilioSendWhatsAppMessageAction.perform(
            createParameters(null), createParameters(null), mockedActionContext);

        assertEquals(sendResponse, result);
        assertEquals(Map.of(FROM, OWN_NUMBER, TO, RECIPIENT, BODY, "hello"), getSentContent());
    }

    @Test
    void testUnreadableStateSendsTheText() {
        when(mockedActionContext.data(any())).thenThrow(new IllegalStateException("environment"));
        when(mockedResponse.getBody(any(TypeReference.class))).thenReturn(sendResponse);

        Object result = TwilioSendWhatsAppMessageAction.perform(
            createParameters(FALLBACK_SID), createParameters(FALLBACK_SID), mockedActionContext);

        assertEquals(sendResponse, result);
        assertEquals(Map.of(FROM, OWN_NUMBER, TO, RECIPIENT, BODY, "hello"), getSentContent());
    }

    private Parameters createParameters(String fallbackContentSid) {
        Map<String, Object> parameters = new HashMap<>();

        parameters.put(BODY, "hello");
        parameters.put(FROM, OWN_NUMBER);
        parameters.put(TO, RECIPIENT);
        parameters.put(USE_TEMPLATE, false);
        parameters.put(USERNAME, "accountSid");

        if (fallbackContentSid != null) {
            parameters.put(FALLBACK_CONTENT_SID, fallbackContentSid);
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
