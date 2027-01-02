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

package com.bytechef.component.ai.agent.chat.memory.jdbc.util;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.component.definition.Parameters;
import com.bytechef.platform.component.definition.ClusterElementContextAware;
import com.bytechef.platform.component.definition.ClusterElementContextAware.ClusterElementFunction;
import com.bytechef.platform.component.definition.ai.agent.DataSourceFunction;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class JdbcChatMemoryUtilsTest {

    @Test
    void testGetClusterElementFirstMessagesReportsInvalidAddress() {
        assertThatThrownBy(() -> getOptions(new IllegalArgumentException("invalid address")))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("invalid address");
    }

    @Test
    void testGetClusterElementFirstMessagesWithoutConnection() throws Exception {
        assertThat(getOptions(new NullPointerException())).isEmpty();
    }

    private static List<?> getOptions(RuntimeException exception) throws Exception {
        DataSourceFunction dataSourceFunction = (
            inputParameters, connectionParameters, extensions, componentConnections) -> {

            throw exception;
        };

        ClusterElementContextAware context = mock(ClusterElementContextAware.class);

        when(context.resolveClusterElement(any(), any())).thenAnswer(invocation -> {
            ClusterElementFunction<?> clusterElementFunction = invocation.getArgument(1);

            return clusterElementFunction.apply(
                dataSourceFunction, mock(Parameters.class), mock(Parameters.class), mock(Parameters.class), Map.of(),
                context);
        });

        return JdbcChatMemoryUtils.getClusterElementFirstMessages()
            .apply(mock(Parameters.class), mock(Parameters.class), Map.of(), "", context);
    }
}
