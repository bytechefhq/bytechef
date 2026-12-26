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

package com.bytechef.component.gaurus;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.RETURNS_SELF;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockingDetails;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.ActionDefinition;
import com.bytechef.component.definition.ActionDefinition.PerformFunction;
import com.bytechef.component.definition.Context.ContextConsumer;
import com.bytechef.component.definition.Context.ContextFunction;
import com.bytechef.component.definition.Context.Encoder;
import com.bytechef.component.definition.Context.Http;
import com.bytechef.component.definition.Context.Http.Body;
import com.bytechef.component.definition.Context.Json;
import com.bytechef.component.definition.Context.Log;
import com.bytechef.component.test.definition.MockParametersFactory;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/**
 * @author Ivica Cardic
 */
class GaurusComponentHandlerRequestTest {

    private static final String CLIENT_SECRET = "a-client-secret";
    private static final String JSON = "[{\"name\":\"Company\"}]";

    private final ActionContext actionContext = mock(ActionContext.class);
    private final Http.Executor executor = mock(Http.Executor.class, RETURNS_SELF);
    private final Log log = mock(Log.class);

    @BeforeEach
    void beforeEach() {
        Encoder encoder = mock(Encoder.class);
        Http http = mock(Http.class);
        Json json = mock(Json.class);

        when(actionContext.getTraceId()).thenReturn("0123456789abcdef0123456789abcdef");
        when(actionContext.encoder(any())).thenAnswer(
            invocation -> invocation.<ContextFunction<Encoder, ?>>getArgument(0)
                .apply(encoder));
        when(actionContext.http(any())).thenAnswer(
            invocation -> invocation.<ContextFunction<Http, ?>>getArgument(0)
                .apply(http));
        when(actionContext.json(any())).thenAnswer(
            invocation -> invocation.<ContextFunction<Json, ?>>getArgument(0)
                .apply(json));
        doAnswer(invocation -> {
            invocation.<ContextConsumer<Log>>getArgument(0)
                .accept(log);

            return null;
        }).when(actionContext)
            .log(any());

        when(encoder.base64Encode(any(byte[].class))).thenAnswer(
            invocation -> Base64.getEncoder()
                .encodeToString(invocation.getArgument(0)));
        when(executor.execute()).thenReturn(mock(Http.Response.class));
        when(http.exchange(anyString(), any())).thenReturn(executor);
        when(json.write(any())).thenReturn(JSON);
    }

    @Test
    void testPerformSignsRequestBody() throws Exception {
        perform("postExternalUsers", Map.of("__items", List.of(Map.of("name", "Company"))));

        ArgumentCaptor<Body> bodyArgumentCaptor = ArgumentCaptor.forClass(Body.class);

        verify(executor).body(bodyArgumentCaptor.capture());

        Body body = bodyArgumentCaptor.getValue();

        assertEquals(JSON, body.getContent());
        assertEquals("application/json", body.getMimeType());
        assertSignature("/external-users", JSON);
    }

    @Test
    void testPerformSignsEmptyBody() throws Exception {
        perform("getExternalUsers", Map.of());

        verify(executor).body(null);

        assertSignature("/external-users", "");
    }

    @Test
    void testPerformLogsNeitherClientSecretNorRequestBody() throws Exception {
        perform("postExternalUsers", Map.of("__items", List.of(Map.of("name", "Company"))));

        List<String> logArguments = mockingDetails(log)
            .getInvocations()
            .stream()
            .map(invocation -> Arrays.deepToString(invocation.getArguments()))
            .toList();

        assertFalse(logArguments.isEmpty());

        for (String logArgument : logArguments) {
            assertFalse(logArgument.contains(CLIENT_SECRET));
            assertFalse(logArgument.contains(JSON));
        }
    }

    @SuppressWarnings("unchecked")
    private void assertSignature(String path, String body) throws Exception {
        ArgumentCaptor<Map<String, List<String>>> headersArgumentCaptor = ArgumentCaptor.forClass(Map.class);

        verify(executor).headers(headersArgumentCaptor.capture());

        Map<String, List<String>> headers = headersArgumentCaptor.getValue();

        String signedText = String.join(
            ";", "a-client-id", getFirst(headers, "requestId"), getFirst(headers, "timestamp"), path, body);

        Mac mac = Mac.getInstance("HmacSHA256");

        mac.init(new SecretKeySpec(CLIENT_SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));

        assertEquals(
            Base64.getEncoder()
                .encodeToString(mac.doFinal(signedText.getBytes(StandardCharsets.UTF_8))),
            getFirst(headers, "signature"));
    }

    private static String getFirst(Map<String, List<String>> headers, String name) {
        return headers.get(name)
            .getFirst();
    }

    private void perform(String actionName, Map<String, Object> inputParameters) throws Exception {
        ActionDefinition actionDefinition = new GaurusComponentHandler().getDefinition()
            .getActions()
            .stream()
            .filter(curActionDefinition -> actionName.equals(curActionDefinition.getName()))
            .findFirst()
            .orElseThrow();

        PerformFunction performFunction = (PerformFunction) actionDefinition.getPerform()
            .orElseThrow();

        performFunction.apply(
            MockParametersFactory.create(inputParameters),
            MockParametersFactory.create(Map.of("clientId", "a-client-id", "clientSecret", CLIENT_SECRET)),
            actionContext);
    }
}
