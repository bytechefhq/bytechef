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

package com.bytechef.component.ai.llm.util;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;

import com.bytechef.exception.ErrorType;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.component.visibility.exception.ComponentDisabledException;
import com.bytechef.platform.configuration.domain.ClusterElement;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.ai.tool.execution.ToolExecutionException;

/**
 * @author Ivica Cardic
 */
class ToolEnabledUtilsTest {

    private static final ClusterElement CLUSTER_ELEMENT = new ClusterElement(
        null, null, Map.of(), null, "slack/v1/sendMessage", Map.of(), "slack_1");

    private static final ToolDefinition TOOL_DEFINITION = ToolDefinition.builder()
        .name("SLACK_SEND_MESSAGE")
        .description("Send a message")
        .inputSchema("{}")
        .build();

    private final ClusterElementDefinitionService clusterElementDefinitionService =
        mock(ClusterElementDefinitionService.class);

    @Test
    void testAnEnabledToolHasNoRefusal() {
        assertThat(ToolEnabledUtils.fetchRefusal(CLUSTER_ELEMENT, clusterElementDefinitionService)).isEmpty();
    }

    @Test
    void testADisabledToolIsRefusedWithTheMessageOfThePolicy() {
        failCheckWith(new ComponentDisabledException("disabled by an administrator", mock(ErrorType.class)));

        assertThatThrownBy(
            () -> ToolEnabledUtils.checkToolEnabled(
                CLUSTER_ELEMENT, TOOL_DEFINITION, clusterElementDefinitionService))
                    .isInstanceOf(ToolExecutionException.class)
                    .hasMessage("disabled by an administrator");
    }

    @Test
    void testAFailedCheckRefusesTheToolWithoutTechnicalText() {
        failCheckWith(new IllegalStateException("ERROR: relation component_policy does not exist"));

        assertThatThrownBy(
            () -> ToolEnabledUtils.checkToolEnabled(
                CLUSTER_ELEMENT, TOOL_DEFINITION, clusterElementDefinitionService))
                    .isInstanceOf(ToolExecutionException.class)
                    .hasMessage(ToolEnabledUtils.CHECK_FAILED_MESSAGE);

        Optional<RuntimeException> refusalOptional = ToolEnabledUtils.fetchRefusal(
            CLUSTER_ELEMENT, clusterElementDefinitionService);

        assertThat(refusalOptional).hasValueSatisfying(
            refusal -> assertThat(refusal).hasMessage(ToolEnabledUtils.CHECK_FAILED_MESSAGE));
    }

    private void failCheckWith(RuntimeException exception) {
        doThrow(exception).when(clusterElementDefinitionService)
            .checkToolEnabled("slack", 1, "sendMessage");
    }
}
