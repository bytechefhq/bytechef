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

package com.bytechef.config.web.filter;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.config.ApplicationProperties;
import jakarta.servlet.ServletException;
import java.io.IOException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

/**
 * @author Ivica Cardic
 */
class DisabledPlatformTypeFilterTest {

    @ParameterizedTest
    @ValueSource(strings = {
        "/api/automation/v1/projects", "/api/automation/a2a/secret", "/api/automation/secret/mcp",
        "/api/o/collection/endpoint", "/api/o/collection/\u0085",
        "/.well-known/oauth-protected-resource/api/automation/secret/mcp"
    })
    void testAutomationPublicApiIsNotFoundWhenAutomationIsDisabled(String path) throws ServletException, IOException {
        assertThat(isNotFound(path, false, true)).isTrue();
        assertThat(isNotFound(path, true, false)).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "/api/automation/internal/projects", "/api/automation/asset-files/public/token",
        "/api/embedded/v1/integrations", "/api/platform/internal/connections", "/api/other", "/graphql", "/webhooks/1",
        "/.well-known/oauth-protected-resource/api/management/mcp"
    })
    void testOtherPathsAreServedWhenAutomationIsDisabled(String path) throws ServletException, IOException {
        assertThat(isNotFound(path, false, true)).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "/api/embedded", "/api/embedded/internal/integrations", "/api/embedded/v1/integrations",
        "/api/embedded/secret/mcp", "/api/embedded/v1/\u0085user/integrations",
        "/.well-known/oauth-protected-resource/api/embedded/secret/mcp"
    })
    void testEmbeddedApiIsNotFoundWhenEmbeddedIsDisabled(String path) throws ServletException, IOException {
        assertThat(isNotFound(path, true, false)).isTrue();
        assertThat(isNotFound(path, false, true)).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "/api/automation/internal/projects", "/api/embedded-other", "/api/platform/internal/connections", "/graphql",
        "/webhooks/1"
    })
    void testOtherPathsAreServedWhenEmbeddedIsDisabled(String path) throws ServletException, IOException {
        assertThat(isNotFound(path, true, false)).isFalse();
    }

    @Test
    void testEveryPathIsServedWhenBothPartsAreEnabled() throws ServletException, IOException {
        assertThat(isNotFound("/api/automation/v1/projects", true, true)).isFalse();
        assertThat(isNotFound("/api/embedded/v1/integrations", true, true)).isFalse();
    }

    private static boolean isNotFound(String path, boolean automationEnabled, boolean embeddedEnabled)
        throws ServletException, IOException {

        ApplicationProperties applicationProperties = new ApplicationProperties();

        ApplicationProperties.Automation automation = applicationProperties.getAutomation();
        ApplicationProperties.Embedded embedded = applicationProperties.getEmbedded();

        automation.setEnabled(automationEnabled);
        embedded.setEnabled(embeddedEnabled);

        DisabledPlatformTypeFilter disabledPlatformTypeFilter = new DisabledPlatformTypeFilter(applicationProperties);

        MockHttpServletRequest request = new MockHttpServletRequest("GET", path);

        request.setServletPath(path);

        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain filterChain = new MockFilterChain();

        disabledPlatformTypeFilter.doFilter(request, response, filterChain);

        boolean notFound = response.getStatus() == 404;

        assertThat(filterChain.getRequest() == null).isEqualTo(notFound);

        return notFound;
    }
}
