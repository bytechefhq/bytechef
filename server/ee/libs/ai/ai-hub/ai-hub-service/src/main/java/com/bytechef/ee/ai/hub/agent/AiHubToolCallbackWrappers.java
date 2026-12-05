/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.agent;

import com.bytechef.ee.ai.hub.approval.AiHubApprovalGate;
import com.bytechef.platform.ai.tool.RehydrateContextToolCallback;
import com.bytechef.platform.ai.tool.SecurityContextRehydrator;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.tool.ToolCallback;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public final class AiHubToolCallbackWrappers {

    private AiHubToolCallbackWrappers() {
    }

    public static ToolCallback wrap(
        ToolCallback callback, @Nullable SecurityContextRehydrator securityContextRehydrator) {

        return wrap(callback, securityContextRehydrator, null);
    }

    public static ToolCallback wrap(
        ToolCallback callback, @Nullable SecurityContextRehydrator securityContextRehydrator,
        @Nullable AiHubApprovalGate approvalGate) {

        ToolCallback nonEmpty = NonEmptyToolCallback.wrap(callback);
        ToolCallback gated = approvalGate == null ? nonEmpty : approvalGate.wrap(nonEmpty);

        if (securityContextRehydrator == null) {
            return gated;
        }

        return RehydrateContextToolCallback.wrap(gated, securityContextRehydrator);
    }
}
