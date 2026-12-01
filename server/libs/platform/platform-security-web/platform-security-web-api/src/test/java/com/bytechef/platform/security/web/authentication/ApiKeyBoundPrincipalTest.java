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

package com.bytechef.platform.security.web.authentication;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.security.web.mcp.TestMcpApiKeyAuthentications;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * @author Ivica Cardic
 */
class ApiKeyBoundPrincipalTest {

    @AfterEach
    void afterEach() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void testFetchReturnsTheBindingOfAWorkspaceApiKey() {
        Authentication authentication = TestMcpApiKeyAuthentications.getWorkspaceApiKeyAuthentication(
            Environment.STAGING, 3L);

        assertThat(ApiKeyBoundPrincipal.fetch(authentication))
            .contains(new ApiKeyBoundPrincipal(Environment.STAGING, 3L));
    }

    @Test
    void testFetchReturnsTheBindingOfAnAuthenticationThatCarriesOne() {
        Authentication authentication = new BoundTestingAuthenticationToken(
            new ApiKeyBoundPrincipal(Environment.PRODUCTION, 4L));

        assertThat(ApiKeyBoundPrincipal.fetch(authentication))
            .contains(new ApiKeyBoundPrincipal(Environment.PRODUCTION, 4L));
    }

    @Test
    void testFetchReturnsNothingForAnotherPrincipal() {
        assertThat(ApiKeyBoundPrincipal.fetch(new TestingAuthenticationToken("user", null, List.of()))).isEmpty();
    }

    @Test
    void testFetchReturnsNothingWithoutAnAuthentication() {
        assertThat(ApiKeyBoundPrincipal.fetch(null)).isEmpty();
    }

    @Test
    void testFetchReturnsNothingForAnUnauthenticatedToken() {
        Authentication authentication = TestMcpApiKeyAuthentications.getWorkspaceApiKeyAuthentication(
            Environment.STAGING, 3L);

        authentication.setAuthenticated(false);

        assertThat(ApiKeyBoundPrincipal.fetch(authentication)).isEmpty();
    }

    @Test
    void testFetchCurrentReadsTheSecurityContext() {
        SecurityContext securityContext = SecurityContextHolder.getContext();

        securityContext.setAuthentication(
            TestMcpApiKeyAuthentications.getWorkspaceApiKeyAuthentication(Environment.PRODUCTION, 5L));

        assertThat(ApiKeyBoundPrincipal.fetchCurrent())
            .contains(new ApiKeyBoundPrincipal(Environment.PRODUCTION, 5L));
    }

    @Test
    void testAdmitsOnlyItsOwnWorkspace() {
        ApiKeyBoundPrincipal apiKeyBoundPrincipal = new ApiKeyBoundPrincipal(Environment.DEVELOPMENT, 3L);

        assertThat(apiKeyBoundPrincipal.admits(OptionalLong.of(3L))).isTrue();
        assertThat(apiKeyBoundPrincipal.admits(OptionalLong.of(4L))).isFalse();
        assertThat(apiKeyBoundPrincipal.admits(OptionalLong.empty())).isFalse();
    }

    @Test
    void testIsOutsideCurrentBindingForABoundApiKey() {
        SecurityContext securityContext = SecurityContextHolder.getContext();

        securityContext.setAuthentication(
            TestMcpApiKeyAuthentications.getWorkspaceApiKeyAuthentication(Environment.DEVELOPMENT, 3L));

        assertThat(ApiKeyBoundPrincipal.isOutsideCurrentBinding(3L)).isFalse();
        assertThat(ApiKeyBoundPrincipal.isOutsideCurrentBinding(4L)).isTrue();
        assertThat(ApiKeyBoundPrincipal.isOutsideCurrentBinding(OptionalLong::empty)).isTrue();
    }

    @Test
    void testIsOutsideCurrentBindingNeverResolvesTheWorkspaceForAnotherPrincipal() {
        SecurityContext securityContext = SecurityContextHolder.getContext();

        securityContext.setAuthentication(new TestingAuthenticationToken("user", null, List.of()));

        AtomicBoolean resolved = new AtomicBoolean();

        assertThat(ApiKeyBoundPrincipal.isOutsideCurrentBinding(() -> {
            resolved.set(true);

            return OptionalLong.empty();
        })).isFalse();
        assertThat(resolved).isFalse();
    }

    private static final class BoundTestingAuthenticationToken extends TestingAuthenticationToken
        implements ApiKeyBoundPrincipalSource {

        private final ApiKeyBoundPrincipal apiKeyBoundPrincipal;

        private BoundTestingAuthenticationToken(ApiKeyBoundPrincipal apiKeyBoundPrincipal) {
            super("user", null, List.of());

            this.apiKeyBoundPrincipal = apiKeyBoundPrincipal;

            setAuthenticated(true);
        }

        @Override
        public Optional<ApiKeyBoundPrincipal> fetchApiKeyBoundPrincipal() {
            return Optional.of(apiKeyBoundPrincipal);
        }
    }
}
