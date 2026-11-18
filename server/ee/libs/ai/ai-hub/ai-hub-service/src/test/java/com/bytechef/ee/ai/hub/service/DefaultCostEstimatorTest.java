/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.config.ApplicationProperties;
import java.math.BigDecimal;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class DefaultCostEstimatorTest {

    private DefaultCostEstimator defaultCostEstimator;

    @BeforeEach
    void beforeEach() {
        ApplicationProperties applicationProperties = new ApplicationProperties();

        ApplicationProperties.Ai ai = applicationProperties.getAi();

        ApplicationProperties.Ai.Hub hub = ai.getHub();

        ApplicationProperties.Ai.Hub.CostEstimation costEstimation = hub.getCostEstimation();

        Map<String, BigDecimal> toolRates = costEstimation.getToolRates();

        toolRates.put("firecrawl_scrape", new BigDecimal("0.0015"));

        defaultCostEstimator = new DefaultCostEstimator(applicationProperties);
    }

    @Test
    void testEstimateToolCostMultipliesRateByUnitCount() {
        assertThat(defaultCostEstimator.estimateToolCost("firecrawl_scrape", 3)).isEqualTo(new BigDecimal("0.004500"));
    }

    @Test
    void testEstimateToolCostClampsNegativeUnitCount() {
        assertThat(defaultCostEstimator.estimateToolCost("firecrawl_scrape", -2)).isEqualByComparingTo(BigDecimal.ZERO);
    }

    @Test
    void testEstimateToolCostReturnsZeroForUnknownTool() {
        assertThat(defaultCostEstimator.estimateToolCost("openai_image", 1)).isEqualTo(BigDecimal.ZERO);
    }

    @Test
    void testEstimateToolCostReturnsZeroForBlankToolName() {
        assertThat(defaultCostEstimator.estimateToolCost(" ", 1)).isEqualTo(BigDecimal.ZERO);
        assertThat(defaultCostEstimator.estimateToolCost(null, 1)).isEqualTo(BigDecimal.ZERO);
    }

    @Test
    void testEstimateToolCostUsesRatesBoundUnderBytechefAiHub() {
        MapConfigurationPropertySource propertySource = new MapConfigurationPropertySource(
            Map.of(
                "bytechef.ai.hub.cost-estimation.tool-rates.[brave_search]", "0.005",
                "bytechef.ai.hub.cost-estimation.tool-rates.[openai_image]", "0.04"));

        Binder binder = new Binder(propertySource);

        ApplicationProperties applicationProperties = binder
            .bind("bytechef", Bindable.ofInstance(new ApplicationProperties()))
            .orElseThrow(() -> new AssertionError("bytechef properties are not bound"));

        DefaultCostEstimator boundCostEstimator = new DefaultCostEstimator(applicationProperties);

        assertThat(boundCostEstimator.estimateToolCost("brave_search", 2)).isEqualTo(new BigDecimal("0.010000"));
        assertThat(boundCostEstimator.estimateToolCost("openai_image", 1)).isEqualTo(new BigDecimal("0.040000"));
    }
}
