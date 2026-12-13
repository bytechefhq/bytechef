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
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

/**
 * @author Ivica Cardic
 */
class CreateA2aProjectToolCallbackIntTest extends AbstractA2aServerToolIntTest {

    private A2aServer a2aServer;
    private String workflowId;

    @BeforeEach
    void beforeEach() {
        a2aServer = createA2aServer(workspaceId);
        workflowId = createWorkflow("Triage");
    }

    @Test
    void testAttachesTheProjectVersionWithTheSelectedWorkflows() {
        Project project = createPublishedProject(workspaceId, "Tickets", workflowId, createWorkflow("Escalate"));

        JsonNode result = callTool("createA2aProject", toolInput(project, 1, "\"" + workflowId + "\""));

        List<A2aProject> a2aProjects = a2aProjectFacade.getA2aServerA2aProjects(a2aServer.getId());

        assertThat(a2aProjects).hasSize(1);

        A2aProject a2aProject = a2aProjects.getFirst();

        assertThat(a2aProject.getProjectId()).isEqualTo(project.getId());
        assertThat(getSkills(a2aProject)).hasSize(1);
        assertThat(result.path("a2aProjectId")
            .asLong()).isEqualTo(a2aProject.getId());
        assertThat(result.path("skills")
            .size()).isEqualTo(1);
        assertThat(result.at("/skills/0/workflowId")
            .asString()).isEqualTo(workflowId);
    }

    @Test
    void testRefusesAProjectOfAnotherWorkspace() {
        Project project = createPublishedProject(createWorkspace("Sales"), "Leads", workflowId);

        JsonNode result = callTool("createA2aProject", toolInput(project, 1, "\"" + workflowId + "\""));

        assertThat(result.path("error")
            .asString()).contains("Project " + project.getId() + " not found in this workspace");
        assertThat(a2aProjectFacade.getA2aServerA2aProjects(a2aServer.getId())).isEmpty();
    }

    @Test
    void testRequiresAtLeastOneWorkflow() {
        Project project = createPublishedProject(workspaceId, "Tickets", workflowId);

        JsonNode result = callTool("createA2aProject", toolInput(project, 1, ""));

        assertThat(result.path("error")
            .asString()).isEqualTo("workflowIds must list at least one workflow");
    }

    @Test
    void testReportsAnUnpublishedProjectVersion() {
        Project project = createPublishedProject(workspaceId, "Tickets", workflowId);

        JsonNode result = callTool("createA2aProject", toolInput(project, 2, "\"" + workflowId + "\""));

        assertThat(result.path("error")
            .asString()).isEqualTo("Version 2 of project " + project.getId() + " is not published");
        assertThat(a2aProjectFacade.getA2aServerA2aProjects(a2aServer.getId())).isEmpty();
    }

    private String toolInput(Project project, int projectVersion, String workflowIds) {
        return "{\"a2aServerId\":" + a2aServer.getId() + ",\"projectId\":" + project.getId() +
            ",\"projectVersion\":" + projectVersion + ",\"workflowIds\":[" + workflowIds + "]}";
    }
}
