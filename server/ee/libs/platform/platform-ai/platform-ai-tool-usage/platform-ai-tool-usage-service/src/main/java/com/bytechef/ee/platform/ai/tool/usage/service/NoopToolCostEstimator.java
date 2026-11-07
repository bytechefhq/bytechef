/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.tool.usage.service;

import java.math.BigDecimal;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public final class NoopToolCostEstimator implements ToolCostEstimator {

    @Override
    public BigDecimal estimateToolCost(String toolName, int unitCount) {
        return BigDecimal.ZERO;
    }
}
