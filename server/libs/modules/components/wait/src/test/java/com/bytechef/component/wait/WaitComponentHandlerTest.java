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

package com.bytechef.component.wait;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import com.bytechef.platform.component.domain.ComponentDefinition;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.test.jsonasssert.JsonFileAssert;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
public class WaitComponentHandlerTest {

    private final WaitComponentHandler waitComponentHandler = new WaitComponentHandler(
        mock(ClusterElementDefinitionService.class));

    @Test
    public void testGetComponentDefinition() {
        JsonFileAssert.assertEquals("definition/wait_v1.json", waitComponentHandler.getDefinition());
    }

    @Test
    public void testOnlyAskAndWaitHasChannels() {
        ComponentDefinition componentDefinition = new ComponentDefinition(waitComponentHandler.getDefinition());

        assertThat(componentDefinition.isClusterRoot("askAndWait")).isTrue();
        assertThat(componentDefinition.isClusterRoot("afterTimeInterval")).isFalse();
        assertThat(componentDefinition.isClusterRoot("atSpecifiedTime")).isFalse();
        assertThat(componentDefinition.isClusterRoot("onWebhookCall")).isFalse();
    }
}
