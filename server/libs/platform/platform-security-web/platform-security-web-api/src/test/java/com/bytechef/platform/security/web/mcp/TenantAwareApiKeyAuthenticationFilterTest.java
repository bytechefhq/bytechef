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

package com.bytechef.platform.security.web.mcp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.security.web.authentication.UnresolvedCredentialAuthenticationToken;
import com.bytechef.tenant.TenantContext;
import com.bytechef.tenant.domain.TenantKey;
import com.bytechef.tenant.exception.InactiveTenantException;
import jakarta.servlet.FilterChain;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.slf4j.LoggerFactory;
import org.springaicommunity.mcp.security.server.apikey.authentication.ApiKeyAuthenticationToken;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.AuthenticationEventPublisher;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.AuthenticationServiceException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.authentication.AuthenticationConverter;
import org.springframework.security.web.util.matcher.RegexRequestMatcher;

/**
 * @author Ivica Cardic
 */
class TenantAwareApiKeyAuthenticationFilterTest {

    private static final String PATH_TENANT_ID = "tenantb";
    private static final String MCP_SERVER_SECRET_KEY = String.valueOf(TenantKey.of(PATH_TENANT_ID));
    private static final String MCP_PATH = "/api/automation/%s/mcp".formatted(MCP_SERVER_SECRET_KEY);

    private final AuthenticationEventPublisher authenticationEventPublisher = mock(AuthenticationEventPublisher.class);
    private final AuthenticationManager authenticationManager = mock(AuthenticationManager.class);
    private final List<String> authenticationTenantIds = new ArrayList<>();
    private final List<String> chainTenantIds = new ArrayList<>();
    private final List<String> presentedApiKeys = new ArrayList<>();

    private final TenantAwareApiKeyAuthenticationFilter tenantAwareApiKeyAuthenticationFilter =
        new TenantAwareApiKeyAuthenticationFilter(
            RegexRequestMatcher.regexMatcher("^/api/automation/.+/mcp"),
            Pattern.compile("/api/automation/(.+)/mcp"), null, authenticationManager,
            new McpApiKeyAuthenticationConverter(() -> List.of(Environment.values()), "/api/automation/"));

    private final TenantAwareApiKeyAuthenticationFilter managementTenantAwareApiKeyAuthenticationFilter =
        new TenantAwareApiKeyAuthenticationFilter(
            RegexRequestMatcher.regexMatcher("^/api/management(/[^/]+)?/mcp$"),
            Pattern.compile("/api/management/([^/]+)/mcp"), "/api/management/mcp", authenticationManager,
            new McpApiKeyAuthenticationConverter(() -> List.of(Environment.values()), "/api/management/"));

    private final FilterChain recordingFilterChain =
        (request, response) -> chainTenantIds.add(TenantContext.getCurrentTenantId());

    @Test
    void testRequestWithoutBearerTokenIsDelegatedToAuthenticationManager() throws Exception {
        MockHttpServletRequest mockHttpServletRequest = getMcpRequest();

        when(authenticationManager.authenticate(any()))
            .thenThrow(new BadCredentialsException("Authentication required"));

        MockHttpServletResponse mockHttpServletResponse = new MockHttpServletResponse();

        tenantAwareApiKeyAuthenticationFilter.doFilter(
            mockHttpServletRequest, mockHttpServletResponse, new MockFilterChain());

        assertThat(mockHttpServletResponse.getStatus()).isEqualTo(401);
        verify(authenticationManager).authenticate(any());
    }

    @Test
    void testDisabledServerAnswersForbiddenWithServerDisabledBody() throws Exception {
        when(authenticationManager.authenticate(any()))
            .thenThrow(new McpServerDisabledException(McpServerDisabledException.MCP_SERVER_MESSAGE));

        MockHttpServletResponse mockHttpServletResponse = new MockHttpServletResponse();
        MockFilterChain mockFilterChain = new MockFilterChain();

        tenantAwareApiKeyAuthenticationFilter.doFilter(getMcpRequest(), mockHttpServletResponse, mockFilterChain);

        assertThat(mockHttpServletResponse.getStatus()).isEqualTo(403);
        assertThat(mockHttpServletResponse.getContentType()).startsWith("application/json");
        assertThat(mockHttpServletResponse.getContentAsString()).isEqualTo(
            "{\"error\":\"server_disabled\",\"message\":\"" + McpServerDisabledException.MCP_SERVER_MESSAGE + "\"}");
        assertThat(mockHttpServletResponse.getHeader("WWW-Authenticate")).isNull();
        assertThat(mockFilterChain.getRequest()).isNull();
    }

    @Test
    void testRequestWithoutBearerTokenRunsInsidePathTenant() throws Exception {
        recordAuthenticationAndAuthenticateAnonymously();

        MockHttpServletResponse mockHttpServletResponse = new MockHttpServletResponse();

        tenantAwareApiKeyAuthenticationFilter.doFilter(getMcpRequest(), mockHttpServletResponse, recordingFilterChain);

        assertThat(mockHttpServletResponse.getStatus()).isEqualTo(200);
        assertThat(authenticationTenantIds).containsExactly(PATH_TENANT_ID);
        assertThat(chainTenantIds).containsExactly(PATH_TENANT_ID);
        assertThat(presentedApiKeys).containsExactly((String) null);
    }

    @Test
    void testSameTenantApiKeyIsPresentedInsidePathTenant() throws Exception {
        String apiKey = String.valueOf(TenantKey.of(PATH_TENANT_ID));

        recordAuthenticationAndAuthenticateAnonymously();

        MockHttpServletRequest mockHttpServletRequest = getMcpRequest();

        mockHttpServletRequest.addHeader("Authorization", "Bearer " + apiKey);

        tenantAwareApiKeyAuthenticationFilter.doFilter(
            mockHttpServletRequest, new MockHttpServletResponse(), recordingFilterChain);

        assertThat(authenticationTenantIds).containsExactly(PATH_TENANT_ID);
        assertThat(chainTenantIds).containsExactly(PATH_TENANT_ID);
        assertThat(presentedApiKeys).containsExactly(apiKey);
    }

    @Test
    void testCrossTenantApiKeyIsIgnoredAndPathTenantUsedWhenAuthenticationIsNotRequired() throws Exception {
        recordAuthenticationAndAuthenticateAnonymously();

        MockHttpServletRequest mockHttpServletRequest = getMcpRequest();

        mockHttpServletRequest.addHeader("Authorization", "Bearer " + TenantKey.of("tenanta"));

        MockHttpServletResponse mockHttpServletResponse = new MockHttpServletResponse();

        tenantAwareApiKeyAuthenticationFilter.doFilter(
            mockHttpServletRequest, mockHttpServletResponse, recordingFilterChain);

        assertThat(mockHttpServletResponse.getStatus()).isEqualTo(200);
        assertThat(authenticationTenantIds).containsExactly(PATH_TENANT_ID);
        assertThat(chainTenantIds).containsExactly(PATH_TENANT_ID);
        assertThat(presentedApiKeys).containsExactly((String) null);
    }

    @Test
    void testCrossTenantApiKeyIsRejectedWhenAuthenticationIsRequired() throws Exception {
        when(authenticationManager.authenticate(any())).thenAnswer(invocation -> {
            McpApiKeyCredentials mcpApiKeyCredentials = getCredentials(invocation.getArgument(0));

            if (mcpApiKeyCredentials.getSecret() == null) {
                throw new BadCredentialsException("Authorization token does not exist");
            }

            return McpAnonymousAuthenticationToken.of("mcp-anonymous:test:1");
        });

        MockHttpServletRequest mockHttpServletRequest = getMcpRequest();

        mockHttpServletRequest.addHeader("Authorization", "Bearer " + TenantKey.of("tenanta"));

        MockHttpServletResponse mockHttpServletResponse = new MockHttpServletResponse();

        tenantAwareApiKeyAuthenticationFilter.doFilter(
            mockHttpServletRequest, mockHttpServletResponse, recordingFilterChain);

        assertThat(mockHttpServletResponse.getStatus()).isEqualTo(401);
        assertThat(chainTenantIds).isEmpty();
    }

    @Test
    void testUnparseablePathSecretIsRejected() throws Exception {
        MockHttpServletRequest mockHttpServletRequest = new MockHttpServletRequest(
            "POST", "/api/automation/server-secret/mcp");

        mockHttpServletRequest.setServletPath("/api/automation/server-secret/mcp");
        mockHttpServletRequest.addHeader("Authorization", "Bearer " + TenantKey.of(PATH_TENANT_ID));

        MockHttpServletResponse mockHttpServletResponse = new MockHttpServletResponse();

        tenantAwareApiKeyAuthenticationFilter.doFilter(
            mockHttpServletRequest, mockHttpServletResponse, recordingFilterChain);

        assertThat(mockHttpServletResponse.getStatus()).isEqualTo(401);
        assertThat(chainTenantIds).isEmpty();
        verifyNoInteractions(authenticationManager);
    }

    @Test
    void testPathSecretWithMalformedTenantIdIsRejected() throws Exception {
        String path = "/api/automation/%s/mcp".formatted(TenantKey.of("bad;tenant"));

        MockHttpServletRequest mockHttpServletRequest = new MockHttpServletRequest("POST", path);

        mockHttpServletRequest.setServletPath(path);

        MockHttpServletResponse mockHttpServletResponse = new MockHttpServletResponse();

        tenantAwareApiKeyAuthenticationFilter.doFilter(
            mockHttpServletRequest, mockHttpServletResponse, recordingFilterChain);

        assertThat(mockHttpServletResponse.getStatus()).isEqualTo(401);
        assertThat(chainTenantIds).isEmpty();
        verifyNoInteractions(authenticationManager);
    }

    @Test
    void testTenantlessBearerWithMalformedTenantIdNeverEntersThatTenant() throws Exception {
        MockHttpServletRequest mockHttpServletRequest = new MockHttpServletRequest("POST", "/api/management/mcp");

        mockHttpServletRequest.setServletPath("/api/management/mcp");
        mockHttpServletRequest.addHeader("Authorization", "Bearer " + TenantKey.of("bad;tenant"));

        managementTenantAwareApiKeyAuthenticationFilter.doFilter(
            mockHttpServletRequest, new MockHttpServletResponse(), recordingFilterChain);

        assertThat(chainTenantIds).doesNotContain("bad;tenant");
        verifyNoInteractions(authenticationManager);
    }

    @Test
    void testRequestWithNonApiKeyBearerFallsThrough() throws Exception {
        MockHttpServletRequest mockHttpServletRequest = getMcpRequest();

        mockHttpServletRequest.addHeader("Authorization", "Bearer not-a-tenant-key");

        MockHttpServletResponse mockHttpServletResponse = new MockHttpServletResponse();
        MockFilterChain mockFilterChain = new MockFilterChain();

        tenantAwareApiKeyAuthenticationFilter.doFilter(
            mockHttpServletRequest, mockHttpServletResponse, mockFilterChain);

        assertThat(mockHttpServletResponse.getStatus()).isEqualTo(200);
        assertThat(mockFilterChain.getRequest()).isNotNull();
        verifyNoInteractions(authenticationManager);
    }

    @Test
    void testTenantlessPathRunsInsideApiKeyTenant() throws Exception {
        String apiKey = String.valueOf(TenantKey.of(PATH_TENANT_ID));

        MockHttpServletRequest mockHttpServletRequest = getCanonicalManagementRequest();

        mockHttpServletRequest.addHeader("Authorization", "Bearer " + apiKey);

        List<String> mcpServerSecretKeys = new ArrayList<>();

        when(authenticationManager.authenticate(any())).thenAnswer(invocation -> {
            McpApiKeyCredentials mcpApiKeyCredentials = getCredentials(invocation.getArgument(0));

            authenticationTenantIds.add(TenantContext.getCurrentTenantId());
            mcpServerSecretKeys.add(mcpApiKeyCredentials.getMcpServerSecretKey());
            presentedApiKeys.add(mcpApiKeyCredentials.getSecret());

            return McpAnonymousAuthenticationToken.of("mcp-anonymous:test:1");
        });

        managementTenantAwareApiKeyAuthenticationFilter.doFilter(
            mockHttpServletRequest, new MockHttpServletResponse(), recordingFilterChain);

        assertThat(authenticationTenantIds).containsExactly(PATH_TENANT_ID);
        assertThat(chainTenantIds).containsExactly(PATH_TENANT_ID);
        assertThat(presentedApiKeys).containsExactly(apiKey);
        assertThat(mcpServerSecretKeys).containsExactly((String) null);
    }

    @Test
    void testTenantlessPathWithoutBearerTokenIsRejected() throws Exception {
        MockHttpServletResponse mockHttpServletResponse = new MockHttpServletResponse();

        managementTenantAwareApiKeyAuthenticationFilter.doFilter(
            getCanonicalManagementRequest(), mockHttpServletResponse, recordingFilterChain);

        assertThat(mockHttpServletResponse.getStatus()).isEqualTo(401);
        assertThat(chainTenantIds).isEmpty();
        verifyNoInteractions(authenticationManager);
    }

    @Test
    void testTenantlessPathWithNonApiKeyBearerFallsThrough() throws Exception {
        MockHttpServletRequest mockHttpServletRequest = getCanonicalManagementRequest();

        mockHttpServletRequest.addHeader("Authorization", "Bearer not-a-tenant-key");

        MockFilterChain mockFilterChain = new MockFilterChain();

        managementTenantAwareApiKeyAuthenticationFilter.doFilter(
            mockHttpServletRequest, new MockHttpServletResponse(), mockFilterChain);

        assertThat(mockFilterChain.getRequest()).isNotNull();
        verifyNoInteractions(authenticationManager);
    }

    @Test
    void testUnanchoredMatcherWithQueryIsNotTreatedAsTenantlessPath() throws Exception {
        MockHttpServletRequest mockHttpServletRequest = new MockHttpServletRequest("POST", "/api/automation/mcp");

        mockHttpServletRequest.setServletPath("/api/automation/mcp");
        mockHttpServletRequest.setQueryString("a=/x/mcp");
        mockHttpServletRequest.addHeader("Authorization", "Bearer " + TenantKey.of(PATH_TENANT_ID));

        MockHttpServletResponse mockHttpServletResponse = new MockHttpServletResponse();

        tenantAwareApiKeyAuthenticationFilter.doFilter(
            mockHttpServletRequest, mockHttpServletResponse, recordingFilterChain);

        assertThat(mockHttpServletResponse.getStatus()).isEqualTo(401);
        assertThat(chainTenantIds).isEmpty();
        verifyNoInteractions(authenticationManager);
    }

    @Test
    void testManagementSecretPathIsNotTreatedAsTenantless() throws Exception {
        MockHttpServletRequest mockHttpServletRequest = new MockHttpServletRequest(
            "POST", "/api/management/not-a-key/mcp");

        mockHttpServletRequest.setServletPath("/api/management/not-a-key/mcp");
        mockHttpServletRequest.addHeader("Authorization", "Bearer " + TenantKey.of(PATH_TENANT_ID));

        MockHttpServletResponse mockHttpServletResponse = new MockHttpServletResponse();

        managementTenantAwareApiKeyAuthenticationFilter.doFilter(
            mockHttpServletRequest, mockHttpServletResponse, recordingFilterChain);

        assertThat(mockHttpServletResponse.getStatus()).isEqualTo(401);
        assertThat(chainTenantIds).isEmpty();
        verifyNoInteractions(authenticationManager);
    }

    @Test
    void testNonMatchingRequestPassesThrough() throws Exception {
        MockHttpServletRequest mockHttpServletRequest = new MockHttpServletRequest("GET", "/api/other");

        mockHttpServletRequest.setServletPath("/api/other");

        MockHttpServletResponse mockHttpServletResponse = new MockHttpServletResponse();

        tenantAwareApiKeyAuthenticationFilter.doFilter(
            mockHttpServletRequest, mockHttpServletResponse, new MockFilterChain());

        assertThat(mockHttpServletResponse.getStatus()).isEqualTo(200);
        verifyNoInteractions(authenticationManager);
    }

    @Test
    void testRejectedPathSecretIsPublishedAsAFailure() throws Exception {
        TenantAwareApiKeyAuthenticationFilter publishingFilter = createPublishingFilter(
            new McpApiKeyAuthenticationConverter(() -> List.of(Environment.values()), "/api/automation/"));

        MockHttpServletRequest mockHttpServletRequest = new MockHttpServletRequest(
            "POST", "/api/automation/server-secret/mcp");

        mockHttpServletRequest.setServletPath("/api/automation/server-secret/mcp");

        MockHttpServletResponse mockHttpServletResponse = new MockHttpServletResponse();

        publishingFilter.doFilter(mockHttpServletRequest, mockHttpServletResponse, recordingFilterChain);

        ArgumentCaptor<Authentication> authenticationCaptor = ArgumentCaptor.forClass(Authentication.class);

        verify(authenticationEventPublisher).publishAuthenticationFailure(
            any(BadCredentialsException.class), authenticationCaptor.capture());

        Authentication authentication = authenticationCaptor.getValue();

        assertThat(authentication.getName()).isEqualTo(UnresolvedCredentialAuthenticationToken.PRINCIPAL);
        assertThat(mockHttpServletResponse.getStatus()).isEqualTo(401);
        verifyNoInteractions(authenticationManager);
    }

    @Test
    void testUnreadableApiKeyIsPublishedAsAFailureInsidePathTenant() throws Exception {
        BadCredentialsException badCredentialsException = new BadCredentialsException("Malformed API key");
        List<String> publishedTenantIds = new ArrayList<>();

        TenantAwareApiKeyAuthenticationFilter publishingFilter = createPublishingFilter(httpServletRequest -> {
            throw badCredentialsException;
        });

        doAnswer(invocation -> publishedTenantIds.add(TenantContext.getCurrentTenantId()))
            .when(authenticationEventPublisher)
            .publishAuthenticationFailure(any(), any());

        MockHttpServletResponse mockHttpServletResponse = new MockHttpServletResponse();

        publishingFilter.doFilter(getMcpRequest(), mockHttpServletResponse, recordingFilterChain);

        verify(authenticationEventPublisher).publishAuthenticationFailure(eq(badCredentialsException), any());

        assertThat(publishedTenantIds).containsExactly(PATH_TENANT_ID);
        assertThat(mockHttpServletResponse.getStatus()).isEqualTo(401);
        verifyNoInteractions(authenticationManager);
    }

    @Test
    void testAnonymousTenantlessRequestIsChallengedWithoutPublishingAFailure() throws Exception {
        TenantAwareApiKeyAuthenticationFilter publishingFilter = new TenantAwareApiKeyAuthenticationFilter(
            RegexRequestMatcher.regexMatcher("^/api/management(/[^/]+)?/mcp$"),
            Pattern.compile("/api/management/([^/]+)/mcp"), "/api/management/mcp", authenticationManager,
            new McpApiKeyAuthenticationConverter(() -> List.of(Environment.values()), "/api/management/"),
            authenticationEventPublisher);

        MockHttpServletResponse mockHttpServletResponse = new MockHttpServletResponse();

        publishingFilter.doFilter(getCanonicalManagementRequest(), mockHttpServletResponse, recordingFilterChain);

        assertThat(mockHttpServletResponse.getStatus()).isEqualTo(401);
        assertThat(chainTenantIds).isEmpty();
        verifyNoInteractions(authenticationEventPublisher, authenticationManager);
    }

    @Test
    void testRejectionByTheAuthenticationManagerIsNotPublishedTwice() throws Exception {
        TenantAwareApiKeyAuthenticationFilter publishingFilter = createPublishingFilter(
            new McpApiKeyAuthenticationConverter(() -> List.of(Environment.values()), "/api/automation/"));

        when(authenticationManager.authenticate(any())).thenThrow(new BadCredentialsException("Invalid API key"));

        MockHttpServletRequest mockHttpServletRequest = getMcpRequest();

        mockHttpServletRequest.addHeader("Authorization", "Bearer " + TenantKey.of(PATH_TENANT_ID));

        MockHttpServletResponse mockHttpServletResponse = new MockHttpServletResponse();

        publishingFilter.doFilter(mockHttpServletRequest, mockHttpServletResponse, recordingFilterChain);

        assertThat(mockHttpServletResponse.getStatus()).isEqualTo(401);
        verify(authenticationEventPublisher, never()).publishAuthenticationFailure(
            any(AuthenticationException.class), any());
    }

    @Test
    void testCrossTenantApiKeyIsPublishedAsAFailureInsidePathTenant() throws Exception {
        List<String> publishedTenantIds = new ArrayList<>();

        TenantAwareApiKeyAuthenticationFilter publishingFilter = createPublishingFilter(
            new McpApiKeyAuthenticationConverter(() -> List.of(Environment.values()), "/api/automation/"));

        recordAuthenticationAndAuthenticateAnonymously();

        doAnswer(invocation -> publishedTenantIds.add(TenantContext.getCurrentTenantId()))
            .when(authenticationEventPublisher)
            .publishAuthenticationFailure(any(), any());

        MockHttpServletRequest mockHttpServletRequest = getMcpRequest();

        mockHttpServletRequest.addHeader("Authorization", "Bearer " + TenantKey.of("tenanta"));

        MockHttpServletResponse mockHttpServletResponse = new MockHttpServletResponse();

        publishingFilter.doFilter(mockHttpServletRequest, mockHttpServletResponse, recordingFilterChain);

        ArgumentCaptor<Authentication> authenticationCaptor = ArgumentCaptor.forClass(Authentication.class);

        verify(authenticationEventPublisher).publishAuthenticationFailure(
            any(BadCredentialsException.class), authenticationCaptor.capture());

        Authentication authentication = authenticationCaptor.getValue();

        assertThat(authentication.getName()).isEqualTo(UnresolvedCredentialAuthenticationToken.PRINCIPAL);
        assertThat(publishedTenantIds).containsExactly(PATH_TENANT_ID);
        assertThat(presentedApiKeys).containsExactly((String) null);
        assertThat(mockHttpServletResponse.getStatus()).isEqualTo(200);
    }

    @Test
    void testCrossTenantApiKeyRejectedByTheAuthenticationManagerIsNotPublishedByTheFilter() throws Exception {
        TenantAwareApiKeyAuthenticationFilter publishingFilter = createPublishingFilter(
            new McpApiKeyAuthenticationConverter(() -> List.of(Environment.values()), "/api/automation/"));

        when(authenticationManager.authenticate(any()))
            .thenThrow(new BadCredentialsException("Authorization token does not exist"));

        MockHttpServletRequest mockHttpServletRequest = getMcpRequest();

        mockHttpServletRequest.addHeader("Authorization", "Bearer " + TenantKey.of("tenanta"));

        MockHttpServletResponse mockHttpServletResponse = new MockHttpServletResponse();

        publishingFilter.doFilter(mockHttpServletRequest, mockHttpServletResponse, recordingFilterChain);

        assertThat(mockHttpServletResponse.getStatus()).isEqualTo(401);
        verify(authenticationEventPublisher, never()).publishAuthenticationFailure(
            any(AuthenticationException.class), any());
    }

    @Test
    void testFailedAuthenticationAnswersServiceUnavailableAndIsPublished() throws Exception {
        List<String> publishedTenantIds = new ArrayList<>();

        TenantAwareApiKeyAuthenticationFilter publishingFilter = createPublishingFilter(
            new McpApiKeyAuthenticationConverter(() -> List.of(Environment.values()), "/api/automation/"));

        when(authenticationManager.authenticate(any())).thenThrow(new IllegalStateException("Database unavailable"));

        doAnswer(invocation -> publishedTenantIds.add(TenantContext.getCurrentTenantId()))
            .when(authenticationEventPublisher)
            .publishAuthenticationFailure(any(), any());

        MockHttpServletRequest mockHttpServletRequest = getMcpRequest();

        mockHttpServletRequest.addHeader("Authorization", "Bearer " + TenantKey.of(PATH_TENANT_ID));

        MockHttpServletResponse mockHttpServletResponse = new MockHttpServletResponse();

        publishingFilter.doFilter(mockHttpServletRequest, mockHttpServletResponse, recordingFilterChain);

        verify(authenticationEventPublisher).publishAuthenticationFailure(
            any(AuthenticationServiceException.class), any(UnresolvedCredentialAuthenticationToken.class));

        assertThat(publishedTenantIds).containsExactly(PATH_TENANT_ID);
        assertThat(mockHttpServletResponse.getStatus()).isEqualTo(503);
        assertThat(chainTenantIds).isEmpty();
    }

    @Test
    void testRefusalOfAnInactiveTenantIsPassedOn() {
        TenantAwareApiKeyAuthenticationFilter publishingFilter = createPublishingFilter(httpServletRequest -> {
            throw new InactiveTenantException(PATH_TENANT_ID);
        });

        assertThatThrownBy(
            () -> publishingFilter.doFilter(getMcpRequest(), new MockHttpServletResponse(), recordingFilterChain))
                .matches(InactiveTenantException::isCauseOf);
        assertThat(chainTenantIds).isEmpty();
        verifyNoInteractions(authenticationEventPublisher);
    }

    @Test
    void testFailedConversionAnswersServiceUnavailableAndIsPublished() throws Exception {
        TenantAwareApiKeyAuthenticationFilter publishingFilter = createPublishingFilter(httpServletRequest -> {
            throw new IllegalStateException("Database unavailable");
        });

        MockHttpServletResponse mockHttpServletResponse = new MockHttpServletResponse();

        publishingFilter.doFilter(getMcpRequest(), mockHttpServletResponse, recordingFilterChain);

        verify(authenticationEventPublisher).publishAuthenticationFailure(
            any(AuthenticationServiceException.class), any(UnresolvedCredentialAuthenticationToken.class));

        assertThat(mockHttpServletResponse.getStatus()).isEqualTo(503);
        assertThat(chainTenantIds).isEmpty();
        verifyNoInteractions(authenticationManager);
    }

    @Test
    void testFailedAuthenticationIsLoggedWithoutTheMcpServerSecretKey() throws Exception {
        TenantAwareApiKeyAuthenticationFilter publishingFilter = createPublishingFilter(httpServletRequest -> {
            throw new IllegalStateException("Database unavailable");
        });

        Logger logger = (Logger) LoggerFactory.getLogger(TenantAwareApiKeyAuthenticationFilter.class);
        ListAppender<ILoggingEvent> listAppender = new ListAppender<>();

        listAppender.start();

        logger.addAppender(listAppender);

        try {
            publishingFilter.doFilter(getMcpRequest(), new MockHttpServletResponse(), recordingFilterChain);
        } finally {
            logger.detachAppender(listAppender);
        }

        assertThat(listAppender.list)
            .isNotEmpty()
            .extracting(ILoggingEvent::getFormattedMessage)
            .noneMatch(formattedMessage -> formattedMessage.contains(MCP_SERVER_SECRET_KEY));
    }

    private TenantAwareApiKeyAuthenticationFilter createPublishingFilter(
        AuthenticationConverter authenticationConverter) {

        return new TenantAwareApiKeyAuthenticationFilter(
            RegexRequestMatcher.regexMatcher("^/api/automation/.+/mcp"),
            Pattern.compile("/api/automation/(.+)/mcp"), null, authenticationManager, authenticationConverter,
            authenticationEventPublisher);
    }

    private static McpApiKeyCredentials getCredentials(ApiKeyAuthenticationToken apiKeyAuthenticationToken) {
        return (McpApiKeyCredentials) apiKeyAuthenticationToken.getCredentials();
    }

    private static MockHttpServletRequest getCanonicalManagementRequest() {
        MockHttpServletRequest mockHttpServletRequest = new MockHttpServletRequest("POST", "/api/management/mcp");

        mockHttpServletRequest.setServletPath("/api/management/mcp");

        return mockHttpServletRequest;
    }

    private static MockHttpServletRequest getMcpRequest() {
        MockHttpServletRequest mockHttpServletRequest = new MockHttpServletRequest("POST", MCP_PATH);

        mockHttpServletRequest.setServletPath(MCP_PATH);

        return mockHttpServletRequest;
    }

    private void recordAuthenticationAndAuthenticateAnonymously() {
        when(authenticationManager.authenticate(any())).thenAnswer(invocation -> {
            McpApiKeyCredentials mcpApiKeyCredentials = getCredentials(invocation.getArgument(0));

            authenticationTenantIds.add(TenantContext.getCurrentTenantId());
            presentedApiKeys.add(mcpApiKeyCredentials.getSecret());

            return McpAnonymousAuthenticationToken.of("mcp-anonymous:test:1");
        });
    }
}
