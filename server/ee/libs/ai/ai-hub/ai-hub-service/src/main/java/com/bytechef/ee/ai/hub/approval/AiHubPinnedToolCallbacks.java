/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.approval;

import com.bytechef.ee.ai.hub.util.Mode;
import java.util.List;
import org.springframework.ai.tool.ToolCallback;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@FunctionalInterface
public interface AiHubPinnedToolCallbacks {

    List<ToolCallback> pinnedToolCallbacks(Mode mode);
}
