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

package com.bytechef.ai.copilot.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.agui.core.agent.AgentSubscriber;
import com.agui.core.agent.RunAgentParameters;
import com.agui.core.event.RunErrorEvent;
import com.agui.core.message.BaseMessage;
import com.agui.server.LocalAgent;
import com.bytechef.ai.agent.AgentStateConstants;
import com.bytechef.ai.copilot.constant.CopilotConstants;
import com.bytechef.tenant.TenantContext;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/**
 * @author Ivica Cardic
 */
class CopilotAiSkillGeneratorTest {

    @Test
    void testGenerateAiSkillRunsTheSkillsBuildAgentAutonomouslyOnTheDraft() {
        LocalAgent localAgent = newAgent(null);

        CopilotAiSkillGeneratorImpl generator = new CopilotAiSkillGeneratorImpl(List.of(localAgent));

        TenantContext.runWithTenantId("acme", () -> generator.generateAiSkill(1061L, "meeting notes", 1L));

        RunAgentParameters runAgentParameters = captureParameters(localAgent);

        Map<String, Object> stateMap = runAgentParameters.getState()
            .getState();

        assertThat(stateMap).containsEntry("autonomous", true)
            .containsEntry("mode", "BUILD")
            .containsEntry("parameters", Map.of("intent", "create_skill", "skillId", "1061"))
            .containsEntry(AgentStateConstants.STATE_ENVIRONMENT_ID, 1L)
            .containsEntry(CopilotConstants.STATE_TENANT_ID, "acme");

        List<BaseMessage> messages = runAgentParameters.getMessages();

        assertThat(messages).singleElement()
            .extracting(BaseMessage::getContent)
            .isEqualTo("meeting notes");
    }

    @Test
    void testGenerateAiSkillFailsWhenTheRunEndsWithARunError() {
        LocalAgent localAgent = newAgent("No AI provider is enabled");

        CopilotAiSkillGeneratorImpl generator = new CopilotAiSkillGeneratorImpl(List.of(localAgent));

        assertThatThrownBy(() -> generator.generateAiSkill(1061L, "meeting notes", 1L))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("skillId=1061")
            .hasMessageContaining("No AI provider is enabled");
    }

    @Test
    void testGenerateAiSkillFailsWithoutTheSkillsBuildAgent() {
        LocalAgent localAgent = mock(LocalAgent.class);

        when(localAgent.getAgentId()).thenReturn("skills_ask");

        CopilotAiSkillGeneratorImpl generator = new CopilotAiSkillGeneratorImpl(List.of(localAgent));

        assertThatThrownBy(() -> generator.generateAiSkill(1061L, "meeting notes", 1L))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("skills_build");
    }

    private static LocalAgent newAgent(@Nullable String runError) {
        LocalAgent localAgent = mock(LocalAgent.class);

        when(localAgent.getAgentId()).thenReturn("skills_build");

        doAnswer(invocation -> {
            AgentSubscriber subscriber = invocation.getArgument(1);

            if (runError != null) {
                RunErrorEvent runErrorEvent = new RunErrorEvent();

                runErrorEvent.setError(runError);

                subscriber.onRunErrorEvent(runErrorEvent);
            }

            subscriber.onRunFinalized(null);

            return null;
        }).when(localAgent)
            .runAgent(any(RunAgentParameters.class), any(AgentSubscriber.class));

        return localAgent;
    }

    private static RunAgentParameters captureParameters(LocalAgent localAgent) {
        ArgumentCaptor<RunAgentParameters> parametersCaptor = ArgumentCaptor.forClass(RunAgentParameters.class);

        verify(localAgent).runAgent(parametersCaptor.capture(), any(AgentSubscriber.class));

        return parametersCaptor.getValue();
    }
}
