/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.usage.cost;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.platform.ai.model.catalog.CatalogModel;
import com.bytechef.platform.ai.model.catalog.Cost;
import com.bytechef.platform.ai.model.catalog.CostTier;
import com.bytechef.platform.ai.model.catalog.ModelCatalog;
import com.bytechef.platform.ai.usage.AiUsageContext;
import com.bytechef.platform.ai.usage.AiUsageEvent;
import com.bytechef.platform.ai.usage.AiUsageSource;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class AiUsageCostEstimatorTest {

    private final ModelCatalog modelCatalog = mock(ModelCatalog.class);

    private final AiUsageCostEstimator aiUsageCostEstimator = new AiUsageCostEstimator(modelCatalog);

    @Test
    void testEstimatePricesInputAndOutputTokens() {
        mockModel("openai", "gpt-5.1", createCost("2", "10", null, null, List.of()));

        assertThat(aiUsageCostEstimator.estimate(createModelEvent("openAi", "gpt-5.1", null, 1_000L, 100L, null, null)))
            .isEqualByComparingTo("0.003");
    }

    @Test
    void testEstimatePricesCachedTokensAtTheirOwnPrice() {
        mockModel("anthropic", "claude-sonnet-4-6", createCost("3", "15", "0.3", "3.75", List.of()));

        assertThat(
            aiUsageCostEstimator.estimate(
                createModelEvent("anthropic", "claude-sonnet-4-6", null, 1_000L, 100L, 600L, 200L)))
                    .isEqualByComparingTo("0.00303");
    }

    @Test
    void testEstimatePricesCachedTokensAsInputWithoutACachePrice() {
        mockModel("openai", "gpt-5.1", createCost("2", "10", null, null, List.of()));

        assertThat(
            aiUsageCostEstimator.estimate(createModelEvent("openAi", "gpt-5.1", null, 1_000L, 0L, 600L, null)))
                .isEqualByComparingTo("0.002");
    }

    @Test
    void testEstimateUsesTheTierOfALongContext() {
        CostTier costTier = new CostTier(200_000, new BigDecimal("6"), new BigDecimal("22.5"), null, null);

        mockModel("anthropic", "claude-sonnet-4-6", createCost("3", "15", null, null, List.of(costTier)));

        assertThat(
            aiUsageCostEstimator.estimate(
                createModelEvent("anthropic", "claude-sonnet-4-6", null, 200_000L, 0L, null, null)))
                    .isEqualByComparingTo("0.6");
        assertThat(
            aiUsageCostEstimator.estimate(
                createModelEvent("anthropic", "claude-sonnet-4-6", null, 300_000L, 0L, null, null)))
                    .isEqualByComparingTo("1.8");
    }

    @Test
    void testEstimateFindsADatedResponseModelByItsUndatedName() {
        mockModel("openai", "gpt-5.1", createCost("2", "10", null, null, List.of()));

        assertThat(
            aiUsageCostEstimator.estimate(
                createModelEvent("openAi", null, "gpt-5.1-2025-11-13", 1_000L, 100L, null, null)))
                    .isEqualByComparingTo("0.003");
    }

    @Test
    void testEstimateLeavesAModelWithoutAPriceUnpriced() {
        mockModel("openai", "gpt-free", null);

        assertThat(aiUsageCostEstimator.estimate(createModelEvent("openAi", "gpt-free", null, 1L, 1L, null, null)))
            .isNull();
        assertThat(aiUsageCostEstimator.estimate(createModelEvent("openAi", "unknown", null, 1L, 1L, null, null)))
            .isNull();
        assertThat(aiUsageCostEstimator.estimate(createModelEvent("ollama", "llama3", null, 1L, 1L, null, null)))
            .isNull();
    }

    @Test
    void testEstimateLeavesUnknownTokensUnpriced() {
        mockModel("openai", "gpt-5.1", createCost("2", "10", null, null, List.of()));

        assertThat(
            aiUsageCostEstimator.estimate(createModelEvent("openAi", "gpt-5.1", null, null, null, null, null)))
                .isNull();
    }

    private void mockModel(String providerId, String modelId, @Nullable Cost cost) {
        CatalogModel catalogModel = mock(CatalogModel.class);

        when(catalogModel.cost()).thenReturn(cost);
        when(modelCatalog.fetchModel(providerId, modelId)).thenReturn(Optional.of(catalogModel));
    }

    private static Cost createCost(
        String input, String output, @Nullable String cacheRead, @Nullable String cacheWrite,
        List<CostTier> costTiers) {

        return new Cost(
            new BigDecimal(input), new BigDecimal(output), cacheRead == null ? null : new BigDecimal(cacheRead),
            cacheWrite == null ? null : new BigDecimal(cacheWrite), null, null, null, costTiers);
    }

    private static AiUsageEvent createModelEvent(
        String provider, @Nullable String model, @Nullable String responseModel, @Nullable Long inputTokens,
        @Nullable Long outputTokens, @Nullable Long cacheReadTokens, @Nullable Long cacheWriteTokens) {

        return new AiUsageEvent(
            createContext(), provider, model, responseModel, inputTokens, outputTokens, cacheReadTokens,
            cacheWriteTokens, 10, Instant.now());
    }

    private static AiUsageContext createContext() {
        return AiUsageContext.builder(AiUsageSource.OTHER)
            .build();
    }
}
