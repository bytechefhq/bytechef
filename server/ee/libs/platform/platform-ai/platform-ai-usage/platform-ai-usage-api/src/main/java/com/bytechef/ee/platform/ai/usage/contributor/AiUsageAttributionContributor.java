/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.usage.contributor;

import com.bytechef.platform.ai.usage.AiUsageContext;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface AiUsageAttributionContributor {

    void attribute(long aiUsageId, AiUsageContext aiUsageContext);
}
