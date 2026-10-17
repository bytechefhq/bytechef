/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.tool;

import com.bytechef.platform.ai.tool.RehydrateContextToolCallback;
import com.bytechef.platform.ai.tool.SecurityContextRehydrator;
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
        ToolCallback callback, SecurityContextRehydrator securityContextRehydrator,
        AiHubApprovalGate aiHubApprovalGate) {

        ToolCallback gated = aiHubApprovalGate.wrap(NonEmptyToolCallback.wrap(callback));

        return RehydrateContextToolCallback.wrap(gated, securityContextRehydrator);
    }
}
