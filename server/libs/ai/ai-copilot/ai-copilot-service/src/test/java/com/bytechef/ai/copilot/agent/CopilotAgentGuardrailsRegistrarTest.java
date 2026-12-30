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

package com.bytechef.ai.copilot.agent;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.agui.server.LocalAgent;
import com.bytechef.platform.ai.guardrails.WorkspaceGuardrailsProvider;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

/**
 * @author Ivica Cardic
 */
class CopilotAgentGuardrailsRegistrarTest {

    private final CopilotSpringAIAgent firstAgent = mock(CopilotSpringAIAgent.class);
    private final CopilotSpringAIAgent secondAgent = mock(CopilotSpringAIAgent.class);
    private final WorkspaceGuardrailsProvider workspaceGuardrailsProvider = mock(WorkspaceGuardrailsProvider.class);

    @Test
    void testEveryCopilotAgentGetsTheWorkspaceGuardrailsWithoutTheCoordinator() {
        new ApplicationContextRunner()
            .withPropertyValues("bytechef.ai.copilot.enabled=true", "bytechef.coordinator.enabled=false")
            .withBean("firstAgent", LocalAgent.class, () -> firstAgent)
            .withBean("secondAgent", LocalAgent.class, () -> secondAgent)
            .withBean(WorkspaceGuardrailsProvider.class, () -> workspaceGuardrailsProvider)
            .withUserConfiguration(CopilotAgentGuardrailsRegistrar.class)
            .run(context -> {
                verify(firstAgent).setWorkspaceGuardrailsProviders(List.of(workspaceGuardrailsProvider));
                verify(secondAgent).setWorkspaceGuardrailsProviders(List.of(workspaceGuardrailsProvider));
            });
    }

    @Test
    void testAnEditionWithoutWorkspaceGuardrailsStarts() {
        new ApplicationContextRunner()
            .withPropertyValues("bytechef.ai.copilot.enabled=true")
            .withBean("firstAgent", LocalAgent.class, () -> firstAgent)
            .withUserConfiguration(CopilotAgentGuardrailsRegistrar.class)
            .run(context -> {
                assertThat(context).hasNotFailed();

                verify(firstAgent).setWorkspaceGuardrailsProviders(List.of());
            });
    }
}
