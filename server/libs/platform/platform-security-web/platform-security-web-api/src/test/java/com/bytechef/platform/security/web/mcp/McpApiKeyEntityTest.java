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
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.platform.security.web.authentication.ApiKeyBoundPrincipal;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.springaicommunity.mcp.security.server.apikey.ApiKey;
import org.springaicommunity.mcp.security.server.apikey.ApiKeyEntity;
import org.springaicommunity.mcp.security.server.apikey.ApiKeyEntityRepository;
import org.springaicommunity.mcp.security.server.apikey.authentication.ApiKeyAuthenticationProvider;
import org.springaicommunity.mcp.security.server.apikey.authentication.ApiKeyAuthenticationToken;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

/**
 * @author Ivica Cardic
 */
class McpApiKeyEntityTest {

    private static final String SECRET_KEY = "bytechef_sk_smoke_test";

    private final ApiKeyEntityRepository<StubApiKeyEntity> apiKeyEntityRepository =
        keyId -> SECRET_KEY.equals(keyId) ? new StubApiKeyEntity(SECRET_KEY, "{noop}" + SECRET_KEY) : null;

    private final ApiKeyAuthenticationProvider<StubApiKeyEntity> apiKeyAuthenticationProvider =
        new ApiKeyAuthenticationProvider<>(apiKeyEntityRepository);

    @Test
    void testAuthenticateWithNoopEncodedSecretSucceeds() {
        Authentication authentication = apiKeyAuthenticationProvider.authenticate(
            ApiKeyAuthenticationToken.unauthenticated(new StubApiKey(SECRET_KEY)));

        assertThat(authentication).isNotNull();
        assertThat(authentication.isAuthenticated()).isTrue();
    }

    @Test
    void testAuthenticateWithUnknownSecretFails() {
        assertThatExceptionOfType(BadCredentialsException.class).isThrownBy(
            () -> apiKeyAuthenticationProvider.authenticate(
                ApiKeyAuthenticationToken.unauthenticated(new StubApiKey("unknown"))));
    }

    @Test
    void testWithWorkspaceIdBindsTheKeyAndDropsTheAdminAuthority() {
        McpApiKeyEntity mcpApiKeyEntity = newMcpApiKeyEntity(PlatformType.AUTOMATION, Environment.STAGING);

        McpApiKeyEntity workspaceMcpApiKeyEntity = mcpApiKeyEntity.withWorkspaceId(3L);

        assertThat(workspaceMcpApiKeyEntity.fetchApiKeyBoundPrincipal())
            .contains(new ApiKeyBoundPrincipal(Environment.STAGING, 3L));
        assertThat(workspaceMcpApiKeyEntity.getAuthorities())
            .extracting(GrantedAuthority::getAuthority)
            .containsExactly(AuthorityConstants.USER);
        assertThat(mcpApiKeyEntity.fetchApiKeyBoundPrincipal()).isEmpty();
    }

    @Test
    void testCopyKeepsTheWorkspaceBinding() {
        McpApiKeyEntity mcpApiKeyEntity = newMcpApiKeyEntity(PlatformType.AUTOMATION, Environment.DEVELOPMENT)
            .withWorkspaceId(3L);

        McpApiKeyEntity copiedMcpApiKeyEntity = mcpApiKeyEntity.copy();

        assertThat(copiedMcpApiKeyEntity.fetchApiKeyBoundPrincipal())
            .contains(new ApiKeyBoundPrincipal(Environment.DEVELOPMENT, 3L));
    }

    @Test
    void testWithEnvironmentSetsTheEnvironmentOfAnAdminApiKey() {
        McpApiKeyEntity mcpApiKeyEntity = newMcpApiKeyEntity(null, null);

        assertThat(mcpApiKeyEntity.getEnvironment()).isNull();

        McpApiKeyEntity productionMcpApiKeyEntity = mcpApiKeyEntity.withEnvironment(Environment.PRODUCTION);

        assertThat(productionMcpApiKeyEntity.getEnvironment()).isEqualTo(Environment.PRODUCTION);
        assertThat(productionMcpApiKeyEntity.fetchApiKeyBoundPrincipal()).isEmpty();
        assertThat(productionMcpApiKeyEntity.getAuthorities())
            .extracting(GrantedAuthority::getAuthority)
            .contains(AuthorityConstants.ADMIN);
    }

    private static McpApiKeyEntity newMcpApiKeyEntity(
        @Nullable PlatformType type, @Nullable Environment environment) {

        com.bytechef.platform.security.domain.ApiKey apiKey = new com.bytechef.platform.security.domain.ApiKey();

        apiKey.setId(7L);
        apiKey.setSecretKey(String.valueOf(UUID.randomUUID()));

        if (type != null) {
            apiKey.setType(type);
        }

        apiKey.setEnvironment(environment);

        return new McpApiKeyEntity(
            apiKey, "user@localhost.com",
            List.of(
                new SimpleGrantedAuthority(AuthorityConstants.ADMIN),
                new SimpleGrantedAuthority(AuthorityConstants.USER)));
    }

    private record StubApiKey(String secretKey) implements ApiKey {

        @Override
        public String getId() {
            return secretKey;
        }

        @Override
        public String getSecret() {
            return secretKey;
        }
    }

    private static final class StubApiKeyEntity implements ApiKeyEntity {

        private final String id;
        private String secret;

        private StubApiKeyEntity(String id, String secret) {
            this.id = id;
            this.secret = secret;
        }

        @Override
        public String getId() {
            return id;
        }

        @Override
        public String getSecret() {
            return secret;
        }

        @Override
        public List<GrantedAuthority> getAuthorities() {
            return List.of();
        }

        @Override
        public void eraseCredentials() {
            secret = null;
        }

        @Override
        @SuppressWarnings("unchecked")
        public <T extends ApiKeyEntity> T copy() {
            return (T) new StubApiKeyEntity(id, secret);
        }
    }
}
