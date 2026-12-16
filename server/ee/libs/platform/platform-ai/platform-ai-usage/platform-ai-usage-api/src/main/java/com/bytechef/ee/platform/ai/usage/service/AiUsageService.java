/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.usage.service;

import com.bytechef.platform.ai.usage.AiUsageEvent;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface AiUsageService {

    void save(AiUsageEvent aiUsageEvent);
}
