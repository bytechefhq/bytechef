/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.service;

import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.ai.hub.config.ConditionalOnAiHub;
import com.bytechef.ee.platform.ai.tool.usage.service.ToolCostEstimator;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Map;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnAiHub
public class DefaultCostEstimator implements ToolCostEstimator {

    private static final Logger log = LoggerFactory.getLogger(DefaultCostEstimator.class);

    private static final int COST_SCALE = 6;

    private final Map<String, BigDecimal> toolRates;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public DefaultCostEstimator(ApplicationProperties applicationProperties) {
        ApplicationProperties.Ai ai = applicationProperties.getAi();

        ApplicationProperties.Ai.Hub hub = ai.getHub();

        ApplicationProperties.Ai.Hub.CostEstimation costEstimation = hub.getCostEstimation();

        this.toolRates = costEstimation.getToolRates();
    }

    @Override
    public BigDecimal estimateToolCost(String toolName, int unitCount) {
        if (StringUtils.isBlank(toolName)) {
            log.warn("Cannot estimate tool cost: toolName is null/blank; charging 0.0");

            return BigDecimal.ZERO;
        }

        BigDecimal rate = toolRates.get(toolName);

        if (rate == null) {
            log.warn("No tool cost rate configured for tool '{}'; charging 0.0", toolName);

            return BigDecimal.ZERO;
        }

        return rate.multiply(BigDecimal.valueOf(Math.max(unitCount, 0)))
            .setScale(COST_SCALE, RoundingMode.HALF_UP);
    }
}
