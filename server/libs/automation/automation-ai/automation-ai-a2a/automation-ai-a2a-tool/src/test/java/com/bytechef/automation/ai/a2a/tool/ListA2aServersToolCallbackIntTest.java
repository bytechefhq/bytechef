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

package com.bytechef.automation.ai.a2a.tool;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.automation.ai.a2a.domain.A2aServer;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

/**
 * @author Ivica Cardic
 */
class ListA2aServersToolCallbackIntTest extends AbstractA2aServerToolIntTest {

    @Test
    void testListsOnlyTheServersOfTheWorkspace() {
        A2aServer a2aServer = createA2aServer(workspaceId);

        createA2aServer(createWorkspace("Sales"));

        JsonNode result = callTool("listA2aServers", "{}");

        assertThat(result.size()).isEqualTo(1);

        JsonNode server = result.get(0);

        assertThat(server.path("id")
            .asLong()).isEqualTo(a2aServer.getId());
        assertThat(server.path("name")
            .asString()).isEqualTo("Support agent");
        assertThat(server.path("environment")
            .asString()).isEqualTo("PRODUCTION");
        assertThat(server.path("authenticationRequired")
            .asBoolean()).isEqualTo(a2aServer.isAuthenticationRequired());
    }

    @Test
    void testNeverReturnsTheSecretKey() {
        A2aServer a2aServer = createA2aServer(workspaceId);

        String result = callToolForText("listA2aServers", "{}", workspaceId);

        assertThat(result).doesNotContain(a2aServer.getSecretKey(), "secretKey");
    }
}
