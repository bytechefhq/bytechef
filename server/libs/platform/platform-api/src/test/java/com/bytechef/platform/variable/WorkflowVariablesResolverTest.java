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

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.platform.constant.JobInputConstants;
import com.bytechef.platform.constant.PlatformType;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class WorkflowVariablesResolverTest {

    private static final WorkflowVariablesResolver WORKFLOW_VARIABLES_RESOLVER = new WorkflowVariablesResolver() {

        @Override
        public Map<String, String> resolveForJobPrincipal(long jobPrincipalId, PlatformType type) {
            return Map.of("PRINCIPAL", jobPrincipalId + ":" + type);
        }

        @Override
        public Map<String, String> resolveForWorkflow(String workflowId, long environmentId) {
            return Map.of();
        }
    };

    @Test
    void testWithVariablesAddsTheResolvedVariablesAndKeepsTheOtherInputs() {
        Map<String, Object> inputs = WorkflowVariablesResolver.withVariables(
            WORKFLOW_VARIABLES_RESOLVER, Map.of("name", "value"), 5L, PlatformType.AUTOMATION);

        assertThat(inputs).containsEntry("name", "value")
            .containsEntry(JobInputConstants.VARIABLES_INPUT, Map.of("PRINCIPAL", "5:AUTOMATION"));
    }

    @Test
    void testWithVariablesReplacesAStoredVarsInput() {
        Map<String, Object> inputs = WorkflowVariablesResolver.withVariables(
            WORKFLOW_VARIABLES_RESOLVER, Map.of(JobInputConstants.VARIABLES_INPUT, Map.of("SPOOFED", "x")), 7L,
            PlatformType.EMBEDDED);

        assertThat(inputs).containsExactly(
            Map.entry(JobInputConstants.VARIABLES_INPUT, Map.of("PRINCIPAL", "7:EMBEDDED")));
    }

    @Test
    void testWithoutAResolverTheInputsAreCopiedUnchanged() {
        Map<String, Object> storedInputs = Map.of("name", "value");

        Map<String, Object> inputs = WorkflowVariablesResolver.withVariables(
            null, storedInputs, 5L, PlatformType.AUTOMATION);

        assertThat(inputs).isEqualTo(storedInputs)
            .isNotSameAs(storedInputs);
    }

    @Test
    void testNullInputsAreTreatedAsEmpty() {
        assertThat(WorkflowVariablesResolver.withVariables(null, null, 5L, PlatformType.AUTOMATION)).isEmpty();
    }
}
