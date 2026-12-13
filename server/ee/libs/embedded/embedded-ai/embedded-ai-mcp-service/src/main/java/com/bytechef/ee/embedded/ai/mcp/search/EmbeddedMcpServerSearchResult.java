/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.ai.mcp.search;

import com.bytechef.ee.embedded.configuration.search.EmbeddedSearchAssetType;
import com.bytechef.ee.embedded.configuration.search.EmbeddedSearchResult;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public record EmbeddedMcpServerSearchResult(Long id, String name, @Nullable String description)
    implements EmbeddedSearchResult {

    @Override
    public EmbeddedSearchAssetType type() {
        return EmbeddedSearchAssetType.MCP_SERVER;
    }
}
