/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.usage.contributor;

import com.bytechef.ee.platform.ai.usage.domain.AiUsage;
import com.bytechef.platform.ai.usage.AiUsageContext;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface AiUsageContributor {

    void contribute(AiUsage aiUsage, AiUsageContext aiUsageContext);
}
