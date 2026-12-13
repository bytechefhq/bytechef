/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.ai.mcp.search;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.ee.embedded.configuration.search.EmbeddedSearchAssetType;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.mcp.domain.McpServer;
import com.bytechef.platform.mcp.service.McpServerService;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class EmbeddedMcpServerSearchAssetProviderTest {

    private final McpServerService mcpServerService = mock(McpServerService.class);
    private final EmbeddedMcpServerSearchAssetProvider embeddedMcpServerSearchAssetProvider =
        new EmbeddedMcpServerSearchAssetProvider(mcpServerService);

    @BeforeEach
    void beforeEach() {
        List<McpServer> mcpServers = List.of(
            createMcpServer(1L, "Tools development", 0L), createMcpServer(2L, "Tools production", 2L),
            createMcpServer(3L, null, 2L));

        when(mcpServerService.getMcpServers(PlatformType.EMBEDDED)).thenReturn(mcpServers);
    }

    @Test
    void testReturnsServersOfEveryEnvironmentWithoutEnvironment() {
        List<EmbeddedMcpServerSearchResult> results = embeddedMcpServerSearchAssetProvider.search("TOOLS", 10, null);

        assertThat(results).extracting(EmbeddedMcpServerSearchResult::id)
            .containsExactly(1L, 2L);
    }

    @Test
    void testReturnsOnlyServersOfTheEnvironment() {
        List<EmbeddedMcpServerSearchResult> results = embeddedMcpServerSearchAssetProvider.search("tools", 10, 2L);

        assertThat(results).extracting(EmbeddedMcpServerSearchResult::id)
            .containsExactly(2L);
        assertThat(results).extracting(EmbeddedMcpServerSearchResult::type)
            .containsOnly(EmbeddedSearchAssetType.MCP_SERVER);
    }

    private static McpServer createMcpServer(long id, String name, long environmentId) {
        McpServer mcpServer = mock(McpServer.class);

        when(mcpServer.getEnvironmentId()).thenReturn(environmentId);
        when(mcpServer.getId()).thenReturn(id);
        when(mcpServer.getName()).thenReturn(name);

        return mcpServer;
    }
}
