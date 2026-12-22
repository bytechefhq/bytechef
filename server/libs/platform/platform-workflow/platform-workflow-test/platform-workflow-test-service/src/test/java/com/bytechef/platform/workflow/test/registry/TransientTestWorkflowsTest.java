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

package com.bytechef.platform.workflow.test.registry;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.tenant.TenantContext;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class TransientTestWorkflowsTest {

    private static final String DEFINITION = """
        {"tasks": [{"name": "agent", "type": "aiAgent/v1/chat", "parameters": {}}]}
        """;

    private final TransientTestWorkflows transientTestWorkflows = new TransientTestWorkflows();

    @Test
    void testRegisteredWorkflowIsServed() {
        String id = transientTestWorkflows.register(DEFINITION);

        assertThat(id).startsWith("aiAgentTest:");
        assertThat(transientTestWorkflows.fetch(id))
            .hasValueSatisfying(workflow -> {
                assertThat(workflow.getId()).isEqualTo(id);
                assertThat(workflow.getDefinition()).isEqualTo(DEFINITION);
            });
    }

    @Test
    void testTwoRegistrationsGetDistinctIds() {
        String firstId = transientTestWorkflows.register(DEFINITION);
        String secondId = transientTestWorkflows.register(DEFINITION);

        assertThat(firstId).isNotEqualTo(secondId);
    }

    @Test
    void testAnotherTenantCannotSeeIt() {
        String id = transientTestWorkflows.register(DEFINITION);

        Optional<Workflow> workflowOptional = TenantContext.callWithTenantId(
            "other", () -> transientTestWorkflows.fetch(id));

        assertThat(workflowOptional).isEmpty();
    }

    @Test
    void testRemovedWorkflowIsGone() {
        String id = transientTestWorkflows.register(DEFINITION);

        transientTestWorkflows.remove(id);

        assertThat(transientTestWorkflows.fetch(id)).isEmpty();
    }
}
