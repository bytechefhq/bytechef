/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.facade;

import com.bytechef.ee.ai.hub.domain.AiHubDisabledTool;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface AiHubDisabledToolFacade {

    List<AiHubDisabledTool> getDisabledTools(long workspaceId, @Nullable String threadId);

    void updateEnabled(
        long workspaceId, @Nullable String threadId, String componentName, @Nullable String toolName, boolean enabled);
}
