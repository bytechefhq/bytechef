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

package com.bytechef.automation.ai.mcp.server.security.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.automation.ai.mcp.domain.McpProject;
import com.bytechef.automation.ai.mcp.server.config.AutomationMcpServerSecurityIntTestConfiguration;
import com.bytechef.automation.ai.mcp.server.facade.AutomationMcpToolFacade;
import com.bytechef.automation.ai.mcp.service.McpProjectService;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.mcp.domain.McpServer;
import com.bytechef.platform.mcp.service.McpServerService;
import com.bytechef.platform.plan.domain.PlanLimits;
import com.bytechef.platform.plan.provider.PlanLimitsProvider;
import com.bytechef.platform.ratelimit.RateLimitDecision;
import com.bytechef.platform.ratelimit.RateLimitPolicy;
import com.bytechef.platform.ratelimit.RateLimiter;
import com.bytechef.platform.security.domain.ApiKey;
import com.bytechef.platform.security.repository.ApiKeyRepository;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.AuthorityService;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.tenant.domain.TenantKey;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import io.modelcontextprotocol.client.McpClient;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.client.transport.HttpClientStreamableHttpTransport;
import io.modelcontextprotocol.spec.McpSchema;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import javax.sql.DataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mockito;
import org.springframework.ai.tool.function.FunctionToolCallback;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
@SpringBootTest(
    classes = AutomationMcpServerSecurityIntTestConfiguration.class,
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(PostgreSQLContainerConfiguration.class)
class AutomationMcpServerSecurityIntTest {

    private static final Environment ENVIRONMENT = Environment.PRODUCTION;
    private static final String MCP_SERVER_SECRET_KEY = String.valueOf(TenantKey.of());
    private static final String OTHER_TENANT_MCP_SERVER_SECRET_KEY = String.valueOf(TenantKey.of("tenantb"));
    private static final String TOOL_CALL_REQUEST = """
        {"jsonrpc":"2.0","id":2,"method":"tools/call","params":{"name":"missing","arguments":{}}}""";
    private static final String WRONG_MCP_SERVER_SECRET_KEY = String.valueOf(TenantKey.of());
    private static final long USER_ID = 1050L;

    @Autowired
    private ApiKeyRepository apiKeyRepository;

    @Autowired
    private AuthorityService authorityService;

    @Autowired
    private DataSource dataSource;

    @Autowired
    private McpProjectService mcpProjectService;

    @Autowired
    private McpServerService mcpServerService;

    @MockitoBean
    private AutomationMcpToolFacade mcpToolFacade;

    @MockitoBean
    private PlanLimitsProvider planLimitsProvider;

    @MockitoBean
    private RateLimiter rateLimiter;

    @Autowired
    private UserService userService;

    @LocalServerPort
    private int port;

    @BeforeEach
    void beforeEach() {
        Mockito.reset(authorityService, mcpProjectService, mcpServerService, userService);

        JdbcTemplate jdbcTemplate = new JdbcTemplate(dataSource);

        jdbcTemplate.update("DELETE FROM api_key");

        User user = mock(User.class);

        when(user.isActivated()).thenReturn(true);
        when(user.getLogin()).thenReturn("admin@localhost.com");
        when(user.getAuthorityIds()).thenReturn(List.of());
        when(userService.fetchUser(USER_ID)).thenReturn(Optional.of(user));

        when(planLimitsProvider.getPlanLimits(any())).thenReturn(new PlanLimits(null, null, null, null, 1, 1, null));
        when(rateLimiter.tryConsume(any(), any())).thenReturn(RateLimitDecision.ALLOWED);
    }

    @AfterEach
    void afterEach() {
        JdbcTemplate jdbcTemplate = new JdbcTemplate(dataSource);

        jdbcTemplate.update("DELETE FROM api_key");
    }

    @Test
    void testInitializeAndListToolsWithValidApiKey() {
        String secretKey = seedApiKey(PlatformType.AUTOMATION, ENVIRONMENT);

        mockMcpServer(ENVIRONMENT);

        try (McpSyncClient mcpSyncClient = createMcpSyncClient(MCP_SERVER_SECRET_KEY, secretKey, null)) {
            McpSchema.InitializeResult initializeResult = mcpSyncClient.initialize();

            assertThat(initializeResult).isNotNull();
            assertThat(initializeResult.serverInfo()
                .name()).isEqualTo("automation-mcp-server");

            McpSchema.ListToolsResult listToolsResult = mcpSyncClient.listTools();

            assertThat(listToolsResult).isNotNull();
            assertThat(listToolsResult.tools()).isEmpty();
        }
    }

    @Test
    void testInitializeWithoutBearerTokenReturnsUnauthorizedWithEmptyBody() throws Exception {
        seedApiKey(PlatformType.AUTOMATION, ENVIRONMENT);

        mockMcpServer(ENVIRONMENT);

        HttpResponse<String> httpResponse = postInitialize(MCP_SERVER_SECRET_KEY, null, null);

        assertThat(httpResponse.statusCode()).isEqualTo(401);
        assertThat(httpResponse.body()).isEmpty();
    }

    @Test
    void testInitializeWithWrongTypeApiKeyIsRejected() throws Exception {
        String secretKey = seedApiKey(PlatformType.EMBEDDED, ENVIRONMENT);

        mockMcpServer(ENVIRONMENT);

        HttpResponse<String> httpResponse = postInitialize(MCP_SERVER_SECRET_KEY, secretKey, null);

        assertThat(httpResponse.statusCode()).isEqualTo(401);
    }

    @Test
    void testInitializeWithEnvironmentMismatchIsRejected() throws Exception {
        String secretKey = seedApiKey(PlatformType.AUTOMATION, Environment.STAGING);

        mockMcpServer(Environment.PRODUCTION);

        HttpResponse<String> httpResponse = postInitialize(MCP_SERVER_SECRET_KEY, secretKey, null);

        assertThat(httpResponse.statusCode()).isEqualTo(401);
    }

    @Test
    void testInitializeWithWrongPathSecretIsRejected() throws Exception {
        String secretKey = seedApiKey(PlatformType.AUTOMATION, ENVIRONMENT);

        when(mcpServerService.getMcpServer(WRONG_MCP_SERVER_SECRET_KEY)).thenThrow(new IllegalArgumentException());

        HttpResponse<String> httpResponse = postInitialize(WRONG_MCP_SERVER_SECRET_KEY, secretKey, null);

        assertThat(httpResponse.statusCode()).isEqualTo(401);
    }

    @Test
    void testInitializeWithoutBearerTokenWhenAuthenticationNotRequiredSucceeds() {
        mockMcpServer(ENVIRONMENT, false);

        try (McpSyncClient mcpSyncClient = createMcpSyncClient(MCP_SERVER_SECRET_KEY, null, null)) {
            McpSchema.InitializeResult initializeResult = mcpSyncClient.initialize();

            assertThat(initializeResult).isNotNull();
            assertThat(initializeResult.serverInfo()
                .name()).isEqualTo("automation-mcp-server");

            McpSchema.ListToolsResult listToolsResult = mcpSyncClient.listTools();

            assertThat(listToolsResult).isNotNull();
            assertThat(listToolsResult.tools()).isEmpty();
        }
    }

    @Test
    void testTokenIgnoredWhenAuthenticationNotRequired() throws Exception {
        String secretKey = seedApiKey(PlatformType.EMBEDDED, ENVIRONMENT);

        mockMcpServer(ENVIRONMENT, false);

        HttpResponse<String> httpResponse = postInitialize(MCP_SERVER_SECRET_KEY, secretKey, null);

        assertThat(httpResponse.statusCode()).isEqualTo(200);
    }

    @Test
    void testToolCallsAreChargedToTheTenantOnceAndRefusedAboveTheLimit() throws Exception {
        String secretKey = seedApiKey(PlatformType.AUTOMATION, ENVIRONMENT);

        mockMcpServer(ENVIRONMENT);

        when(rateLimiter.tryConsume(eq("mcp:public"), any()))
            .thenReturn(RateLimitDecision.ALLOWED, RateLimitDecision.refused(Duration.ofSeconds(7)));

        String sessionId = getSessionId(postInitialize(MCP_SERVER_SECRET_KEY, secretKey, null));

        verify(rateLimiter, never()).tryConsume(any(), any());

        HttpResponse<String> toolCallHttpResponse = postMessage(
            MCP_SERVER_SECRET_KEY, secretKey, sessionId, TOOL_CALL_REQUEST);

        assertThat(toolCallHttpResponse.statusCode()).isEqualTo(200);
        assertThat(toolCallHttpResponse.body()).contains("Unknown tool: missing");

        verify(rateLimiter, times(1)).tryConsume(any(), any());

        HttpResponse<String> refusedHttpResponse = postMessage(
            MCP_SERVER_SECRET_KEY, secretKey, sessionId, TOOL_CALL_REQUEST);

        assertThat(refusedHttpResponse.statusCode()).isEqualTo(429);
        assertThat(refusedHttpResponse.headers()
            .firstValue("Retry-After")).contains("7");

        verify(rateLimiter, times(2)).tryConsume("mcp:public", new RateLimitPolicy(1, 1));
    }

    @Test
    void testApprovalAnswerOfTheClientIsNotRefusedAboveTheLimit() {
        String secretKey = seedApiKey(PlatformType.AUTOMATION, ENVIRONMENT);

        mockMcpServer(ENVIRONMENT);

        FunctionToolCallback<Map<String, Object>, Map<String, Object>> toolCallback = FunctionToolCallback
            .builder(
                "runWorkflow",
                (Map<String, Object> arguments) -> Map.<String, Object>of("status", "approval_required", "jobId", 1L))
            .description("Runs a workflow")
            .inputType(new ParameterizedTypeReference<Map<String, Object>>() {})
            .build();

        when(mcpProjectService.getMcpServerMcpProjects(anyLong())).thenReturn(List.of(mock(McpProject.class)));
        when(mcpToolFacade.getFunctionToolCallbacks(any())).thenReturn(List.of(toolCallback));
        when(mcpToolFacade.isJobWorkflowExposedByMcpServer(anyLong(), anyLong())).thenReturn(true);
        when(mcpToolFacade.resolvePendingApprovalFormUrl(1L)).thenReturn(Optional.empty());
        when(mcpToolFacade.resolvePendingApprovalResumeToken(1L)).thenReturn(Optional.of("token"));
        when(mcpToolFacade.resolveApprovalAndAwait(eq("token"), any(), eq(1L))).thenReturn(Map.of("result", "done"));
        when(rateLimiter.tryConsume(any(), any()))
            .thenReturn(RateLimitDecision.ALLOWED, RateLimitDecision.refused(Duration.ofSeconds(7)));

        McpClient.SyncSpec syncSpec = McpClient.sync(createTransport(MCP_SERVER_SECRET_KEY, secretKey, null))
            .capabilities(
                McpSchema.ClientCapabilities.builder()
                    .elicitation(true, false)
                    .build())
            .elicitation(
                elicitRequest -> new McpSchema.ElicitResult(
                    McpSchema.ElicitResult.Action.ACCEPT, Map.of("approved", true)))
            .requestTimeout(Duration.ofSeconds(30));

        try (McpSyncClient mcpSyncClient = syncSpec.build()) {
            mcpSyncClient.initialize();

            McpSchema.CallToolResult callToolResult = mcpSyncClient.callTool(
                new McpSchema.CallToolRequest("runWorkflow", Map.of()));

            assertThat(callToolResult.content()
                .toString()).contains("done");
        }

        verify(mcpToolFacade).resolveApprovalAndAwait("token", Map.of("approved", true), 1L);
        verify(rateLimiter, times(1)).tryConsume(any(), any());
    }

    @Test
    void testRejectedToolCallsAreNotCharged() throws Exception {
        mockMcpServer(ENVIRONMENT);

        assertThat(postMessage(MCP_SERVER_SECRET_KEY, null, "session", TOOL_CALL_REQUEST).statusCode())
            .isEqualTo(401);
        assertThat(
            postMessage(
                MCP_SERVER_SECRET_KEY, String.valueOf(TenantKey.of()), "session", TOOL_CALL_REQUEST).statusCode())
                    .isEqualTo(401);

        verify(rateLimiter, never()).tryConsume(any(), any());
    }

    @Test
    void testToolCallsOfAServerWithoutAuthenticationAreLimitedPerTenant() throws Exception {
        mockMcpServer(ENVIRONMENT, false, OTHER_TENANT_MCP_SERVER_SECRET_KEY);

        when(rateLimiter.tryConsume(any(), any())).thenReturn(RateLimitDecision.refused(Duration.ofSeconds(7)));

        String sessionId = getSessionId(postInitialize(OTHER_TENANT_MCP_SERVER_SECRET_KEY, null, null));

        assertThat(
            postMessage(OTHER_TENANT_MCP_SERVER_SECRET_KEY, null, sessionId, TOOL_CALL_REQUEST).statusCode())
                .isEqualTo(429);

        verify(rateLimiter).tryConsume("mcp:tenantb", new RateLimitPolicy(1, 1));
    }

    private static String getSessionId(HttpResponse<String> httpResponse) {
        assertThat(httpResponse.statusCode()).isEqualTo(200);

        return httpResponse.headers()
            .firstValue("Mcp-Session-Id")
            .orElseThrow();
    }

    private void mockMcpServer(Environment environment) {
        mockMcpServer(environment, true);
    }

    private void mockMcpServer(Environment environment, boolean authenticationRequired) {
        mockMcpServer(environment, authenticationRequired, MCP_SERVER_SECRET_KEY);
    }

    private void mockMcpServer(Environment environment, boolean authenticationRequired, String secretKey) {
        McpServer mcpServer = mock(McpServer.class);

        when(mcpServer.getType()).thenReturn(PlatformType.AUTOMATION);
        when(mcpServer.getEnvironment()).thenReturn(environment);
        when(mcpServer.isAuthenticationRequired()).thenReturn(authenticationRequired);
        when(mcpServer.isEnabled()).thenReturn(true);
        when(mcpServerService.getMcpServer(secretKey)).thenReturn(mcpServer);
        when(mcpServerService.fetchMcpServer(secretKey)).thenReturn(Optional.of(mcpServer));
    }

    private String seedApiKey(PlatformType type, Environment environment) {
        String secretKey = String.valueOf(TenantKey.of());

        ApiKey apiKey = new ApiKey();

        apiKey.setName("test");
        apiKey.setSecretKey(secretKey);
        apiKey.setType(type);
        apiKey.setEnvironment(environment);
        apiKey.setUserId(USER_ID);

        apiKeyRepository.save(apiKey);

        return secretKey;
    }

    private McpSyncClient createMcpSyncClient(String pathSecret, String bearerSecret, String environmentHeader) {
        return McpClient.sync(createTransport(pathSecret, bearerSecret, environmentHeader))
            .requestTimeout(Duration.ofSeconds(30))
            .build();
    }

    private HttpClientStreamableHttpTransport createTransport(
        String pathSecret, String bearerSecret, String environmentHeader) {

        String baseUrl = "http://localhost:" + port;
        String endpoint = "/api/automation/" + pathSecret + "/mcp";

        return HttpClientStreamableHttpTransport.builder(baseUrl)
            .endpoint(endpoint)
            .httpRequestCustomizer((httpRequestBuilder, method, uri, body, transportContext) -> {
                if (bearerSecret != null) {
                    httpRequestBuilder.header("Authorization", "Bearer " + bearerSecret);
                }

                if (environmentHeader != null) {
                    httpRequestBuilder.header("X-ENVIRONMENT", environmentHeader);
                }
            })
            .build();
    }

    private HttpResponse<String> postInitialize(String pathSecret, String bearerSecret, String environmentHeader)
        throws Exception {

        String initializeRequest = """
            {"jsonrpc":"2.0","id":1,"method":"initialize","params":{"protocolVersion":"2024-11-05",\
            "capabilities":{},"clientInfo":{"name":"test-client","version":"1.0.0"}}}""";

        HttpRequest.Builder requestBuilder = HttpRequest.newBuilder()
            .uri(URI.create("http://localhost:" + port + "/api/automation/" + pathSecret + "/mcp"))
            .header("Content-Type", "application/json")
            .header("Accept", "application/json, text/event-stream")
            .POST(HttpRequest.BodyPublishers.ofString(initializeRequest));

        if (bearerSecret != null) {
            requestBuilder.header("Authorization", "Bearer " + bearerSecret);
        }

        if (environmentHeader != null) {
            requestBuilder.header("X-ENVIRONMENT", environmentHeader);
        }

        try (HttpClient httpClient = HttpClient.newHttpClient()) {
            return httpClient.send(requestBuilder.build(), HttpResponse.BodyHandlers.ofString());
        }
    }

    private HttpResponse<String> postMessage(
        String pathSecret, String bearerSecret, String sessionId, String message) throws Exception {

        HttpRequest.Builder requestBuilder = HttpRequest.newBuilder()
            .uri(URI.create("http://localhost:" + port + "/api/automation/" + pathSecret + "/mcp"))
            .header("Content-Type", "application/json")
            .header("Accept", "application/json, text/event-stream")
            .header("Mcp-Session-Id", sessionId)
            .POST(HttpRequest.BodyPublishers.ofString(message));

        if (bearerSecret != null) {
            requestBuilder.header("Authorization", "Bearer " + bearerSecret);
        }

        try (HttpClient httpClient = HttpClient.newHttpClient()) {
            return httpClient.send(requestBuilder.build(), HttpResponse.BodyHandlers.ofString());
        }
    }
}
