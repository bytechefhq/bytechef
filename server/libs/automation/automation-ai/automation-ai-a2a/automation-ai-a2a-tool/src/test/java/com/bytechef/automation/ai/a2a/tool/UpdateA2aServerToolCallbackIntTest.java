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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

import com.bytechef.automation.ai.a2a.domain.A2aServer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

/**
 * @author Ivica Cardic
 */
class UpdateA2aServerToolCallbackIntTest extends AbstractA2aServerToolIntTest {

    private A2aServer a2aServer;

    @BeforeEach
    void beforeEach() {
        a2aServer = createA2aServer(workspaceId);
    }

    @Test
    void testDisablesTheServerLeavingTheOtherFieldsUnchanged() {
        JsonNode result = callTool(
            "updateA2aServer", "{\"a2aServerId\":" + a2aServer.getId() + ",\"enabled\":false}");

        assertThat(result.path("id")
            .asLong()).isEqualTo(a2aServer.getId());
        assertThat(result.path("enabled")
            .asBoolean()).isFalse();

        A2aServer updatedA2aServer = getA2aServer(a2aServer.getId());

        assertThat(updatedA2aServer.isEnabled()).isFalse();
        assertThat(updatedA2aServer.getName()).isEqualTo("Support agent");
        assertThat(updatedA2aServer.getDescription()).isEqualTo("Answers tickets");
        assertThat(updatedA2aServer.isAuthenticationRequired()).isEqualTo(a2aServer.isAuthenticationRequired());
    }

    @Test
    void testRefusesAServerOfAnotherWorkspace() {
        long otherWorkspaceId = createWorkspace("Sales");

        A2aServer otherA2aServer = createA2aServer(otherWorkspaceId);

        JsonNode result = callTool(
            "updateA2aServer", "{\"a2aServerId\":" + otherA2aServer.getId() + ",\"name\":\"Other\"}");

        assertThat(result.path("error")
            .asString()).contains("A2A server " + otherA2aServer.getId() + " not found in this workspace");
        assertThat(a2aServerFacade.getWorkspaceA2aServers(otherWorkspaceId))
            .extracting(A2aServer::getName)
            .containsExactly("Support agent");
    }

    @Test
    void testRejectsAnUpdateWithoutFields() {
        JsonNode result = callTool("updateA2aServer", "{\"a2aServerId\":" + a2aServer.getId() + "}");

        assertThat(result.path("error")
            .asString()).contains("at least one of name, description, enabled or authenticationRequired");
    }

    @Test
    void testRejectsABlankName() {
        JsonNode result = callTool(
            "updateA2aServer", "{\"a2aServerId\":" + a2aServer.getId() + ",\"name\":\" \"}");

        assertThat(result.path("error")
            .asString()).isEqualTo("name must not be blank");
    }

    @Test
    void testReportsADeniedUpdateAndKeepsTheServer() {
        when(permissionService.hasResourceScope(any(), eq("A2aServer"), eq("A2A_EDIT"))).thenReturn(false);

        JsonNode result = callTool(
            "updateA2aServer", "{\"a2aServerId\":" + a2aServer.getId() + ",\"enabled\":false}");

        assertThat(result.path("error")
            .asString()).isEqualTo(AbstractA2aServerToolCallback.ACCESS_DENIED_MESSAGE);

        A2aServer unchangedA2aServer = getA2aServer(a2aServer.getId());

        assertThat(unchangedA2aServer.isEnabled()).isTrue();
    }
}
