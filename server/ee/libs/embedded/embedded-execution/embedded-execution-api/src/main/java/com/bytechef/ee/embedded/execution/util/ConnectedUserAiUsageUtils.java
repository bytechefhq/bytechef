/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.execution.util;

import com.bytechef.platform.ai.usage.AiUsageContext;
import com.bytechef.platform.ai.usage.AiUsageContextHolder;
import com.bytechef.platform.ai.usage.AiUsageSource;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.constant.PlatformType;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public final class ConnectedUserAiUsageUtils {

    private ConnectedUserAiUsageUtils() {
    }

    public static <T> T callWith(
        @Nullable Long connectedUserId, @Nullable Long integrationInstanceId, Environment environment,
        Supplier<T> supplier) {

        AiUsageContext.Builder builder = AiUsageContext.builder(AiUsageSource.OTHER);

        AiUsageContext aiUsageContext = builder.connectedUserId(connectedUserId)
            .environmentId((long) environment.ordinal())
            .jobPrincipalId(integrationInstanceId)
            .platformType(PlatformType.EMBEDDED)
            .build();

        return AiUsageContextHolder.callWith(aiUsageContext, supplier);
    }
}
