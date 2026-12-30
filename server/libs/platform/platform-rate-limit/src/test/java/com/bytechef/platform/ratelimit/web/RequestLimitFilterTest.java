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

package com.bytechef.platform.ratelimit.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.plan.domain.PlanLimits;
import com.bytechef.platform.ratelimit.LocalRateLimiter;
import com.bytechef.platform.ratelimit.RateLimitDecision;
import com.bytechef.platform.ratelimit.RequestLimitType;
import com.bytechef.platform.ratelimit.RequestLimiter;
import com.bytechef.platform.security.web.authentication.AbstractApiKeyAuthenticationToken;
import com.bytechef.platform.security.web.authentication.CredentialType;
import com.bytechef.platform.security.web.filter.ApiKeyAuthenticationFilter;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.context.SecurityContextImpl;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.web.DefaultSecurityFilterChain;
import org.springframework.security.web.FilterChainProxy;
import org.springframework.security.web.util.matcher.AnyRequestMatcher;
import org.springframework.util.StreamUtils;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class RequestLimitFilterTest {

    private static final List<String> MCP_PATHS = List.of(
        "/api/automation/secret/mcp", "/api/embedded/secret/mcp", "/api/management/secret/mcp", "/api/management/mcp");
    private static final String MCP_TOOL_CALL = """
        {"jsonrpc":"2.0","id":1,"method":"tools/call","params":{"name":"tool","arguments":{}}}""";
    private static final Authentication USER = new TestingAuthenticationToken("user", "password", "ROLE_USER");

    private final RequestLimiter requestLimiter = mock(RequestLimiter.class);

    @AfterEach
    void afterEach() {
        SecurityContextHolder.clearContext();
    }

    @ParameterizedTest
    @CsvSource({
        "GET, /api/automation/v1/projects, API", "POST, /api/embedded/v1/integrations, API",
        "DELETE, /api/platform/v1/connections/1, API", "GET, /api/automation/v12, API",
        "POST, /api/embedded/v1/tools/mcp, API", "GET, /api/o/collection/endpoint, SYNC",
        "POST, /api/o/collection/endpoint, SYNC", "POST, /api/automation/secret/mcp, MCP",
        "POST, /api/embedded/secret/mcp, MCP", "POST, /api/management/secret/mcp, MCP",
        "POST, /api/management/mcp, MCP", "POST, /api/automation/a2a/secret, A2A"
    })
    void testLimitedPaths(String method, String path, RequestLimitType requestLimitType) throws Exception {
        when(requestLimiter.tryConsume(any())).thenReturn(RateLimitDecision.refused(Duration.ofMillis(1500)));

        MockHttpServletResponse mockHttpServletResponse = filter(method, path, USER);

        verify(requestLimiter).tryConsume(requestLimitType);

        assertThat(mockHttpServletResponse.getStatus()).isEqualTo(429);
        assertThat(mockHttpServletResponse.getHeader("Retry-After")).isEqualTo("2");
        assertThat(mockHttpServletResponse.getContentType()).isEqualTo("application/problem+json");
        assertThat(mockHttpServletResponse.getContentAsString())
            .contains("\"status\":429", "Request limit reached. Try again in 2 seconds.");
    }

    @ParameterizedTest
    @CsvSource({
        "GET, /api/automation/internal/projects", "POST, /api/embedded/internal/integrations",
        "POST, /api/platform/internal/connections", "POST, /graphql", "POST, /api/authentication",
        "GET, /api/account", "POST, /api/billing/webhook", "GET, /api/automation/asset-files/public/token",
        "POST, /webhooks/id", "POST, /webhooks/id/sse", "POST, /approvals/id", "GET, /job/resume/id",
        "GET, /actuator/health", "GET, /index.html", "GET, /api/automation/secret/mcp",
        "GET, /api/automation/a2a/secret/.well-known/agent-card.json", "POST, /scim/v2/Users",
        "GET, /api/automation/v1x/projects"
    })
    void testUnlimitedPaths(String method, String path) throws Exception {
        assertThat(filter(method, path, USER).getStatus()).isEqualTo(200);

        verifyNoInteractions(requestLimiter);
    }

    @Test
    void testUnauthenticatedRequestsAreNotCharged() throws Exception {
        Authentication anonymousAuthentication = new AnonymousAuthenticationToken(
            "key", "anonymous", AuthorityUtils.createAuthorityList("ROLE_ANONYMOUS"));

        assertThat(filter("GET", "/api/automation/v1/projects", null).getStatus()).isEqualTo(200);
        assertThat(filter("GET", "/api/automation/v1/projects", anonymousAuthentication).getStatus()).isEqualTo(200);

        verifyNoInteractions(requestLimiter);
    }

    @Test
    void testRequestsAreChargedToTheTenantOfTheApiKey() throws Exception {
        RequestLimiter tenantRequestLimiter = new RequestLimiter(
            tenantId -> new PlanLimits(1, null, null, null, null, 1, null), new LocalRateLimiter(),
            new StaticListableBeanFactory().getBeanProvider(MeterRegistry.class));

        assertThat(filterWithApiKey(tenantRequestLimiter, "tenant1").getStatus()).isEqualTo(200);
        assertThat(filterWithApiKey(tenantRequestLimiter, "tenant1").getStatus()).isEqualTo(429);
        assertThat(filterWithApiKey(tenantRequestLimiter, "tenant2").getStatus()).isEqualTo(200);
    }

    @Test
    void testARefusedConnectedUserDoesNotUseTheBudgetOfTheTenant() throws Exception {
        RequestLimiter connectedUserRequestLimiter = createRequestLimiter(
            new PlanLimits(3, null, 1, null, null, 1, null));

        assertThat(filterApiRequest(connectedUserRequestLimiter, 1L)).isEqualTo(200);
        assertThat(filterApiRequest(connectedUserRequestLimiter, 1L)).isEqualTo(429);
        assertThat(filterApiRequest(connectedUserRequestLimiter, 1L)).isEqualTo(429);
        assertThat(filterApiRequest(connectedUserRequestLimiter, 2L)).isEqualTo(200);
        assertThat(filterApiRequest(connectedUserRequestLimiter, 3L)).isEqualTo(200);
        assertThat(filterApiRequest(connectedUserRequestLimiter, 4L)).isEqualTo(429);
    }

    @Test
    void testRequestsWithoutAConnectedUserOnlyCountForTheTenant() throws Exception {
        RequestLimiter connectedUserRequestLimiter = createRequestLimiter(
            new PlanLimits(2, null, 1, null, null, 1, null));

        assertThat(filterApiRequest(connectedUserRequestLimiter, null)).isEqualTo(200);
        assertThat(filterApiRequest(connectedUserRequestLimiter, null)).isEqualTo(200);
        assertThat(filterApiRequest(connectedUserRequestLimiter, null)).isEqualTo(429);
    }

    @Test
    void testMcpToolCallsOfAConnectedUserAreLimitedWithoutATenantLimit() throws Exception {
        RequestLimiter connectedUserRequestLimiter = createRequestLimiter(
            new PlanLimits(null, null, 1, null, null, 1, null));

        String path = "/api/embedded/secret/mcp";
        String toolList = "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tools/list\"}";

        assertThat(filterConnectedUser(connectedUserRequestLimiter, 1L, path, toolList)).isEqualTo(200);
        assertThat(filterConnectedUser(connectedUserRequestLimiter, 1L, path, MCP_TOOL_CALL)).isEqualTo(200);
        assertThat(filterConnectedUser(connectedUserRequestLimiter, 1L, path, MCP_TOOL_CALL)).isEqualTo(429);
        assertThat(filterConnectedUser(connectedUserRequestLimiter, 1L, path, toolList)).isEqualTo(200);
        assertThat(filterConnectedUser(connectedUserRequestLimiter, 2L, path, MCP_TOOL_CALL)).isEqualTo(200);
    }

    @Test
    void testRequestsWithARejectedApiKeyAreNotCharged() throws Exception {
        assertThat(filterWithApiKey(requestLimiter, "invalid").getStatus()).isEqualTo(401);

        verifyNoInteractions(requestLimiter);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "{\"jsonrpc\":\"2.0\",\"id\":\"1\",\"result\":{\"action\":\"accept\",\"content\":{\"approved\":true}}}",
        "{\"jsonrpc\":\"2.0\",\"id\":\"1\",\"error\":{\"code\":-32603,\"message\":\"declined\"}}",
        "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"initialize\",\"params\":{}}",
        "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tools/list\"}",
        "{\"jsonrpc\":\"2.0\",\"method\":\"notifications/initialized\"}"
    })
    void testMcpMessagesThatCallNoToolAreNotCharged(String body) throws Exception {
        when(requestLimiter.isLimited(RequestLimitType.MCP)).thenReturn(true);

        for (String path : MCP_PATHS) {
            MockFilterChain mockFilterChain = new MockFilterChain();

            MockHttpServletResponse mockHttpServletResponse = filterMcp(
                path, "application/json", body.getBytes(StandardCharsets.UTF_8), mockFilterChain);

            assertThat(mockHttpServletResponse.getStatus()).isEqualTo(200);
            assertThat(getForwardedBody(mockFilterChain)).isEqualTo(body.getBytes(StandardCharsets.UTF_8));
        }

        verify(requestLimiter, never()).tryConsume(any());
    }

    @ParameterizedTest
    @CsvSource({
        "application/json, UTF-8", "application/json;charset=UTF-16, UTF-16",
        "application/json;charset=IBM1047, IBM1047"
    })
    void testMcpToolCallsAreCharged(String contentType, String charsetName) throws Exception {
        byte[] body = MCP_TOOL_CALL.getBytes(Charset.forName(charsetName));

        when(requestLimiter.isLimited(RequestLimitType.MCP)).thenReturn(true);
        when(requestLimiter.tryConsume(RequestLimitType.MCP))
            .thenReturn(RateLimitDecision.ALLOWED, RateLimitDecision.refused(Duration.ofSeconds(3)));

        MockFilterChain mockFilterChain = new MockFilterChain();

        assertThat(filterMcp(MCP_PATHS.getFirst(), contentType, body, mockFilterChain).getStatus()).isEqualTo(200);
        assertThat(getForwardedBody(mockFilterChain)).isEqualTo(body);

        MockFilterChain refusedMockFilterChain = new MockFilterChain();

        assertThat(filterMcp(MCP_PATHS.getFirst(), contentType, body, refusedMockFilterChain).getStatus())
            .isEqualTo(429);
        assertThat(refusedMockFilterChain.getRequest()).isNull();

        verify(requestLimiter, times(2)).tryConsume(RequestLimitType.MCP);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "", "not json", "null", "[{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tools/call\"}]",
        "{\"method\":\"tools/list\",\"method\":\"tools/call\"}"
    })
    void testMcpMessagesThatHideTheirMethodAreCharged(String body) throws Exception {
        when(requestLimiter.isLimited(RequestLimitType.MCP)).thenReturn(true);
        when(requestLimiter.tryConsume(RequestLimitType.MCP)).thenReturn(RateLimitDecision.ALLOWED);

        filterMcp(
            MCP_PATHS.getFirst(), "application/json", body.getBytes(StandardCharsets.UTF_8), new MockFilterChain());

        verify(requestLimiter).tryConsume(RequestLimitType.MCP);
    }

    private static RequestLimiter createRequestLimiter(PlanLimits planLimits) {
        return new RequestLimiter(
            tenantId -> planLimits, new LocalRateLimiter(),
            new StaticListableBeanFactory().getBeanProvider(MeterRegistry.class));
    }

    private static int filterApiRequest(RequestLimiter requestLimiter, @Nullable Long connectedUserId)
        throws Exception {

        return filterConnectedUser(requestLimiter, connectedUserId, "/api/embedded/v1/integrations", "{}");
    }

    private static int filterConnectedUser(
        RequestLimiter requestLimiter, @Nullable Long connectedUserId, String path, String body) throws Exception {

        TestApiKeyAuthenticationToken testApiKeyAuthenticationToken = new TestApiKeyAuthenticationToken(
            new User("user", "", List.of()), connectedUserId);

        SecurityContextHolder.setContext(new SecurityContextImpl(testApiKeyAuthenticationToken));

        MockHttpServletRequest mockHttpServletRequest = new MockHttpServletRequest("POST", path);

        mockHttpServletRequest.setContent(body.getBytes(StandardCharsets.UTF_8));
        mockHttpServletRequest.setContentType("application/json");
        mockHttpServletRequest.setServletPath(path);

        MockHttpServletResponse mockHttpServletResponse = new MockHttpServletResponse();

        new RequestLimitFilter(requestLimiter).doFilter(
            mockHttpServletRequest, mockHttpServletResponse, new MockFilterChain());

        return mockHttpServletResponse.getStatus();
    }

    private MockHttpServletResponse filterMcp(
        String path, String contentType, byte[] body, MockFilterChain mockFilterChain) throws Exception {

        SecurityContextHolder.setContext(new SecurityContextImpl(USER));

        MockHttpServletRequest mockHttpServletRequest = new MockHttpServletRequest("POST", path);

        mockHttpServletRequest.setContent(body);
        mockHttpServletRequest.setContentType(contentType);
        mockHttpServletRequest.setServletPath(path);

        MockHttpServletResponse mockHttpServletResponse = new MockHttpServletResponse();

        new RequestLimitFilter(requestLimiter).doFilter(
            mockHttpServletRequest, mockHttpServletResponse, mockFilterChain);

        return mockHttpServletResponse;
    }

    private static byte[] getForwardedBody(MockFilterChain mockFilterChain) throws Exception {
        ServletRequest servletRequest = Objects.requireNonNull(mockFilterChain.getRequest());

        return StreamUtils.copyToByteArray(servletRequest.getInputStream());
    }

    private MockHttpServletResponse filter(String method, String path, Authentication authentication)
        throws Exception {

        SecurityContextHolder.setContext(new SecurityContextImpl(authentication));

        MockHttpServletRequest mockHttpServletRequest = new MockHttpServletRequest(method, path);

        mockHttpServletRequest.setServletPath(path);

        MockHttpServletResponse mockHttpServletResponse = new MockHttpServletResponse();

        new RequestLimitFilter(requestLimiter).doFilter(
            mockHttpServletRequest, mockHttpServletResponse, new MockFilterChain());

        return mockHttpServletResponse;
    }

    private static MockHttpServletResponse filterWithApiKey(RequestLimiter requestLimiter, String tenantId)
        throws Exception {

        Filter apiKeyAuthenticationFilter = new ApiKeyAuthenticationFilter(
            AnyRequestMatcher.INSTANCE, request -> new TestApiKeyAuthenticationToken(request.getHeader("tenant")),
            RequestLimitFilterTest::authenticate);

        FilterChainProxy filterChainProxy = new FilterChainProxy(
            List.of(new DefaultSecurityFilterChain(AnyRequestMatcher.INSTANCE, apiKeyAuthenticationFilter)));

        MockHttpServletRequest mockHttpServletRequest = new MockHttpServletRequest(
            "GET", "/api/automation/v1/projects");

        mockHttpServletRequest.addHeader("tenant", tenantId);
        mockHttpServletRequest.setServletPath("/api/automation/v1/projects");

        MockHttpServletResponse mockHttpServletResponse = new MockHttpServletResponse();

        FilterChain filterChain = new MockFilterChain(
            new HttpServlet() {

                @Override
                protected void doGet(HttpServletRequest request, HttpServletResponse response) {

                    response.setStatus(200);
                }
            }, filterChainProxy, new RequestLimitFilter(requestLimiter));

        filterChain.doFilter(mockHttpServletRequest, mockHttpServletResponse);

        return mockHttpServletResponse;
    }

    private static Authentication authenticate(Authentication authentication) {
        TestApiKeyAuthenticationToken testApiKeyAuthenticationToken = (TestApiKeyAuthenticationToken) authentication;

        if ("invalid".equals(testApiKeyAuthenticationToken.getTenantId())) {
            throw new BadCredentialsException("invalid");
        }

        return new TestApiKeyAuthenticationToken(new User("user", "", List.of()));
    }

    private static final class TestApiKeyAuthenticationToken extends AbstractApiKeyAuthenticationToken {

        private final @Nullable Long connectedUserId;

        private TestApiKeyAuthenticationToken(String tenantId) {
            super(0, tenantId);

            this.connectedUserId = null;
        }

        private TestApiKeyAuthenticationToken(User user) {
            this(user, null);
        }

        private TestApiKeyAuthenticationToken(User user, @Nullable Long connectedUserId) {
            super(user);

            this.connectedUserId = connectedUserId;
        }

        @Override
        public @Nullable Long getConnectedUserId() {
            return connectedUserId;
        }

        @Override
        public CredentialType getCredentialType() {
            return CredentialType.AUTOMATION_API_KEY;
        }

        @Override
        public @Nullable PlatformType getPlatformType() {
            return null;
        }
    }
}
