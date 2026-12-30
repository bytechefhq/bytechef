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

package com.bytechef.platform.ai.guardrails;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.component.definition.Context;
import com.bytechef.platform.ai.guardrails.exception.GuardrailsException;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class AgentGuardrailsTest {

    @Test
    void testRefusedToolInputIsAnsweredWithAnErrorAndTheToolIsNotRun() {
        WorkspaceGuardrails workspaceGuardrails = mock(WorkspaceGuardrails.class);

        when(workspaceGuardrails.checkToolInput("{\"key\":\"masked\"}")).thenReturn(Optional.of("not \"run\""));
        when(workspaceGuardrails.checkToolInput("{}")).thenReturn(Optional.empty());

        AgentGuardrails agentGuardrails = AgentGuardrails.of(
            List.of((platformType, jobPrincipalId, workflowId) -> Optional.of(workspaceGuardrails)),
            mock(Context.class));
        ToolCallback toolCallback = mock(ToolCallback.class);
        ToolContext toolContext = new ToolContext(Map.of());

        when(toolCallback.call("{}")).thenReturn("done");
        when(toolCallback.call("{}", toolContext)).thenReturn("done with context");

        ToolCallback checkedToolCallback = agentGuardrails.checkToolInput(toolCallback);

        assertThat(checkedToolCallback.call("{\"key\":\"masked\"}")).isEqualTo("{\"error\":\"not \\\"run\\\"\"}");
        assertThat(checkedToolCallback.call("{\"key\":\"masked\"}", toolContext)).contains("error");

        verifyNoInteractions(toolCallback);

        assertThat(checkedToolCallback.call("{}")).isEqualTo("done");
        assertThat(checkedToolCallback.call("{}", toolContext)).isEqualTo("done with context");
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void testUnreadablePolicyIsLoggedWithItsCause(CapturedOutput capturedOutput) {
        assertThatThrownBy(
            () -> AgentGuardrails.of(
                List.of((platformType, jobPrincipalId, workflowId) -> {
                    throw new IllegalStateException("database error");
                }), mock(Context.class)))
                    .isInstanceOf(GuardrailsException.class)
                    .hasMessage("The workspace guardrails could not be read");
        assertThat(capturedOutput.getAll()).contains("IllegalStateException: database error");
    }

    @Test
    void testRefusalOfAProviderKeepsItsReason() {
        GuardrailsException guardrailsException = new GuardrailsException("no workspace");

        assertThatThrownBy(
            () -> AgentGuardrails.of(
                List.of((platformType, jobPrincipalId, workflowId) -> {
                    throw guardrailsException;
                }), mock(Context.class))).isSameAs(guardrailsException);
    }

    @Test
    void testToolsOfARunWithoutGuardrailsAreNotWrapped() {
        AgentGuardrails agentGuardrails = AgentGuardrails.of(List.of(), mock(Context.class));
        ToolCallback toolCallback = mock(ToolCallback.class);

        assertThat(agentGuardrails.checkToolInput(toolCallback)).isSameAs(toolCallback);
    }

    @Test
    void testFailureOfANestedToolIsRaisedAgainByTheNextTool() {
        AgentGuardrails agentGuardrails = AgentGuardrails.of(List.of(), mock(Context.class));
        GuardrailsException guardrailsException = new GuardrailsException("prompt not checked");
        ToolCallback nestedToolCallback = mock(ToolCallback.class);
        ToolCallback taskOutputToolCallback = mock(ToolCallback.class);

        when(nestedToolCallback.call(any())).thenThrow(new IllegalStateException(guardrailsException));
        when(taskOutputToolCallback.call(any())).thenReturn("Status: Failed");

        ToolCallback guardedNestedToolCallback = agentGuardrails.propagateFailures(nestedToolCallback);
        ToolCallback guardedTaskOutputToolCallback = agentGuardrails.propagateFailures(taskOutputToolCallback);

        assertThatThrownBy(() -> guardedNestedToolCallback.call("{}")).isSameAs(guardrailsException);
        assertThatThrownBy(() -> guardedTaskOutputToolCallback.call("{}")).isSameAs(guardrailsException);
    }

    @Test
    void testOtherToolFailuresAreLeftAlone() {
        AgentGuardrails agentGuardrails = AgentGuardrails.of(List.of(), mock(Context.class));
        IllegalStateException exception = new IllegalStateException("not reachable");
        ToolCallback failingToolCallback = mock(ToolCallback.class);
        ToolCallback toolCallback = mock(ToolCallback.class);

        when(failingToolCallback.call(any())).thenThrow(exception);
        when(toolCallback.call(any())).thenReturn("done");

        ToolCallback guardedFailingToolCallback = agentGuardrails.propagateFailures(failingToolCallback);
        ToolCallback guardedToolCallback = agentGuardrails.propagateFailures(toolCallback);

        assertThatThrownBy(() -> guardedFailingToolCallback.call("{}")).isSameAs(exception);
        assertThat(guardedToolCallback.call("{}")).isEqualTo("done");
    }
}
