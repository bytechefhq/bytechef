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

package com.bytechef.platform.configuration.domain;

import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * The single definition of "this workflow is reachable as a hosted chat".
 *
 * <p>
 * A chat trigger (type prefixed with {@code chat/}) can run in more than one mode. Only <em>hosted</em> mode, the mode
 * in which ByteChef itself serves the chat UI and accepts messages on the workflow's static webhook, makes a workflow
 * openable from a chat surface. Hosted is encoded as the chat trigger's own {@code parameters.mode} being absent (the
 * legacy default, written before the parameter existed) or equal to {@code 1}. Any other value, including a non-numeric
 * one, means that trigger is driven by an external chat channel and must not be offered as a hosted chat.
 * </p>
 *
 * <p>
 * The two halves are exposed separately on purpose. {@link #hasHostedChatTrigger(List)} is the product-level question
 * and is what every surface that lists chats must ask, so those lists stay mutually consistent;
 * {@link #isHostedChatTrigger(WorkflowTrigger)} picks the trigger that question found.
 * {@link #isChatTriggerType(String)} is only the trigger-type prefix test, for callers that have a type string but no
 * {@link WorkflowTrigger} instances to inspect.
 * </p>
 *
 * @author Ivica Cardic
 */
public class HostedChatTriggers {

    private static final String CHAT_TRIGGER_TYPE_PREFIX = "chat/";

    private static final String MODE = "mode";

    private static final int HOSTED_CHAT_MODE = 1;

    private HostedChatTriggers() {
    }

    public static boolean hasHostedChatTrigger(List<WorkflowTrigger> workflowTriggers) {
        return workflowTriggers.stream()
            .anyMatch(HostedChatTriggers::isHostedChatTrigger);
    }

    public static boolean isHostedChatTrigger(WorkflowTrigger workflowTrigger) {
        if (!isChatTriggerType(workflowTrigger.getType())) {
            return false;
        }

        Map<String, ?> parameters = workflowTrigger.getParameters();

        Object mode = parameters.get(MODE);

        if (mode == null) {
            return true;
        }

        return mode instanceof Number number && number.intValue() == HOSTED_CHAT_MODE;
    }

    public static boolean isChatTriggerType(@Nullable String type) {
        return type != null && type.startsWith(CHAT_TRIGGER_TYPE_PREFIX);
    }
}
