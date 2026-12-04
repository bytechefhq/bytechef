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

package com.bytechef.ai.tool.ask;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.model.ToolContext;

/**
 * @author Ivica Cardic
 */
public final class SubAgentPendingQuestionSignal {

    private static final String PENDING_QUESTION_SIGNAL_KEY = "bytechef.subAgent.pendingQuestionSignal";

    private SubAgentPendingQuestionSignal() {
    }

    public static Map<String, Object> withSignal(Map<String, Object> context) {
        Map<String, Object> signalContext = new HashMap<>(context);

        signalContext.put(PENDING_QUESTION_SIGNAL_KEY, new AtomicBoolean());

        return signalContext;
    }

    public static void markPending(@Nullable ToolContext toolContext) {
        if (toolContext == null) {
            return;
        }

        Map<String, Object> context = toolContext.getContext();

        if (context != null && context.get(PENDING_QUESTION_SIGNAL_KEY) instanceof AtomicBoolean signal) {
            signal.set(true);
        }
    }

    public static boolean isPending(Map<String, Object> context) {
        return context.get(PENDING_QUESTION_SIGNAL_KEY) instanceof AtomicBoolean signal && signal.get();
    }
}
