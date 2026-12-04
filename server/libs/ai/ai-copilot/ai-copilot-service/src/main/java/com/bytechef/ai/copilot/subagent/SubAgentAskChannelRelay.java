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

package com.bytechef.ai.copilot.subagent;

import com.bytechef.ai.tool.ask.SubAgentAskRelay;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.stereotype.Component;

/**
 * @author Ivica Cardic
 */
@Component
public class SubAgentAskChannelRelay implements SubAgentAskRelay {

    private static final ThreadLocal<String[]> HOLDER = new ThreadLocal<>();

    @Override
    public ToolCallback askUserQuestionToolCallback() {
        return new SubAgentAskUserQuestionToolCallback();
    }

    @Override
    public <T> AskOutcome<T> runWithChannel(Supplier<T> supplier) {
        return runInChannel(() -> {
            T result = supplier.get();

            return new AskOutcome<>(result, pending());
        });
    }

    static <T> T runInChannel(Supplier<T> supplier) {
        String[] previous = HOLDER.get();

        HOLDER.set(new String[1]);

        try {
            return supplier.get();
        } finally {
            if (previous == null) {
                HOLDER.remove();
            } else {
                HOLDER.set(previous);
            }
        }
    }

    static boolean offer(String payloadJson) {
        String[] slot = HOLDER.get();

        if (slot == null || slot[0] != null) {
            return false;
        }

        slot[0] = payloadJson;

        return true;
    }

    static @Nullable String pending() {
        String[] slot = HOLDER.get();

        return slot == null ? null : slot[0];
    }
}
