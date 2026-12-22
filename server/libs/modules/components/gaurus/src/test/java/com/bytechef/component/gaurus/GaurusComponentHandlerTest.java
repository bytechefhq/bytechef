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

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.ActionDefinition.PerformFunction;
import com.bytechef.component.definition.ComponentDsl.ModifiableActionDefinition;
import com.bytechef.component.definition.Context.ContextFunction;
import com.bytechef.component.definition.Context.Encoder;
import com.bytechef.component.definition.Context.Http;
import com.bytechef.component.definition.Context.Json;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.gaurus.action.GaurusGetAccountTransactionsAction;
import com.bytechef.component.gaurus.action.GaurusGetAccountsAction;
import com.bytechef.component.gaurus.action.GaurusPostExternalUsersAction;
import com.bytechef.component.test.definition.MockParametersFactory;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/**
 * This class will not be overwritten on the repeated calls of the generator.
 */
public class GaurusComponentHandlerTest extends AbstractGaurusComponentHandlerTest {

    private static final String CLIENT_ID = "9175c555-376b-48fc-a87e-29aade8fbfc8";
    private static final String CLIENT_SECRET = "test-secret";
    private static final String REQUEST_ID = "f43651d1-49a1-8db4-2196-89233f3647c6";
    private static final String SERIALIZED_BODY = "[{\"name\":\"Pero\"}]";
    private static final String TEST_BASE_URI = "https://172.16.22.101:1443/api/client";

    private final ArgumentCaptor<Http.Body> bodyArgumentCaptor = ArgumentCaptor.forClass(Http.Body.class);
    @SuppressWarnings("unchecked")
    private final ArgumentCaptor<Map<String, List<String>>> headersArgumentCaptor =
        ArgumentCaptor.forClass(Map.class);
    private final ActionContext mockedActionContext = mock(ActionContext.class);
    private final Http.Executor mockedExecutor = mock(Http.Executor.class);
    private final Http mockedHttp = mock(Http.class);
    private final ArgumentCaptor<String> urlArgumentCaptor = ArgumentCaptor.forClass(String.class);

    @Test
    public void testPerformSignsFullApiPath() throws Exception {
        perform(GaurusGetAccountsAction.ACTION_DEFINITION, Map.of(), TEST_BASE_URI);

        assertThat(urlArgumentCaptor.getValue()).isEqualTo("/accounts");
        assertSignature("/api/client/accounts", "");
    }

    @Test
    public void testPerformSignsDefaultBaseUriPath() throws Exception {
        perform(GaurusGetAccountsAction.ACTION_DEFINITION, Map.of(), null);

        assertSignature("/api/client/accounts", "");
    }

    @Test
    public void testPerformSignsQueryParameters() throws Exception {
        Map<String, Object> inputParameters = new LinkedHashMap<>();

        inputParameters.put("iban", "HR1210010051863000160");
        inputParameters.put("dateFrom", "2021-01-01");
        inputParameters.put("dateTo", "2021-01-02");

        perform(GaurusGetAccountTransactionsAction.ACTION_DEFINITION, inputParameters, TEST_BASE_URI);

        String expectedRelativeUrl =
            "/accounts/HR1210010051863000160/transactions?dateFrom=2021-01-01&dateTo=2021-01-02";

        assertThat(urlArgumentCaptor.getValue()).isEqualTo(expectedRelativeUrl);
        assertSignature("/api/client" + expectedRelativeUrl, "");
    }

    @Test
    public void testPerformSignsRequestBody() throws Exception {
        perform(
            GaurusPostExternalUsersAction.ACTION_DEFINITION, Map.of("__items", List.of(Map.of("name", "Pero"))),
            TEST_BASE_URI);

        Http.Body body = bodyArgumentCaptor.getValue();

        assertThat(body.getContent()).isEqualTo(SERIALIZED_BODY);
        assertThat(body.getMimeType()).isEqualTo("application/json");
        assertSignature("/api/client/external-users", SERIALIZED_BODY);
    }

    @Test
    public void testGetSignableUriStartsAtApiPath() {
        assertThat(GaurusComponentHandler.getSignableUri("https://example.com/MyProject/api/client/", "/accounts"))
            .isEqualTo("/api/client/accounts");
    }

    private void assertSignature(String expectedUri, String expectedBody) throws Exception {
        Map<String, List<String>> headers = headersArgumentCaptor.getValue();

        String timestamp = getHeader(headers, "timestamp");

        String payload = String.join(";", CLIENT_ID, REQUEST_ID, timestamp, expectedUri, expectedBody);

        Mac mac = Mac.getInstance("HmacSHA256");

        mac.init(new SecretKeySpec(CLIENT_SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));

        Base64.Encoder base64Encoder = Base64.getEncoder();

        assertThat(getHeader(headers, "signature"))
            .isEqualTo(base64Encoder.encodeToString(mac.doFinal(payload.getBytes(StandardCharsets.UTF_8))));
        assertThat(getHeader(headers, "clientId")).isEqualTo(CLIENT_ID);
        assertThat(getHeader(headers, "requestId")).isEqualTo(REQUEST_ID);
    }

    private static String getHeader(Map<String, List<String>> headers, String name) {
        List<String> values = headers.get(name);

        return values.getFirst();
    }

    @SuppressWarnings("unchecked")
    private void perform(
        ModifiableActionDefinition actionDefinition, Map<String, Object> inputParameters, String baseUri)
        throws Exception {

        Map<String, Object> connectionParameters = new LinkedHashMap<>();

        connectionParameters.put("clientId", CLIENT_ID);
        connectionParameters.put("clientSecret", CLIENT_SECRET);

        if (baseUri != null) {
            connectionParameters.put("baseUri", baseUri);
        }

        Encoder mockedEncoder = mock(Encoder.class);
        Json mockedJson = mock(Json.class);

        when(mockedEncoder.base64Encode(any(byte[].class)))
            .thenAnswer(invocation -> {
                Base64.Encoder base64Encoder = Base64.getEncoder();

                return base64Encoder.encodeToString(invocation.getArgument(0));
            });
        when(mockedJson.write(any()))
            .thenReturn(SERIALIZED_BODY);
        when(mockedActionContext.getTraceId())
            .thenReturn(REQUEST_ID);
        when(mockedActionContext.encoder(any()))
            .thenAnswer(invocation -> {
                ContextFunction<Encoder, ?> encoderFunction = invocation.getArgument(0);

                return encoderFunction.apply(mockedEncoder);
            });
        when(mockedActionContext.json(any()))
            .thenAnswer(invocation -> {
                ContextFunction<Json, ?> jsonFunction = invocation.getArgument(0);

                return jsonFunction.apply(mockedJson);
            });
        when(mockedActionContext.http(any()))
            .thenAnswer(invocation -> {
                ContextFunction<Http, Http.Executor> httpFunction = invocation.getArgument(0);

                return httpFunction.apply(mockedHttp);
            });
        when(mockedHttp.exchange(urlArgumentCaptor.capture(), any()))
            .thenReturn(mockedExecutor);
        when(mockedExecutor.configuration(any()))
            .thenReturn(mockedExecutor);
        when(mockedExecutor.headers(headersArgumentCaptor.capture()))
            .thenReturn(mockedExecutor);
        when(mockedExecutor.body(bodyArgumentCaptor.capture()))
            .thenReturn(mockedExecutor);
        when(mockedExecutor.execute())
            .thenReturn(mock(Http.Response.class));

        GaurusComponentHandler gaurusComponentHandler = new GaurusComponentHandler();

        ModifiableActionDefinition modifiedActionDefinition = gaurusComponentHandler.modifyAction(actionDefinition);

        PerformFunction performFunction = (PerformFunction) modifiedActionDefinition.getPerform()
            .orElseThrow();

        Parameters mockedInputParameters = MockParametersFactory.create(inputParameters);
        Parameters mockedConnectionParameters = MockParametersFactory.create(connectionParameters);

        performFunction.apply(mockedInputParameters, mockedConnectionParameters, mockedActionContext);

        verify(mockedExecutor).execute();
    }
}
