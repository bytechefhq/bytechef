/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.mcp.server.security.web.authentication;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.configuration.service.EnvironmentService;
import com.bytechef.platform.security.web.mcp.McpApiKeyCredentials;
import java.util.List;
import java.util.Objects;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.Authentication;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class AppMcpApiKeyAuthenticationConverterTest {

    private final EnvironmentService environmentService = () -> List.of(Environment.values());

    private final AppMcpApiKeyAuthenticationConverter appMcpApiKeyAuthenticationConverter =
        new AppMcpApiKeyAuthenticationConverter(environmentService);

    @Test
    void testThePathWithoutASecretHasNone() {
        McpApiKeyCredentials credentials = convert("/api/management/mcp/apps");

        assertThat(credentials.getMcpServerSecretKey()).isNull();
        assertThat(credentials.getSecret()).isEqualTo("key");
    }

    @Test
    void testTheSecretIsReadFromThePath() {
        McpApiKeyCredentials credentials = convert("/api/management/secret/mcp/apps");

        assertThat(credentials.getMcpServerSecretKey()).isEqualTo("secret");
        assertThat(credentials.getSecret()).isEqualTo("key");
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "/api/management/mcp", "/api/management/secret/mcp", "/api/management/a/b/mcp/apps"
    })
    void testAnotherPathIsNeverReadAsOneWithoutASecret(String path) {
        assertThatThrownBy(() -> convert(path)).isInstanceOf(BadCredentialsException.class);
    }

    private McpApiKeyCredentials convert(String path) {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", path);

        request.addHeader("Authorization", "Bearer key");
        request.setServletPath(path);

        Authentication authentication = Objects.requireNonNull(
            appMcpApiKeyAuthenticationConverter.convert(request));

        return (McpApiKeyCredentials) Objects.requireNonNull(authentication.getCredentials());
    }
}
