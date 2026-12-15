/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.toolsearch;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public final class ToolSearchCatalogWarmup {

    private static final Logger log = LoggerFactory.getLogger(ToolSearchCatalogWarmup.class);

    private final @Nullable ToolSearchCatalogFeeder toolSearchCatalogFeeder;
    private final List<AiHubGlobalToolCatalog> globalToolCatalogs;
    private final boolean componentToolsEnabled;

    private volatile boolean populated;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public ToolSearchCatalogWarmup(
        @Nullable ToolSearchCatalogFeeder toolSearchCatalogFeeder, List<AiHubGlobalToolCatalog> globalToolCatalogs,
        boolean componentToolsEnabled) {

        this.toolSearchCatalogFeeder = toolSearchCatalogFeeder;
        this.globalToolCatalogs = List.copyOf(globalToolCatalogs);
        this.componentToolsEnabled = componentToolsEnabled;
    }

    public boolean warmUp() {
        if (populated) {
            return true;
        }

        if (toolSearchCatalogFeeder == null) {
            return false;
        }

        synchronized (this) {
            if (populated) {
                return true;
            }

            try {
                for (AiHubGlobalToolCatalog aiHubGlobalToolCatalog : globalToolCatalogs) {
                    toolSearchCatalogFeeder.populateGlobalTools(aiHubGlobalToolCatalog.sessionId(),
                        aiHubGlobalToolCatalog.toolCallbacks());
                }

                if (componentToolsEnabled) {
                    toolSearchCatalogFeeder.populateClusterElementTools();
                }

                populated = true;
            } catch (RuntimeException exception) {
                log.warn(
                    "Tool search catalog warm-up failed; the turn gets the catalog tools directly and the next turn retries it",
                    exception);
            }

            return populated;
        }
    }
}
