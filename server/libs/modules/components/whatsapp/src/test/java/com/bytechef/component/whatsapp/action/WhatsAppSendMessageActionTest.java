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

package com.bytechef.component.whatsapp.action;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.RETURNS_SELF;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.ActionContext.Data;
import com.bytechef.component.definition.Context.ContextFunction;
import com.bytechef.component.definition.Context.Http;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.TypeReference;
import com.bytechef.component.exception.ProviderException;
import com.bytechef.component.test.definition.MockParametersFactory;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/**
 * @author Luka Ljubić
 * @author Ivica Cardic
 */
class WhatsAppSendMessageActionTest {

    private static final Parameters CONNECTION_PARAMETERS = MockParametersFactory.create(
        Map.of("phoneNumberId", "1234", "businessAccountId", "777"));
    private static final Map<String, Object> RESPONSE = Map.of("messages", List.of(Map.of("id", "wamid.2")));
    private static final String TO = "+385915555555";

    private final ActionContext actionContext = mock(ActionContext.class);
    private final Data data = mock(Data.class);
    private final Http.Executor executor = mock(Http.Executor.class, RETURNS_SELF);
    private final Http http = mock(Http.class);
    private final Http.Response response = mock(Http.Response.class);

    @BeforeEach
    void beforeEach() {
        when(actionContext.data(any())).thenAnswer(invocation -> {
            ContextFunction<Data, ?> contextFunction = invocation.getArgument(0);

            return contextFunction.apply(data);
        });
        when(actionContext.http(any())).thenAnswer(invocation -> {
            ContextFunction<Http, ?> contextFunction = invocation.getArgument(0);

            return contextFunction.apply(http);
        });
        when(data.fetch(any(), anyString())).thenReturn(Optional.empty());
        when(executor.execute()).thenReturn(response);
        when(http.get(anyString())).thenReturn(executor);
        when(http.post(anyString())).thenReturn(executor);
        when(response.getBody(any(TypeReference.class))).thenReturn(RESPONSE);
    }

    @Test
    void testPerform() {
        Object result = perform(Map.of("body", "Hello", "to", TO));

        assertEquals(RESPONSE, result);
        assertEquals(
            List.of(
                Map.of(
                    "messaging_product", "whatsapp", "recipient_type", "individual", "to", TO, "type", "text", "text",
                    Map.of("body", "Hello"))),
            getSentBodies(1));
        verify(http).post("/1234/messages");
    }

    @Test
    void testAUserIdIsSentAsTheRecipient() {
        perform(Map.of("body", "Hello", "to", "US.13491208655302741918"));

        assertEquals(
            List.of(
                Map.of(
                    "messaging_product", "whatsapp", "recipient_type", "individual", "recipient",
                    "US.13491208655302741918", "type", "text", "text", Map.of("body", "Hello"))),
            getSentBodies(1));
        verify(data).fetch(Data.Scope.ACCOUNT, "conversation:1234:US.13491208655302741918");
    }

    @Test
    void testALongMessageIsSentInParts() {
        perform(Map.of("body", "a".repeat(5000), "to", TO));

        for (Map<String, ?> body : getSentBodies(2)) {
            Map<?, ?> text = (Map<?, ?>) body.get("text");
            String message = (String) text.get("body");

            assertTrue(message.length() <= 4096);
        }
    }

    @Test
    void testARateLimitedMessageIsSentAgain() {
        when(executor.execute())
            .thenThrow(new ProviderException(400, "400: {\"error\":{\"code\":130429}}"))
            .thenReturn(response);

        assertEquals(RESPONSE, perform(Map.of("body", "Hello", "to", TO)));

        getSentBodies(2);
    }

    @Test
    void testTheMessageIsSentWhenTheLastMessageTimeCannotBeRead() {
        when(data.fetch(any(), anyString())).thenThrow(new NullPointerException());

        assertEquals(RESPONSE, perform(Map.of("body", "Hello", "to", TO)));

        getSentBodies(1);
    }

    @Test
    void testOtherErrorsAreNotRetried() {
        ProviderException providerException = new ProviderException(400, "400: {\"error\":{\"code\":131026}}");

        when(executor.execute()).thenThrow(providerException);

        assertSame(
            providerException,
            assertThrows(ProviderException.class, () -> perform(Map.of("body", "Hello", "to", TO))));

        getSentBodies(1);
    }

    @Test
    void testTheFallbackTemplateIsSentWhenTheReplyWindowIsClosed() {
        stubLastMessage(Duration.ofHours(25));
        stubTemplate("Update: {{1}}", "POSITIONAL");

        perform(Map.of("body", "Your order\n\nis ready", "to", TO, "fallbackTemplateName", "update"));

        Map<String, ?> body = getSentBodies(1).getFirst();

        assertEquals("template", body.get("type"));
        assertEquals(
            Map.of(
                "name", "update", "language", Map.of("code", "en_US"), "components", List.of(
                    Map.of(
                        "type", "body", "parameters", List.of(
                            Map.of("type", "text", "text", "Your order is ready"))))),
            body.get("template"));
    }

    @Test
    void testTheMessageItselfIsSentWhenTheReplyWindowIsOpen() {
        stubLastMessage(Duration.ofHours(23));

        perform(Map.of("body", "Hello", "to", TO, "fallbackTemplateName", "update"));

        Map<String, ?> body = getSentBodies(1).getFirst();

        assertEquals("text", body.get("type"));
    }

    @Test
    void testTheFallbackTemplateIsSentWhenWhatsAppRejectsTheMessage() {
        stubTemplate("We have news for you.", "POSITIONAL");

        when(executor.execute())
            .thenThrow(new ProviderException(400, "400: {\"error\":{\"code\":131047}}"))
            .thenReturn(response);

        perform(Map.of("body", "Hello", "to", TO, "fallbackTemplateName", "update"));

        Map<String, ?> body = getSentBodies(2).getLast();

        assertEquals(Map.of("name", "update", "language", Map.of("code", "en_US")), body.get("template"));
    }

    @Test
    void testARejectedMessageWithoutAFallbackTemplateExplainsTheLimit() {
        when(executor.execute()).thenThrow(
            new ProviderException(400, "400: {\"error\":{\"code\":131047}}"));

        ProviderException providerException = assertThrows(
            ProviderException.class, () -> perform(Map.of("body", "Hello", "to", TO)));

        String message = providerException.getMessage();

        assertTrue(message.contains("older than 24 hours"));
    }

    @Test
    void testAFallbackTemplateWithSeveralVariablesIsRejected() {
        stubLastMessage(Duration.ofHours(25));
        stubTemplate("Hi {{name}}, {{text}}", "NAMED");

        ProviderException providerException = assertThrows(
            ProviderException.class,
            () -> perform(Map.of("body", "Hello", "to", TO, "fallbackTemplateName", "update")));

        String message = providerException.getMessage();

        assertTrue(message.contains("2 variables"));
    }

    private Object perform(Map<String, Object> inputParameters) {
        return WhatsAppSendMessageAction.perform(
            MockParametersFactory.create(inputParameters), CONNECTION_PARAMETERS, actionContext);
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, ?>> getSentBodies(int count) {
        ArgumentCaptor<Http.Body> bodyArgumentCaptor = ArgumentCaptor.forClass(Http.Body.class);

        verify(executor, times(count)).body(bodyArgumentCaptor.capture());

        return bodyArgumentCaptor.getAllValues()
            .stream()
            .<Map<String, ?>>map(body -> (Map<String, ?>) body.getContent())
            .toList();
    }

    private void stubLastMessage(Duration age) {
        Instant lastMessageAt = Instant.now()
            .minus(age);

        when(data.fetch(eq(Data.Scope.ACCOUNT), eq("conversation:1234:385915555555"))).thenReturn(
            Optional.of(Map.of("lastMessageAt", lastMessageAt.getEpochSecond())));
    }

    private void stubTemplate(String text, String parameterFormat) {
        when(response.getBody(any(TypeReference.class))).thenReturn(
            Map.of(
                "data", List.of(
                    Map.of(
                        "name", "update", "language", "en_US", "category", "UTILITY", "parameter_format",
                        parameterFormat, "components", List.of(Map.of("type", "BODY", "text", text))))));
    }
}
