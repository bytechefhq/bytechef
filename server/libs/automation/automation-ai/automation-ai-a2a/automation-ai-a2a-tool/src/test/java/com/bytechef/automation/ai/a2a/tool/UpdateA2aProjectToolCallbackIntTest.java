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
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.automation.ai.a2a.domain.A2aProject;
import com.bytechef.automation.ai.a2a.domain.A2aServer;
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.platform.constant.PlatformType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import tools.jackson.databind.JsonNode;

/**
 * @author Ivica Cardic
 */
class UpdateA2aProjectToolCallbackIntTest extends AbstractA2aServerToolIntTest {

    private A2aProject a2aProject;
    private A2aServer a2aServer;
    private String firstWorkflowId;
    private String secondWorkflowId;

    @BeforeEach
    void beforeEach() {
        a2aServer = createA2aServer(workspaceId);
        firstWorkflowId = createWorkflow("Triage");
        secondWorkflowId = createWorkflow("Escalate");

        Project project = createPublishedProject(workspaceId, "Tickets", firstWorkflowId, secondWorkflowId);

        a2aProject = attachProject(a2aServer, project, firstWorkflowId);
    }

    @Test
    void testReplacesTheExposedWorkflows() {
        when(
            principalJobService.getJobIds(
                eq(Job.Status.STARTED), isNull(), isNull(), anyList(), eq(PlatformType.AUTOMATION), anyList(),
                eq(false), eq(0)))
                    .thenReturn(Page.empty());

        JsonNode result = callTool(
            "updateA2aProject", toolInput(a2aServer, "\"" + secondWorkflowId + "\""));

        assertThat(result.path("a2aProjectId")
            .asLong()).isEqualTo(a2aProject.getId());
        assertThat(result.path("skills")
            .size()).isEqualTo(1);
        assertThat(result.at("/skills/0/workflowId")
            .asString()).isEqualTo(secondWorkflowId);
        assertThat(getSkills(a2aProject)).hasSize(1);
    }

    @Test
    void testRefusesAProjectOfAnotherServer() {
        A2aServer otherA2aServer = createA2aServer(workspaceId);

        JsonNode result = callTool(
            "updateA2aProject", toolInput(otherA2aServer, "\"" + secondWorkflowId + "\""));

        assertThat(result.path("error")
            .asString()).contains(
                "A2A project " + a2aProject.getId() + " is not attached to A2A server " + otherA2aServer.getId());

        JsonNode server = callTool("getA2aServer", "{\"a2aServerId\":" + a2aServer.getId() + "}");

        assertThat(server.at("/projects/0/skills/0/workflowId")
            .asString()).isEqualTo(firstWorkflowId);
    }

    @Test
    void testPointsAnEmptyWorkflowListToDeleteA2aProject() {
        JsonNode result = callTool("updateA2aProject", toolInput(a2aServer, ""));

        assertThat(result.path("error")
            .asString()).contains("deleteA2aProject");
        assertThat(getSkills(a2aProject)).hasSize(1);
    }

    private String toolInput(A2aServer server, String workflowIds) {
        return "{\"a2aServerId\":" + server.getId() + ",\"a2aProjectId\":" + a2aProject.getId() +
            ",\"workflowIds\":[" + workflowIds + "]}";
    }
}
