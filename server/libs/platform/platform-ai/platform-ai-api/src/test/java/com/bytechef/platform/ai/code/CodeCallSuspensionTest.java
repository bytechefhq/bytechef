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

package com.bytechef.platform.ai.code;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.ActionContext.Suspend;
import com.bytechef.platform.component.definition.ActionContextAware;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class CodeCallSuspensionTest {

    @Test
    void testCheckClusterElements() {
        Map<String, ?> approval = Map.of("type", "approval/v1/requestApproval");
        Map<String, ?> gate = Map.of(
            "type", "aiAgentUtils/v1/approvalToolGate", "clusterElements", Map.of("tools", List.of()));
        Map<String, ?> nested = Map.of("type", "team/v1/agent", "clusterElements", Map.of("tools", List.of(approval)));

        for (Map<String, ?> element : List.of(approval, gate, nested)) {
            assertThatThrownBy(() -> CodeCallSuspension.checkClusterElements(Map.of("tools", List.of(element))))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("cannot pause the run");
        }

        assertThatCode(() -> {
            CodeCallSuspension.checkClusterElements(null);
            CodeCallSuspension.checkClusterElements(
                Map.of("model", Map.of("type", "openAi/v1/model"), "tools", List.of(Map.of("type", "slack/v1/post"))));
        }).doesNotThrowAnyException();
    }

    @Test
    void testCheckNotSuspended() {
        ActionContextAware actionContext = mock(ActionContextAware.class);

        assertThatCode(() -> CodeCallSuspension.checkNotSuspended(actionContext)).doesNotThrowAnyException();
        assertThatCode(() -> CodeCallSuspension.checkNotSuspended(mock(ActionContext.class)))
            .doesNotThrowAnyException();

        when(actionContext.getSuspend()).thenReturn(new Suspend(Map.of(), null));

        assertThatThrownBy(() -> CodeCallSuspension.checkNotSuspended(actionContext))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("cannot pause the run");
    }
}
