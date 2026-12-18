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

import com.bytechef.automation.ai.a2a.domain.A2aProject;
import com.bytechef.automation.ai.a2a.domain.A2aServer;
import com.bytechef.automation.configuration.domain.Project;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

/**
 * @author Ivica Cardic
 */
class DeleteA2aProjectToolCallbackIntTest extends AbstractA2aServerToolIntTest {

    private A2aProject a2aProject;
    private A2aServer a2aServer;
    private Project project;

    @BeforeEach
    void beforeEach() {
        a2aServer = createA2aServer(workspaceId);

        String workflowId = createWorkflow("Triage");

        project = createPublishedProject(workspaceId, "Tickets", workflowId);

        a2aProject = attachProject(a2aServer, project, workflowId);
    }

    @Test
    void testDetachesTheProjectFromTheServerAndKeepsTheProject() {
        JsonNode result = callTool("deleteA2aProject", toolInput(a2aServer));

        assertThat(result.path("a2aProjectId")
            .asLong()).isEqualTo(a2aProject.getId());
        assertThat(result.path("deleted")
            .asBoolean()).isTrue();
        assertThat(a2aProjectFacade.getA2aServerA2aProjects(a2aServer.getId())).isEmpty();
        assertThat(projectRepository.findById(project.getId())).isPresent();
    }

    @Test
    void testRefusesAServerOfAnotherWorkspace() {
        A2aServer otherA2aServer = createA2aServer(createWorkspace("Sales"));

        JsonNode result = callTool("deleteA2aProject", toolInput(otherA2aServer));

        assertThat(result.path("error")
            .asString()).contains("A2A server " + otherA2aServer.getId() + " not found in this workspace");
        assertThat(a2aProjectFacade.getA2aServerA2aProjects(a2aServer.getId())).hasSize(1);
    }

    @Test
    void testRefusesAProjectOfAnotherServer() {
        A2aServer otherA2aServer = createA2aServer(workspaceId);

        JsonNode result = callTool("deleteA2aProject", toolInput(otherA2aServer));

        assertThat(result.path("error")
            .asString()).contains("is not attached to A2A server " + otherA2aServer.getId());
        assertThat(a2aProjectFacade.getA2aServerA2aProjects(a2aServer.getId())).hasSize(1);
    }

    private String toolInput(A2aServer server) {
        return "{\"a2aServerId\":" + server.getId() + ",\"a2aProjectId\":" + a2aProject.getId() + "}";
    }
}
