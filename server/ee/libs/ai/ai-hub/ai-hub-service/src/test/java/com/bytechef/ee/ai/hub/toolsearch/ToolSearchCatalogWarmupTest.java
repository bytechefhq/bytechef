/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.toolsearch;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.ai.tool.ToolCallback;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class ToolSearchCatalogWarmupTest {

    private final ToolSearchCatalogFeeder toolSearchCatalogFeeder = mock(ToolSearchCatalogFeeder.class);

    @Test
    void testWarmUpIsNoOpWhenFeederAbsent() {
        ToolSearchCatalogWarmup toolSearchCatalogWarmup = new ToolSearchCatalogWarmup(null, List.of());

        assertThat(toolSearchCatalogWarmup.warmUp()).isFalse();

        verifyNoInteractions(toolSearchCatalogFeeder);
    }

    @Test
    void testWarmUpPopulatesGlobalToolsExactlyOnce() {
        AiHubGlobalToolCatalog askCatalog = new AiHubGlobalToolCatalog(
            "ask-session", List.of(mock(ToolCallback.class)));

        ToolSearchCatalogWarmup toolSearchCatalogWarmup =
            new ToolSearchCatalogWarmup(toolSearchCatalogFeeder, List.of(askCatalog));

        toolSearchCatalogWarmup.warmUp();
        toolSearchCatalogWarmup.warmUp();

        verify(toolSearchCatalogFeeder, times(1)).populateGlobalTools("ask-session", askCatalog.toolCallbacks());
    }

    @Test
    void testWarmUpRetriesAfterAFailure() {
        AiHubGlobalToolCatalog askCatalog = new AiHubGlobalToolCatalog(
            "ask-session", List.of(mock(ToolCallback.class)));

        doThrow(new IllegalStateException("embedding unavailable")).doNothing()
            .when(toolSearchCatalogFeeder)
            .populateGlobalTools("ask-session", askCatalog.toolCallbacks());

        ToolSearchCatalogWarmup toolSearchCatalogWarmup =
            new ToolSearchCatalogWarmup(toolSearchCatalogFeeder, List.of(askCatalog));

        assertThat(toolSearchCatalogWarmup.warmUp()).isFalse();
        assertThat(toolSearchCatalogWarmup.warmUp()).isTrue();
        assertThat(toolSearchCatalogWarmup.warmUp()).isTrue();

        verify(toolSearchCatalogFeeder, times(2)).populateGlobalTools("ask-session", askCatalog.toolCallbacks());
    }
}
