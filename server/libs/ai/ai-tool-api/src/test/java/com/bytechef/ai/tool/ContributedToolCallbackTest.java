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

package com.bytechef.ai.tool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;

/**
 * @author Ivica Cardic
 */
class ContributedToolCallbackTest {

    @Test
    void testApprovalIsExemptibleByDefault() {
        ToolCallback toolCallback = newToolCallback("publishProject");

        List<ContributedToolCallback> contributedToolCallbacks = List.of(
            ContributedToolCallback.of(toolCallback), new ContributedToolCallback(toolCallback, true, true),
            ContributedToolCallback.of(List.of(toolCallback))
                .getFirst(),
            ContributedToolCallback.of(List.of(toolCallback), Set.of("publishProject"), Set.of("publishProject"))
                .getFirst());

        assertThat(contributedToolCallbacks).allMatch(ContributedToolCallback::approvalExemptible);
    }

    @Test
    void testWithApprovalNotExemptibleChangesOnlyTheNamedTools() {
        ToolCallback toolCallback = newToolCallback("createByteChefApp");

        ContributedToolCallback contributedToolCallback = new ContributedToolCallback(toolCallback, true, true);

        assertThat(contributedToolCallback.withApprovalNotExemptible(Set.of("createByteChefApp")))
            .isEqualTo(new ContributedToolCallback(toolCallback, true, true, false, null));
        assertThat(contributedToolCallback.withApprovalNotExemptible(Set.of("publishProject")))
            .isEqualTo(contributedToolCallback);
    }

    @Test
    void testWithArgumentCheckChangesOnlyTheNamedTools() {
        ToolCallback toolCallback = newToolCallback("createByteChefApp");
        ToolArgumentCheck toolArgumentCheck = arguments -> null;

        ContributedToolCallback contributedToolCallback = new ContributedToolCallback(toolCallback, true, true);

        assertThat(contributedToolCallback.withArgumentCheck(Map.of("createByteChefApp", toolArgumentCheck)))
            .isEqualTo(new ContributedToolCallback(toolCallback, true, true, true, toolArgumentCheck));
        assertThat(contributedToolCallback.withArgumentCheck(Map.of("publishProject", toolArgumentCheck)))
            .isEqualTo(contributedToolCallback);
    }

    private static ToolCallback newToolCallback(String name) {
        ToolCallback toolCallback = mock(ToolCallback.class);

        when(toolCallback.getToolDefinition()).thenReturn(
            ToolDefinition.builder()
                .name(name)
                .inputSchema("{}")
                .build());

        return toolCallback;
    }
}
