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

package com.bytechef.platform.workflow.execution;

import com.bytechef.commons.util.MapUtils;
import com.bytechef.platform.constant.JobInputConstants;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
public final class TriggerOutputs {

    private TriggerOutputs() {
    }

    public static Map<String, ?> toJobInputs(Map<String, Object> inputMap, String triggerName, Object runOutput) {
        return MapUtils.concat(
            inputMap, Map.of(triggerName, runOutput, JobInputConstants.TRIGGER_NAME_INPUT, triggerName));
    }

    public static List<?> toRunOutputs(boolean batch, @Nullable Object output) {
        if (output == null) {
            return List.of(Map.of());
        }

        if (batch) {
            return output instanceof Collection<?> items && !items.isEmpty() ? List.of(output) : List.of();
        }

        return output instanceof Collection<?> items ? new ArrayList<>(items) : List.of(output);
    }
}
