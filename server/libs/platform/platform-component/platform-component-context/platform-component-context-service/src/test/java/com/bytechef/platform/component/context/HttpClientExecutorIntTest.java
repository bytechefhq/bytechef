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

package com.bytechef.platform.component.context;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.containing;
import static com.github.tomakehurst.wiremock.client.WireMock.delete;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.head;
import static com.github.tomakehurst.wiremock.client.WireMock.ok;
import static com.github.tomakehurst.wiremock.client.WireMock.patch;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.put;
import static com.github.tomakehurst.wiremock.client.WireMock.stubFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathMatching;
import static com.github.tomakehurst.wiremock.client.WireMock.verify;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.commons.util.ConvertUtils;
import com.bytechef.commons.util.EncodingUtils;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.commons.util.UrlValidationException;
import com.bytechef.commons.util.XmlUtils;
import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.Authorization.ApplyResponse;
import com.bytechef.component.definition.Authorization.AuthorizationType;
import com.bytechef.component.definition.ClusterElementContext;
import com.bytechef.component.definition.Context.Http;
import com.bytechef.component.definition.Context.Http.Body;
import com.bytechef.component.definition.Context.Http.Configuration;
import com.bytechef.component.definition.Context.Http.RequestMethod;
import com.bytechef.component.definition.Context.Http.Response;
import com.bytechef.component.exception.ProviderException;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.platform.component.ComponentConnection;
import com.bytechef.platform.component.context.jackson.FileEntryDeserializer;
import com.bytechef.platform.component.log.LogFileStorageWriter;
import com.bytechef.platform.component.log.domain.LogEntry;
import com.bytechef.platform.component.service.ActionDefinitionService;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.component.service.ConnectionDefinitionService;
import com.bytechef.platform.component.service.TriggerDefinitionService;
import com.bytechef.platform.file.storage.TempFileStorage;
import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.net.ProxySelector;
import java.net.URI;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Collectors;
import org.apache.commons.lang3.exception.ExceptionUtils;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.mockito.ArgumentMatchers;
import org.springframework.context.ApplicationContext;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.module.SimpleModule;
import tools.jackson.dataformat.xml.XmlMapper;

/**
 * Integration tests for {@link HttpClientExecutor} that test the execute method with actual HTTP calls using WireMock
 * to mock server responses.
 *
 * @author Ivica Cardic
 */
@SuppressWarnings("PMD.AvoidUsingHardCodedIP")
class HttpClientExecutorIntTest {

    private static final ConnectionValueMasker MASKER = new ConnectionValueMasker(null);

    static {
        ObjectMapper objectMapper = JsonMapper.builder()
            .build();

        ConvertUtils.setObjectMapper(objectMapper);
        JsonUtils.setObjectMapper(objectMapper);
        XmlUtils.setXmlMapper(
            XmlMapper.builder()
                .build());
    }

    @RegisterExtension
    static WireMockExtension wireMock = WireMockExtension.newInstance()
        .options(wireMockConfig()
            .dynamicPort()
            .http2PlainDisabled(true))
        .configureStaticDsl(true)
        .build();

    private HttpClientExecutor httpClientExecutor;
    private ApplicationContext applicationContext;
    private TempFileStorage tempFileStorage;
    private ActionContext actionContext;
    private ConnectionDefinitionService connectionDefinitionService;
    private String baseUrl;

    @BeforeEach
    void setUp() {
        baseUrl = "http://localhost:" + wireMock.getPort();
        applicationContext = mock(ApplicationContext.class);
        tempFileStorage = mock(TempFileStorage.class);
        actionContext = mock(ActionContext.class);
        connectionDefinitionService = mock(ConnectionDefinitionService.class);

        when(applicationContext.getBean(ActionDefinitionService.class))
            .thenReturn(mock(ActionDefinitionService.class));
        when(applicationContext.getBean(TriggerDefinitionService.class))
            .thenReturn(mock(TriggerDefinitionService.class));
        when(applicationContext.getBean(ClusterElementDefinitionService.class))
            .thenReturn(mock(ClusterElementDefinitionService.class));
        when(applicationContext.getBean(ConnectionDefinitionService.class))
            .thenReturn(connectionDefinitionService);

        ApplicationProperties.Component.Http httpProperties = new ApplicationProperties.Component.Http();

        httpProperties.setAllowedPrivateHosts(List.of("localhost"));

        httpClientExecutor = new HttpClientExecutor(applicationContext, httpProperties, tempFileStorage);
    }

    @Nested
    @DisplayName("Private Address Guard Tests")
    class PrivateAddressGuardTests {

        @BeforeEach
        void beforeEach() {
            stubFor(get(urlPathEqualTo("/internal"))
                .willReturn(aResponse()
                    .withStatus(200)
                    .withBody("internal")));
            stubFor(get(urlPathEqualTo("/redirect"))
                .willReturn(aResponse()
                    .withStatus(302)
                    .withHeader("Location", "http://127.0.0.1:" + wireMock.getPort() + "/internal")
                    .withBody("moved")));
        }

        @Test
        @DisplayName("Should reach an allowed private address")
        void testAllowedPrivateAddressIsReached() throws Exception {
            Http.Response response = execute(
                createHttpClientExecutor("127.0.0.1"), "http://127.0.0.1:" + wireMock.getPort() + "/internal",
                Http.responseType(Http.ResponseType.TEXT));

            assertEquals("internal", response.getBody());
        }

        @Test
        @DisplayName("Should refuse a private address by default")
        void testPrivateAddressIsRefused() {
            Exception exception = assertThrows(
                Exception.class,
                () -> execute(
                    createHttpClientExecutor(), baseUrl + "/internal", Http.responseType(Http.ResponseType.TEXT)));

            assertTrue(exception.toString()
                .contains("private or loopback address"), exception.toString());
            wireMock.verify(0, getRequestedFor(urlPathEqualTo("/internal")));
        }

        @Test
        @DisplayName("Should name the reason and the setting in the error of a component")
        void testRefusalNamesTheReasonAndTheSetting() {
            ContextImpl contextImpl = new ContextImpl(
                "testComponent", 1, "testAction", null, false, createHttpClientExecutor(), tempFileStorage);

            RuntimeException exception = assertThrows(
                RuntimeException.class,
                () -> contextImpl.http(http -> http.get(baseUrl + "/internal?api_key=secret"))
                    .configuration(Http.responseType(Http.ResponseType.TEXT))
                    .execute());

            String message = exception.getMessage();

            assertTrue(message.contains("private or loopback address"), message);
            assertTrue(message.contains("bytechef.component.http.allowed-private-hosts"), message);
            assertFalse(message.contains("secret"), message);
        }

        @Test
        @DisplayName("Should reach an allowed host")
        void testAllowedHostIsReached() throws Exception {
            Http.Response response = execute(
                createHttpClientExecutor("localhost"), baseUrl + "/internal",
                Http.responseType(Http.ResponseType.TEXT));

            assertEquals("internal", response.getBody());
        }

        @Test
        @DisplayName("Should refuse a redirect to a private address")
        void testRedirectToPrivateAddressIsRefused() {
            for (Configuration.ConfigurationBuilder configurationBuilder : List.of(
                Http.responseType(Http.ResponseType.TEXT)
                    .followRedirect(true),
                Http.responseType(Http.ResponseType.TEXT)
                    .followAllRedirects(true))) {

                Exception exception = assertThrows(
                    Exception.class,
                    () -> execute(
                        createHttpClientExecutor("localhost"), baseUrl + "/redirect", configurationBuilder));

                assertTrue(exception.toString()
                    .contains("private or loopback address"), exception.toString());
            }

            wireMock.verify(0, getRequestedFor(urlPathEqualTo("/internal")));
        }

        @Test
        @DisplayName("Should not follow redirects by default")
        void testRedirectIsNotFollowedByDefault() throws Exception {
            Http.Response response = execute(
                createHttpClientExecutor("localhost", "127.0.0.1"), baseUrl + "/redirect",
                Http.responseType(Http.ResponseType.TEXT));

            assertEquals(302, response.getStatusCode());
            wireMock.verify(0, getRequestedFor(urlPathEqualTo("/internal")));
        }

        @Test
        @DisplayName("Should refuse a proxy on a private address")
        void testProxyOnPrivateAddressIsRefused() {
            Exception exception = assertThrows(
                Exception.class,
                () -> execute(
                    createHttpClientExecutor("localhost"), baseUrl + "/internal",
                    Http.responseType(Http.ResponseType.TEXT)
                        .proxy("127.0.0.1:" + wireMock.getPort())));

            assertTrue(exception.toString()
                .contains("private or loopback address"), exception.toString());
            wireMock.verify(0, getRequestedFor(urlPathEqualTo("/internal")));
        }

        private HttpClientExecutor createHttpClientExecutor(String... allowedPrivateHosts) {
            ApplicationProperties.Component.Http httpProperties = new ApplicationProperties.Component.Http();

            httpProperties.setAllowedPrivateHosts(List.of(allowedPrivateHosts));

            return new HttpClientExecutor(applicationContext, httpProperties, tempFileStorage);
        }
    }

    @Nested
    @DisplayName("Cluster Element Error Response Tests")
    class ClusterElementErrorResponseTests {

        @Test
        @DisplayName("Should process a cluster element's error response through the cluster element service")
        void testClusterElementErrorResponseUsesClusterElementDefinitionService() {
            stubFor(get(urlPathEqualTo("/api/error"))
                .willReturn(aResponse()
                    .withStatus(401)
                    .withBody("unauthorized")));

            ClusterElementDefinitionService clusterElementDefinitionService = mock(
                ClusterElementDefinitionService.class);
            ProviderException providerException = new ProviderException("Unauthorized by provider");

            when(applicationContext.getBean(ClusterElementDefinitionService.class))
                .thenReturn(clusterElementDefinitionService);
            when(clusterElementDefinitionService.executeProcessErrorResponse(
                ArgumentMatchers.eq("telegram"), ArgumentMatchers.eq(1), ArgumentMatchers.anyInt(),
                ArgumentMatchers.eq("telegram"), ArgumentMatchers.eq(401), ArgumentMatchers.any(),
                ArgumentMatchers.any()))
                    .thenReturn(providerException);

            ComponentConnection componentConnection = new ComponentConnection(
                "telegram", 1, 1L, Map.of("token", "secret-token"), AuthorizationType.BEARER_TOKEN);

            Configuration configuration = Http.responseType(Http.ResponseType.TEXT)
                .build();

            Exception exception = assertThrows(
                Exception.class,
                () -> httpClientExecutor.execute(
                    baseUrl + "/api/error", Collections.emptyMap(), Collections.emptyMap(), null, configuration,
                    RequestMethod.GET, "telegram", 1, "telegram", componentConnection,
                    mock(ClusterElementContext.class), MASKER));

            assertTrue(hasCause(exception, providerException), exception.toString());
        }

        private static boolean hasCause(Throwable throwable, Throwable expectedCause) {
            Throwable currentThrowable = throwable;

            while (currentThrowable != null) {
                if (currentThrowable == expectedCause) {
                    return true;
                }

                currentThrowable = currentThrowable.getCause();
            }

            return false;
        }
    }

    @Nested
    @DisplayName("Ignore Response Code Tests")
    class IgnoreResponseCodeTests {

        private ActionDefinitionService actionDefinitionService;

        @BeforeEach
        void setUp() {
            actionDefinitionService = mock(ActionDefinitionService.class);

            when(applicationContext.getBean(ActionDefinitionService.class))
                .thenReturn(actionDefinitionService);
            when(actionDefinitionService.executeProcessErrorResponse(
                ArgumentMatchers.anyString(), ArgumentMatchers.anyInt(), ArgumentMatchers.anyInt(),
                ArgumentMatchers.anyString(), ArgumentMatchers.anyInt(), ArgumentMatchers.any(),
                ArgumentMatchers.any()))
                    .thenAnswer(invocation -> ProviderException.getProviderException(
                        invocation.getArgument(4, Integer.class), invocation.getArgument(5)));
            when(connectionDefinitionService.getAuthorizationRefreshOn(
                ArgumentMatchers.anyString(), ArgumentMatchers.anyInt(), ArgumentMatchers.any()))
                    .thenReturn(List.of(401));
        }

        @Test
        @DisplayName("Should throw on an error response with a connection when ignoreResponseCode is false")
        void testErrorResponseThrowsWhenIgnoreResponseCodeIsFalse() {
            stubFor(get(urlPathEqualTo("/api/error"))
                .willReturn(aResponse()
                    .withStatus(500)
                    .withBody("boom")));

            ComponentConnection componentConnection = new ComponentConnection(
                "httpClient", 1, 1L, Map.of("token", "secret-token"), AuthorizationType.BEARER_TOKEN);

            Configuration configuration = Http.responseType(Http.ResponseType.TEXT)
                .build();

            assertThrows(
                Exception.class,
                () -> httpClientExecutor.execute(
                    baseUrl + "/api/error", Collections.emptyMap(), Collections.emptyMap(), null, configuration,
                    RequestMethod.GET, "httpClient", 1, "get", componentConnection, actionContext, MASKER));
        }

        @Test
        @DisplayName("Should return an error response with a connection when ignoreResponseCode is true")
        void testErrorResponseIsReturnedWhenIgnoreResponseCodeIsTrue() throws Exception {
            stubFor(get(urlPathEqualTo("/api/error"))
                .willReturn(aResponse()
                    .withStatus(500)
                    .withHeader("Content-Type", "text/plain")
                    .withBody("boom")));

            ComponentConnection componentConnection = new ComponentConnection(
                "httpClient", 1, 1L, Map.of("token", "secret-token"), AuthorizationType.BEARER_TOKEN);

            Configuration configuration = Http.responseType(Http.ResponseType.TEXT)
                .ignoreResponseCode(true)
                .build();

            Response response = httpClientExecutor.execute(
                baseUrl + "/api/error", Collections.emptyMap(), Collections.emptyMap(), null, configuration,
                RequestMethod.GET, "httpClient", 1, "get", componentConnection, actionContext, MASKER);

            assertEquals(500, response.getStatusCode());
            assertEquals("boom", response.getBody());
        }

        @Test
        @DisplayName("Should return a refresh-triggering response when the connection cannot be refreshed")
        void testRefreshStatusIsReturnedWhenCredentialsCannotBeRefreshed() throws Exception {
            stubFor(get(urlPathEqualTo("/api/error"))
                .willReturn(aResponse()
                    .withStatus(401)
                    .withHeader("Content-Type", "text/plain")
                    .withBody("unauthorized")));

            ComponentConnection componentConnection = new ComponentConnection(
                "httpClient", 1, 1L, Map.of("token", "secret-token"), AuthorizationType.BEARER_TOKEN);

            Configuration configuration = Http.responseType(Http.ResponseType.TEXT)
                .ignoreResponseCode(true)
                .build();

            Response response = httpClientExecutor.execute(
                baseUrl + "/api/error", Collections.emptyMap(), Collections.emptyMap(), null, configuration,
                RequestMethod.GET, "httpClient", 1, "get", componentConnection, actionContext, MASKER);

            assertEquals(401, response.getStatusCode());
        }

        @Test
        @DisplayName("Should still throw a refresh-triggering response so the credentials can be refreshed")
        void testRefreshStatusThrowsWhenCredentialsCanBeRefreshed() {
            stubFor(get(urlPathEqualTo("/api/error"))
                .willReturn(aResponse()
                    .withStatus(401)
                    .withBody("unauthorized")));

            ComponentConnection componentConnection = new ComponentConnection(
                "httpClient", 1, 1L, Map.of("access_token", "expired-token"),
                AuthorizationType.OAUTH2_AUTHORIZATION_CODE);

            Configuration configuration = Http.responseType(Http.ResponseType.TEXT)
                .ignoreResponseCode(true)
                .build();

            Exception exception = assertThrows(
                Exception.class,
                () -> httpClientExecutor.execute(
                    baseUrl + "/api/error", Collections.emptyMap(), Collections.emptyMap(), null, configuration,
                    RequestMethod.GET, "httpClient", 1, "get", componentConnection, actionContext, MASKER));

            assertTrue(
                ExceptionUtils.indexOfThrowable(exception, ProviderException.UnauthorizedException.class) >= 0,
                exception.toString());
        }

        @Test
        @DisplayName("Should return a non-refresh error response when the connection can be refreshed")
        void testNonRefreshErrorIsReturnedWhenCredentialsCanBeRefreshed() throws Exception {
            stubFor(get(urlPathEqualTo("/api/error"))
                .willReturn(aResponse()
                    .withStatus(404)
                    .withHeader("Content-Type", "text/plain")
                    .withBody("missing")));

            ComponentConnection componentConnection = new ComponentConnection(
                "httpClient", 1, 1L, Map.of("access_token", "valid-token"),
                AuthorizationType.OAUTH2_AUTHORIZATION_CODE);

            Configuration configuration = Http.responseType(Http.ResponseType.TEXT)
                .ignoreResponseCode(true)
                .build();

            Response response = httpClientExecutor.execute(
                baseUrl + "/api/error", Collections.emptyMap(), Collections.emptyMap(), null, configuration,
                RequestMethod.GET, "httpClient", 1, "get", componentConnection, actionContext, MASKER);

            assertEquals(404, response.getStatusCode());
            assertEquals("missing", response.getBody());
        }
    }

    @Nested
    @DisplayName("GET Request Tests")
    class GetRequestTests {

        @Test
        @DisplayName("Should execute GET request and return JSON response")
        void testGetRequestWithJsonResponse() throws Exception {
            String responseBody = "{\"id\": 1, \"name\": \"Test\"}";

            stubFor(get(urlPathEqualTo("/api/test"))
                .willReturn(ok()
                    .withHeader("Content-Type", "application/json")
                    .withBody(responseBody)));

            Configuration configuration = Http.responseType(Http.ResponseType.JSON)
                .build();

            Response response = httpClientExecutor.execute(
                baseUrl + "/api/test",
                Collections.emptyMap(),
                Collections.emptyMap(),
                null,
                configuration,
                RequestMethod.GET,
                "testComponent",
                1,
                null,
                null,
                actionContext, MASKER);

            assertNotNull(response);
            assertEquals(200, response.getStatusCode());

            @SuppressWarnings("unchecked")
            Map<String, Object> body = (Map<String, Object>) response.getBody();

            assertEquals(1, body.get("id"));
            assertEquals("Test", body.get("name"));
        }

        @Test
        @DisplayName("Should execute GET request with query parameters")
        void testGetRequestWithQueryParameters() throws Exception {
            stubFor(get(urlPathEqualTo("/api/search"))
                .withQueryParam("query", equalTo("test"))
                .withQueryParam("page", equalTo("1"))
                .willReturn(ok()
                    .withHeader("Content-Type", "application/json")
                    .withBody("{\"results\": []}")));

            Map<String, List<String>> queryParameters = Map.of(
                "query", List.of("test"),
                "page", List.of("1"));

            Configuration configuration = Http.responseType(Http.ResponseType.JSON)
                .build();

            Response response = httpClientExecutor.execute(
                baseUrl + "/api/search",
                Collections.emptyMap(),
                queryParameters,
                null,
                configuration,
                RequestMethod.GET,
                "testComponent",
                1,
                null,
                null,
                actionContext, MASKER);

            assertNotNull(response);
            assertEquals(200, response.getStatusCode());
        }

        @Test
        @DisplayName("Should execute GET request with custom headers")
        void testGetRequestWithCustomHeaders() throws Exception {
            stubFor(get(urlPathEqualTo("/api/protected"))
                .withHeader("X-Custom-Header", equalTo("custom-value"))
                .willReturn(ok()
                    .withHeader("Content-Type", "application/json")
                    .withBody("{\"status\": \"ok\"}")));

            Map<String, List<String>> headers = Map.of(
                "X-Custom-Header", List.of("custom-value"));

            Configuration configuration = Http.responseType(Http.ResponseType.JSON)
                .build();

            Response response = httpClientExecutor.execute(
                baseUrl + "/api/protected",
                headers,
                Collections.emptyMap(),
                null,
                configuration,
                RequestMethod.GET,
                "testComponent",
                1,
                null,
                null,
                actionContext, MASKER);

            assertNotNull(response);
            assertEquals(200, response.getStatusCode());
        }

        @Test
        @DisplayName("Should execute GET request and return TEXT response")
        void testGetRequestWithTextResponse() throws Exception {
            String responseBody = "Plain text response";

            stubFor(get(urlPathEqualTo("/api/text"))
                .willReturn(ok()
                    .withHeader("Content-Type", "text/plain")
                    .withBody(responseBody)));

            Configuration configuration = Http.responseType(Http.ResponseType.TEXT)
                .build();

            Response response = httpClientExecutor.execute(
                baseUrl + "/api/text",
                Collections.emptyMap(),
                Collections.emptyMap(),
                null,
                configuration,
                RequestMethod.GET,
                "testComponent",
                1,
                null,
                null,
                actionContext, MASKER);

            assertNotNull(response);
            assertEquals(200, response.getStatusCode());
            assertEquals(responseBody, response.getBody());
        }

        @Test
        @DisplayName("Should execute GET request and return XML response")
        void testGetRequestWithXmlResponse() throws Exception {
            String responseBody = "<root><name>Test</name></root>";

            stubFor(get(urlPathEqualTo("/api/xml"))
                .willReturn(ok()
                    .withHeader("Content-Type", "application/xml")
                    .withBody(responseBody)));

            Configuration configuration = Http.responseType(Http.ResponseType.XML)
                .build();

            Response response = httpClientExecutor.execute(
                baseUrl + "/api/xml",
                Collections.emptyMap(),
                Collections.emptyMap(),
                null,
                configuration,
                RequestMethod.GET,
                "testComponent",
                1,
                null,
                null,
                actionContext, MASKER);

            assertNotNull(response);
            assertEquals(200, response.getStatusCode());
        }

        @Test
        @DisplayName("Should execute GET request and return binary response")
        void testGetRequestWithBinaryResponse() throws Exception {
            byte[] binaryData = new byte[] {
                0x00, 0x01, 0x02, 0x03
            };

            stubFor(get(urlPathEqualTo("/api/binary"))
                .willReturn(ok()
                    .withHeader("Content-Type", "application/octet-stream")
                    .withBody(binaryData)));

            FileEntry mockFileEntry = mock(FileEntry.class);

            when(mockFileEntry.getName()).thenReturn("binary.dat");
            when(mockFileEntry.getMimeType()).thenReturn("application/octet-stream");
            when(mockFileEntry.getUrl()).thenReturn("file:///tmp/binary.dat");

            when(tempFileStorage.storeFileContent(
                ArgumentMatchers.anyString(),
                ArgumentMatchers.any(InputStream.class)))
                    .thenReturn(mockFileEntry);

            Configuration configuration = Http.responseType(Http.ResponseType.BINARY)
                .build();

            Response response = httpClientExecutor.execute(
                baseUrl + "/api/binary",
                Collections.emptyMap(),
                Collections.emptyMap(),
                null,
                configuration,
                RequestMethod.GET,
                "testComponent",
                1,
                null,
                null,
                actionContext, MASKER);

            assertNotNull(response);
            assertEquals(200, response.getStatusCode());
        }
    }

    @Nested
    @DisplayName("POST Request Tests")
    class PostRequestTests {

        @Test
        @DisplayName("Should execute POST request with JSON body")
        void testPostRequestWithJsonBody() throws Exception {
            String requestBody = "{\"name\":\"Test\",\"value\":123}";
            String responseBody = "{\"id\": 1, \"created\": true}";

            stubFor(post(urlPathEqualTo("/api/create"))
                .withRequestBody(equalToJson(requestBody))
                .willReturn(ok()
                    .withHeader("Content-Type", "application/json")
                    .withBody(responseBody)));

            Map<String, Object> bodyContent = new HashMap<>();
            bodyContent.put("name", "Test");
            bodyContent.put("value", 123);

            Body body = Http.Body.of(bodyContent, Http.BodyContentType.JSON);

            Configuration configuration = Http.responseType(Http.ResponseType.JSON)
                .build();

            Response response = httpClientExecutor.execute(
                baseUrl + "/api/create",
                Collections.emptyMap(),
                Collections.emptyMap(),
                body,
                configuration,
                RequestMethod.POST,
                "testComponent",
                1,
                null,
                null,
                actionContext, MASKER);

            assertNotNull(response);
            assertEquals(200, response.getStatusCode());

            @SuppressWarnings("unchecked")
            Map<String, Object> responseMap = (Map<String, Object>) response.getBody();

            assertEquals(1, responseMap.get("id"));
            assertEquals(true, responseMap.get("created"));
        }

        @SuppressFBWarnings("HARD_CODE_PASSWORD")
        @Test
        @DisplayName("Should execute POST request with form URL encoded body")
        void testPostRequestWithFormUrlEncodedBody() throws Exception {
            stubFor(post(urlPathEqualTo("/api/form"))
                .withHeader("Content-Type", containing("application/x-www-form-urlencoded"))
                .willReturn(ok()
                    .withHeader("Content-Type", "application/json")
                    .withBody("{\"received\": true}")));

            Map<String, Object> formData = new HashMap<>();
            formData.put("username", "testuser");
            formData.put("password", "testpassword");

            Body body = Http.Body.of(formData, Http.BodyContentType.FORM_URL_ENCODED);

            Configuration configuration = Http.responseType(Http.ResponseType.JSON)
                .build();

            Response response = httpClientExecutor.execute(
                baseUrl + "/api/form",
                Collections.emptyMap(),
                Collections.emptyMap(),
                body,
                configuration,
                RequestMethod.POST,
                "testComponent",
                1,
                null,
                null,
                actionContext, MASKER);

            assertNotNull(response);
            assertEquals(200, response.getStatusCode());
        }

        @Test
        @DisplayName("Should execute POST request with XML body")
        void testPostRequestWithXmlBody() throws Exception {
            stubFor(post(urlPathEqualTo("/api/xml"))
                .withHeader("Content-Type", containing("application/xml"))
                .willReturn(ok()
                    .withHeader("Content-Type", "application/xml")
                    .withBody("<response><status>ok</status></response>")));

            Map<String, Object> xmlContent = new HashMap<>();
            xmlContent.put("name", "Test");

            Body body = Http.Body.of(xmlContent, Http.BodyContentType.XML);

            Configuration configuration = Http.responseType(Http.ResponseType.XML)
                .build();

            Response response = httpClientExecutor.execute(
                baseUrl + "/api/xml",
                Collections.emptyMap(),
                Collections.emptyMap(),
                body,
                configuration,
                RequestMethod.POST,
                "testComponent",
                1,
                null,
                null,
                actionContext, MASKER);

            assertNotNull(response);
            assertEquals(200, response.getStatusCode());
        }

        @Test
        @DisplayName("Should execute POST request without body")
        void testPostRequestWithoutBody() throws Exception {
            stubFor(post(urlPathEqualTo("/api/trigger"))
                .willReturn(ok()
                    .withHeader("Content-Type", "application/json")
                    .withBody("{\"triggered\": true}")));

            Configuration configuration = Http.responseType(Http.ResponseType.JSON)
                .build();

            Response response = httpClientExecutor.execute(
                baseUrl + "/api/trigger",
                Collections.emptyMap(),
                Collections.emptyMap(),
                null,
                configuration,
                RequestMethod.POST,
                "testComponent",
                1,
                null,
                null,
                actionContext, MASKER);

            assertNotNull(response);
            assertEquals(200, response.getStatusCode());
        }
    }

    @Nested
    @DisplayName("PUT Request Tests")
    class PutRequestTests {

        @Test
        @DisplayName("Should execute PUT request with JSON body")
        void testPutRequestWithJsonBody() throws Exception {
            String responseBody = "{\"updated\": true}";

            stubFor(put(urlPathEqualTo("/api/update/1"))
                .willReturn(ok()
                    .withHeader("Content-Type", "application/json")
                    .withBody(responseBody)));

            Map<String, Object> bodyContent = new HashMap<>();
            bodyContent.put("name", "Updated Name");

            Body body = Http.Body.of(bodyContent, Http.BodyContentType.JSON);

            Configuration configuration = Http.responseType(Http.ResponseType.JSON)
                .build();

            Response response = httpClientExecutor.execute(
                baseUrl + "/api/update/1",
                Collections.emptyMap(),
                Collections.emptyMap(),
                body,
                configuration,
                RequestMethod.PUT,
                "testComponent",
                1,
                null,
                null,
                actionContext, MASKER);

            assertNotNull(response);
            assertEquals(200, response.getStatusCode());
        }
    }

    @Nested
    @DisplayName("PATCH Request Tests")
    class PatchRequestTests {

        @Test
        @DisplayName("Should execute PATCH request with JSON body")
        void testPatchRequestWithJsonBody() throws Exception {
            String responseBody = "{\"patched\": true}";

            stubFor(patch(urlPathEqualTo("/api/patch/1"))
                .willReturn(ok()
                    .withHeader("Content-Type", "application/json")
                    .withBody(responseBody)));

            Map<String, Object> bodyContent = new HashMap<>();
            bodyContent.put("field", "newValue");

            Body body = Http.Body.of(bodyContent, Http.BodyContentType.JSON);

            Configuration configuration = Http.responseType(Http.ResponseType.JSON)
                .build();

            Response response = httpClientExecutor.execute(
                baseUrl + "/api/patch/1",
                Collections.emptyMap(),
                Collections.emptyMap(),
                body,
                configuration,
                RequestMethod.PATCH,
                "testComponent",
                1,
                null,
                null,
                actionContext, MASKER);

            assertNotNull(response);
            assertEquals(200, response.getStatusCode());
        }
    }

    @Nested
    @DisplayName("DELETE Request Tests")
    class DeleteRequestTests {

        @Test
        @DisplayName("Should execute DELETE request")
        void testDeleteRequest() throws Exception {
            stubFor(delete(urlPathEqualTo("/api/delete/1"))
                .willReturn(ok()));

            Configuration configuration = Http.responseType(Http.ResponseType.JSON)
                .build();

            Response response = httpClientExecutor.execute(
                baseUrl + "/api/delete/1",
                Collections.emptyMap(),
                Collections.emptyMap(),
                null,
                configuration,
                RequestMethod.DELETE,
                "testComponent",
                1,
                null,
                null,
                actionContext, MASKER);

            assertNotNull(response);
            assertEquals(200, response.getStatusCode());
        }

        @Test
        @DisplayName("Should execute DELETE request with body")
        void testDeleteRequestWithBody() throws Exception {
            stubFor(delete(urlPathEqualTo("/api/delete"))
                .willReturn(ok()
                    .withHeader("Content-Type", "application/json")
                    .withBody("{\"deleted\": true}")));

            Map<String, Object> bodyContent = new HashMap<>();
            bodyContent.put("ids", List.of(1, 2, 3));

            Body body = Http.Body.of(bodyContent, Http.BodyContentType.JSON);

            Configuration configuration = Http.responseType(Http.ResponseType.JSON)
                .build();

            Response response = httpClientExecutor.execute(
                baseUrl + "/api/delete",
                Collections.emptyMap(),
                Collections.emptyMap(),
                body,
                configuration,
                RequestMethod.DELETE,
                "testComponent",
                1,
                null,
                null,
                actionContext, MASKER);

            assertNotNull(response);
            assertEquals(200, response.getStatusCode());
        }
    }

    @Nested
    @DisplayName("Error Response Tests")
    class ErrorResponseTests {

        @Test
        @DisplayName("Should handle 400 Bad Request response")
        void testBadRequestResponse() throws Exception {
            stubFor(get(urlPathEqualTo("/api/bad-request"))
                .willReturn(aResponse()
                    .withStatus(400)
                    .withHeader("Content-Type", "application/json")
                    .withBody("{\"error\": \"Bad Request\"}")));

            Configuration configuration = Http.responseType(Http.ResponseType.JSON)
                .build();

            Response response = httpClientExecutor.execute(
                baseUrl + "/api/bad-request",
                Collections.emptyMap(),
                Collections.emptyMap(),
                null,
                configuration,
                RequestMethod.GET,
                "testComponent",
                1,
                null,
                null,
                actionContext, MASKER);

            assertNotNull(response);
            assertEquals(400, response.getStatusCode());
        }

        @Test
        @DisplayName("Should handle 401 Unauthorized response")
        void testUnauthorizedResponse() throws Exception {
            stubFor(get(urlPathEqualTo("/api/unauthorized"))
                .willReturn(aResponse()
                    .withStatus(401)
                    .withHeader("Content-Type", "application/json")
                    .withBody("{\"error\": \"Unauthorized\"}")));

            Configuration configuration = Http.responseType(Http.ResponseType.JSON)
                .build();

            Response response = httpClientExecutor.execute(
                baseUrl + "/api/unauthorized",
                Collections.emptyMap(),
                Collections.emptyMap(),
                null,
                configuration,
                RequestMethod.GET,
                "testComponent",
                1,
                null,
                null,
                actionContext, MASKER);

            assertNotNull(response);
            assertEquals(401, response.getStatusCode());
        }

        @Test
        @DisplayName("Should handle 404 Not Found response")
        void testNotFoundResponse() throws Exception {
            stubFor(get(urlPathEqualTo("/api/not-found"))
                .willReturn(aResponse()
                    .withStatus(404)
                    .withHeader("Content-Type", "application/json")
                    .withBody("{\"error\": \"Not Found\"}")));

            Configuration configuration = Http.responseType(Http.ResponseType.JSON)
                .build();

            Response response = httpClientExecutor.execute(
                baseUrl + "/api/not-found",
                Collections.emptyMap(),
                Collections.emptyMap(),
                null,
                configuration,
                RequestMethod.GET,
                "testComponent",
                1,
                null,
                null,
                actionContext, MASKER);

            assertNotNull(response);
            assertEquals(404, response.getStatusCode());
        }

        @Test
        @DisplayName("Should handle 500 Internal Server Error response")
        void testInternalServerErrorResponse() throws Exception {
            stubFor(get(urlPathEqualTo("/api/server-error"))
                .willReturn(aResponse()
                    .withStatus(500)
                    .withHeader("Content-Type", "application/json")
                    .withBody("{\"error\": \"Internal Server Error\"}")));

            Configuration configuration = Http.responseType(Http.ResponseType.JSON)
                .build();

            Response response = httpClientExecutor.execute(
                baseUrl + "/api/server-error",
                Collections.emptyMap(),
                Collections.emptyMap(),
                null,
                configuration,
                RequestMethod.GET,
                "testComponent",
                1,
                null,
                null,
                actionContext, MASKER);

            assertNotNull(response);
            assertEquals(500, response.getStatusCode());
        }

        @Test
        @DisplayName("Should handle 204 No Content response")
        void testNoContentResponse() throws Exception {
            stubFor(delete(urlPathEqualTo("/api/no-content"))
                .willReturn(aResponse()
                    .withStatus(204)));

            Configuration configuration = Http.responseType(Http.ResponseType.JSON)
                .build();

            Response response = httpClientExecutor.execute(
                baseUrl + "/api/no-content",
                Collections.emptyMap(),
                Collections.emptyMap(),
                null,
                configuration,
                RequestMethod.DELETE,
                "testComponent",
                1,
                null,
                null,
                actionContext, MASKER);

            assertNotNull(response);
            assertEquals(204, response.getStatusCode());
        }
    }

    @Nested
    @DisplayName("Response Headers Tests")
    class ResponseHeadersTests {

        @Test
        @DisplayName("Should capture response headers")
        void testResponseHeaders() throws Exception {
            stubFor(get(urlPathEqualTo("/api/with-headers"))
                .willReturn(ok()
                    .withHeader("Content-Type", "application/json")
                    .withHeader("X-Custom-Header", "custom-value")
                    .withHeader("X-Request-Id", "12345")
                    .withBody("{\"status\": \"ok\"}")));

            Configuration configuration = Http.responseType(Http.ResponseType.JSON)
                .build();

            Response response = httpClientExecutor.execute(
                baseUrl + "/api/with-headers",
                Collections.emptyMap(),
                Collections.emptyMap(),
                null,
                configuration,
                RequestMethod.GET,
                "testComponent",
                1,
                null,
                null,
                actionContext, MASKER);

            assertNotNull(response);
            assertEquals(200, response.getStatusCode());

            Map<String, List<String>> headers = response.getHeaders();

            assertNotNull(headers);
            assertTrue(headers.containsKey("X-Custom-Header") || headers.containsKey("x-custom-header"));
        }
    }

    @Nested
    @DisplayName("Configuration Options Tests")
    class ConfigurationOptionsTests {

        @Test
        @DisplayName("Should follow redirects when configured")
        void testFollowRedirects() throws Exception {
            stubFor(get(urlPathEqualTo("/api/redirect"))
                .willReturn(aResponse()
                    .withStatus(302)
                    .withHeader("Location", baseUrl + "/api/final")));

            stubFor(get(urlPathEqualTo("/api/final"))
                .willReturn(ok()
                    .withHeader("Content-Type", "application/json")
                    .withBody("{\"redirected\": true}")));

            Configuration configuration = Http.responseType(Http.ResponseType.JSON)
                .followRedirect(true)
                .build();

            Response response = httpClientExecutor.execute(
                baseUrl + "/api/redirect",
                Collections.emptyMap(),
                Collections.emptyMap(),
                null,
                configuration,
                RequestMethod.GET,
                "testComponent",
                1,
                null,
                null,
                actionContext, MASKER);

            assertNotNull(response);
            assertEquals(200, response.getStatusCode());
        }

        @Test
        @DisplayName("Should not follow redirects when not configured")
        void testNoRedirectFollow() throws Exception {
            stubFor(get(urlPathEqualTo("/api/redirect-no-follow"))
                .willReturn(aResponse()
                    .withStatus(302)
                    .withHeader("Location", baseUrl + "/api/final")));

            Configuration configuration = Http.responseType(Http.ResponseType.JSON)
                .followRedirect(false)
                .build();

            Response response = httpClientExecutor.execute(
                baseUrl + "/api/redirect-no-follow",
                Collections.emptyMap(),
                Collections.emptyMap(),
                null,
                configuration,
                RequestMethod.GET,
                "testComponent",
                1,
                null,
                null,
                actionContext, MASKER);

            assertNotNull(response);
            assertEquals(302, response.getStatusCode());
        }

        @Test
        @DisplayName("Should disable authorization when configured")
        void testDisableAuthorization() throws Exception {
            stubFor(get(urlPathEqualTo("/api/no-auth"))
                .willReturn(ok()
                    .withHeader("Content-Type", "application/json")
                    .withBody("{\"status\": \"ok\"}")));

            ComponentConnection connection = new ComponentConnection(
                "testComponent",
                1,
                1L,
                Map.of("token", "secret-token"),
                AuthorizationType.BEARER_TOKEN);

            Configuration configuration = Http.responseType(Http.ResponseType.JSON)
                .disableAuthorization(true)
                .build();

            Response response = httpClientExecutor.execute(
                baseUrl + "/api/no-auth",
                Collections.emptyMap(),
                Collections.emptyMap(),
                null,
                configuration,
                RequestMethod.GET,
                "testComponent",
                1,
                null,
                connection,
                actionContext, MASKER);

            assertNotNull(response);
            assertEquals(200, response.getStatusCode());
        }
    }

    @Nested
    @DisplayName("Multiple Query Parameter Values Tests")
    class MultipleQueryParameterValuesTests {

        @Test
        @DisplayName("Should handle multiple values for same query parameter")
        void testMultipleQueryParameterValues() throws Exception {
            stubFor(get(urlPathEqualTo("/api/multi-query"))
                .withQueryParam("status", equalTo("active"))
                .willReturn(ok()
                    .withHeader("Content-Type", "application/json")
                    .withBody("{\"results\": []}")));

            Map<String, List<String>> queryParameters = Map.of(
                "status", List.of("active", "pending"));

            Configuration configuration = Http.responseType(Http.ResponseType.JSON)
                .build();

            Response response = httpClientExecutor.execute(
                baseUrl + "/api/multi-query",
                Collections.emptyMap(),
                queryParameters,
                null,
                configuration,
                RequestMethod.GET,
                "testComponent",
                1,
                null,
                null,
                actionContext, MASKER);

            assertNotNull(response);
            assertEquals(200, response.getStatusCode());
        }
    }

    @Nested
    @DisplayName("Binary Response Tests")
    class BinaryResponseTests {

        @Test
        @DisplayName("Should handle binary response with content-disposition header")
        void testBinaryResponseWithContentDisposition() throws Exception {
            byte[] pngData = new byte[] {
                (byte) 0x89, 0x50, 0x4E, 0x47
            };

            stubFor(get(urlPathEqualTo("/api/download"))
                .willReturn(ok()
                    .withHeader("Content-Type", "image/png")
                    .withHeader("Content-Disposition", "attachment; filename=\"image.png\"")
                    .withBody(pngData)));

            FileEntry mockFileEntry = mock(FileEntry.class);

            when(mockFileEntry.getName()).thenReturn("image.png");
            when(mockFileEntry.getMimeType()).thenReturn("image/png");
            when(mockFileEntry.getUrl()).thenReturn("file:///tmp/image.png");

            when(tempFileStorage.storeFileContent(
                ArgumentMatchers.eq("image.png"),
                ArgumentMatchers.any(InputStream.class)))
                    .thenAnswer(invocation -> {
                        InputStream inputStream = invocation.getArgument(1);

                        inputStream.readAllBytes();

                        return mockFileEntry;
                    });

            Configuration configuration = Http.responseType(Http.ResponseType.BINARY)
                .build();

            Response response = httpClientExecutor.execute(
                baseUrl + "/api/download",
                Collections.emptyMap(),
                Collections.emptyMap(),
                null,
                configuration,
                RequestMethod.GET,
                "testComponent",
                1,
                null,
                null,
                actionContext, MASKER);

            assertNotNull(response);
            assertEquals(200, response.getStatusCode());
        }
    }

    @Nested
    @DisplayName("Binary Download Tests")
    class BinaryDownloadTests {

        private static final byte[] CONTENT = new byte[200_000];

        @BeforeEach
        void beforeEach() {
            SimpleModule simpleModule = new SimpleModule();

            simpleModule.addDeserializer(
                com.bytechef.component.definition.FileEntry.class, new FileEntryDeserializer());

            ConvertUtils.setObjectMapper(
                JsonMapper.builder()
                    .addModule(simpleModule)
                    .build());

            stubFor(get(urlPathEqualTo("/file"))
                .willReturn(ok()
                    .withHeader("Content-Length", String.valueOf(CONTENT.length))
                    .withBody(CONTENT)));
            stubFor(get(urlPathEqualTo("/missing"))
                .willReturn(aResponse()
                    .withStatus(404)
                    .withBody("no such file")));

            when(tempFileStorage.storeFileContent(
                ArgumentMatchers.anyString(), ArgumentMatchers.any(InputStream.class)))
                    .thenAnswer(invocation -> {
                        InputStream inputStream = invocation.getArgument(1);

                        assertEquals(CONTENT.length, inputStream.readAllBytes().length);

                        return new FileEntry(
                            "report.pdf", "pdf", "application/pdf", "file:///tmp/report.pdf");
                    });
        }

        @Test
        @DisplayName("Should return the downloaded file as a file entry and report the progress")
        void testDownloadReturnsAFileEntryAndReportsTheProgress() throws Exception {
            List<Integer> progressList = new ArrayList<>();

            Configuration configuration = Http.responseType(Http.ResponseType.BINARY)
                .filename("report.pdf")
                .progressListener(progressList::add)
                .build();

            Http.Response response = httpClientExecutor.execute(
                baseUrl + "/file", Map.of("Accept-Encoding", List.of("identity")), Collections.emptyMap(), null,
                configuration, RequestMethod.GET, "fileStorage", 1, "download", null, actionContext, MASKER);

            com.bytechef.component.definition.FileEntry fileEntry = response.getBody(
                com.bytechef.component.definition.FileEntry.class);

            assertEquals("report.pdf", fileEntry.getName());
            assertEquals("application/pdf", fileEntry.getMimeType());
            assertEquals(100, progressList.getLast());
            assertEquals(1, Collections.frequency(progressList, 100));
        }

        @Test
        @DisplayName("Should not store the body of a failed download")
        void testFailedDownloadIsNotStored() throws Exception {
            Http.Response response = execute(
                httpClientExecutor, baseUrl + "/missing", Http.responseType(Http.ResponseType.BINARY));

            assertEquals(404, response.getStatusCode());
            assertEquals("no such file", response.getBody());

            verify(tempFileStorage, never()).storeFileContent(
                ArgumentMatchers.anyString(), ArgumentMatchers.any(InputStream.class));
        }

        @Test
        @DisplayName("Should fail at once when the file can not be stored")
        void testFailedStoreDoesNotWaitForTheRestOfTheBody() {
            when(tempFileStorage.storeFileContent(
                ArgumentMatchers.eq("broken.pdf"), ArgumentMatchers.any(InputStream.class)))
                    .thenThrow(new IllegalStateException("disk full"));

            stubFor(get(urlPathEqualTo("/slow"))
                .willReturn(ok()
                    .withBody(new byte[5_000_000])
                    .withChunkedDribbleDelay(50, 60_000)));

            IllegalStateException exception = assertTimeoutPreemptively(
                Duration.ofSeconds(20),
                () -> assertThrows(
                    IllegalStateException.class,
                    () -> execute(
                        httpClientExecutor, baseUrl + "/slow",
                        Http.responseType(Http.ResponseType.BINARY)
                            .filename("broken.pdf"))));

            assertEquals("disk full", exception.getMessage());
        }
    }

    @Nested
    @DisplayName("HEAD Request Tests")
    class HeadRequestTests {

        @Test
        @DisplayName("Should execute HEAD request")
        void testHeadRequest() throws Exception {
            stubFor(head(urlPathEqualTo("/api/head-test"))
                .willReturn(ok()
                    .withHeader("Content-Type", "application/json")
                    .withHeader("Content-Length", "100")));

            Configuration configuration = Http.responseType(Http.ResponseType.JSON)
                .build();

            Response response = httpClientExecutor.execute(
                baseUrl + "/api/head-test",
                Collections.emptyMap(),
                Collections.emptyMap(),
                null,
                configuration,
                RequestMethod.HEAD,
                "testComponent",
                1,
                null,
                null,
                actionContext, MASKER);

            assertNotNull(response);
            assertEquals(200, response.getStatusCode());
        }
    }

    @Nested
    @DisplayName("Content Type Handling Tests")
    class ContentTypeHandlingTests {

        @Test
        @DisplayName("Should handle JSON content type with charset")
        void testJsonContentTypeWithCharset() throws Exception {
            stubFor(get(urlPathEqualTo("/api/json-charset"))
                .willReturn(ok()
                    .withHeader("Content-Type", "application/json; charset=utf-8")
                    .withBody("{\"message\": \"Hello\"}")));

            Configuration configuration = Http.responseType(Http.ResponseType.JSON)
                .build();

            Response response = httpClientExecutor.execute(
                baseUrl + "/api/json-charset",
                Collections.emptyMap(),
                Collections.emptyMap(),
                null,
                configuration,
                RequestMethod.GET,
                "testComponent",
                1,
                null,
                null,
                actionContext, MASKER);

            assertNotNull(response);
            assertEquals(200, response.getStatusCode());
        }

        @Test
        @DisplayName("Should handle vendor-specific JSON content type")
        void testVendorSpecificJsonContentType() throws Exception {
            stubFor(get(urlPathEqualTo("/api/vendor-json"))
                .willReturn(ok()
                    .withHeader("Content-Type", "application/vnd.api+json")
                    .withBody("{\"data\": []}")));

            Configuration configuration = Http.responseType(Http.ResponseType.JSON)
                .build();

            Response response = httpClientExecutor.execute(
                baseUrl + "/api/vendor-json",
                Collections.emptyMap(),
                Collections.emptyMap(),
                null,
                configuration,
                RequestMethod.GET,
                "testComponent",
                1,
                null,
                null,
                actionContext, MASKER);

            assertNotNull(response);
            assertEquals(200, response.getStatusCode());
        }
    }

    @Nested
    @DisplayName("Timeout Tests")
    class TimeoutTests {

        @Test
        @DisplayName("Should use configured timeout")
        void testConfiguredTimeout() throws Exception {
            stubFor(get(urlPathEqualTo("/api/slow"))
                .willReturn(ok()
                    .withFixedDelay(100)
                    .withHeader("Content-Type", "application/json")
                    .withBody("{\"status\": \"ok\"}")));

            Configuration configuration = Http.responseType(Http.ResponseType.JSON)
                .timeout(Duration.ofMillis(5000))
                .build();

            Response response = httpClientExecutor.execute(
                baseUrl + "/api/slow",
                Collections.emptyMap(),
                Collections.emptyMap(),
                null,
                configuration,
                RequestMethod.GET,
                "testComponent",
                1,
                null,
                null,
                actionContext, MASKER);

            assertNotNull(response);
            assertEquals(200, response.getStatusCode());
        }
    }

    @Nested
    @DisplayName("Empty Response Tests")
    class EmptyResponseTests {

        @Test
        @DisplayName("Should handle empty JSON response body")
        void testEmptyJsonResponse() throws Exception {
            stubFor(get(urlPathEqualTo("/api/empty"))
                .willReturn(ok()
                    .withHeader("Content-Type", "application/json")
                    .withBody("")));

            Configuration configuration = Http.responseType(Http.ResponseType.JSON)
                .build();

            Response response = httpClientExecutor.execute(
                baseUrl + "/api/empty",
                Collections.emptyMap(),
                Collections.emptyMap(),
                null,
                configuration,
                RequestMethod.GET,
                "testComponent",
                1,
                null,
                null,
                actionContext, MASKER);

            assertNotNull(response);
            assertEquals(200, response.getStatusCode());
        }

        @Test
        @DisplayName("Should handle whitespace-only response body")
        void testWhitespaceOnlyResponse() throws Exception {
            stubFor(get(urlPathEqualTo("/api/whitespace"))
                .willReturn(ok()
                    .withHeader("Content-Type", "text/plain")
                    .withBody("   ")));

            Configuration configuration = Http.responseType(Http.ResponseType.TEXT)
                .build();

            Response response = httpClientExecutor.execute(
                baseUrl + "/api/whitespace",
                Collections.emptyMap(),
                Collections.emptyMap(),
                null,
                configuration,
                RequestMethod.GET,
                "testComponent",
                1,
                null,
                null,
                actionContext, MASKER);

            assertNotNull(response);
            assertEquals(200, response.getStatusCode());
        }
    }

    @Nested
    @DisplayName("Array Response Tests")
    class ArrayResponseTests {

        @Test
        @DisplayName("Should handle JSON array response")
        void testJsonArrayResponse() throws Exception {
            stubFor(get(urlPathEqualTo("/api/array"))
                .willReturn(ok()
                    .withHeader("Content-Type", "application/json")
                    .withBody("[{\"id\": 1}, {\"id\": 2}, {\"id\": 3}]")));

            Configuration configuration = Http.responseType(Http.ResponseType.JSON)
                .build();

            Response response = httpClientExecutor.execute(
                baseUrl + "/api/array",
                Collections.emptyMap(),
                Collections.emptyMap(),
                null,
                configuration,
                RequestMethod.GET,
                "testComponent",
                1,
                null,
                null,
                actionContext, MASKER);

            assertNotNull(response);
            assertEquals(200, response.getStatusCode());
            assertInstanceOf(List.class, response.getBody());

            @SuppressWarnings("unchecked")
            List<Map<String, Object>> bodyList = (List<Map<String, Object>>) response.getBody();

            assertEquals(3, bodyList.size());
        }
    }

    @Nested
    @DisplayName("Unicode Content Tests")
    class UnicodeContentTests {

        @Test
        @DisplayName("Should handle Unicode characters in response")
        void testUnicodeResponse() throws Exception {
            String unicodeBody = "{\"message\": \"Hello, 世界! 🌍\"}";

            stubFor(get(urlPathEqualTo("/api/unicode"))
                .willReturn(ok()
                    .withHeader("Content-Type", "application/json; charset=utf-8")
                    .withBody(unicodeBody.getBytes(StandardCharsets.UTF_8))));

            Configuration configuration = Http.responseType(Http.ResponseType.JSON)
                .build();

            Response response = httpClientExecutor.execute(
                baseUrl + "/api/unicode",
                Collections.emptyMap(),
                Collections.emptyMap(),
                null,
                configuration,
                RequestMethod.GET,
                "testComponent",
                1,
                null,
                null,
                actionContext, MASKER);

            assertNotNull(response);
            assertEquals(200, response.getStatusCode());

            @SuppressWarnings("unchecked")
            Map<String, Object> body = (Map<String, Object>) response.getBody();

            assertTrue(body.get("message")
                .toString()
                .contains("世界"));
        }
    }

    @Nested
    @DisplayName("Large Response Tests")
    class LargeResponseTests {

        @Test
        @DisplayName("Should handle large JSON response")
        void testLargeJsonResponse() throws Exception {
            StringBuilder largeJson = new StringBuilder("{\"items\": [");

            for (int i = 0; i < 1000; i++) {
                if (i > 0) {
                    largeJson.append(",");
                }

                largeJson.append("{\"id\": ")
                    .append(i)
                    .append(", \"name\": \"Item ")
                    .append(i)
                    .append("\"}");
            }

            largeJson.append("]}");

            stubFor(get(urlPathEqualTo("/api/large"))
                .willReturn(ok()
                    .withHeader("Content-Type", "application/json")
                    .withBody(largeJson.toString())));

            Configuration configuration = Http.responseType(Http.ResponseType.JSON)
                .build();

            Response response = httpClientExecutor.execute(
                baseUrl + "/api/large",
                Collections.emptyMap(),
                Collections.emptyMap(),
                null,
                configuration,
                RequestMethod.GET,
                "testComponent",
                1,
                null,
                null,
                actionContext, MASKER);

            assertNotNull(response);
            assertEquals(200, response.getStatusCode());

            @SuppressWarnings("unchecked")
            Map<String, Object> body = (Map<String, Object>) response.getBody();

            @SuppressWarnings("unchecked")
            List<Object> items = (List<Object>) body.get("items");

            assertEquals(1000, items.size());
        }
    }

    @Nested
    @DisplayName("Proxy configuration edge cases tests")
    class ProxyConfigurationEdgeCasesTests {

        @Test
        @DisplayName("Should throw exception for invalid proxy format without port")
        void testInvalidProxyFormatThrowsException() {
            Http.Configuration configuration = Http.responseType(Http.ResponseType.JSON)
                .proxy("localhost")
                .build();

            assertThrows(UrlValidationException.class, () -> httpClientExecutor.createHttpClient(
                new HashMap<>(), new HashMap<>(), configuration, "testComponent", 1, null, null, actionContext,
                MASKER));
        }

        @Test
        @DisplayName("Should throw exception for invalid proxy port")
        void testInvalidProxyPortThrowsException() {
            Http.Configuration configuration = Http.responseType(Http.ResponseType.JSON)
                .proxy("localhost:invalid")
                .build();

            assertThrows(UrlValidationException.class, () -> httpClientExecutor.createHttpClient(
                new HashMap<>(), new HashMap<>(), configuration, "testComponent", 1, null, null, actionContext,
                MASKER));
        }

        @Test
        @DisplayName("Should refuse a proxy whose checked host differs from the host it connects to")
        void testProxyWithUserInfoIsRefused() {
            for (String proxy : List.of(
                "169.254.169.254:80:@example.com", "127.0.0.1:8080:x@8.8.8.8", "user@8.8.8.8:80", "8.8.8.8:80/path",
                "http://8.8.8.8:80", "8.8.8.8:80#fragment", "8.8.8.8:99999")) {

                Http.Configuration configuration = Http.responseType(Http.ResponseType.JSON)
                    .proxy(proxy)
                    .build();

                assertThrows(UrlValidationException.class, () -> httpClientExecutor.createHttpClient(
                    new HashMap<>(), new HashMap<>(), configuration, "testComponent", 1, null, null, actionContext,
                    MASKER),
                    proxy);
            }
        }

        @Test
        @DisplayName("Should connect to the proxy that was checked")
        void testAllowedProxyIsUsed() {
            ApplicationProperties.Component.Http httpProperties = new ApplicationProperties.Component.Http();

            httpProperties.setAllowedPrivateHosts(List.of("my_proxy", "::1"));

            HttpClientExecutor allowedHttpClientExecutor = new HttpClientExecutor(
                applicationContext, httpProperties, tempFileStorage);

            for (String proxy : List.of("my_proxy:3128", "[::1]:3128")) {
                Http.Configuration configuration = Http.responseType(Http.ResponseType.JSON)
                    .proxy(proxy)
                    .build();

                HttpClient httpClient = allowedHttpClientExecutor.createHttpClient(
                    new HashMap<>(), new HashMap<>(), configuration, "testComponent", 1, null, null, actionContext,
                    MASKER);

                ProxySelector proxySelector = httpClient.proxy()
                    .orElseThrow();

                InetSocketAddress address = (InetSocketAddress) proxySelector.select(URI.create("http://1.1.1.1"))
                    .getFirst()
                    .address();

                assertEquals(3128, address.getPort());
                assertEquals(proxy.startsWith("[") ? "0:0:0:0:0:0:0:1" : "my_proxy", address.getHostString());
            }
        }
    }

    private Http.Response execute(
        HttpClientExecutor httpClientExecutor, String url, Configuration.ConfigurationBuilder configurationBuilder)
        throws Exception {

        return httpClientExecutor.execute(
            url, Collections.emptyMap(), Collections.emptyMap(), null, configurationBuilder.build(),
            RequestMethod.GET, "httpClient", 1, "get", null, actionContext, MASKER);
    }

    @Nested
    @DisplayName("connection values in the step log and in errors")
    class ConnectionValueTests {

        private static final String CHECK_KEY = "Wq7!made/up+Key=42";

        private final List<LogEntry> logEntries = new CopyOnWriteArrayList<>();

        @Test
        @DisplayName("Should hide a connection header whatever its name and keep the typed values")
        void testConnectionHeaderIsHiddenWhateverItsName() throws Exception {
            stubFor(get(urlPathEqualTo("/api/items")).willReturn(aResponse().withStatus(200)));

            ComponentConnection componentConnection = createApiKeyConnection("x-check-stamp", CHECK_KEY);

            applyHeaders(Map.of("x-check-stamp", List.of(CHECK_KEY), "x-check-mode", List.of("on")));

            execute(
                baseUrl + "/api/items?color=green", Map.of("x-typed", List.of("typed-value")),
                Map.of("page", List.of("7")), null, componentConnection);

            verify(getRequestedFor(urlPathEqualTo("/api/items")).withHeader("x-check-stamp", equalTo(CHECK_KEY)));

            assertThat(getLog()).contains(
                "x-check-stamp=[***]", "x-check-mode=[***]", "x-typed=[typed-value]", "color=green", "page=[7]",
                "localhost", "/api/items");
            assertNothingLeaks();
        }

        @Test
        @DisplayName("Should hide a connection query parameter in the URI and in the parameters")
        void testConnectionQueryParameterIsHidden() throws Exception {
            stubFor(get(urlPathEqualTo("/api/items")).willReturn(aResponse().withStatus(200)));

            when(connectionDefinitionService.executeAuthorizationApply(
                ArgumentMatchers.anyString(), ArgumentMatchers.anyInt(), ArgumentMatchers.any(),
                ArgumentMatchers.any(), ArgumentMatchers.any()))
                    .thenReturn(ApplyResponse.ofQueryParameters(
                        Map.of("stamp", List.of(CHECK_KEY), "q9", List.of("ab"))));

            execute(
                baseUrl + "/api/items?color=green", Map.of(), Map.of("page", List.of("7")), null,
                createApiKeyConnection("stamp", CHECK_KEY));

            assertThat(getLog()).contains("color=green", "stamp=***", "q9=***", "stamp=[***]", "q9=[***]", "page=7");
            assertNothingLeaks();
        }

        @Test
        @DisplayName("Should hide a connection value in the address and in the body")
        void testConnectionValueInAddressAndBodyIsHidden() throws Exception {
            stubFor(post(urlPathMatching("/bot.*")).willReturn(aResponse().withStatus(200)));

            ComponentConnection componentConnection = new ComponentConnection(
                "telegram", 1, 1L, Map.of("botToken", "998877:AAmadeUpBot", "region", "us-east-1"), null);

            execute(
                baseUrl + "/bot998877:AAmadeUpBot/send", Map.of(), Map.of(),
                Http.Body.of(
                    Map.of(
                        "text", "hello from us-east-1", "copy", "998877:AAmadeUpBot"),
                    Http.BodyContentType.JSON),
                componentConnection);

            assertThat(getLog())
                .contains("/bot***/send", "\"copy\":\"***\"", "hello from us-east-1")
                .doesNotContain("AAmadeUpBot");
        }

        @Test
        @DisplayName("Should hide a private key with line breaks and a password with a quote in a JSON body")
        void testEscapedSecretsInJsonBodyAreHidden() {
            stubFor(post(urlPathEqualTo("/api/items")).willReturn(aResponse().withStatus(200)));

            String privateKey = "-----BEGIN MADE UP-----\nQUJDmadeUpKey\nREVGmadeUpKey\n-----END MADE UP-----";
            String password = "made\"up\\Pass-42";

            execute(
                baseUrl + "/api/items", Map.of(), Map.of(),
                Http.Body.of(
                    Map.of("first", "a " + privateKey + " b", "second", "c " + password + " d"),
                    Http.BodyContentType.JSON),
                new ComponentConnection(
                    "httpClient", 1, 1L, Map.of("privateKey", privateKey, "password", password), null));

            assertThat(getLog()).contains("\"first\":\"a *** b\"", "\"second\":\"c *** d\"")
                .doesNotContain("madeUpKey")
                .doesNotContain("Pass-42");
        }

        @Test
        @DisplayName("Should hide a connection value that an error response repeats")
        void testErrorResponseRepeatingTheConnectionValueIsMasked() {
            stubFor(get(urlPathEqualTo("/api/items")).willReturn(
                aResponse().withStatus(429)
                    .withHeader("Retry-After", "30")
                    .withBody("Too many calls with " + CHECK_KEY.toUpperCase(Locale.ROOT) + " from acme")));
            applyHeaders(Map.of("x-check-stamp", List.of(CHECK_KEY)));

            when(connectionDefinitionService.executeProcessErrorResponse(
                ArgumentMatchers.anyString(), ArgumentMatchers.anyInt(), ArgumentMatchers.anyInt(),
                ArgumentMatchers.isNull(), ArgumentMatchers.anyInt(), ArgumentMatchers.any(),
                ArgumentMatchers.any()))
                    .thenAnswer(invocation -> ProviderException.getProviderException(
                        invocation.getArgument(4, Integer.class), invocation.getArgument(5),
                        invocation.getArgument(6)));

            Exception exception = assertThrows(
                RuntimeException.class,
                () -> execute(
                    baseUrl + "/api/items", Map.of(), Map.of(), null,
                    createApiKeyConnection("x-check-stamp", CHECK_KEY)));

            ProviderException providerException = assertInstanceOf(ProviderException.class, exception.getCause());

            assertEquals("429: Too many calls with *** from acme", providerException.getMessage());
            assertEquals("30", providerException.getRetryAfter());
        }

        @Test
        @DisplayName("Should hide a connection value in the error of a refused address")
        void testRefusedAddressWithAConnectionValueIsMasked() {
            String hiddenLabel = String.join("-", "hidden", "label", "42");

            ComponentConnection componentConnection = new ComponentConnection(
                "httpClient", 1, 1L, Map.of("password", hiddenLabel), null);

            Exception exception = assertThrows(
                RuntimeException.class,
                () -> execute(
                    "https://" + hiddenLabel + ".invalid/items", Map.of(), Map.of(), null, componentConnection));

            assertThat(exception)
                .hasMessageContaining("'***.invalid'")
                .hasMessageContaining("bytechef.component.http.allowed-private-hosts")
                .hasMessageNotContaining(hiddenLabel);
        }

        @Test
        @DisplayName("Should give the component the original error body and keep status, type and retry data")
        void testComponentReadsTheOriginalErrorBody() {
            String errorBody = "{\"error\":{\"id\":123456789,\"message\":\"Key " + CHECK_KEY + " expired\"}}";

            stubFor(get(urlPathEqualTo("/api/items")).willReturn(
                aResponse().withStatus(401)
                    .withBody(errorBody)));
            applyHeaders(Map.of("x-check-stamp", List.of(CHECK_KEY)));

            when(connectionDefinitionService.executeProcessErrorResponse(
                ArgumentMatchers.anyString(), ArgumentMatchers.anyInt(), ArgumentMatchers.anyInt(),
                ArgumentMatchers.isNull(), ArgumentMatchers.anyInt(), ArgumentMatchers.any(),
                ArgumentMatchers.any()))
                    .thenAnswer(invocation -> {
                        assertEquals(errorBody, invocation.getArgument(5));

                        Map<?, ?> body = (Map<?, ?>) JsonUtils.read(invocation.getArgument(5, String.class));
                        Map<?, ?> error = (Map<?, ?>) body.get("error");

                        assertEquals(123456789, error.get("id"));

                        return new ProviderException.UnauthorizedException((String) error.get("message"));
                    });

            Exception exception = assertThrows(
                RuntimeException.class,
                () -> execute(
                    baseUrl + "/api/items", Map.of(), Map.of(), null,
                    new ComponentConnection(
                        "httpClient", 1, 1L, Map.of("value", CHECK_KEY, "pin", "123456789"),
                        AuthorizationType.API_KEY)));

            assertEquals("Key *** expired", exception.getMessage());

            ProviderException providerException = assertInstanceOf(
                ProviderException.UnauthorizedException.class, exception.getCause());

            assertEquals("Key *** expired", providerException.getMessage());
            assertEquals(401, providerException.getStatusCode());
        }

        @Test
        @DisplayName("Should keep constant headers of the authorization out of the search")
        void testConstantHeaderStaysVisibleInOtherTexts() {
            stubFor(get(urlPathEqualTo("/api/items")).willReturn(aResponse().withStatus(200)));
            applyHeaders(Map.of("api-key", List.of(CHECK_KEY), "User-Agent", List.of("ByteChef")));

            ContextImpl context = execute(
                baseUrl + "/api/items", Map.of(), Map.of(), null, createApiKeyConnection("api-key", CHECK_KEY));

            context.log(log -> log.warn("Failed", new IllegalStateException("bad " + CHECK_KEY)));

            assertThat(getLog()).contains("User-Agent=[***]", "at com.bytechef.platform.component", "bad ***");
            assertNothingLeaks();
        }

        @Test
        @DisplayName("Should hide a connection value that an unreadable response repeats")
        void testUnreadableResponseRepeatingTheConnectionValueIsMasked() {
            stubFor(get(urlPathEqualTo("/api/items")).willReturn(
                aResponse().withStatus(200)
                    .withBody("You sent " + CHECK_KEY)));
            applyHeaders(Map.of("x-check-stamp", List.of(CHECK_KEY)));

            Exception exception = assertThrows(
                Exception.class,
                () -> execute(
                    baseUrl + "/api/items", Map.of(), Map.of(), null,
                    createApiKeyConnection("x-check-stamp", CHECK_KEY)));

            Throwable wrapperException = exception.getCause();

            Throwable unreadableBodyException = wrapperException.getCause();

            assertThat(unreadableBodyException).hasMessageContaining("The body starts with: You sent ***")
                .hasMessageNotContaining(CHECK_KEY)
                .cause()
                .hasMessageContaining("'You'");
        }

        @Test
        @DisplayName("Should hide a token that the authorization obtained in what the component logs later")
        void testObtainedTokenIsHiddenInLaterLogEntries() throws Exception {
            stubFor(get(urlPathEqualTo("/api/items")).willReturn(aResponse().withStatus(200)));
            applyHeaders(
                Map.of("X-Acme", List.of("Bearer obtained-token-1234"), "Accept", List.of("application/json")));

            ContextImpl context = execute(
                baseUrl + "/api/items", Map.of(), Map.of(), null, createApiKeyConnection("X-Acme", CHECK_KEY));

            context.log(log -> log.debug("Response: {} as application/json", "obtained-token-1234"));
            context.log(log -> log.warn("Failed", new IllegalStateException("bad " + CHECK_KEY)));

            assertThat(getLog()).contains("Response: *** as application/json", "bad ***")
                .doesNotContain("obtained-token-1234");
            assertNothingLeaks();
        }

        private void applyHeaders(Map<String, List<String>> headers) {
            when(connectionDefinitionService.executeAuthorizationApply(
                ArgumentMatchers.anyString(), ArgumentMatchers.anyInt(), ArgumentMatchers.any(),
                ArgumentMatchers.any(), ArgumentMatchers.any()))
                    .thenReturn(ApplyResponse.ofHeaders(headers));
        }

        private void assertNothingLeaks() {
            assertThat(getLog()).doesNotContain(CHECK_KEY)
                .doesNotContain(EncodingUtils.urlEncode(CHECK_KEY));
        }

        private ComponentConnection createApiKeyConnection(String key, String value) {
            return new ComponentConnection(
                "httpClient", 1, 1L, Map.of("key", key, "value", value), AuthorizationType.API_KEY);
        }

        private ContextImpl execute(
            String url, Map<String, List<String>> headers, Map<String, List<String>> queryParameters,
            Http.Body body, ComponentConnection componentConnection) {

            LogFileStorageWriter logFileStorageWriter = mock(LogFileStorageWriter.class);

            doAnswer(invocation -> logEntries.addAll(invocation.getArgument(2)))
                .when(logFileStorageWriter)
                .storeLogEntries(anyLong(), anyLong(), ArgumentMatchers.anyList());

            ContextImpl context = new ContextImpl(
                componentConnection.componentName(), 1, null, componentConnection, 1L, 1L, false, httpClientExecutor,
                tempFileStorage, logFileStorageWriter, false, null);

            context.http(
                http -> http.exchange(url, body == null ? RequestMethod.GET : RequestMethod.POST)
                    .headers(headers)
                    .queryParameters(queryParameters)
                    .body(body)
                    .configuration(Http.responseType(Http.ResponseType.JSON))
                    .execute());

            return context;
        }

        private String getLog() {
            return logEntries.stream()
                .map(logEntry -> logEntry.message() + "\n" + logEntry.exceptionMessage() + "\n" +
                    logEntry.stackTrace())
                .collect(Collectors.joining("\n"));
        }
    }
}
