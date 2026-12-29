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

package com.bytechef.component.mcp.client.connection;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import com.bytechef.component.definition.Authorization;
import com.bytechef.component.definition.Authorization.ApplyFunction;
import com.bytechef.component.definition.Authorization.ApplyResponse;
import com.bytechef.component.definition.Authorization.AuthorizationType;
import com.bytechef.component.definition.ConnectionDefinition.BaseUriFunction;
import com.bytechef.component.definition.Context;
import com.bytechef.component.test.definition.MockParametersFactory;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class McpClientConnectionTest {

    @Test
    void testApiKeyAuthorizationSendsTheValueInTheNamedHeader() throws Exception {
        ApplyResponse applyResponse = applyApiKey("x-api-key", "secret-key", null);

        assertThat(applyResponse.getHeaders()).containsExactly(Map.entry("x-api-key", List.of("secret-key")));
    }

    @Test
    void testApiKeyAuthorizationPutsTheValuePrefixBeforeTheValue() throws Exception {
        ApplyResponse applyResponse = applyApiKey("Authorization", "secret-key", "App");

        assertThat(applyResponse.getHeaders()).containsExactly(Map.entry("Authorization", List.of("App secret-key")));
    }

    @Test
    void testApiKeyAuthorizationIgnoresABlankValuePrefix() throws Exception {
        ApplyResponse applyResponse = applyApiKey("x-api-key", "secret-key", " ");

        assertThat(applyResponse.getHeaders()).containsExactly(Map.entry("x-api-key", List.of("secret-key")));
    }

    @Test
    void testBaseUriHasOnlyTheOriginOfTheServerUrl() {
        assertThat(getBaseUri("https://user:pass@mcp.example.com:8443/token-abc/mcp?key=secret"))
            .isEqualTo("https://mcp.example.com:8443");
        assertThat(getBaseUri("https://mcp.example.com/mcp")).isEqualTo("https://mcp.example.com");
        assertThat(getBaseUri("not a url")).isNull();
        assertThat(getBaseUri(null)).isNull();
    }

    private static String getBaseUri(String url) {
        Map<String, Object> connectionParameterMap = new HashMap<>();

        connectionParameterMap.put("url", url);

        Optional<BaseUriFunction> baseUriFunctionOptional = McpClientConnection.CONNECTION_DEFINITION.getBaseUri();

        BaseUriFunction baseUriFunction = baseUriFunctionOptional.orElseThrow();

        return baseUriFunction.apply(MockParametersFactory.create(connectionParameterMap), mock(Context.class));
    }

    private static ApplyResponse applyApiKey(String headerName, String value, String valuePrefix) throws Exception {
        List<? extends Authorization> authorizations = McpClientConnection.CONNECTION_DEFINITION.getAuthorizations();

        Authorization apiKeyAuthorization = authorizations.stream()
            .filter(authorization -> authorization.getType() == AuthorizationType.API_KEY)
            .findFirst()
            .orElseThrow();

        Optional<ApplyFunction> applyFunctionOptional = apiKeyAuthorization.getApply();

        ApplyFunction applyFunction = applyFunctionOptional.orElseThrow();

        Map<String, Object> connectionParameterMap = new HashMap<>();

        connectionParameterMap.put(Authorization.KEY, headerName);
        connectionParameterMap.put(Authorization.VALUE, value);

        if (valuePrefix != null) {
            connectionParameterMap.put(Authorization.HEADER_PREFIX, valuePrefix);
        }

        return applyFunction.apply(MockParametersFactory.create(connectionParameterMap), mock(Context.class));
    }
}
