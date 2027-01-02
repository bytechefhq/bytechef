/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.mcp.server.security.web.authentication;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.ai.mcp.server.security.web.authentication.ManagementMcpEndpoint;
import com.bytechef.tenant.domain.TenantKey;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class AppMcpEndpointTest {

    private final AppMcpEndpoint appMcpEndpoint = new AppMcpEndpoint();
    private final ManagementMcpEndpoint managementMcpEndpoint = new ManagementMcpEndpoint();

    @ParameterizedTest
    @CsvSource({
        "/api/management/mcp/apps, true, false", "/api/management/secret/mcp/apps, true, false",
        "/api/management/mcp/mcp/apps, true, false", "/api/management/mcp, false, true",
        "/api/management/secret/mcp, false, true", "/api/management/mcp/mcp, false, true",
        "/api/management/apps/mcp, false, true", "/api/management/mcp/apps/mcp, false, false",
        "/api/management/secret/other/mcp/apps, false, false", "/api/automation/secret/mcp/apps, false, false",
        "/api/management/mcp/apps/more, false, false"
    })
    void testAPathBelongsToAtMostOneEndpoint(String path, boolean apps, boolean management) {
        assertThat(appMcpEndpoint.matches(path)).isEqualTo(apps);
        assertThat(managementMcpEndpoint.matches(path)).isEqualTo(management);
    }

    @Test
    void testTheScopeIsNotTheOneOfTheManagementEndpoint() {
        assertThat(appMcpEndpoint.getScope()).isEqualTo("mcp:apps")
            .isNotEqualTo(managementMcpEndpoint.getScope());
    }

    @Test
    void testTheTenantComesFromTheSecretKeyInThePath() {
        assertThat(appMcpEndpoint.resolveTenantId("/api/management/mcp/apps")).isEmpty();
        assertThat(appMcpEndpoint.resolveTenantId("/api/management/" + TenantKey.of("acme") + "/mcp/apps"))
            .contains("acme");
        assertThatThrownBy(() -> appMcpEndpoint.resolveTenantId("/api/management/mcp"))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "https://bytechef.example.com/api/management/mcp/apps",
        "https://bytechef.example.com/api/management/secret/mcp/apps/"
    })
    void testTheResourceIsNamed(String resource) {
        assertThat(appMcpEndpoint.resolveResourceName(resource)).contains("Apps in Claude");
        assertThat(managementMcpEndpoint.resolveResourceName(resource)).isEmpty();
    }

    @Test
    void testTheResourceOfTheManagementEndpointIsNotNamed() {
        assertThat(appMcpEndpoint.resolveResourceName("https://bytechef.example.com/api/management/mcp")).isEmpty();
        assertThat(appMcpEndpoint.resolveResourceName("https://bytechef.example.com/api/management/secret/mcp"))
            .isEmpty();
    }
}
