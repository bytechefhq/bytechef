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

import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.security.domain.ApiKey;
import java.util.List;
import java.util.UUID;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.Authentication;

/**
 * @author Ivica Cardic
 */
public final class TestMcpApiKeyAuthentications {

    private TestMcpApiKeyAuthentications() {
    }

    public static Authentication getWorkspaceApiKeyAuthentication(Environment environment, long workspaceId) {
        ApiKey apiKey = new ApiKey();

        apiKey.setId(1L);
        apiKey.setSecretKey(String.valueOf(UUID.randomUUID()));
        apiKey.setType(PlatformType.AUTOMATION);
        apiKey.setEnvironment(environment);

        McpApiKeyEntity mcpApiKeyEntity = new McpApiKeyEntity(apiKey, "user", List.of());

        TestingAuthenticationToken authentication = new TestingAuthenticationToken(
            mcpApiKeyEntity.withWorkspaceId(workspaceId), null, List.of());

        authentication.setAuthenticated(true);

        return authentication;
    }

    public static Authentication getEmbeddedApiKeyAuthentication(Environment environment) {
        ApiKey apiKey = new ApiKey();

        apiKey.setId(2L);
        apiKey.setSecretKey(String.valueOf(UUID.randomUUID()));
        apiKey.setType(PlatformType.EMBEDDED);
        apiKey.setEnvironment(environment);

        TestingAuthenticationToken authentication = new TestingAuthenticationToken(
            new McpApiKeyEntity(apiKey, "user", List.of()), null, List.of());

        authentication.setAuthenticated(true);

        return authentication;
    }
}
