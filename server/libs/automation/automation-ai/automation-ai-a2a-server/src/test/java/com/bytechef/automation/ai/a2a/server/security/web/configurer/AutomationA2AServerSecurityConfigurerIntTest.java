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

package com.bytechef.automation.ai.a2a.server.security.web.configurer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.automation.ai.a2a.domain.A2aServer;
import com.bytechef.automation.ai.a2a.server.config.AutomationA2AServerSecurityIntTestConfiguration;
import com.bytechef.automation.ai.a2a.server.executor.A2AAgentExecutorImpl;
import com.bytechef.automation.ai.a2a.service.A2aServerService;
import com.bytechef.platform.ai.a2a.A2AAgentDescriptor;
import com.bytechef.platform.ai.a2a.A2AProtocolHandler;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.plan.domain.PlanLimits;
import com.bytechef.platform.plan.provider.PlanLimitsProvider;
import com.bytechef.platform.ratelimit.RateLimitDecision;
import com.bytechef.platform.ratelimit.RateLimitPolicy;
import com.bytechef.platform.ratelimit.RateLimiter;
import com.bytechef.platform.security.domain.ApiKey;
import com.bytechef.platform.security.repository.ApiKeyRepository;
import com.bytechef.platform.security.service.ApiKeyService;
import com.bytechef.platform.security.web.mcp.McpAnonymousAuthenticationToken;
import com.bytechef.platform.security.web.mcp.McpApiKeyEntity;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.AuthorityService;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.tenant.TenantContext;
import com.bytechef.tenant.domain.TenantKey;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import io.a2a.spec.JSONRPCErrorResponse;
import io.a2a.spec.TaskNotFoundError;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import javax.sql.DataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springaicommunity.mcp.security.server.apikey.authentication.ApiKeyAuthenticationToken;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
@SpringBootTest(
    classes = AutomationA2AServerSecurityIntTestConfiguration.class, properties = "bytechef.public-url=",
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(PostgreSQLContainerConfiguration.class)
class AutomationA2AServerSecurityConfigurerIntTest {

    private static final long A2A_SERVER_ID = 42L;
    private static final String A2A_SERVER_SECRET_KEY = String.valueOf(TenantKey.of());
    private static final String JSON_RPC_REQUEST = """
        {"jsonrpc":"2.0","id":1,"method":"tasks/get","params":{"id":"task-1"}}""";
    private static final String OTHER_TENANT_ID = "tenantb";
    private static final String OTHER_TENANT_A2A_SERVER_SECRET_KEY = String.valueOf(TenantKey.of(OTHER_TENANT_ID));
    private static final String TASK_ID = "task-1";
    private static final long USER_ID = 1050L;

    @Autowired
    private A2aServerService a2aServerService;

    @MockitoBean
    private A2AProtocolHandler a2aProtocolHandler;

    @MockitoSpyBean
    private ApiKeyService apiKeyService;

    @Autowired
    private ApiKeyRepository apiKeyRepository;

    @Autowired
    private AuthorityService authorityService;

    @MockitoBean
    private A2AAgentExecutorImpl a2aAgentExecutor;

    @Autowired
    private DataSource dataSource;

    @MockitoBean
    private PlanLimitsProvider planLimitsProvider;

    @MockitoBean
    private RateLimiter rateLimiter;

    @Autowired
    private UserService userService;

    @LocalServerPort
    private int port;

    private final List<Authentication> handlerAuthentications = new ArrayList<>();
    private final List<String> handlerTenantIds = new ArrayList<>();
    private final List<String> a2aServerLookupTenantIds = new ArrayList<>();

    @BeforeEach
    void beforeEach() {
        reset(a2aServerService, authorityService, userService);

        JdbcTemplate jdbcTemplate = new JdbcTemplate(dataSource);

        jdbcTemplate.update("DELETE FROM api_key");

        User user = mock(User.class);

        when(user.isActivated()).thenReturn(true);
        when(user.getLogin()).thenReturn("admin@localhost.com");
        when(user.getAuthorityIds()).thenReturn(List.of());
        when(userService.fetchUser(USER_ID)).thenReturn(Optional.of(user));

        when(a2aAgentExecutor.getAgentDescriptor(anyString(), anyString())).thenAnswer(invocation -> {
            recordHandlerInvocation();

            return new A2AAgentDescriptor("agent", "description", invocation.getArgument(1), "1.0.0", List.of());
        });
        when(a2aProtocolHandler.handleGetTask(anyString(), any(), any())).thenAnswer(invocation -> {
            recordHandlerInvocation();

            return new JSONRPCErrorResponse(invocation.getArgument(1), new TaskNotFoundError());
        });
        when(planLimitsProvider.getPlanLimits(any())).thenReturn(new PlanLimits(null, null, null, null, 1, 1, null));
        when(rateLimiter.tryConsume(any(), any())).thenReturn(RateLimitDecision.ALLOWED);
    }

    @AfterEach
    void afterEach() {
        JdbcTemplate jdbcTemplate = new JdbcTemplate(dataSource);

        jdbcTemplate.update("DELETE FROM api_key");
    }

    @Test
    void testAgentCardRequestWithoutBearerTokenIsRejected() throws Exception {
        stubA2aServer(A2A_SERVER_SECRET_KEY, Environment.PRODUCTION, true, true);

        HttpResponse<String> httpResponse = getAgentCard(A2A_SERVER_SECRET_KEY, null);

        assertThat(httpResponse.statusCode()).isEqualTo(401);

        verify(a2aServerService).fetchA2aServer(A2A_SERVER_SECRET_KEY);
        verifyNoInteractions(apiKeyService, a2aAgentExecutor, a2aProtocolHandler);
    }

    @Test
    void testJsonRpcRequestWithoutBearerTokenIsRejected() throws Exception {
        stubA2aServer(A2A_SERVER_SECRET_KEY, Environment.PRODUCTION, true, true);

        HttpResponse<String> httpResponse = postJsonRpc(A2A_SERVER_SECRET_KEY, null);

        assertThat(httpResponse.statusCode()).isEqualTo(401);

        verify(a2aServerService).fetchA2aServer(A2A_SERVER_SECRET_KEY);
        verifyNoInteractions(apiKeyService, a2aAgentExecutor, a2aProtocolHandler);
    }

    @Test
    void testAgentCardRequestWithValidApiKeySucceeds() throws Exception {
        ApiKey apiKey = seedApiKey(PlatformType.AUTOMATION, Environment.PRODUCTION);

        stubA2aServer(A2A_SERVER_SECRET_KEY, Environment.PRODUCTION, true, true);

        HttpResponse<String> httpResponse = getAgentCard(A2A_SERVER_SECRET_KEY, apiKey.getSecretKey());

        assertThat(httpResponse.statusCode()).isEqualTo(200);
        assertThat(httpResponse.body()).contains("\"name\":\"agent\"");

        verify(a2aAgentExecutor).getAgentDescriptor(anyString(), anyString());
        verify(apiKeyService).updateLastUsedDate(apiKey.getId());

        assertApiKeyAuthentication(apiKey);
    }

    @Test
    void testJsonRpcRequestWithValidApiKeySucceeds() throws Exception {
        ApiKey apiKey = seedApiKey(PlatformType.AUTOMATION, Environment.PRODUCTION);

        stubA2aServer(A2A_SERVER_SECRET_KEY, Environment.PRODUCTION, true, true);

        HttpResponse<String> httpResponse = postJsonRpc(A2A_SERVER_SECRET_KEY, apiKey.getSecretKey());

        assertThat(httpResponse.statusCode()).isEqualTo(200);

        verify(a2aProtocolHandler).handleGetTask(A2A_SERVER_SECRET_KEY, 1, TASK_ID);
        verify(apiKeyService).updateLastUsedDate(apiKey.getId());

        assertApiKeyAuthentication(apiKey);
    }

    @Test
    void testApiKeyFromAnotherEnvironmentIsRejected() throws Exception {
        ApiKey apiKey = seedApiKey(PlatformType.AUTOMATION, Environment.STAGING);

        stubA2aServer(A2A_SERVER_SECRET_KEY, Environment.PRODUCTION, true, true);

        HttpResponse<String> httpResponse = postJsonRpc(A2A_SERVER_SECRET_KEY, apiKey.getSecretKey());

        assertThat(httpResponse.statusCode()).isEqualTo(401);

        assertApiKeyLookedUpButNotUsed(apiKey);
    }

    @Test
    void testEmbeddedApiKeyIsRejected() throws Exception {
        ApiKey apiKey = seedApiKey(PlatformType.EMBEDDED, Environment.PRODUCTION);

        stubA2aServer(A2A_SERVER_SECRET_KEY, Environment.PRODUCTION, true, true);

        HttpResponse<String> httpResponse = postJsonRpc(A2A_SERVER_SECRET_KEY, apiKey.getSecretKey());

        assertThat(httpResponse.statusCode()).isEqualTo(401);

        assertApiKeyLookedUpButNotUsed(apiKey);
    }

    @Test
    void testUnknownApiKeyIsRejected() throws Exception {
        String unknownApiSecretKey = String.valueOf(TenantKey.of());

        stubA2aServer(A2A_SERVER_SECRET_KEY, Environment.PRODUCTION, true, true);

        HttpResponse<String> httpResponse = postJsonRpc(A2A_SERVER_SECRET_KEY, unknownApiSecretKey);

        assertThat(httpResponse.statusCode()).isEqualTo(401);

        verify(a2aServerService).fetchA2aServer(A2A_SERVER_SECRET_KEY);
        verify(apiKeyService).fetchApiKey(unknownApiSecretKey);
        verify(apiKeyService, never()).updateLastUsedDate(anyLong());
        verifyNoInteractions(a2aAgentExecutor, a2aProtocolHandler);
    }

    @Test
    void testAnonymousAgentCardRequestIsAuthenticatedAsTheA2aServer() throws Exception {
        stubA2aServer(A2A_SERVER_SECRET_KEY, Environment.PRODUCTION, true, false);

        HttpResponse<String> httpResponse = getAgentCard(A2A_SERVER_SECRET_KEY, null);

        assertThat(httpResponse.statusCode()).isEqualTo(200);

        verifyNoInteractions(apiKeyService);

        assertAnonymousAuthentication();
    }

    @Test
    void testAnonymousJsonRpcRequestIsAuthenticatedAsTheA2aServer() throws Exception {
        stubA2aServer(A2A_SERVER_SECRET_KEY, Environment.PRODUCTION, true, false);

        HttpResponse<String> httpResponse = postJsonRpc(A2A_SERVER_SECRET_KEY, null);

        assertThat(httpResponse.statusCode()).isEqualTo(200);

        verify(a2aProtocolHandler).handleGetTask(A2A_SERVER_SECRET_KEY, 1, TASK_ID);
        verifyNoInteractions(apiKeyService);

        assertAnonymousAuthentication();
    }

    @Test
    void testPresentedApiKeyIsIgnoredWhenAuthenticationIsNotRequired() throws Exception {
        ApiKey apiKey = seedApiKey(PlatformType.EMBEDDED, Environment.STAGING);

        stubA2aServer(A2A_SERVER_SECRET_KEY, Environment.PRODUCTION, true, false);

        HttpResponse<String> httpResponse = postJsonRpc(A2A_SERVER_SECRET_KEY, apiKey.getSecretKey());

        assertThat(httpResponse.statusCode()).isEqualTo(200);

        verifyNoInteractions(apiKeyService);

        assertAnonymousAuthentication();
    }

    @Test
    void testDisabledA2aServerAnswersAValidApiKeyWithServerDisabled() throws Exception {
        ApiKey apiKey = seedApiKey(PlatformType.AUTOMATION, Environment.PRODUCTION);

        stubA2aServer(A2A_SERVER_SECRET_KEY, Environment.PRODUCTION, false, true);

        HttpResponse<String> httpResponse = postJsonRpc(A2A_SERVER_SECRET_KEY, apiKey.getSecretKey());

        assertServerDisabled(httpResponse);

        verifyNoInteractions(a2aAgentExecutor, a2aProtocolHandler);
    }

    @Test
    void testDisabledA2aServerStillRejectsAnInvalidApiKey() throws Exception {
        stubA2aServer(A2A_SERVER_SECRET_KEY, Environment.PRODUCTION, false, true);

        HttpResponse<String> httpResponse = postJsonRpc(A2A_SERVER_SECRET_KEY, String.valueOf(TenantKey.of()));

        assertThat(httpResponse.statusCode()).isEqualTo(401);
        assertThat(httpResponse.body()).doesNotContain("server_disabled");

        verifyNoInteractions(a2aAgentExecutor, a2aProtocolHandler);
    }

    @Test
    void testDisabledA2aServerAnswersAnAnonymousRequestWithServerDisabled() throws Exception {
        stubA2aServer(A2A_SERVER_SECRET_KEY, Environment.PRODUCTION, false, false);

        HttpResponse<String> httpResponse = getAgentCard(A2A_SERVER_SECRET_KEY, null);

        assertServerDisabled(httpResponse);

        verifyNoInteractions(apiKeyService, a2aAgentExecutor, a2aProtocolHandler);
    }

    @Test
    void testUnknownA2aServerSecretKeyIsRejected() throws Exception {
        ApiKey apiKey = seedApiKey(PlatformType.AUTOMATION, Environment.PRODUCTION);
        String unknownA2aServerSecretKey = String.valueOf(TenantKey.of());

        when(a2aServerService.fetchA2aServer(unknownA2aServerSecretKey)).thenReturn(Optional.empty());

        HttpResponse<String> httpResponse = postJsonRpc(unknownA2aServerSecretKey, apiKey.getSecretKey());

        assertThat(httpResponse.statusCode()).isEqualTo(401);

        verify(a2aServerService).fetchA2aServer(unknownA2aServerSecretKey);
        verifyNoInteractions(apiKeyService, a2aAgentExecutor, a2aProtocolHandler);
    }

    @Test
    void testUnparseableA2aServerSecretKeyIsRejected() throws Exception {
        ApiKey apiKey = seedApiKey(PlatformType.AUTOMATION, Environment.PRODUCTION);

        HttpResponse<String> httpResponse = getAgentCard("server-secret", apiKey.getSecretKey());

        assertThat(httpResponse.statusCode()).isEqualTo(401);

        verifyNoInteractions(a2aServerService, apiKeyService, a2aAgentExecutor, a2aProtocolHandler);
    }

    @Test
    void testAgentCardRequestResolvesTheA2aServerInsideThePathTenant() throws Exception {
        stubA2aServer(OTHER_TENANT_A2A_SERVER_SECRET_KEY, Environment.PRODUCTION, true, false);

        HttpResponse<String> httpResponse = getAgentCard(OTHER_TENANT_A2A_SERVER_SECRET_KEY, null);

        assertThat(httpResponse.statusCode()).isEqualTo(200);
        assertThat(a2aServerLookupTenantIds).containsExactly(OTHER_TENANT_ID);
        assertThat(handlerTenantIds).containsExactly(OTHER_TENANT_ID);
    }

    @Test
    void testJsonRpcRequestResolvesTheA2aServerInsideThePathTenant() throws Exception {
        stubA2aServer(OTHER_TENANT_A2A_SERVER_SECRET_KEY, Environment.PRODUCTION, true, false);

        HttpResponse<String> httpResponse = postJsonRpc(OTHER_TENANT_A2A_SERVER_SECRET_KEY, null);

        assertThat(httpResponse.statusCode()).isEqualTo(200);
        assertThat(a2aServerLookupTenantIds).containsExactly(OTHER_TENANT_ID);
        assertThat(handlerTenantIds).containsExactly(OTHER_TENANT_ID);
    }

    @Test
    void testApiKeyFromAnotherTenantIsRejectedWhenAuthenticationIsRequired() throws Exception {
        ApiKey apiKey = seedApiKey(PlatformType.AUTOMATION, Environment.PRODUCTION);

        stubA2aServer(OTHER_TENANT_A2A_SERVER_SECRET_KEY, Environment.PRODUCTION, true, true);

        HttpResponse<String> httpResponse = postJsonRpc(OTHER_TENANT_A2A_SERVER_SECRET_KEY, apiKey.getSecretKey());

        assertThat(httpResponse.statusCode()).isEqualTo(401);
        assertThat(a2aServerLookupTenantIds).containsExactly(OTHER_TENANT_ID);

        verify(a2aServerService).fetchA2aServer(OTHER_TENANT_A2A_SERVER_SECRET_KEY);
        verifyNoInteractions(apiKeyService, a2aAgentExecutor, a2aProtocolHandler);
    }

    @Test
    void testOtherPathUnderTheA2aServerIsRejectedEvenWhenAuthenticationIsNotRequired() throws Exception {
        stubA2aServer(A2A_SERVER_SECRET_KEY, Environment.PRODUCTION, true, false);

        HttpRequest.Builder requestBuilder = HttpRequest.newBuilder()
            .uri(URI.create("http://localhost:%d/api/automation/a2a/%s/tasks".formatted(port, A2A_SERVER_SECRET_KEY)))
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(JSON_RPC_REQUEST));

        HttpResponse<String> httpResponse = send(requestBuilder, null);

        assertThat(httpResponse.statusCode()).isEqualTo(401);

        verifyNoInteractions(a2aServerService, apiKeyService, a2aAgentExecutor, a2aProtocolHandler);
    }

    @Test
    void testJsonRpcRequestsAreChargedToTheTenantAndRefusedAboveTheLimit() throws Exception {
        ApiKey apiKey = seedApiKey(PlatformType.AUTOMATION, Environment.PRODUCTION);

        stubA2aServer(A2A_SERVER_SECRET_KEY, Environment.PRODUCTION, true, true);

        when(rateLimiter.tryConsume(any(), any()))
            .thenReturn(RateLimitDecision.ALLOWED, RateLimitDecision.refused(Duration.ofSeconds(7)));

        assertThat(postJsonRpc(A2A_SERVER_SECRET_KEY, apiKey.getSecretKey()).statusCode()).isEqualTo(200);

        HttpResponse<String> refusedHttpResponse = postJsonRpc(A2A_SERVER_SECRET_KEY, apiKey.getSecretKey());

        assertThat(refusedHttpResponse.statusCode()).isEqualTo(429);
        assertThat(refusedHttpResponse.headers()
            .firstValue("Retry-After")).contains("7");

        verify(a2aProtocolHandler, times(1)).handleGetTask(any(), any(), any());
        verify(rateLimiter, times(2)).tryConsume("a2a:public", new RateLimitPolicy(1, 1));
    }

    @Test
    void testRejectedJsonRpcRequestsAndAgentCardsAreNotCharged() throws Exception {
        ApiKey apiKey = seedApiKey(PlatformType.AUTOMATION, Environment.PRODUCTION);

        stubA2aServer(A2A_SERVER_SECRET_KEY, Environment.PRODUCTION, true, true);

        assertThat(postJsonRpc(A2A_SERVER_SECRET_KEY, null).statusCode()).isEqualTo(401);
        assertThat(postJsonRpc(A2A_SERVER_SECRET_KEY, String.valueOf(TenantKey.of())).statusCode()).isEqualTo(401);
        assertThat(getAgentCard(A2A_SERVER_SECRET_KEY, apiKey.getSecretKey()).statusCode()).isEqualTo(200);

        verify(rateLimiter, never()).tryConsume(any(), any());
    }

    @Test
    void testJsonRpcRequestsOfAServerWithoutAuthenticationAreLimitedPerTenant() throws Exception {
        stubA2aServer(OTHER_TENANT_A2A_SERVER_SECRET_KEY, Environment.PRODUCTION, true, false);

        when(rateLimiter.tryConsume(any(), any())).thenReturn(RateLimitDecision.refused(Duration.ofSeconds(7)));

        assertThat(postJsonRpc(OTHER_TENANT_A2A_SERVER_SECRET_KEY, null).statusCode()).isEqualTo(429);

        verify(rateLimiter).tryConsume("a2a:" + OTHER_TENANT_ID, new RateLimitPolicy(1, 1));
        verifyNoInteractions(a2aProtocolHandler);
    }

    @Test
    void testStreamedJsonRpcResponseIsChargedOnce() throws Exception {
        stubA2aServer(A2A_SERVER_SECRET_KEY, Environment.PRODUCTION, true, false);

        doAnswer(invocation -> {
            A2AProtocolHandler.StreamSink streamSink = invocation.getArgument(4);

            Thread.startVirtualThread(() -> {
                try {
                    streamSink.send(new JSONRPCErrorResponse(1, new TaskNotFoundError()));
                    streamSink.complete();
                } catch (Exception exception) {
                    streamSink.completeWithError(exception);
                }
            });

            return null;
        }).when(a2aProtocolHandler)
            .handleStream(any(), any(), any(), any(), any());

        HttpRequest.Builder requestBuilder = HttpRequest.newBuilder()
            .uri(URI.create("http://localhost:%d/api/automation/a2a/%s".formatted(port, A2A_SERVER_SECRET_KEY)))
            .header("Content-Type", "application/json")
            .POST(
                HttpRequest.BodyPublishers.ofString(
                    "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"message/stream\"}"));

        HttpResponse<String> httpResponse = send(requestBuilder, null);

        assertThat(httpResponse.statusCode()).isEqualTo(200);
        assertThat(httpResponse.body()).startsWith("data:");

        verify(rateLimiter, times(1)).tryConsume(any(), any());
    }

    private void assertAnonymousAuthentication() {
        assertThat(handlerAuthentications).singleElement()
            .isInstanceOfSatisfying(McpAnonymousAuthenticationToken.class, authentication -> {
                assertThat(authentication.isAuthenticated()).isTrue();
                assertThat(authentication.getPrincipal()).isEqualTo("a2a-anonymous:automation:" + A2A_SERVER_ID);
                assertThat(authentication.getAuthorities()).isEmpty();
            });
    }

    private void assertApiKeyAuthentication(ApiKey apiKey) {
        assertThat(handlerAuthentications).singleElement()
            .isInstanceOfSatisfying(ApiKeyAuthenticationToken.class, authentication -> {
                assertThat(authentication.isAuthenticated()).isTrue();
                assertThat(authentication.getPrincipal()).isInstanceOfSatisfying(
                    McpApiKeyEntity.class,
                    mcpApiKeyEntity -> assertThat(mcpApiKeyEntity.getApiKeyId()).isEqualTo(apiKey.getId()));
            });
    }

    private void assertApiKeyLookedUpButNotUsed(ApiKey apiKey) {
        verify(a2aServerService).fetchA2aServer(A2A_SERVER_SECRET_KEY);
        verify(apiKeyService).fetchApiKey(apiKey.getSecretKey());
        verify(apiKeyService, never()).updateLastUsedDate(anyLong());
        verifyNoInteractions(a2aAgentExecutor, a2aProtocolHandler);
    }

    private HttpResponse<String> getAgentCard(String a2aServerSecretKey, String bearerSecretKey) throws Exception {
        HttpRequest.Builder requestBuilder = HttpRequest.newBuilder()
            .uri(URI.create(
                "http://localhost:%d/api/automation/a2a/%s/.well-known/agent-card.json".formatted(
                    port, a2aServerSecretKey)))
            .GET();

        return send(requestBuilder, bearerSecretKey);
    }

    private HttpResponse<String> postJsonRpc(String a2aServerSecretKey, String bearerSecretKey) throws Exception {
        HttpRequest.Builder requestBuilder = HttpRequest.newBuilder()
            .uri(URI.create("http://localhost:%d/api/automation/a2a/%s".formatted(port, a2aServerSecretKey)))
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(JSON_RPC_REQUEST));

        return send(requestBuilder, bearerSecretKey);
    }

    private void recordHandlerInvocation() {
        SecurityContext securityContext = SecurityContextHolder.getContext();

        handlerAuthentications.add(securityContext.getAuthentication());
        handlerTenantIds.add(TenantContext.getCurrentTenantId());
    }

    private ApiKey seedApiKey(PlatformType type, Environment environment) {
        ApiKey apiKey = new ApiKey();

        apiKey.setName("test");
        apiKey.setSecretKey(String.valueOf(TenantKey.of()));
        apiKey.setType(type);
        apiKey.setEnvironment(environment);
        apiKey.setUserId(USER_ID);

        return apiKeyRepository.save(apiKey);
    }

    private HttpResponse<String> send(HttpRequest.Builder requestBuilder, String bearerSecretKey) throws Exception {
        if (bearerSecretKey != null) {
            requestBuilder.header("Authorization", "Bearer " + bearerSecretKey);
        }

        try (HttpClient httpClient = HttpClient.newHttpClient()) {
            return httpClient.send(requestBuilder.build(), HttpResponse.BodyHandlers.ofString());
        }
    }

    private void stubA2aServer(
        String a2aServerSecretKey, Environment environment, boolean enabled, boolean authenticationRequired) {

        A2aServer a2aServer = new A2aServer("server", "description", environment);

        a2aServer.setId(A2A_SERVER_ID);
        a2aServer.setEnabled(enabled);
        a2aServer.setWorkspaceId(1L);
        a2aServer.setAuthenticationRequired(authenticationRequired);

        when(a2aServerService.fetchA2aServer(a2aServerSecretKey)).thenAnswer(invocation -> {
            a2aServerLookupTenantIds.add(TenantContext.getCurrentTenantId());

            return Optional.of(a2aServer);
        });
    }

    private static void assertServerDisabled(HttpResponse<String> httpResponse) {
        assertThat(httpResponse.statusCode()).isEqualTo(403);
        assertThat(httpResponse.headers()
            .firstValue("Content-Type")).hasValueSatisfying(
                contentType -> assertThat(contentType)
                    .startsWith("application/json"));
        assertThat(httpResponse.headers()
            .firstValue("WWW-Authenticate")).isEmpty();
        assertThat(httpResponse.body()).contains("\"error\":\"server_disabled\"")
            .contains("This A2A server is disabled");
    }
}
