/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.ai.mcp.search;

import com.bytechef.ee.embedded.configuration.search.EmbeddedSearchAssetProvider;
import com.bytechef.ee.embedded.configuration.search.EmbeddedSearchAssetType;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.mcp.service.McpServerService;
import java.util.List;
import java.util.Locale;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
class EmbeddedMcpServerSearchAssetProvider implements EmbeddedSearchAssetProvider {

    private final McpServerService mcpServerService;

    EmbeddedMcpServerSearchAssetProvider(McpServerService mcpServerService) {
        this.mcpServerService = mcpServerService;
    }

    @Override
    public List<EmbeddedMcpServerSearchResult> search(String query, int limit, @Nullable Long environmentId) {
        String queryLower = query.toLowerCase(Locale.ROOT);

        return mcpServerService.getMcpServers(PlatformType.EMBEDDED)
            .stream()
            .filter(mcpServer -> environmentId == null || mcpServer.getEnvironmentId() == environmentId)
            .filter(mcpServer -> containsIgnoreCase(mcpServer.getName(), queryLower))
            .limit(limit)
            .map(mcpServer -> new EmbeddedMcpServerSearchResult(mcpServer.getId(), mcpServer.getName(), null))
            .toList();
    }

    @Override
    public EmbeddedSearchAssetType getAssetType() {
        return EmbeddedSearchAssetType.MCP_SERVER;
    }

    @Override
    public String getViewScope() {
        return "MCP_VIEW";
    }

    private static boolean containsIgnoreCase(@Nullable String text, String query) {
        if (text == null) {
            return false;
        }

        return text.toLowerCase(Locale.ROOT)
            .contains(query);
    }
}
