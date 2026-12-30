/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.bytechef.platform.discord.gateway.domain;

import com.bytechef.platform.definition.WorkflowNodeType;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
public record DiscordBot(
    String tenantId, String botId, String workflowExecutionId, long connectionId, @Nullable String guildId,
    boolean allowDirectMessages) {

    public static final String COMPONENT_NAME = "discord";
    public static final int COMPONENT_VERSION = 1;
    public static final String TOKEN = "token";
    public static final String TRIGGER_TYPE = "discord/v1/newAgentMessage";

    private static final WorkflowNodeType TRIGGER_WORKFLOW_NODE_TYPE = WorkflowNodeType.ofType(TRIGGER_TYPE);

    public static boolean isDiscordBotTrigger(WorkflowNodeType workflowNodeType) {
        return TRIGGER_WORKFLOW_NODE_TYPE.equals(workflowNodeType);
    }
}
