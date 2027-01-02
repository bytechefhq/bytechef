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

package com.bytechef.component.http.client.util;

import static com.bytechef.component.definition.ComponentDsl.integer;
import static com.bytechef.component.definition.ComponentDsl.string;
import static com.bytechef.component.http.client.constant.HttpClientConstants.BODY;
import static com.bytechef.component.http.client.constant.HttpClientConstants.BODY_CONTENT;
import static com.bytechef.component.http.client.constant.HttpClientConstants.BODY_CONTENT_MIME_TYPE;
import static com.bytechef.component.http.client.constant.HttpClientConstants.BODY_CONTENT_TYPE;
import static com.bytechef.component.http.client.constant.HttpClientConstants.FULL_RESPONSE;
import static com.bytechef.component.http.client.constant.HttpClientConstants.HEADERS;
import static com.bytechef.component.http.client.constant.HttpClientConstants.IDEMPOTENCY_KEY_HEADER;
import static com.bytechef.component.http.client.constant.HttpClientConstants.IGNORE_RESPONSE_CODE;
import static com.bytechef.component.http.client.constant.HttpClientConstants.SEND_IDEMPOTENCY_KEY;
import static com.bytechef.component.http.client.constant.HttpClientConstants.URI;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentCaptor.forClass;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.ActionDefinition;
import com.bytechef.component.definition.Context.ContextFunction;
import com.bytechef.component.definition.Context.Http;
import com.bytechef.component.definition.Context.Http.Body;
import com.bytechef.component.definition.Context.Http.BodyContentType;
import com.bytechef.component.definition.Context.Http.Configuration.ConfigurationBuilder;
import com.bytechef.component.definition.Context.Http.Executor;
import com.bytechef.component.definition.Context.Http.RequestMethod;
import com.bytechef.component.definition.Context.Http.Response;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.Property;
import com.bytechef.component.exception.ProviderException;
import com.bytechef.component.http.client.action.HttpClientDeleteAction;
import com.bytechef.component.http.client.action.HttpClientGetAction;
import com.bytechef.component.http.client.action.HttpClientHeadAction;
import com.bytechef.component.http.client.action.HttpClientPatchAction;
import com.bytechef.component.http.client.action.HttpClientPostAction;
import com.bytechef.component.http.client.action.HttpClientPutAction;
import com.bytechef.component.http.client.action.HttpClientV2DeleteAction;
import com.bytechef.component.http.client.action.HttpClientV2GetAction;
import com.bytechef.component.http.client.action.HttpClientV2HeadAction;
import com.bytechef.component.http.client.action.HttpClientV2PatchAction;
import com.bytechef.component.http.client.action.HttpClientV2PostAction;
import com.bytechef.component.http.client.action.HttpClientV2PutAction;
import com.bytechef.component.test.definition.MockParametersFactory;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;

/**
 * @author Monika Kušter
 */
class HttpClientActionUtilsTest {

    private final ArgumentCaptor<Body> bodyArgumentCaptor = forClass(Http.Body.class);
    private final ArgumentCaptor<ConfigurationBuilder> configurationBuilderArgumentCaptor =
        forClass(ConfigurationBuilder.class);
    private final ArgumentCaptor<ContextFunction<Http, Executor>> contextFunctionArgumentCaptor =
        forClass(ContextFunction.class);
    private final ArgumentCaptor<Map<String, List<String>>> mapArgumentCaptor = forClass(Map.class);
    private final ActionContext mockedContext = mock(ActionContext.class);
    private final Executor mockedExecutor = mock(Executor.class);
    private final Http mockedHttp = mock(Http.class);
    private final Response mockedResponse = mock(Response.class);
    private final ArgumentCaptor<Http.RequestMethod> requestMethodArgumentCaptor = forClass(Http.RequestMethod.class);
    private final ArgumentCaptor<String> stringArgumentCaptor = forClass(String.class);

    @BeforeEach
    void beforeEach() {
        when(mockedResponse.getStatusCode())
            .thenReturn(200);
    }

    @Test
    void testExecuteReturnsResponseBodyWhenFullResponseFalseAndNoBody() throws Exception {
        Parameters mockedParameters = MockParametersFactory.create(Map.of(URI, "http://example.com"));

        Object expectedBody = Map.of("ok", true);

        when(mockedContext.http(contextFunctionArgumentCaptor.capture()))
            .thenAnswer(inv -> contextFunctionArgumentCaptor.getValue()
                .apply(mockedHttp));
        when(mockedHttp.exchange(stringArgumentCaptor.capture(), requestMethodArgumentCaptor.capture()))
            .thenReturn(mockedExecutor);
        when(mockedExecutor.configuration(configurationBuilderArgumentCaptor.capture()))
            .thenReturn(mockedExecutor);
        when(mockedExecutor.headers(mapArgumentCaptor.capture()))
            .thenReturn(mockedExecutor);
        when(mockedExecutor.queryParameters(mapArgumentCaptor.capture()))
            .thenReturn(mockedExecutor);
        when(mockedExecutor.body(bodyArgumentCaptor.capture()))
            .thenReturn(mockedExecutor);
        when(mockedExecutor.execute())
            .thenReturn(mockedResponse);
        when(mockedResponse.getBody())
            .thenReturn(expectedBody);

        Object result = HttpClientActionUtils.execute(mockedParameters, RequestMethod.GET, mockedContext);

        assertEquals(expectedBody, result);

        ConfigurationBuilder expectedConfiguratioinBuilder = Http.allowUnauthorizedCerts(false)
            .filename(null)
            .followAllRedirects(false)
            .followRedirect(false)
            .proxy(null)
            .responseType(Http.ResponseType.JSON)
            .timeout(Duration.ofMillis(10000));

        ContextFunction<Http, Executor> capturedFunction = contextFunctionArgumentCaptor.getValue();

        assertNotNull(capturedFunction);
        assertEquals(mockedExecutor, capturedFunction.apply(mockedHttp));
        assertEquals("http://example.com", stringArgumentCaptor.getValue());
        assertEquals(RequestMethod.GET, requestMethodArgumentCaptor.getValue());
        assertEquals(expectedConfiguratioinBuilder, configurationBuilderArgumentCaptor.getValue());
        assertEquals(List.of(Map.of(), Map.of()), mapArgumentCaptor.getAllValues());
        assertNull(bodyArgumentCaptor.getValue());
    }

    @Test
    void testExecuteReturnsFullResponseWhenFlagTrue() throws Exception {
        Parameters mockedParameters =
            MockParametersFactory.create(Map.of(FULL_RESPONSE, true, URI, "http://example.com"));

        when(mockedContext.http(contextFunctionArgumentCaptor.capture()))
            .thenAnswer(inv -> contextFunctionArgumentCaptor.getValue()
                .apply(mockedHttp));
        when(mockedHttp.exchange(stringArgumentCaptor.capture(), requestMethodArgumentCaptor.capture()))
            .thenReturn(mockedExecutor);
        when(mockedExecutor.configuration(configurationBuilderArgumentCaptor.capture()))
            .thenReturn(mockedExecutor);
        when(mockedExecutor.headers(mapArgumentCaptor.capture()))
            .thenReturn(mockedExecutor);
        when(mockedExecutor.queryParameters(mapArgumentCaptor.capture()))
            .thenReturn(mockedExecutor);
        when(mockedExecutor.body(bodyArgumentCaptor.capture()))
            .thenReturn(mockedExecutor);
        when(mockedExecutor.execute())
            .thenReturn(mockedResponse);
        when(mockedExecutor.execute())
            .thenReturn(mockedResponse);

        Object result = HttpClientActionUtils.execute(mockedParameters, RequestMethod.GET, mockedContext);

        assertEquals(mockedResponse, result);

        ConfigurationBuilder expectedConfiguratioinBuilder = Http.allowUnauthorizedCerts(false)
            .filename(null)
            .followAllRedirects(false)
            .followRedirect(false)
            .proxy(null)
            .responseType(Http.ResponseType.JSON)
            .timeout(Duration.ofMillis(10000));

        ContextFunction<Http, Executor> capturedFunction = contextFunctionArgumentCaptor.getValue();

        assertNotNull(capturedFunction);
        assertEquals(mockedExecutor, capturedFunction.apply(mockedHttp));
        assertEquals("http://example.com", stringArgumentCaptor.getValue());
        assertEquals(RequestMethod.GET, requestMethodArgumentCaptor.getValue());
        assertEquals(expectedConfiguratioinBuilder, configurationBuilderArgumentCaptor.getValue());
        assertEquals(List.of(Map.of(), Map.of()), mapArgumentCaptor.getAllValues());
        assertNull(bodyArgumentCaptor.getValue());
    }

    @Test
    void testExecuteWithRawBodyBuildsCorrectHttpBody() throws Exception {
        Parameters mockedParameters = MockParametersFactory.create(
            Map.of(
                URI, "http://example.com",
                BODY,
                Map.of(
                    BODY_CONTENT_TYPE, BodyContentType.RAW.name(),
                    BODY_CONTENT, "hello",
                    BODY_CONTENT_MIME_TYPE, "text/plain")));

        when(mockedContext.http(contextFunctionArgumentCaptor.capture()))
            .thenAnswer(inv -> contextFunctionArgumentCaptor.getValue()
                .apply(mockedHttp));
        when(mockedHttp.exchange(stringArgumentCaptor.capture(), requestMethodArgumentCaptor.capture()))
            .thenReturn(mockedExecutor);
        when(mockedExecutor.configuration(configurationBuilderArgumentCaptor.capture()))
            .thenReturn(mockedExecutor);
        when(mockedExecutor.headers(mapArgumentCaptor.capture()))
            .thenReturn(mockedExecutor);
        when(mockedExecutor.queryParameters(mapArgumentCaptor.capture()))
            .thenReturn(mockedExecutor);
        when(mockedExecutor.body(bodyArgumentCaptor.capture()))
            .thenReturn(mockedExecutor);
        when(mockedExecutor.execute())
            .thenReturn(mockedResponse);
        when(mockedExecutor.execute())
            .thenReturn(mockedResponse);

        Object expectedBody = Map.of("ok", true);
        when(mockedResponse.getBody())
            .thenReturn(expectedBody);

        Object result = HttpClientActionUtils.execute(mockedParameters, RequestMethod.POST, mockedContext);

        assertEquals(expectedBody, result);

        ConfigurationBuilder expectedConfiguratioinBuilder = Http.allowUnauthorizedCerts(false)
            .filename(null)
            .followAllRedirects(false)
            .followRedirect(false)
            .proxy(null)
            .responseType(Http.ResponseType.JSON)
            .timeout(Duration.ofMillis(10000));

        ContextFunction<Http, Executor> capturedFunction = contextFunctionArgumentCaptor.getValue();

        assertNotNull(capturedFunction);
        assertEquals(mockedExecutor, capturedFunction.apply(mockedHttp));
        assertEquals("http://example.com", stringArgumentCaptor.getValue());
        assertEquals(RequestMethod.POST, requestMethodArgumentCaptor.getValue());
        assertEquals(expectedConfiguratioinBuilder, configurationBuilderArgumentCaptor.getValue());
        assertEquals(List.of(Map.of(), Map.of()), mapArgumentCaptor.getAllValues());
        assertEquals(Body.of("hello", "text/plain"), bodyArgumentCaptor.getValue());
    }

    @Test
    void testExecuteWithJsonObjectBodyBuildsMapHttpBody() {
        Map<String, Object> bodyContent = Map.of("name", "ByteChef", "count", 2);

        Body body = executeWithBody(BodyContentType.JSON, bodyContent);

        assertEquals(Body.of(bodyContent, BodyContentType.JSON), body);
    }

    @Test
    void testExecuteWithJsonArrayBodyBuildsListHttpBody() {
        List<Map<String, Object>> bodyContent = List.of(Map.of("id", 1), Map.of("id", 2));

        Body body = executeWithBody(BodyContentType.JSON, bodyContent);

        assertEquals(Body.of(bodyContent, BodyContentType.JSON), body);
    }

    @Test
    void testExecuteWithXmlArrayBodyBuildsListHttpBody() {
        List<String> bodyContent = List.of("first", "second");

        Body body = executeWithBody(BodyContentType.XML, bodyContent);

        assertEquals(Body.of(bodyContent, BodyContentType.XML), body);
    }

    @Test
    void testExecuteWithJsonBodyWithoutContentBuildsEmptyMapHttpBody() {
        Body body = executeWithBody(BodyContentType.JSON, null);

        assertEquals(Body.of(Map.of(), BodyContentType.JSON), body);
    }

    @Test
    void testExecuteThrowsProviderExceptionWhenStatusCodeIsNot2xx() {
        Parameters mockedParameters = MockParametersFactory.create(Map.of(URI, "http://example.com"));

        stubExchange(500, Map.of("error", "boom"), Map.of());

        ProviderException providerException = assertThrows(
            ProviderException.class,
            () -> HttpClientActionUtils.execute(mockedParameters, RequestMethod.GET, mockedContext));

        assertEquals(500, providerException.getStatusCode());
        assertEquals("500: {error=boom}", providerException.getMessage());
    }

    @Test
    void testExecuteThrowsRetryableProviderExceptionWhenServiceUnavailableWithoutBody() {
        Parameters mockedParameters = MockParametersFactory.create(Map.of(URI, "http://example.com"));

        stubExchange(503, null, Map.of());

        ProviderException providerException = assertThrows(
            ProviderException.class,
            () -> HttpClientActionUtils.executeV2(mockedParameters, RequestMethod.GET, mockedContext));

        assertEquals(503, providerException.getStatusCode());
        assertEquals("503", providerException.getMessage());
        assertTrue(providerException.isRetryable());
    }

    @Test
    void testExecuteThrowsNotFoundExceptionWhenStatusCodeIs404() {
        Parameters mockedParameters = MockParametersFactory.create(Map.of(URI, "http://example.com"));

        stubExchange(404, "missing", Map.of());

        assertThrows(
            ProviderException.NotFoundException.class,
            () -> HttpClientActionUtils.execute(mockedParameters, RequestMethod.GET, mockedContext));
    }

    @Test
    void testExecuteThrowsProviderExceptionWithRetryAfterHeader() {
        Parameters mockedParameters = MockParametersFactory.create(Map.of(URI, "http://example.com"));

        stubExchange(429, null, Map.of("Retry-After", List.of("30")));

        ProviderException providerException = assertThrows(
            ProviderException.class,
            () -> HttpClientActionUtils.execute(mockedParameters, RequestMethod.GET, mockedContext));

        assertEquals("30", providerException.getRetryAfter());
    }

    @Test
    void testExecuteReturnsBodyWhenStatusCodeIsNot2xxAndIgnoreResponseCodeIsTrue() {
        Parameters mockedParameters = MockParametersFactory.create(
            Map.of(IGNORE_RESPONSE_CODE, true, URI, "http://example.com"));

        Map<String, String> expectedBody = Map.of("error", "boom");

        stubExchange(500, expectedBody, Map.of());

        Object result = HttpClientActionUtils.execute(mockedParameters, RequestMethod.GET, mockedContext);

        assertEquals(expectedBody, result);

        ConfigurationBuilder configurationBuilder = configurationBuilderArgumentCaptor.getValue();

        Http.Configuration configuration = configurationBuilder.build();

        assertTrue(configuration.isIgnoreResponseCode());
    }

    @Test
    void testExecuteReturnsFullResponseWhenStatusCodeIsNot2xxAndIgnoreResponseCodeIsTrue() {
        Parameters mockedParameters = MockParametersFactory.create(
            Map.of(FULL_RESPONSE, true, IGNORE_RESPONSE_CODE, true, URI, "http://example.com"));

        stubExchange(503, null, Map.of());

        Object result = HttpClientActionUtils.execute(mockedParameters, RequestMethod.GET, mockedContext);

        assertSame(mockedResponse, result);
    }

    @Test
    void testExecuteV2DoesNotSendIdempotencyKeyByDefault() {
        Map<String, List<String>> headers = executeV2WithHeaders(Map.of(HEADERS, Map.of("X-Test", "1")));

        assertEquals(Map.of("X-Test", List.of("1")), headers);

        verify(mockedContext, never()).getIdempotencyKey();
    }

    @Test
    void testExecuteV2IgnoresIdempotencyKeyHeaderWhenSendIdempotencyKeyIsOff() {
        Map<String, List<String>> headers = executeV2WithHeaders(
            Map.of(
                HEADERS, Map.of("idempotency-key", "mine"), IDEMPOTENCY_KEY_HEADER, "Idempotency-Key",
                SEND_IDEMPOTENCY_KEY, false));

        assertEquals(Map.of("idempotency-key", List.of("mine")), headers);

        verify(mockedContext, never()).getIdempotencyKey();
    }

    @Test
    void testExecuteV2SendsIdempotencyKeyWithOtherHeaders() {
        Map<String, List<String>> headers = executeV2WithHeaders(
            Map.of(HEADERS, Map.of("X-Test", "1"), SEND_IDEMPOTENCY_KEY, true));

        assertEquals(Map.of("Idempotency-Key", List.of("step-key"), "X-Test", List.of("1")), headers);
    }

    @Test
    void testExecuteV2SendsIdempotencyKeyInCustomHeader() {
        Map<String, List<String>> headers = executeV2WithHeaders(
            Map.of(
                HEADERS, Map.of("Idempotency-Key", "mine"), IDEMPOTENCY_KEY_HEADER, "X-Request-Id",
                SEND_IDEMPOTENCY_KEY, true));

        assertEquals(Map.of("Idempotency-Key", List.of("mine"), "X-Request-Id", List.of("step-key")), headers);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "", "  "
    })
    void testExecuteV2SendsIdempotencyKeyInDefaultHeaderWhenNameIsBlank(String headerName) {
        Map<String, List<String>> headers = executeV2WithHeaders(
            Map.of(IDEMPOTENCY_KEY_HEADER, headerName, SEND_IDEMPOTENCY_KEY, true));

        assertEquals(Map.of("Idempotency-Key", List.of("step-key")), headers);
    }

    @Test
    void testExecuteV2StripsIdempotencyKeyHeaderName() {
        Map<String, List<String>> headers = executeV2WithHeaders(
            Map.of(IDEMPOTENCY_KEY_HEADER, " X-Request-Id ", SEND_IDEMPOTENCY_KEY, true));

        assertEquals(Map.of("X-Request-Id", List.of("step-key")), headers);
    }

    @ParameterizedTest
    @CsvSource({
        "Idempotency-Key, idempotency-key", "Idempotency-Key, IDEMPOTENCY-KEY", "X-Request-Id, x-request-id",
        "' X-Request-Id ', x-request-id"
    })
    void testExecuteV2FailsWhenIdempotencyKeyHeaderIsAlreadySet(String headerName, String userHeaderName) {
        Map<String, Object> inputParameters = Map.of(
            HEADERS, Map.of(userHeaderName, "mine"), IDEMPOTENCY_KEY_HEADER, headerName, SEND_IDEMPOTENCY_KEY, true);

        IllegalArgumentException illegalArgumentException = assertThrows(
            IllegalArgumentException.class, () -> executeV2WithHeaders(inputParameters));

        assertEquals(
            "The header '%s' is already set. Remove it, or turn off Send Idempotency Key.".formatted(
                headerName.strip()),
            illegalArgumentException.getMessage());

        verify(mockedExecutor, never()).execute();
    }

    @Test
    void testExecuteDoesNotSendIdempotencyKey() {
        stubExchange(200, null, Map.of());

        HttpClientActionUtils.execute(
            MockParametersFactory.create(Map.of(SEND_IDEMPOTENCY_KEY, true, URI, "http://example.com")),
            RequestMethod.POST, mockedContext);

        assertEquals(List.of(Map.of(), Map.of()), mapArgumentCaptor.getAllValues());

        verify(mockedContext, never()).getIdempotencyKey();
    }

    @Test
    void testOnlyWritingActionsOfVersion2HaveIdempotencyProperties() {
        for (ActionDefinition actionDefinition : List.of(
            HttpClientV2DeleteAction.ACTION_DEFINITION, HttpClientV2PatchAction.ACTION_DEFINITION,
            HttpClientV2PostAction.ACTION_DEFINITION, HttpClientV2PutAction.ACTION_DEFINITION)) {

            List<String> propertyNames = getPropertyNames(actionDefinition);

            assertTrue(propertyNames.containsAll(List.of(SEND_IDEMPOTENCY_KEY, IDEMPOTENCY_KEY_HEADER)));
        }

        for (ActionDefinition actionDefinition : List.of(
            HttpClientDeleteAction.ACTION_DEFINITION, HttpClientGetAction.ACTION_DEFINITION,
            HttpClientHeadAction.ACTION_DEFINITION, HttpClientPatchAction.ACTION_DEFINITION,
            HttpClientPostAction.ACTION_DEFINITION, HttpClientPutAction.ACTION_DEFINITION,
            HttpClientV2GetAction.ACTION_DEFINITION, HttpClientV2HeadAction.ACTION_DEFINITION)) {

            List<String> propertyNames = getPropertyNames(actionDefinition);

            assertFalse(propertyNames.contains(SEND_IDEMPOTENCY_KEY));
            assertFalse(propertyNames.contains(IDEMPOTENCY_KEY_HEADER));
        }
    }

    @Test
    void testToArrayMergesLists() {
        List<Property> list1 = List.of(string("a"));
        List<Property> list2 = List.of(integer("b"));

        Property[] merged = HttpClientActionUtils.toArray(list1, list2);

        assertEquals(2, merged.length);
        assertEquals("a", merged[0].getName());
        assertEquals("b", merged[1].getName());
    }

    private Map<String, List<String>> executeV2WithHeaders(Map<String, Object> inputParameters) {
        Map<String, Object> parameters = new HashMap<>(inputParameters);

        parameters.put(URI, "http://example.com");

        when(mockedContext.getIdempotencyKey())
            .thenReturn("step-key");

        stubExchange(200, null, Map.of());

        HttpClientActionUtils.executeV2(MockParametersFactory.create(parameters), RequestMethod.POST, mockedContext);

        List<Map<String, List<String>>> capturedMaps = mapArgumentCaptor.getAllValues();

        return capturedMaps.getFirst();
    }

    private static List<String> getPropertyNames(ActionDefinition actionDefinition) {
        List<? extends Property> properties = actionDefinition.getProperties();

        return properties.stream()
            .map(Property::getName)
            .toList();
    }

    private void stubExchange(int statusCode, Object body, Map<String, List<String>> headers) {
        when(mockedContext.http(contextFunctionArgumentCaptor.capture()))
            .thenAnswer(inv -> contextFunctionArgumentCaptor.getValue()
                .apply(mockedHttp));
        when(mockedHttp.exchange(stringArgumentCaptor.capture(), requestMethodArgumentCaptor.capture()))
            .thenReturn(mockedExecutor);
        when(mockedExecutor.configuration(configurationBuilderArgumentCaptor.capture()))
            .thenReturn(mockedExecutor);
        when(mockedExecutor.headers(mapArgumentCaptor.capture()))
            .thenReturn(mockedExecutor);
        when(mockedExecutor.queryParameters(mapArgumentCaptor.capture()))
            .thenReturn(mockedExecutor);
        when(mockedExecutor.body(bodyArgumentCaptor.capture()))
            .thenReturn(mockedExecutor);
        when(mockedExecutor.execute())
            .thenReturn(mockedResponse);
        when(mockedResponse.getStatusCode())
            .thenReturn(statusCode);
        when(mockedResponse.getBody())
            .thenReturn(body);
        when(mockedResponse.getHeaders())
            .thenReturn(headers);
    }

    private Body executeWithBody(BodyContentType bodyContentType, Object bodyContent) {
        Map<String, Object> bodyParameters = new HashMap<>();

        bodyParameters.put(BODY_CONTENT_TYPE, bodyContentType.name());

        if (bodyContent != null) {
            bodyParameters.put(BODY_CONTENT, bodyContent);
        }

        Parameters mockedParameters = MockParametersFactory.create(
            Map.of(URI, "http://example.com", BODY, bodyParameters));

        when(mockedContext.http(contextFunctionArgumentCaptor.capture()))
            .thenAnswer(inv -> contextFunctionArgumentCaptor.getValue()
                .apply(mockedHttp));
        when(mockedHttp.exchange(stringArgumentCaptor.capture(), requestMethodArgumentCaptor.capture()))
            .thenReturn(mockedExecutor);
        when(mockedExecutor.configuration(configurationBuilderArgumentCaptor.capture()))
            .thenReturn(mockedExecutor);
        when(mockedExecutor.headers(mapArgumentCaptor.capture()))
            .thenReturn(mockedExecutor);
        when(mockedExecutor.queryParameters(mapArgumentCaptor.capture()))
            .thenReturn(mockedExecutor);
        when(mockedExecutor.body(bodyArgumentCaptor.capture()))
            .thenReturn(mockedExecutor);
        when(mockedExecutor.execute())
            .thenReturn(mockedResponse);

        HttpClientActionUtils.execute(mockedParameters, RequestMethod.POST, mockedContext);

        return bodyArgumentCaptor.getValue();
    }
}
