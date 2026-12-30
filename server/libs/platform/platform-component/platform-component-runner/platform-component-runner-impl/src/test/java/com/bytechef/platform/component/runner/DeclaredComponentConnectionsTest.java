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

package com.bytechef.platform.component.runner;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.platform.component.ComponentConnection;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class DeclaredComponentConnectionsTest {

    private static final ComponentConnection MODEL_CONNECTION = new ComponentConnection(
        "openAi", 1, 1L, Map.of("token", "model"), null);
    private static final ComponentConnection SLACK_CONNECTION = new ComponentConnection(
        "slack", 1, 2L, Map.of("token", "slack"), null);

    private static final Map<String, ComponentConnection> COMPONENT_CONNECTIONS = Map.of(
        "openAi_1", MODEL_CONNECTION, "my_slack", SLACK_CONNECTION);

    @Test
    void testOfKeepsOnlyTheDeclaredConnections() {
        assertThat(DeclaredComponentConnections.of(createExtensions("my_slack", "slack"), COMPONENT_CONNECTIONS))
            .isEqualTo(Map.of("my_slack", SLACK_CONNECTION));
    }

    @Test
    void testOfWithoutDeclaredConnectionsIsEmpty() {
        assertThat(DeclaredComponentConnections.of(Map.of(), COMPONENT_CONNECTIONS)).isEmpty();
    }

    @Test
    void testOfLeavesOutADeclaredConnectionThatIsNotSet() {
        assertThat(DeclaredComponentConnections.of(createExtensions("my_github", "github"), COMPONENT_CONNECTIONS))
            .isEmpty();
    }

    @Test
    void testOfLeavesOutAConnectionOfAnotherComponentWithTheSameName() {
        assertThat(DeclaredComponentConnections.of(createExtensions("openAi_1", "slack"), COMPONENT_CONNECTIONS))
            .isEmpty();
    }

    private static Map<String, ?> createExtensions(String name, String componentName) {
        return Map.of("connections", Map.of(name, Map.of("componentName", componentName, "componentVersion", 1)));
    }
}
