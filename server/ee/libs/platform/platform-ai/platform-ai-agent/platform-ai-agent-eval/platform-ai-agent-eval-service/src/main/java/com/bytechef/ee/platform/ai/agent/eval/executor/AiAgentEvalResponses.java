/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.agent.eval.executor;

import com.bytechef.commons.util.JsonUtils;
import com.bytechef.component.definition.ActionContext;
import java.util.Collection;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 * @author Ivica Cardic
 */
final class AiAgentEvalResponses {

    private AiAgentEvalResponses() {
    }

    static String toText(@Nullable Object output) {
        if (output == null) {
            return "";
        }

        if (output instanceof ActionContext.Suspend) {
            throw new IllegalStateException(
                "The agent paused for an approval or an answer, which an evaluation cannot give. Simulate the tool " +
                    "that asks for it.");
        }

        if (output instanceof Map<?, ?> map) {
            if (map.containsKey("response") && (map.containsKey("toolExecutions") || map.containsKey("guardrail"))) {
                return toText(map.get("response"));
            }

            Object content = map.get("content");

            if (content != null) {
                return content.toString();
            }

            Object text = map.get("output");

            if (text != null) {
                return text.toString();
            }

            return JsonUtils.write(map);
        }

        if (output instanceof Collection<?> collection) {
            return JsonUtils.write(collection);
        }

        return output.toString();
    }
}
