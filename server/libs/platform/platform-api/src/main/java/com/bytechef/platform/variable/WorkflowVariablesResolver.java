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

package com.bytechef.platform.variable;

import com.bytechef.platform.constant.JobInputConstants;
import com.bytechef.platform.constant.PlatformType;
import java.util.HashMap;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
public interface WorkflowVariablesResolver {

    Map<String, String> resolveForJobPrincipal(long jobPrincipalId, PlatformType type);

    Map<String, String> resolveForWorkflow(String workflowId, long environmentId);

    static Map<String, Object> withVariables(
        @Nullable WorkflowVariablesResolver workflowVariablesResolver, @Nullable Map<String, ?> inputs,
        long jobPrincipalId, PlatformType type) {

        Map<String, Object> inputsWithVariables = inputs == null ? new HashMap<>() : new HashMap<>(inputs);

        if (workflowVariablesResolver == null) {
            return inputsWithVariables;
        }

        inputsWithVariables.put(
            JobInputConstants.VARIABLES_INPUT, workflowVariablesResolver.resolveForJobPrincipal(jobPrincipalId, type));

        return inputsWithVariables;
    }
}
