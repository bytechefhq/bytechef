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
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.RETURNS_SELF;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.Context.ContextFunction;
import com.bytechef.component.definition.Context.Http;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.TypeReference;
import com.bytechef.component.exception.ProviderException;
import com.bytechef.component.test.definition.MockParametersFactory;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/**
 * @author Ivica Cardic
 */
class WhatsAppSendTemplateMessageActionTest {

    private static final Parameters CONNECTION_PARAMETERS = MockParametersFactory.create(
        Map.of("phoneNumberId", "1234", "businessAccountId", "777"));

    private final ActionContext actionContext = mock(ActionContext.class);
    private final Http.Executor executor = mock(Http.Executor.class, RETURNS_SELF);
    private final Http http = mock(Http.class);
    private final Http.Response response = mock(Http.Response.class);

    @BeforeEach
    void beforeEach() {
        when(actionContext.http(any())).thenAnswer(invocation -> {
            ContextFunction<Http, ?> contextFunction = invocation.getArgument(0);

            return contextFunction.apply(http);
        });
        when(executor.execute()).thenReturn(response);
        when(http.get(anyString())).thenReturn(executor);
        when(http.post(anyString())).thenReturn(executor);
        when(response.getBody(any(TypeReference.class))).thenReturn(
            Map.of(
                "data", List.of(
                    Map.of(
                        "name", "order", "language", "hr", "category", "UTILITY", "parameter_format", "NAMED",
                        "components", List.of(
                            Map.of("type", "HEADER", "text", "Order"),
                            Map.of("type", "BODY", "text", "Hi {{first_name}}, order {{order_id}} is ready."))))));
    }

    @Test
    void testPerformNamesTheParametersOfATemplateWithNamedVariables() {
        perform(CONNECTION_PARAMETERS, List.of("Ana", "42"));

        assertEquals(
            Map.of(
                "name", "order", "language", Map.of("code", "hr"), "components", List.of(
                    Map.of(
                        "type", "body", "parameters", List.of(
                            Map.of("type", "text", "text", "Ana", "parameter_name", "first_name"),
                            Map.of("type", "text", "text", "42", "parameter_name", "order_id"))))),
            getSentTemplate());
    }

    @Test
    void testPerformRejectsAWrongNumberOfParameters() {
        ProviderException providerException = assertThrows(
            ProviderException.class, () -> perform(CONNECTION_PARAMETERS, List.of("Ana")));

        String message = providerException.getMessage();

        assertTrue(message.contains("[first_name, order_id]"));
        verify(http, never()).post(anyString());
    }

    @Test
    void testPerformSendsPositionalParametersWithoutABusinessAccountId() {
        perform(MockParametersFactory.create(Map.of("phoneNumberId", "1234")), List.of("Ana"));

        assertEquals(
            Map.of(
                "name", "order", "language", Map.of("code", "hr"), "components", List.of(
                    Map.of("type", "body", "parameters", List.of(Map.of("type", "text", "text", "Ana"))))),
            getSentTemplate());
        verify(http, never()).get(anyString());
    }

    @Test
    void testListTemplates() {
        Object templates = WhatsAppListTemplatesAction.perform(
            MockParametersFactory.create(Map.of()), CONNECTION_PARAMETERS, actionContext);

        assertEquals(
            List.of(
                Map.of(
                    "name", "order", "language", "hr", "category", "UTILITY", "body",
                    "Hi {{first_name}}, order {{order_id}} is ready.", "variables",
                    List.of("first_name", "order_id"))),
            templates);
        verify(http).get("/777/message_templates");
    }

    private void perform(Parameters connectionParameters, List<String> bodyParameters) {
        WhatsAppSendTemplateMessageAction.perform(
            MockParametersFactory.create(
                Map.of(
                    "to", "+385915555555", "templateName", "order", "templateLanguage", "hr", "bodyParameters",
                    bodyParameters)),
            connectionParameters, actionContext);
    }

    private Object getSentTemplate() {
        ArgumentCaptor<Http.Body> bodyArgumentCaptor = ArgumentCaptor.forClass(Http.Body.class);

        verify(executor).body(bodyArgumentCaptor.capture());

        Http.Body body = bodyArgumentCaptor.getValue();

        Map<?, ?> content = (Map<?, ?>) body.getContent();

        return content.get("template");
    }
}
